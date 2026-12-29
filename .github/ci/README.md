# CI for Minecraft 1.20.1

On a pull request, a push to `1.20.1` or its `refactor/95-plus-1.20.1` branch, GitHub Actions checks the **submitted revision**, not another port's default branch. The two jobs use JDK 17 and Forge 47.0.0 (supported minimum) / 47.4.28 (newer compatibility baseline, not a claim about all future versions). These are headless tests on disposable machines. No secrets, deployment, release upload, or real player world are involved.

- The minimum-loader job checks the reviewed shared-core manifest and its synchronizer tests.
- The production JAR is compiled and tested on the declared minimum (the project's build target is fixed). Both loader jobs compile and run the multiplayer fixture, including the production source, on the selected Forge version.
- The JAR build includes Gradle's registered `check` tasks. CI separately requests `verifyLocalizedGuideCoverage` and `verifyLocalizedBalanceDenominationsTest`, which are not guaranteed to run as part of `check`.
- GameTests must both return success and report at least **21 required tests** in a fresh server log. A missing log or empty suite fails CI. Local replays should use a clean, throwaway checkout.
- The runner obtains Gradle, Jade, the loader and Minecraft development dependencies from the repositories in the build. No locally installed launcher, optional modpack or desktop path is required.

Each branch's committed workflow contains the literal Gradle commands. For local verification, use a matching JDK, choose `LOADER=47.0.0` or `47.4.28`, and run those commands from the project root (on Windows use `gradlew.bat`). Manual graphical comparison, performance, real modpack behavior and real servers with third-party mods remain separate release checks.
