# Copperline passenger service

## Release client

On December 6, 2026, a NeoForge 21.1.268 Survival client boarded the same line in both directions. This run loaded the production Copperline 0.4.0 JAR and all nine pinned third-party mods in a separate project, build and disposable singleplayer world. A temporary test mod called the client's normal crouch and block-use controls. Minecraft handled the packets between the client and integrated server. No input was sent to the Windows desktop or the owner's open game.

The final test used release JAR SHA-256 `4c1c0537522396ee1aadc45abc9d835861126a248ac8ed99eaf5a8194c6fb4cf`. The client fixture started with two signed barrels 640 blocks apart, the existing return-freight advancement, three paper and two loaded station chunks. The stations were 40 chunks apart. The server reported a two-chunk view distance, a five-chunk simulation distance and exactly two forced chunks, one per station. The fixture preloaded those endpoints and granted the older freight milestones. The server GameTests below separately exercise earning the stamp. No test code awarded the passenger advancement, completed its FTB quest, or moved the player between boarding attempts.

| Boarding attempt | Where the client and server found the player | Paper | Personal ride count | Client's passenger quest |
| --- | --- | ---: | ---: | --- |
| All landing squares blocked | Home at (−1.5, −46, −5.5) | 3 | 0 | Incomplete |
| One safe square opened west of the far barrel | Field at (637.5, −46, −6.5) | 2 | 1 | Task and quest complete |
| Return ticket at the field barrel | Home at (−1.5, −46, −5.5) | 1 | 2 | Task and quest complete |

The player received the safe-platform refusal, then the station messages naming East Platform and North Platform. Each server check counted the original seven emeralds at home and twelve iron ingots at the field station. The client and server agreed on the paper count and position. Both fixture chunk tickets were released and the test client shut down.

## Server checks

[PassengerGameTests.java](../../demo/src/testmod/java/dev/mycraft/copperline/PassengerGameTests.java) registers physical stations, sends ordinary freight and exercises the production boarding operation. The successful test reloads the player's saved route and original return advancement without any passenger fields, buys the first ticket, and boards the second using the normal NeoForge block-use event. It checks exact arrival centers, remaining fare, view direction, fall and velocity reset, the passenger advancement and both station inventories. The freight trip count stays separate from the passenger count.

The refusal checks keep snapshots of the player's position, held paper, ledger state, advancement and both barrels. They cover boarding before the first shipment or after only an outbound shipment, ordinary and offhand use, a denied block interaction, copied addresses, another player's receiver, a locked barrel, a detuned route, a missing rod, low headroom, a magma floor, standing water, an indexed armor stand in the only open square, and an unloaded receiver. The unavailable chunk had no loaded chunk or stored chunk record before the attempt or twenty ticks later.

A third passenger test creates a receiver whose blocks already exist while its saved entity data is pending. Boarding refused in that interval, preserving both cargo and fare. During the 0.6.0 tests, Minecraft sometimes indexed a freshly spawned armor stand before it had finished loading the saved entities. The current test uses a physically clear square, confirms the occupancy query is empty and checks that the incomplete data alone prevents boarding. A separate test still blocks a ready platform with a visible armor stand. Only the test fixture supplies station chunk tickets for successful rides.

All nine combined 0.4.0 GameTests passed at 5:39 p.m. Central. The release client passed the long-distance round trip at 5:40 p.m. Central. Run the combined suite from the workspace with `gradlew.bat --project-cache-dir .gradle/copper-tests runGameTestServer -Pdemo -PcopperTests`. The Java server actor has real advancement state and no network socket. The release client run separately checks the actual network move and FTB synchronization.
