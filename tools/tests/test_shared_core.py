"""Regression tests using synthetic checkouts, never the developer's production sources."""
from contextlib import redirect_stdout
import io
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import shared_core as core


class SharedCoreTests(unittest.TestCase):
    rel = "src/main/java/com/sss/core/Scale.java"
    base = b"class Scale {}\n"
    changed = b"class Scale { int precision; }\n"

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.roots = [Path(tmp.name).resolve() / v for v in core.VERSIONS]
        self.src = self.roots[1] / self.rel
        for root, version in zip(self.roots, core.VERSIONS):
            java = root / self.rel
            java.parent.mkdir(parents=True)
            java.write_bytes(self.base)
            pin = root / core.MANIFEST
            pin.parent.mkdir()
            pin.write_bytes(core.encode({self.rel: core.digest(self.base)}))
            meta = root / "src/main/resources/META-INF"
            meta.mkdir(parents=True)
            (meta / ("mods.toml" if version == core.VERSIONS[0] else "neoforge.mods.toml")).write_text(
                f'[[mods]]\nmodId="crypto_economy"\n[[dependencies.crypto_economy]]\nmodId="minecraft"\nversionRange="[{version}]"\n',
                encoding="utf-8"
            )
            subprocess.run(["git", "init", "-q", "-b", "refactor/test", str(root)], check=True)
        self.output = redirect_stdout(io.StringIO())
        self.output.__enter__()
        self.addCleanup(self.output.__exit__, None, None, None)

    def test_check_locally_or_across_ports_without_edits(self):
        core.check_local(self.roots[1])
        self.assertEqual(0, core.cross("check", self.roots))

    def test_dry_run_then_apply_idempotent(self):
        self.src.write_bytes(self.changed)
        with self.assertRaisesRegex(ValueError, "drift"):
            core.check_local(self.roots[1])
        self.assertEqual(1, core.cross("check", self.roots))
        self.assertEqual(0, core.cross("plan", self.roots))
        self.assertEqual(self.base, (self.roots[0] / self.rel).read_bytes())
        self.assertEqual(0, core.cross("apply", self.roots))
        self.assertEqual(0, core.cross("apply", self.roots))
        self.assertEqual(0, core.cross("check", self.roots))
        for root in self.roots:
            self.assertEqual(self.changed, (root / self.rel).read_bytes())
            core.check_local(root)

    def test_divergence_does_not_partially_update_first_port(self):
        self.src.write_bytes(self.changed)
        (self.roots[2] / self.rel).write_bytes(b"independent edit")
        with self.assertRaisesRegex(ValueError, "diverged"):
            core.cross("apply", self.roots)
        self.assertEqual(self.base, (self.roots[0] / self.rel).read_bytes())

    def test_interrupted_sync_can_resume(self):
        self.src.write_bytes(self.changed)
        (self.roots[0] / self.rel).write_bytes(self.changed)
        (self.roots[0] / core.MANIFEST).write_bytes(core.encode({self.rel: core.digest(self.changed)}))
        self.assertEqual(0, core.cross("apply", self.roots))
        self.assertEqual(0, core.cross("check", self.roots))

    def test_refuses_release_branch_and_wrong_version(self):
        self.src.write_bytes(self.changed)
        subprocess.run(["git", "-C", str(self.roots[2]), "symbolic-ref", "HEAD", "refs/heads/26.3"], check=True)
        with self.assertRaisesRegex(ValueError, "release branch"):
            core.cross("apply", self.roots)
        self.assertEqual(self.base, (self.roots[0] / self.rel).read_bytes())
        with self.assertRaises((ValueError, FileNotFoundError)):
            core.cross("plan", self.roots[::-1])
        with self.assertRaisesRegex(ValueError, "distinct"):
            core.cross("plan", [self.roots[0]] * 3)

    def test_manifest_paths_and_changed_manifest_rejected(self):
        for rel in ("../outside.java", "/outside.java", self.rel + "/../Else.java"):
            with self.assertRaises(ValueError):
                core.parse_manifest(core.encode({rel: "0" * 64}))
        data = core.encode({self.rel: core.digest(self.base)})
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            core.parse_manifest(data + data)
        (self.roots[2] / core.MANIFEST).write_bytes(core.encode({self.rel: "0" * 64}))
        with self.assertRaisesRegex(ValueError, "Conflicting manifest"):
            core.cross("plan", self.roots)

    def test_line_endings_do_not_trigger_writes(self):
        (self.roots[0] / self.rel).write_bytes(self.base.replace(b"\n", b"\r\n"))
        self.assertEqual(0, core.cross("check", self.roots))
        with patch.object(core, "replace_if_expected", side_effect=AssertionError):
            self.assertEqual(0, core.cross("apply", self.roots))


if __name__ == "__main__":
    unittest.main()
