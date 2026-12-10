# The Copperline — server gameplay evidence

On December 6, 2026, the NeoForge GameTest server passed all five required gameplay tests with the hopper transfer meter enabled. These tests exercised the actual Minecraft and Create block entities and the same Copperline inspection method used by a crouch-use interaction.

## Reproduce

With Java 21 selected, run this from the repository root. The separate GameTest world lives under `runs/demo-gametest/`. Test actors have new random identifiers. The test sources and room structure are enabled only with `-PcopperTests`.

```powershell
.\gradlew.bat --project-cache-dir .gradle/copper-tests runGameTestServer -Pdemo -PcopperTests --console=plain
```

The observed run used Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. It finished with `All 5 required tests passed :)`, saved the dimensions and exited successfully. The [engineering tests](../../demo/src/testmod/java/dev/mycraft/copperline/CopperlineGameTests.java), [Postmark test](../../demo/src/testmod/java/dev/mycraft/copperline/PostmarkGameTests.java), [return-freight test](../../demo/src/testmod/java/dev/mycraft/copperline/ReturnFreightGameTests.java) and [keeper-entry test](../../demo/src/testmod/java/dev/mycraft/copperline/StationEntryGameTests.java) contain the assertions.

## Observed behavior

| What was tested | What passed |
| --- | --- |
| Two personal stations | A fresh player registered a home station. A second player could not register the same signed barrel. A candidate 95 horizontal blocks away was rejected. A station exactly 96 blocks away earned the survey. The survey alone did not unlock Age II. |
| Workshop milestone | The observer rejected a chest already holding stone. Manually filling a chest without smelting did not count. Replacing a marked hopper cancelled its batch. After rearming, the vanilla furnace smelted four fresh cobblestone, and its hopper delivered all four stone to the chest. The player earned the kiln fact and Age II. |
| Hopper-specific control | A redstone block locked the hopper. The furnace smelted four real stone and held them in its output slot. Moving those exact four to the chest by hand did not qualify. After a fresh witness and removing the redstone block, an ordinary hopper-delivered batch on the same rig earned credit. |
| Mechanical press | A Create mechanical press operating over its depot converted a copper ingot into a sheet. The test used a Create creative motor for repeatable power. The registered inspection worked while the press turned and the sheet sat on its depot. The test did not establish survival acquisition time or a water-wheel build. |
| Score and tuning cost | A valid physical score before Age II, and a valid score without a commissioned press, both failed without consuming the sheet. A wrong eastern pitch after commissioning also failed without consuming it. The correct row succeeded and consumed exactly one sheet. Re-inspecting a tuned station consumed none. |
| Real freight | Early dispatch, an empty source, a missing partner rod, and a destination with room for only seven of eight items all left the player’s dust and cargo intact. A valid dispatch moved eight torches from a stack of twelve, left four torches and the next-slot glass untouched, spent one dust, and earned the delivery fact. A return shipment of three carrots spent one dust. The trip count was two. |
| Optional Postmark route | Two test players recorded copper and amethyst in different orders. The first coordinates survived repeated observations. FTB decoded the named survey compass as a vanilla compass and both named and ordinary compasses worked. A denied use did nothing. The station reported how many slots were free in its loaded receiver without removing items. An unloaded receiver stayed unloaded and gave no capacity reading. |
| Optional opposite-direction stamp | Two shipments in one direction earned no return stamp. Renaming endpoints did not change the route. A failed return consumed no dust and gave no stamp. A successful shipment of the same cargo in the reverse direction earned the optional stamp. |
| Personal keeper entry | A regular player could write beside a signed station after first delivery, then revise the text on the same page. Attempts before delivery, from too far away, or above 120 characters failed. The entry carried its coordinates and remained private to that player. |
| Persistence and isolation | A second player gained no age or delivery credit. Personal addresses, tuning and trip count survived Minecraft player-NBT serialization and loading into a new player object. The first player’s advancement file was saved, read and then reloaded through the advancement manager. The earned age and delivery survived that reload. |

In the GameTest run, the actors were server-side `ServerPlayer` instances with packet connections that never open a socket. The test invokes the authoritative operation and advances the kiln observer while genuine furnace, hopper and Create ticks run. It does not click a client, supply proof of FTB quest-book synchronization, or time a human survival playthrough. The destination chunk is made available directly for the freight test. [FTB remote furnace evidence](chunk-loading.md) covers online ticket behavior separately. The dedicated reconnect check below exercises the live account separately.

## Dedicated server with a connected client

A separate loopback server ran the demo on port 25568 with one survival client, Dev, in the isolated `copperline-qa` world. It loaded three FTB chapters and 21 quests. The [test-only console command](../../demo/src/testmod/java/dev/mycraft/copperline/CopperlineQaCommands.java) supplied materials, staged fixtures, and used the connected player's normal server game-mode block interaction for station registration, kiln witnessing, press inspection, tuning and dispatch. The furnace, hopper, flowing water, wheel and press all ran on ordinary world ticks. The client operator opened the real FTB interfaces and claimed the reward. No command awarded a quest, advanced the age or granted an advancement.

