# Create: Coppermine for Windows

This QA launcher uses a **new, empty instance** for the Coppermine registry break in [#382](https://github.com/zekenaulty/Coppermine/issues/382). Keep the previous installation and its worlds intact. Never copy a played save, old mods, prepared launch commands or server properties into QA. There is no save conversion.

## Install from a clean branch

Use Windows x64, Git, Python 3.13 with the Windows py launcher, Pillow, the .NET Framework 4.x C# compiler, Java 21 and the repository's Gradle prerequisites. Set COPPERMINE_JAVA_HOME if the JDK is outside the default Program Files Java directory. In a clean checkout of codex/qa-test-build run

```powershell
python -m pip install Pillow
python launcher/windows/install.py D:\Coppermine-QA
```

The destination must be new and outside any checkout, installation or world. The installer clones the committed QA branch from this checkout by default. Local updates follow commits on that branch in that checkout, including when its working directory is on another branch. To follow the published branch directly, supply `--repository https://github.com/zekenaulty/Coppermine.git`. Use only trusted repositories. The launcher executes their build scripts. Use `--branch NAME` for a different Coppermine branch and `--port NUMBER` for a second test instance. The updater never switches branches.

Optional switches include `--mod-cache PATH` for an existing directory of dependency JARs checked against the Coppermine lockfile and `--launcher-only` for compiling and inspecting the launchers without building the game. Set COPPERMINE_OFFLINE=1 with a populated Java and mod cache. Read the [Minecraft EULA](https://www.minecraft.net/eula) before starting the server. If you agree, put eula=true on its own line in server/eula.txt, or supply an already accepted test server file with `--eula-file PATH`. The installer never accepts it for you.

## Play or update

Use **Start Server.cmd** and **Start Client.cmd**, or the two per-install shortcuts. The QA player is CoppermineQA. Connect by direct connection to **127.0.0.1:25566** unless a different port was specified. For a direct join, run `"Start Client.cmd" --join` after the server finishes starting. Only loopback is allowed. No Start menu entries or pins are replaced.

**Stop Server.cmd** requests a save and graceful stop. **Restart Server.cmd** starts the prepared server again. Close the client before **Update Coppermine.cmd**. The updater checks for a clean branch and a fast-forward, validates the new source, saves and stops a managed server, stages both sides and reopens a previously running server. A failed preparation keeps the last published launch manifest. An update rebuilds the game and leaves the installed launcher code in place. To qualify a new launcher revision, build a fresh installation alongside the old one.

## Worlds and rollback

The game writes its saves locally. Only source/ is a Git checkout. client/, server/, .state/, icons/, tools/, shortcuts and backups/ are outside it. Never publish .state, which contains local launch arguments and the running server's control token. Keep the whole install in its original location. The launch manifests contain absolute paths.

- **Show World Folders.cmd** lists the active save and all dimensions. **Preview Server Reset.cmd** and **Preview Dungeon Reset.cmd** show the target without stopping anything.
- **Reset Server World.cmd** requires RESET. It archives the entire marked QA save, including players and team data, and the previous properties under backups/world-*. A new server generates coppermine:hub.
- **Reset Dungeon World.cmd** requires DUNGEON. Move players out and review FTB claims first. Only dimensions/coppermine/dungeon moves to backups/dungeon-*/dungeon. Claims, inventories and all other dimensions stay in place. Both resets restart only a previously running server.
- To restore, stop the server first. Move the replacement folder aside and copy the archived world or dungeon back to the exact path shown in the preview. For a whole save, also restore server.properties.before-reset as server/server.properties. Keep the backup until verified.
- For a failed game update, run either Start command with `--installed` to use the last prepared snapshot. Keep source/.local and the shared Gradle cache because the manifests reference them. For a full rollback, stop QA and reopen the unchanged previous installation. Never point an old build at the new instance.

## Build contract and checks

The source of truth is coppermine/pack.json, coppermine/mods.lock.json and scripts/play_client.py. Staging uses the shipping -Pcoppermine profile, the repository's -PcopperRelease JAR build and -PcopperPlay digest. The launcher verifies `coppermine-<version>.jar` in both classpaths. It does not consume the `create-coppermine-<version>.zip` distribution. The Gradle init script extracts both NeoForge commands, then exits before either Java process runs. The overrides task preserves local edits. Hub, dungeon, resources and mod ID must all use coppermine.

The installer regenerates both EXEs, shortcuts and original copper icons. No installed binary, world, local asset or credential is required from another installation. From the repository root run `py -3 -m unittest discover -s launcher/windows -p "test_*.py" -v`. The Windows lock and junction tests use temporary fixtures. Smoke-test startup only in a separate new install on an unused port.
