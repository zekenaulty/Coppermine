# Create: Coppermine builds

Verified jars of the Coppermine mod, published automatically after the GameTests pass on `main` of [zekenaulty/Coppermine](https://github.com/zekenaulty/Coppermine). This branch has its own history: it shares no commits with `main` and holds only build output.

## Download

- **Latest:** [coppermine.jar](https://github.com/zekenaulty/Coppermine/raw/builds/latest/coppermine.jar) ([SHA-256](https://github.com/zekenaulty/Coppermine/raw/builds/latest/coppermine.jar.sha256), [build.json](https://github.com/zekenaulty/Coppermine/raw/builds/latest/build.json)): version 0.41.0, [d97c20445e87](https://github.com/zekenaulty/Coppermine/commit/d97c20445e8756608e4e6a77cf7e27ef5ee9812e). The same jar at an address that never changes: [coppermine-0.41.0.jar](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/d97c20445e87/coppermine-0.41.0.jar) ([SHA-256](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/d97c20445e87/coppermine-0.41.0.jar.sha256)).
- **Every build** stays at `versions/<version>/<commit>/`, listed below. A newer build never replaces an older one there; only `latest/` moves.

Check a download before you use it: `sha256sum -c coppermine.jar.sha256` (Linux or macOS), or `Get-FileHash coppermine.jar -Algorithm SHA256` in PowerShell and compare it with the `.sha256` file.

`latest/` moves with every build, and GitHub caches downloads for up to five minutes. A jar and checksum fetched from `latest/` just after a new build can come from two different builds and fail the check. Use the fixed address above, or try again a few minutes later.

## What this jar is

This is the Coppermine mod alone. The full playable game is the Coppermine modpack: this mod plus every pinned mod, quest and config, built from `main` with `python scripts/guidance.py build` (the `create-coppermine-<version>.zip` archive) or started from a checkout with `Play Coppermine.cmd`. Put the jar into the pack's `mods` folder to update the mod in an existing Coppermine instance, or use it in your own instance with the requirements below.

## Requirements

Minecraft 1.21.1, NeoForge 21.1.268 or later in 21.1, and Java 21. Required mods, with the versions the full game pins:

| Mod | Accepts | Pinned in the game | Side |
| --- | --- | --- | --- |
| `create` | `[6.0.10,6.1)` | 6.0.10 | both |
| `ftbchunks` | `[2101.1.24,2102)` | 2101.1.24 | both |
| `invtweaks` | `[1.21.1-1.4.0]` | 1.21.1-1.4.0 | client |

Each of those mods brings its own requirements. The modpack lists every mod it installs in [`coppermine/mods.lock.json`](https://github.com/zekenaulty/Coppermine/blob/main/coppermine/mods.lock.json).

## Install

1. Install NeoForge 21.1.268 for Minecraft 1.21.1.
2. Put the required mods and `coppermine.jar` in the instance's `mods` folder, replacing any older `coppermine-*.jar`.
3. Start the game. Back up worlds before moving between versions.

## Storage

Each build adds about 11 MB to this branch, and git keeps every version in history for good. A full `git clone` fetches this branch too. Clone only the source with `git clone --single-branch --branch main https://github.com/zekenaulty/Coppermine.git`.

## All builds

| Version | Commit | Committed | SHA-256 | Size |
| --- | --- | --- | --- | --- |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/d97c20445e87/coppermine-0.41.0.jar) | [d97c20445e87](https://github.com/zekenaulty/Coppermine/commit/d97c20445e8756608e4e6a77cf7e27ef5ee9812e) | 2026-12-22T20:48:40-06:00 | `078a4c6416fe6dee2d66155ffb60cad47eef2b107ccd61d43c1646c61b896e96` | 11,143,143 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/28ff8a422fbf/coppermine-0.41.0.jar) | [28ff8a422fbf](https://github.com/zekenaulty/Coppermine/commit/28ff8a422fbfa3d77d97009ff89f69728cca122f) | 2026-12-22T20:37:18-06:00 | `078a4c6416fe6dee2d66155ffb60cad47eef2b107ccd61d43c1646c61b896e96` | 11,143,143 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/94f154523298/coppermine-0.41.0.jar) | [94f154523298](https://github.com/zekenaulty/Coppermine/commit/94f154523298b3c03d7c36024d9caf833778072b) | 2026-12-22T20:26:38-06:00 | `6123e740a2d3c34d0f0ca80a09715a4ec531c53830c668f5656de2cf369ac997` | 11,117,218 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/0e1099c98d80/coppermine-0.41.0.jar) | [0e1099c98d80](https://github.com/zekenaulty/Coppermine/commit/0e1099c98d803628538a97c287fc46d844561931) | 2026-12-22T20:07:56-06:00 | `85136a32107b6de1409c2cdb4db2f8a6793823d932578bf25040d308ad96b846` | 11,100,552 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/a68d20df3e5c/coppermine-0.41.0.jar) | [a68d20df3e5c](https://github.com/zekenaulty/Coppermine/commit/a68d20df3e5c374de62772fa4927402231536fd4) | 2026-12-22T19:47:53-06:00 | `ea96d61b5cba0b9013cf877df44e52f891a5f4fb0ace2125544bb8f175ea83f3` | 11,086,901 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/c7a06bd400f7/coppermine-0.41.0.jar) | [c7a06bd400f7](https://github.com/zekenaulty/Coppermine/commit/c7a06bd400f73be00b49055f0cc6f28859c39f1e) | 2026-12-22T19:01:19-06:00 | `14ad18f74ea8fe5fbc6db28d9c716f94b73fb017543fcbd8814018b142603288` | 11,075,780 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/3f9dbfd28219/coppermine-0.41.0.jar) | [3f9dbfd28219](https://github.com/zekenaulty/Coppermine/commit/3f9dbfd28219f7e6a14d68b2d4d204f8d408af7b) | 2026-12-22T18:47:50-06:00 | `606277331f8ad0f639f3348337848a171c860834a7efa718a3e737000b100192` | 11,065,844 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/534aac3f8ae9/coppermine-0.41.0.jar) | [534aac3f8ae9](https://github.com/zekenaulty/Coppermine/commit/534aac3f8ae9388fa5906456e61f885a1429b998) | 2026-12-22T18:29:03-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/01846b0da3d3/coppermine-0.41.0.jar) | [01846b0da3d3](https://github.com/zekenaulty/Coppermine/commit/01846b0da3d32efacaae8958b615c45e57ab6dc2) | 2026-12-22T18:16:06-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/fe2de4972221/coppermine-0.41.0.jar) | [fe2de4972221](https://github.com/zekenaulty/Coppermine/commit/fe2de4972221b4c9781ed316da4a28852d9446c6) | 2026-12-22T17:23:01-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/6cf890f7b38f/coppermine-0.41.0.jar) | [6cf890f7b38f](https://github.com/zekenaulty/Coppermine/commit/6cf890f7b38fdb6bdf440f65ade7fe0a5aec5e66) | 2026-12-22T16:47:43-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/2ddca12652dd/coppermine-0.41.0.jar) | [2ddca12652dd](https://github.com/zekenaulty/Coppermine/commit/2ddca12652ddbe998eb5ccdca0306315753694d3) | 2026-12-22T16:09:43-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/46ba025d95c5/coppermine-0.41.0.jar) | [46ba025d95c5](https://github.com/zekenaulty/Coppermine/commit/46ba025d95c56fc523ead16e7e9049f658a73c23) | 2026-12-22T15:34:05-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/a6427a802d8a/coppermine-0.41.0.jar) | [a6427a802d8a](https://github.com/zekenaulty/Coppermine/commit/a6427a802d8a285b5cc467a6a173fa7d06d45b01) | 2026-12-22T14:35:50-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/083b43981cd5/coppermine-0.41.0.jar) | [083b43981cd5](https://github.com/zekenaulty/Coppermine/commit/083b43981cd522283709fdca900614f0be4d05d6) | 2026-12-22T14:10:52-06:00 | `8237d52858edebbc79c5239876d57503cb8296b63e0139d6e957ee9c6f2f84cf` | 11,064,160 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/48d3aa495a92/coppermine-0.41.0.jar) | [48d3aa495a92](https://github.com/zekenaulty/Coppermine/commit/48d3aa495a92c8d96d196c9671b4fcb084995b0c) | 2026-12-22T13:13:51-06:00 | `0196ef996d28d8e48e1fa0e8be74193f9ef20b03555f05d162bfc3c0ffe6a0b4` | 11,062,267 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/2931d99067c5/coppermine-0.41.0.jar) | [2931d99067c5](https://github.com/zekenaulty/Coppermine/commit/2931d99067c5c8be3f07e859d62718937e0f7ac9) | 2026-12-22T12:42:58-06:00 | `42796824dbeb50fb347a939c38b014fd5d5f52b196f63f281b5b07f139266bc5` | 11,062,185 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/1f5e97dbc0c2/coppermine-0.41.0.jar) | [1f5e97dbc0c2](https://github.com/zekenaulty/Coppermine/commit/1f5e97dbc0c230a3414372d20f29b587622d2be1) | 2026-12-22T12:14:13-06:00 | `f355bf3fe8c31198c22075196f0e6cee49f8776e55cadad814f376e8c3df8ac6` | 11,061,955 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/26dd51b99808/coppermine-0.41.0.jar) | [26dd51b99808](https://github.com/zekenaulty/Coppermine/commit/26dd51b998080dc6ab3d9f332acc03d58e1c2844) | 2026-12-22T12:01:57-06:00 | `139a3a781fa2d453aab158acfc9f1725bd700a6e4b2f80e655216fbf51b03b61` | 11,058,247 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/e1f79e361bce/coppermine-0.41.0.jar) | [e1f79e361bce](https://github.com/zekenaulty/Coppermine/commit/e1f79e361bce3b5fe1a19616be9709621503310d) | 2026-12-22T10:14:54-06:00 | `8b4bae619ed2efa6e8286a2fd44dcdbedd801f29b1a44b462dccf2a08b6f6d84` | 11,058,225 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/dfa4966a2375/coppermine-0.41.0.jar) | [dfa4966a2375](https://github.com/zekenaulty/Coppermine/commit/dfa4966a2375ac4f224f00a2ea762232a5a41a43) | 2026-12-22T10:02:03-06:00 | `e0185cf461e2e8dbd2b5038f1c3ee9d4841ddd3f316c84edf6d98a9fb3d72312` | 11,058,156 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/ef4579ca0762/coppermine-0.41.0.jar) | [ef4579ca0762](https://github.com/zekenaulty/Coppermine/commit/ef4579ca0762dd46648a8d1b8f9af5d891f380b0) | 2026-12-22T09:49:17-06:00 | `e6ddc0e972a8a7cb5327765d50b041c39cf8bf061d2607a2f374d5dcda7b44db` | 11,050,860 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/497ee0c042af/coppermine-0.41.0.jar) | [497ee0c042af](https://github.com/zekenaulty/Coppermine/commit/497ee0c042affbaff5658b79facd803c5b5cf97d) | 2026-12-22T09:27:42-06:00 | `c8ae320230abb565702f240f5414edfd16ca8ddf486cd42bf2f9c19f9b06a594` | 11,044,140 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/7e83121f1401/coppermine-0.41.0.jar) | [7e83121f1401](https://github.com/zekenaulty/Coppermine/commit/7e83121f14012b437de7205b2a79ef7a89835a4c) | 2026-12-22T08:57:18-06:00 | `8337ba4c3c92acc8a20e585fd35b997971911a6a7b32cf32d60eff487f41da58` | 11,021,811 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/0ea0b5115582/coppermine-0.41.0.jar) | [0ea0b5115582](https://github.com/zekenaulty/Coppermine/commit/0ea0b5115582000b75bb539f0def82ea6886f8d2) | 2026-12-22T08:43:00-06:00 | `b0bcef9760cd3013211bb7c131cced34ef2665f7c2ed9889a53ead4b2579d174` | 11,012,372 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/baa2220a494e/coppermine-0.41.0.jar) | [baa2220a494e](https://github.com/zekenaulty/Coppermine/commit/baa2220a494e09c2cc8c7e67d286282edee610a6) | 2026-12-22T08:30:57-06:00 | `cd32bd5b860091b074131610a193004189df65203b33daef60e8f08b0cda7213` | 11,006,045 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/e4e4b27b7a11/coppermine-0.41.0.jar) | [e4e4b27b7a11](https://github.com/zekenaulty/Coppermine/commit/e4e4b27b7a119a9c7ea81ed8398cc1139dd75793) | 2026-12-22T08:22:57-06:00 | `313df54c29e549f70688d15031a05f300bf068ceee92c45834b6e96659191947` | 10,937,200 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/4d15b9bdea52/coppermine-0.41.0.jar) | [4d15b9bdea52](https://github.com/zekenaulty/Coppermine/commit/4d15b9bdea522a04713df39dac71b720091974a6) | 2026-12-22T07:59:55-06:00 | `313df54c29e549f70688d15031a05f300bf068ceee92c45834b6e96659191947` | 10,937,200 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/7804f2b7aa68/coppermine-0.41.0.jar) | [7804f2b7aa68](https://github.com/zekenaulty/Coppermine/commit/7804f2b7aa68da9033233b6eea04f0545898f706) | 2026-12-22T07:52:53-06:00 | `932b2ca8f1ad2dde164508e19965194aa2000248ae67b458bc29fa4283b46358` | 10,936,755 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/3b00e5773762/coppermine-0.41.0.jar) | [3b00e5773762](https://github.com/zekenaulty/Coppermine/commit/3b00e5773762047a29f82853f0fd1f24a6219577) | 2026-12-22T07:44:49-06:00 | `932b2ca8f1ad2dde164508e19965194aa2000248ae67b458bc29fa4283b46358` | 10,936,755 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/bb4eaa9efc3b/coppermine-0.41.0.jar) | [bb4eaa9efc3b](https://github.com/zekenaulty/Coppermine/commit/bb4eaa9efc3b5e6453bea5b6135d607263edf47f) | 2026-12-22T07:31:05-06:00 | `51ce014b7f4b04cf2dd355f2b0b0a83d4e50f379cacab888059dc74e8a7f7929` | 10,931,597 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/5533fc58025a/coppermine-0.41.0.jar) | [5533fc58025a](https://github.com/zekenaulty/Coppermine/commit/5533fc58025ad05e59bd81b5d7ce4b05f54de39e) | 2026-12-22T07:22:53-06:00 | `51ce014b7f4b04cf2dd355f2b0b0a83d4e50f379cacab888059dc74e8a7f7929` | 10,931,597 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/1660f5340861/coppermine-0.41.0.jar) | [1660f5340861](https://github.com/zekenaulty/Coppermine/commit/1660f53408610fde33a5cdc3b222328783283e52) | 2026-12-22T07:07:16-06:00 | `51ce014b7f4b04cf2dd355f2b0b0a83d4e50f379cacab888059dc74e8a7f7929` | 10,931,597 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/756db6d32050/coppermine-0.41.0.jar) | [756db6d32050](https://github.com/zekenaulty/Coppermine/commit/756db6d320505577d4d27b12c1c7b548334a239a) | 2026-12-22T05:25:44-06:00 | `787820eb760adc8cde7e08ca758da34f1214e5837c940344145dad93ab7ce829` | 10,923,751 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/b7036d2d8e80/coppermine-0.41.0.jar) | [b7036d2d8e80](https://github.com/zekenaulty/Coppermine/commit/b7036d2d8e80cbf8728ac946e8b7100a4519b455) | 2026-12-22T04:56:50-06:00 | `9cc512166c7ea4f4840b330336d273784e2376631d3d66df7b3680bb4223b446` | 10,923,751 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/30d216ec5a2f/coppermine-0.41.0.jar) | [30d216ec5a2f](https://github.com/zekenaulty/Coppermine/commit/30d216ec5a2fc5341e36b51b07fb32dbcb62167c) | 2026-12-22T04:34:12-06:00 | `c1a3acacf7251ce432fc4ce4cd265139542096b71aae941f9a6b105b8e087191` | 10,918,994 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/c095047605c1/coppermine-0.41.0.jar) | [c095047605c1](https://github.com/zekenaulty/Coppermine/commit/c095047605c163d6eafa78a2d6fd7ff7f079e0b4) | 2026-12-22T04:14:20-06:00 | `921fd5b30bf30d944ae0dbb8a916aa6accc7d1304fd80bdde5d5185ad4981fc8` | 10,908,803 bytes |
| [0.41.0](https://github.com/zekenaulty/Coppermine/raw/builds/versions/0.41.0/33f0e1384d0e/coppermine-0.41.0.jar) | [33f0e1384d0e](https://github.com/zekenaulty/Coppermine/commit/33f0e1384d0ebefeb83f75b2d0ae86e96381f191) | 2026-12-22T04:08:21-06:00 | `6e33200a3fb225abb58e56247ce91c8f7efbec13c9866f62c47ed9d59efa5b60` | 10,907,135 bytes |
