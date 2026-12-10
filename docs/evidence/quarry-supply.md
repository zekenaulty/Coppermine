# Fuel, starter postage and a renewable quarry

Copperline 0.18.0, Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. The tests ran in disposable worlds separate from the player's save.

## A quarry that can pay for a shipment

The [native machine test](../../demo/src/testmod/java/dev/mycraft/copperline/RenewableQuarryGameTests.java) harvested nine cobblestone from water and lava. A furnace smelted eight into stone. A Millstone processed the ninth twice into gravel. A powered Mechanical Press compacted two stone and one gravel in an unheated Basin. Two opposed Crushing Wheels recovered one grit and the same quantity of gravel. Four cycles paid one marked Quarry Redstone and left exactly one gravel. The harness transferred stacks between machines. A fully belted continuous factory was not part of this check.

A [separate test](../../demo/src/testmod/java/dev/mycraft/copperline/CobbleSourceGameTests.java) dug the first block with a survival player's stone pick, waited for the cobble to reform, then powered a side-facing Create drill against that same cell. A hopper collected at least eight cobble into a barrel with both sources intact. Either route can also start with mined cobble. The drill is optional.

## Gravel yield

The native crusher recipe pays iron, copper and zinc fines and one Clay Dust every time. It draws independently for Coal Dust (50%), flint (10%) and a whole clay ball (5%). With a fixed random seed, 256 rolls of the loaded recipe yielded 136 Coal Dust. On 25 of those rolls another chance product also appeared. The Millstone keeps its 12.5% coal-dust chance and guaranteed flint. Sixty-four gravel therefore average 32 dust through the wheels or eight through the mill. Eight dust craft one coal.

## The first two fares

After a team reaches **Three voices at home**, each member can claim two ordinary redstone once in **Resonance → The first two fares**. Each player still needs their own signed, tuned route. One dust pays for up to eight items from the first occupied slot. Starting at the far end, send the same parcel back using the second dust. That player's passenger service then accepts one sheet of paper per successful ride. The crew's first ordinary shipments do not sign Ada's quarry postage receipt. For that separate job, use marked Quarry Redstone to send from Field to Home.

The [fare tests](../../demo/src/testmod/java/dev/mycraft/copperline/FirstFaresGameTests.java) submitted the normal FTB claim to a tuned player. The player sent the same four torches out and back, then rode with one paper. Both redstone were spent, the four torches came home, the paper was consumed and XP did not change. The separate migration check imported historical tuning and a claimed compass. Two players in one party each claimed exactly two dust, duplicate claims paid nothing, and the prior compass stayed claimed. Saving and reading the party data preserved all three receipts. The teammate still had to earn their own right to transport.

A [private connected survival client](first-fares.md) opened [the new reward card](first-two-fares.png) on the release JAR. Clicking the redstone icon paid exactly two ordinary dust. A second click left the count at two. The player’s own save was not used.

See [the player guide](../../demo/PLAY.md#send-the-quarrys-first-shipment-home) for drill and basin setup, and [the two compact refining machines](../quarry-compaction.md) for the extension released in 0.20.0.

## Compatibility with 0.17.1

The export retains all 45 prior FTB quest records, all 80 native advancement JSON files and all 11 external mod pins. Of the 76 previous recipes, only gravel crushing changed. The unheated Basin recipe and the optional postage card are additions. All 111 GameTests passed in a fresh test directory and all 17 authoring checks passed. The exported ZIP booted a fresh server with five chapters and 46 quests and shut down normally. The player’s running session was left alone.

One headless run reused a populated test profile and seven party tests failed at simulated login. A private copy reproduced the failure before any quest or reward code ran: FTB Chunks sent its LoginDataPacket, for which Architectury had no encoder on the synthetic connection. Both profiles loaded the same 46 quests from byte-identical config. Copying team data alone did not reproduce it. The exact additional saved state was not isolated. The clean suite, the imported historical party and the connected survival client are separate checks.
