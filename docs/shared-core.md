# Shared Java core across Minecraft editions

The **1.21.1 checkout is the editing source** for the files listed in
`tools/shared-core.sha256`. The two other ports keep checked-in copies, so a
single release branch builds offline exactly as before. There is no separate JAR,
new runtime dependency, submodule, symlink, network step, or Gradle source path
outside the checkout. The ports do not magically share Git history: contributors
must run the explicit sync below and review the resulting three diffs.

## Normal workflow

1. Check out a feature branch in each of the three clean worktrees.
2. Edit the listed Java sources in the **NeoForge 1.21.1** tree only. Avoid
   concurrent edits while syncing. Leave any unlisted files to the port owners.
3. From that tree, run (Python 3.9+, Git; substitute real checkout paths):
   ```text
   python tools/shared_core.py plan "<Forge 1.20.1>" "<NeoForge 1.21.1>" "<NeoForge 26.3>"
   python tools/shared_core.py apply "<Forge 1.20.1>" "<NeoForge 1.21.1>" "<NeoForge 26.3>"
   python tools/shared_core.py check "<Forge 1.20.1>" "<NeoForge 1.21.1>" "<NeoForge 26.3>"
   ```
4. Run `python tools/shared_core.py check-local --compile` and the normal Gradle
   checks in each tree. Review and commit the source and updated pins together.
   A failed standalone check means either a stale pin or an edit on the wrong port;
   do not silence it by independently repinning each copy.

`check` and `check-local` exit nonzero on any drift. `plan` previews an expected
sync and writes nothing; a divergence or a wrong checkout still returns failure.
`apply` requires all three edition identities to match and refuses the version
release branches, main, master, release/*, or detached HEAD. It rejects conflicting
edits before writing anything, skips identical content, and replaces whole files
atomically. In case of interruption it can resume as long as source and unrelated
local edits haven't changed. This is not a transaction across filesystems: keep
your Git checkpoint. There are no automatic commits, pushes, deletions, or resets.

## What qualifies

The 1.2.1 baseline had 420 distinct production Java paths, 393 in all three trees.
151 of those had exactly the same Git blob; 242 common paths differed and 27
appeared in fewer than three trees. Identity alone does not make a file portable.
The initial **79 files (4,314 lines)** form a set that compiles together with
`javac --release 17` on an empty classpath/sourcepath, without Minecraft, Forge
or NeoForge. This includes achievement thresholds, wallet math, denominations,
mining tiers, some game rules and small UI geometry functions. World access,
network registration, renderer bindings and persistence adapters stay per-port.
Do not infer semantic equivalence of the other files from a matching filename.

The refactor also adds three independently compiled and identical presentation
helpers (trade field parsing, Crash chart state and sale feedback), bringing
the checked set to 82 files. The achievement display/ownership views add two more independently compiled files (84 total). Shop dialogue geometry still uses a platform UI
helper and is deliberately excluded.

Pins use SHA-256 of source bytes after changing CRLF to LF and nothing else.
A pin is a drift check, not a test of gameplay. To extend the group, review the
source on all three editions, ensure no loader dependencies, add the same path
and starting hash to all three manifests, and rerun standalone compilation plus
the normal release tests. Never bulk-mark edited files portable only to make
a check pass. For the sync tool's own regression tests, run:
`python -m unittest discover -s tools/tests -p test_shared_core.py`.
