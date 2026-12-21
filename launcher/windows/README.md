# Create: Coppermine for Windows

This QA launcher uses a **new, empty instance** for the Coppermine registry break in [#382](https://github.com/zekenaulty/Coppermine/issues/382). Keep the previous installation and its worlds intact. Never copy a played save, old mods, prepared launch commands or server properties into QA. There is no save conversion.

## Install from GitHub in an empty folder

Use Windows x64 with Git, Python 3.13 and the Windows py launcher, the .NET Framework 4.x C# compiler and JDK 21. Set COPPERMINE_JAVA_HOME to the JDK directory if it is outside the default Program Files Java location. Install Pillow once with **python -m pip install Pillow**. Git needs read access to the repository. The first build downloads Gradle and mod dependencies.

Open Command Prompt in a new, empty folder outside any checkout, installation or world. Run these two commands. No existing game or launcher is needed.

~~~bat
git clone --depth 1 --filter=blob:none --sparse -b codex/qa-test-build https://github.com/zekenaulty/Coppermine.git .launcher
.launcher\Setup.cmd --branch main --port 25566
~~~

To create the folder first, run **mkdir D:\Coppermine-QA** and **cd /d D:\Coppermine-QA** before the two commands. Pick a different empty folder and a different port, such as 25567, for a second installation. Setup accepts only its own .launcher checkout in the destination. It refuses to overwrite other files.

Read the [Minecraft EULA](https://www.minecraft.net/eula). If you agree, run **notepad server\eula.txt**, change the line to **eula=true** and save. Setup leaves acceptance to you. The optional **--eula-file PATH** reuses your previously accepted test server file.

## Start and join

1. Run **Start Server.cmd**. Wait for **Done** in the console.
2. Run **Join Server.cmd** in the same folder. It opens the matching client and connects automatically.
3. If the client is already open, use **Multiplayer → Direct Connection** and paste the one line from **Server Address.txt**. **Show Server Address.cmd** also shows the address and whether the server is stopped. Ignore the LAN discovery entry. The server accepts connections only from this PC on 127.0.0.1.

Use **Start Client.cmd** or the client shortcut to open the menu without joining. The QA player is CoppermineQA. Both shortcuts are local to this folder.

## Change the port

Run **Edit Port.cmd** to see the current setting. Type an available port from 1024 to 65535 and press Enter to save it to **Port.txt**. Press Enter with no value to cancel. A busy or invalid port leaves the file unchanged. You can also edit the single line in **Port.txt** yourself. The default is **25566**.

The change takes effect on the **next server start or restart**. Until then, **Join Server.cmd**, **Show Server Address.cmd** and **Server Address.txt** keep using the running server's address. The launcher checks the port again at startup and never silently picks another one. Update any manually saved Minecraft server entry after restarting, or use **Join Server.cmd**.

## Change the game source

The first command downloads the Windows launcher from **codex/qa-test-build** into **.launcher**. Setup builds the installed tools in **tools** and clones the selected game branch into **source**. **--branch** defaults to **main**. The game branch need not contain a launcher. The GitHub checkout includes root files, coppermine, gradle and scripts. To include all artwork and documentation, run **git -C source sparse-checkout disable**.

1. Run **Edit Branch.cmd** to see the selected game source. Type a short branch name such as **main** or **dev** and press Enter to save it to **Branch.txt**. Omit origin/. Press Enter with no value to cancel. Invalid names leave the file unchanged.
2. You can also edit **Branch.txt** directly. Keep one branch name on a single line. Choose a trusted branch because the build runs its scripts.
3. Close the client and run **Update Coppermine.cmd** to apply the selection. The prompt checks the name locally. Update checks that the remote branch exists and contains a compatible Coppermine build. The installed launcher and its checkout stay in place. Missing branches, incompatible builds, local source edits and non-fast-forward updates stop the update. Fix the selection and retry.

Switching branches keeps the same game directories. Use a separate empty folder for incompatible builds. Switching back cannot undo changes a game made to a save. Run **py -3 tools\coppermine.py status** to check the selected branch, prepared branch, commit, address and server process.

**Stop Server.cmd** saves and stops the server gracefully. **Restart Server.cmd** starts the prepared server again. The updater validates source before stopping a managed server, stages both sides and reopens a previously running server. A failed preparation keeps the last published launch manifest. To try a different launcher revision, build a fresh installation alongside the old one.

For development, **--repository PATH** selects a trusted game repository. **--mod-cache PATH** seeds dependencies matching the Coppermine lockfile. **--launcher-only** builds the Windows tools and leaves game preparation to **Update Coppermine.cmd**. Use COPPERMINE_OFFLINE=1 only with populated Java and mod caches.


## Worlds and rollback

The game writes its saves locally. Git checkouts are confined to source/ and, for a GitHub setup, .launcher/. client/, server/, .state/, icons/, tools/, shortcuts and backups/ are outside it. Never publish .state, which contains local launch arguments and the running server's control token. Keep the whole install in its original location. The launch manifests contain absolute paths.

- **Show World Folders.cmd** lists the active save and all dimensions. **Preview Server Reset.cmd** and **Preview Dungeon Reset.cmd** show the target without stopping anything.
- **Reset Server World.cmd** requires RESET. It archives the entire marked QA save, including players and team data, and the previous properties under backups/world-*. A new server generates coppermine:hub.
- **Reset Dungeon World.cmd** requires DUNGEON. Move players out and review FTB claims first. Only dimensions/coppermine/dungeon moves to backups/dungeon-*/dungeon. Claims, inventories and all other dimensions stay in place. Both resets restart only a previously running server.
- To restore, stop the server first. Move the replacement folder aside and copy the archived world or dungeon back to the exact path shown in the preview. For a whole save, also restore server.properties.before-reset as server/server.properties. Keep the backup until verified.
- For a failed game update, run either Start command with `--installed` to use the last prepared snapshot. Keep source/.local and the shared Gradle cache because the manifests reference them. For a full rollback, stop QA and reopen the unchanged previous installation. Never point an old build at the new instance.

## Build contract and checks

The source of truth is coppermine/pack.json, coppermine/mods.lock.json and scripts/play_client.py. Staging uses the shipping -Pcoppermine profile, the repository's -PcopperRelease JAR build and -PcopperPlay digest. The launcher verifies `coppermine-<version>.jar` in both classpaths. It does not consume the `create-coppermine-<version>.zip` distribution. The Gradle init script extracts both NeoForge commands, then exits before either Java process runs. The overrides task preserves local edits. Hub, dungeon, resources and mod ID must all use coppermine.

The installer regenerates both EXEs, shortcuts and original copper icons. No installed binary, world, local asset or credential is required from another installation. From the repository root run `py -3 -m unittest discover -s launcher/windows -p "test_*.py" -v`. The Windows lock and junction tests use temporary fixtures. Smoke-test startup only in a separate new install on an unused port.
