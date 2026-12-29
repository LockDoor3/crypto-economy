# Realty multiplayer GameTests (Forge 47.0.0 / 47.4.28)

From the repository root, with the Forge 1.20.1 development dependencies already cached and JDK 17 installed:

```text
./gradlew --offline -p gradle/fixtures/realty-multiplayer runGameTestServer
```

On Windows use `gradlew.bat`. The required tests use a throwaway dedicated GameTest world under the project's `build/realty-mp-fixture-server-47.0.0`, and do not load a player world, start a graphical client, or publish a server. Network settings are restricted to loopback; release/update or authentication lookup warnings are expected. Successful completion is reported in `build/realty-mp-fixture-server-47.0.0/logs/latest.log` as `All 21 required tests passed`. Fixture classes/resources are not included in the release JAR.

- **ownerBuild**: fund the virtual wallet, obtain access, start an order, tick until a real block appears, verify its receipt and another player's ownership isolation.
- **laptopRoute**: open a physical laptop in the fixture, send the same Forge custom packets as the client (begin, chunk, seal, quote, start), detach the laptop menu to preview, then verify actual placement. A separate player cannot use the same session.
- **laptopEmptyReplacement**: the same network flow with a plain empty chest and the existing 10-cent full replacement charge.
- **containerGuards**: missing build permission, unopened loot, custom/locked/open/nonempty containers, both halves of a chest, storage checkpoints and unchanged price by mode.
- **largeReplacementRechecksAndResumes**: run the sliced large-plan scanner, pause when a Forge listener fills the barrel, resume once empty, assert exactly one paid change and no dropped items.
- **replacementRespectsProtection**: a regular Forge break-event veto preserves the container and the unspent replacement fee.
- **laptopWhiteBed**, **furnitureGuards**, **pairedLargeReload**, **packedPairRecovery**: replace both halves of a white bed through the laptop network; block a cropped, occupied or custom bed; test exact open-menu ownership and configured beacon protection; verify a claim on the second cell prevents either edit, and that only the same durable order can finish a bed after restoring progress (ordinary and packed checkpoint paths).
- The players use in-memory Forge connections; these tests do not assert LAN discovery, internet connectivity, third-party mod claims integrations, or desktop rendering.

To verify the newer loader without changing the shipped compile target, add `-PforgeVersion=47.4.28` to the command. Its test world and build output are separate.