| Checkpoint | Observed on the live server |
| --- | --- |
| Before work | Dev had a field journal. None of the seven critical personal advancements, corresponding FTB team tasks or their quests were complete. |
| Survey alone | Dev registered rod-and-barrel stations 112 horizontal blocks apart. FTB Chunks reported both positions owned by Dev with force-loading on. Only origin and survey were complete. Early dispatch retained its dust. |
| Working kiln | The furnace smelted four cobblestone, the hopper unloaded it, and the chest contained four stone. Both FTB and Minecraft now showed the four Fieldwork milestones. Dev's actual journal held the field register and route sketch and still lacked a freight receipt. |
| Survey reward | The client claimed the reward from the FTB quest screen. The server found exactly one vanilla `minecraft:compass` with the custom name **Ada’s Survey Compass** in Dev's inventory. A GameTest separately exercised the ordinary crafted compass on the same optional survey. |
| Working press | Flowing water drove an ordinary Create water wheel and adjacent mechanical press at −8 RPM. A click against the side of the depot did not insert copper. An east-facing hopper then fed a copper ingot to the depot, and the server observed the ingot become one Create copper sheet. The retained fixture uses the hopper. A second sheet was pressed for the client photograph. |
| Tuning and freight | The inspector registered the moving press with its produced sheet on the depot. A wrong chord retained the sheet. The correct chord consumed one. A full field barrel rejected a 12-torch source stack without spending dust. With room available, dispatch consumed one dust, left four torches at home and deposited eight at the field. |
| Receipt and FTB | The connected player's bound book held one **FREIGHT RECEIPT** for eight torches. All seven personal critical advancements matched both the FTB team's advancement tasks and their parent quests. The receiver still contained eight torches. |
| First shutdown | Dev disconnected. The server reported zero players, saved all dimensions and exited successfully. Before the next login the world held seven completed custom advancements in Dev’s vanilla advancement file and seven progress entries in the saved FTB team file. |
| Restart and reconnect | A new server process loaded the same world, and Dev rejoined with the bound folio and the named compass. Minecraft and FTB agreed on all seven critical facts. Both station tickets persisted. The inventory folio recorded the original eight torches received at the field and one successful dispatch. |
| Optional opposite direction | The final edition added an observed return stamp to the existing optional quest. Dev dispatched the same eight torches back from the field. The field barrel emptied and the home barrel again held twelve. All eight personal advancements, FTB tasks and parent quests matched. The original folio’s new receipt read **Last received at home: 8 × Torch. Successful dispatches: 2.** |
| Player-written entry | The connected client entered `/copperline entry Eight torches came back to the sill.` beside the field barrel. The server read that exact text from the keeper entry in Dev’s persistent data and from the written folio, which also gave the field coordinates. |
| Cleanup | Both FTB claims and their tickets were released. Each endpoint reported unclaimed. Dev disconnected, the server saved all dimensions and exited with code 0, the team’s saved chunk list was empty, and nothing was listening on 25568. The isolated test platforms were retained. |


The return stamp was authored between these two server runs. FTB had normalized the first edition’s files on disk, so the development launcher preserved them as locally modified. The QA operator backed up the previous Resonance chapter and translation, installed the final authoring output into the isolated QA server, and reloaded quest definitions. No team progress was reset or granted. The live run also exposed an incorrectly encoded multiplication sign in one test assertion. The independent inventory NBT contained the correct symbol and the expected receipt. The assertion now uses a Java Unicode escape.

The [selected server log lines](demo-dedicated-checkpoints.txt) retain the failed assertions alongside the observed machine results and clean shutdowns.

### Repeat the dedicated check

Use a fresh test-only world for the initial `fresh` and `setup` phases. The fixture refuses to run on any server except port 25568 and world name `copperline-qa`. Prepare `runs/demo-qa-server/server.properties` with `level-name=copperline-qa`, `server-port=25568`, `server-ip=127.0.0.1` and `gamemode=survival`. This isolated development test used `online-mode=false` on loopback for the development profile. Provide the local server with the normal Minecraft EULA acceptance, select Java 21, and run the following command.

```powershell
.\gradlew.bat --project-cache-dir .gradle/copper-tests runServer -Pdemo -PcopperTests --console=plain
```

Join with a matching client in survival and run `copperqa <phase> <player>` from the server console. Use phases in this order.

1. Run `fresh`, `setup` and `fire`. Wait for the furnace to finish four ordinary smelts, then run `age`. `state` compares the saved team and personal progress at any point after FTB processes the events.
2. Run `press` and wait for the depot's copper ingot to turn into a sheet. Run `tune`, `freight` and `receipt`. The GUI operator can claim the survey reward independently.
3. Leave the QA claims in place for the restart check. Disconnect, stop the server cleanly, restart and reconnect with the same profile. Run `receipt` again. To check the optional reverse route, run `reverse`, then `returnstate` after FTB processes the advancement. Finish with `release`. Check `ftbchunks info 800 800` and `ftbchunks info 912 800` to confirm cleanup. Test platforms and inventories remain in the isolated QA world for inspection.

The fixtures supply survival materials and configure the note blocks. This measures real event integration, machine behavior and shipping accounting. The estimated two-to-four-hour campaign duration still needs an unassisted playthrough.
