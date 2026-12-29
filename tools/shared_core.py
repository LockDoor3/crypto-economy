#!/usr/bin/env python3
"""Check or sync the explicitly approved, loader-neutral subset of Crypto Economy.

check-local never consults another checkout; check and plan never write.
The canonical edition is Minecraft 1.21.1. No mode touches Git's index or remotes.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile

MANIFEST = "tools/shared-core.sha256"
VERSIONS = ("1.20.1", "1.21.1", "26.3")
CANONICAL = 1
JAVA_PATH = re.compile(r"src/main/java/com/sss/(?:[A-Za-z_][A-Za-z_0-9]*/)*[A-Za-z_][A-Za-z_0-9]*\.java")


def digest(data):
    # Git's text checkout setting may change CRLF only.
    return hashlib.sha256(data.replace(b"\r\n", b"\n")).hexdigest()


def regular(root, rel):
    path = root / rel
    # resolve() also detects a Windows junction in the middle of the path.
    if path.resolve(strict=True) != path or not path.is_file():
        raise ValueError(f"Not a regular in-tree file: {path}")
    return path


def parse_manifest(data):
    entries = {}
    seen = set()
    for line in data.decode("ascii").splitlines():
        fields = line.split("  ")
        if len(fields) != 2 or not re.fullmatch(r"[a-f0-9]{64}", fields[0]) or not JAVA_PATH.fullmatch(fields[1]):
            raise ValueError("Invalid shared-core manifest entry")
        sha, rel = fields
        if rel.casefold() in seen:
            raise ValueError(f"Duplicate manifest path: {rel}")
        seen.add(rel.casefold())
        entries[rel] = sha
    if not entries:
        raise ValueError("Empty shared-core manifest")
    return entries


def encode(entries):
    return "".join(f"{sha}  {rel}\n" for rel, sha in sorted(entries.items())).encode("ascii")


def manifest(root):
    return parse_manifest(regular(root, MANIFEST).read_bytes())


def identity(root, version):
    toml = "mods.toml" if version == VERSIONS[0] else "neoforge.mods.toml"
    data = regular(root, "src/main/resources/META-INF/" + toml).read_text(encoding="utf-8-sig")
    parts = data.split("[[dependencies.crypto_economy]]")
    if 'modId="crypto_economy"' not in parts[0] or not any(
        'modId="minecraft"' in section.split("[[", 1)[0] and
        f'versionRange="[{version}]"' in section.split("[[", 1)[0] for section in parts[1:]
    ):
        raise ValueError(f"{root} is not the expected Crypto Economy {version} checkout")


def require_feature_branch(root):
    git = ["git", "-C", str(root)]
    top = subprocess.check_output(git + ["rev-parse", "--show-toplevel"], text=True).strip()
    if Path(top).resolve() != root:
        raise ValueError(f"Expected a Git checkout root: {root}")
    branch = subprocess.check_output(git + ["symbolic-ref", "--short", "HEAD"], text=True).strip()
    if branch in {*VERSIONS, "main", "master"} or branch.startswith("release/"):
        raise ValueError(f"Refusing to modify release branch {branch}; use a feature branch")


def replace_if_expected(path, old, new):
    # Atomic per file, not across repositories. Source/destination conflicts fail closed.
    if path.read_bytes() != old:
        raise ValueError(f"Concurrent modification: {path}")
    with tempfile.NamedTemporaryFile(dir=path.parent, prefix=".shared-core-", delete=False) as tmp:
        name = Path(tmp.name)
        try:
            tmp.write(new)
        except BaseException:
            tmp.close()
            name.unlink(missing_ok=True)
            raise
    try:
        shutil.copymode(path, name)
        os.replace(name, path)
    finally:
        name.unlink(missing_ok=True)


def check_local(root, compile_java=False):
    expected = manifest(root)
    bad = [rel for rel, sha in expected.items() if digest(regular(root, rel).read_bytes()) != sha]
    if bad:
        raise ValueError("Shared-core drift: " + ", ".join(bad))
    if compile_java:
        # Empty classpath/sourcepath prevents accidental reliance on cached loader/mod classes.
        with tempfile.TemporaryDirectory(prefix="ce-core-") as tmp:
            subprocess.run(["javac", "-proc:none", "--release", "17", "-encoding", "UTF-8",
                            "-classpath", tmp, "-sourcepath", tmp, "-d", tmp]
                           + [str(root / rel) for rel in expected], check=True)
    print(f"OK: {len(expected)} pinned Java files in {root.name}")


def cross(mode, roots):
    if len(set(roots)) != 3:
        raise ValueError("Three distinct checkout roots are required")
    for root, version in zip(roots, VERSIONS):
        identity(root, version)
    source = roots[CANONICAL]
    baseline = manifest(source)
    raw = {rel: regular(source, rel).read_bytes() for rel in baseline}
    updated = {rel: digest(data) for rel, data in raw.items()}
    plan = []
    # Preflight the complete set before writing a single byte. During a restart a
    # target manifest can already be updated, but only to this exact source state.
    for index, root in enumerate(roots):
        if index == CANONICAL:
            continue
        if manifest(root) not in (baseline, updated):
            raise ValueError(f"Conflicting manifest at {root}; reconcile manually")
        for rel, old_hash in baseline.items():
            dest = regular(root, rel)
            old = dest.read_bytes()
            current = digest(old)
            if current == updated[rel]:
                continue
            if current != old_hash:
                raise ValueError(f"Refusing to overwrite diverged copy: {dest}")
            plan.append((dest, old, raw[rel]))
    # Canonical manifest last: interrupted applies can be resumed with unchanged sources.
    for root in (roots[0], roots[2], source):
        path = regular(root, MANIFEST)
        old = path.read_bytes()
        if parse_manifest(old) != updated:
            plan.append((path, old, encode(updated)))
    if not plan:
        print(f"OK: {len(baseline)} shared files match across all 3 editions")
        return 0
    for path, _, _ in plan:
        print(f"{mode}: {path}")
    if mode == "check":
        return 1
    if mode == "apply":
        for root in roots:
            require_feature_branch(root)
        for rel, data in raw.items():
            if regular(source, rel).read_bytes() != data:
                raise ValueError(f"Canonical source changed during planning: {rel}")
        for path, old, new in plan:
            replace_if_expected(path, old, new)
        print(f"Updated {len(plan)} files; inspect the Git diffs before committing")
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="mode", required=True)
    local = sub.add_parser("check-local", help="compare this standalone checkout with its pinned source hashes")
    local.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1])
    local.add_argument("--compile", action="store_true", help="also compile the allowlist alone with javac --release 17")
    for key in ("check", "plan", "apply"):
        cmd = sub.add_parser(key, help={"check":"fail on cross-edition drift", "plan":"preview sync without writing",
                                       "apply":"apply a preflighted sync on feature branches"}[key])
        for arg in ("forge120", "neo121", "neo263"):
            cmd.add_argument(arg, type=Path)
    args = parser.parse_args()
    if args.mode == "check-local":
        check_local(args.root.resolve(strict=True), args.compile)
        return 0
    return cross(args.mode, [p.resolve(strict=True) for p in (args.forge120, args.neo121, args.neo263)])


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        sys.exit(1)
