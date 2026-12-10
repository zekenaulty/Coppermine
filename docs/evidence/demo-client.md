# Copperline client playtest

## Dependencies in the player build

The [Create release](https://modrinth.com/mod/create/version/UjX6dr61) and [CurseForge file 7963363](https://www.curseforge.com/minecraft/mc-mods/create/files/7963363) identify the same named Minecraft 1.21.1 / NeoForge build. The downloaded 19,123,767-byte JAR matched the publisher's SHA-512. The pack locks its SHA-256 in [the demo manifest](../../demo/mods.lock.json). For the other seven distributions, the demo uses the same file pins as the guidance pilot.

The JAR's `META-INF/jarjar/metadata.json` declares three embedded libraries. Registrate `MC1.21-1.3.0+67` is a game library. Flywheel `1.0.6` and Ponder `1.0.82+mc1.21.1` provide mod descriptors. All three are already in the Create distribution. The static verifier reads the embedded descriptors and defers Ponder's Maven qualifier to NeoForge.

## Early workshop materials

The shipped Create recipes offer a direct water-powered workshop without a previous factory. One press, one depot, a shaft batch and a standard water wheel require five andesite alloy, two stripped logs, one iron block and eight planks. The shaft batch leaves six spares after using one for the press recipe and one for the wheel recipe. Making the alloy by hand takes ten andesite and ten iron nuggets, or zinc nuggets as an alternative. From whole iron ingots that is eleven, including the iron block, with eight nuggets left. Tools, the kiln hopper, stations, food and water transport are separate costs. One copper ingot under the press yields one copper sheet.

A hand crank can run a single press at a matching direct-drive speed. The crank stops ten game ticks after its last use, which makes a water wheel easier for one player inspecting the depot. These costs come from the release recipes and are separate from the gameplay timing.

## What the client showed

A standard `runClient -Pdemo` displayed Minecraft 1.21.1, NeoForge 21.1.268 and 13 mod entries at the title screen. The 13 include the game, loader, the eight top-level third-party mods, embedded Flywheel and Ponder, and the Copperline runtime. Registrate is a game library and has no separate menu entry.

The fresh normal-survival QA character spawned in a birch forest with just [Ada’s seven-page ledger](copperline-opening-ledger.png). Through the regular inventory quest button, Fieldwork first showed an introductory book, the home barrel, and the kiln. The station page explained the barrel, rod and copper interaction. Without game commands, the player surveyed the connected lakes and marked the shore as a prospective workshop. This was one short, automated opening session.

A separate, local dedicated test staged materials, stations and machinery for an actual connected development player. The live FTB quest graph changed as the server finished its tests. The client showed the four-stone completion toast, the age milestone and the Fieldwork chapter completion. The player claimed [Ada’s Survey Compass](copperline-survey-reward.png), and a compass appeared in the hotbar. The FTB chapter list included Fieldwork, Resonance and The Lost Postmark. The [water wheel and press](copperline-working-press.png) were photographed in the running trial. This fixture does not establish normal resource-gathering or human playtime.

After a server and client restart, the same dedicated-test player reconnected with the field folio and compass. The return shipment brought the original eight torches home and stamped the player's record. Beside the field barrel, the player recorded “Eight torches came back to the sill.”

## Survival opening

In the disposable `Copperline QA Workshop` save, the player gathered four birch logs, made a crafting table and wooden picks, mined ten stone blocks, crafted and placed a furnace, and [smelted stone with birch planks](copperline-survival-stone.png). A flooded shaft caused one drowning, after which the player recovered the supplies. A test-only client helper operated ordinary movement, mining and recipe controls. This sequence used no item grants, game commands, teleports or tick-speed changes.

The save recorded **15,472 play ticks**, about **12 minutes 54 seconds** at 20 ticks per second, including in-world menus and idle time. This covers the opening. Neither this run nor the dedicated trial measured a complete two-to-four-hour human playthrough.

## Player handoff

`Copperline - First Departure` was created at 10:45 a.m. Central on December 6, 2026 in the standard `runClient -Pdemo` client. It uses the QA forest and lake terrain seed in a new Normal Survival save with commands and bonus chest off. The character previewed [the first page of Ada’s ledger](copperline-first-departure.png) and was left paused at spawn with only the starting ledger. No crafting, mining or quest claims were made in this save. The test input helper is absent. On the final login, the existing signed book refreshed and the complete invitation to I · Fieldwork fit on page one of six. All five staged FTB quest files matched the authored configuration byte for byte before the world opened. FTB then rewrote the three chapter files and `data.snbt` in the running instance and synchronized 47 quest objects and 50 English strings.
