# Packaged JAR smoke

After building the experimental JAR, run gradlew.bat --offline -p gradle/fixtures/teams-jar-smoke -PneoForgeVersion=26.3.0.76 runGameTestServer (or .119). Uses the actual packaged JAR from build/libs, an isolated disposable game-test world, loopback only, and the vanilla always-pass startup test. No real user profile or world.
