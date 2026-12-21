# Development client

Use the Gradle wrapper in the repository root. The project follows the [official 1.21.1 ModDevGradle MDK](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle/tree/82b1a8d55938b8209e09848c626e5b8d0f9caaf9), with Java 21, no sample content mod, and separate run directories. The Minecraft and NeoForge baseline is recorded in `pack.lock.json`. The wrapper pins Gradle 9.2.0 and checks its distribution checksum. The build pins ModDevGradle 2.0.141. Both tool versions were already cached on the development machine. For faster pack iteration, Minecraft decompilation and recompilation are disabled by default. Add `-PfullSources` only when you need matching Minecraft sources for debugging.

## Run Create: Coppermine

Use [Play Coppermine.cmd](../Play%20Coppermine.cmd) for ordinary play on Windows. For a development run, select Java 21 and run `.\gradlew.bat -Pcoppermine runClient` in PowerShell or `bash gradlew -Pcoppermine runClient` on Linux or macOS. The [shipping profile](../coppermine/pack.json) loads Create, Coppermine and the [locked dependencies](installed-mods.md).

The game uses `runs/coppermine-client/` and `runs/coppermine-server/`. Start new worlds in these directories. Preserve earlier installs and their saves separately. The launcher does not convert them. See the [fresh install and rollback guide](coppermine-migration.md) and the [server runbook](handoff/engineering.md#build-and-release).

## Run the baseline

From PowerShell on this machine, set the JDK for the current shell and run the client.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\gradlew.bat runClient
```

On another machine, point `JAVA_HOME` to a JDK 21. On macOS or Linux use `bash gradlew runClient`. The first run needs internet access for Minecraft, NeoForge, game assets and build dependencies. Later runs reuse the Gradle cache. There is no Microsoft sign-in in the default development run. It uses the test identity provided by ModDevGradle.

The baseline client stores saves, options, screenshots and logs in `runs/client/`. Use **Singleplayer → Create New World** for a disposable test world. The normal overworld in a smoke test does not pick the pack's starting environment. When finished, use **Save and Quit to Title**, then **Quit Game** to finish the Gradle task. Subsequent launches reuse this instance. Existing launcher installations are separate.

## Development limits

An open title screen demonstrates client startup. Creating a world, moving, saving and reopening it tests the integrated server and world persistence. A separate dedicated server and a real launcher account are further checks. A default development identity cannot authenticate to a normal online-mode server. Keep any offline-mode multiplayer experiment on loopback.

The MDK supplies no extra technology, recipes, example blocks or items. Runtime dependencies, game directories and profile-specific changes belong in the build so that two clean checkouts launch the same pack. The [ModDevGradle documentation](https://github.com/neoforged/ModDevGradle) describes development runs and additional dependencies.

## Open the guidance pilot

Run `.\gradlew.bat runClient -Pguidance` from the same shell. The pilot has its own saves and options in `runs/guidance-client/`. In a world, press **E**, click the brown quest book at the top left, then click the first furnace node to read **Fire the kiln**. The later nodes stay locked until their prerequisites are met. The last check is a player report.

On December 6, 2026, the base reached the Minecraft 1.21.1 title screen with NeoForge 21.1.268 and two listed entries. The guidance client showed six entries. In the fresh normal-difficulty survival world **Mycraft Workshop Test**, with commands off, the player opened the book through the inventory and read the first milestone. No items were granted and no quests were marked complete. See the [in-game screenshot](evidence/first-workshop-in-game.png).
