# CI for Minecraft 26.3

On a pull request, a push to `26.3` or its `refactor/95-plus-26.3` branch, GitHub Actions checks the **submitted revision**, not another port's default branch. The two jobs use JDK 25 and NeoForge 26.3.0.76 (supported minimum) / 26.3.0.119 (newer compatibility baseline, not a claim about all future versions). These are headless tests on disposable machines. No secrets, deployment, release upload, or real player world are involved.

- The minimum-loader job checks the reviewed shared-core manifest and its synchronizer tests.
- Each matrix job compiles, builds and checks the mod with its loader, then runs the root project's native GameTest server. The larger, legacy multiplayer fixture is not counted as coverage for this port.
- The JAR build includes Gradle's registered `check` tasks. CI separately requests `verifyLocalizedGuideCoverage` and `verifyLocalizedBalanceDenominationsTest` and `verifyEcoGuideLabelTest`, which are not guaranteed to run as part of `check`.
- GameTests must both return success and report at least **1 required tests** in a fresh server log. A missing log or empty suite fails CI. Local replays should use a clean, throwaway checkout.
- The runner obtains Gradle, Jade, the loader and Minecraft development dependencies from the repositories in the build. No locally installed launcher, optional modpack or desktop path is required.

Each branch's committed workflow contains the literal Gradle commands. For local verification, use a matching JDK, choose `LOADER=26.3.0.76` or `26.3.0.119`, and run those commands from the project root (on Windows use `gradlew.bat`). Manual graphical comparison, performance, real modpack behavior and real servers with third-party mods remain separate release checks.
