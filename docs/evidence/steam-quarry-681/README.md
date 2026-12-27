# The last stroke at a quarry

[Assignment](https://github.com/zekenaulty/Coppermine/issues/681) · [Design boundary before the marker](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8114649568) · [Comparison](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8114887912) · [Two focused runs](quarry.txt)

**Keep the quarry mechanical.** If you already have a line, a shaft or Ender Cog works. If the face needs independent power, a sealed Industrial Compact Water Mill fits in one block and handles the whole load. A finite reserve can cross a supply interruption, but the mill makes the same order without a refill or exhaust.

## One order

Four crushers each accept 64 cobbled deepslate from above. They all share one spindle. At 256 RPM, each has rolled its own products by working tick 68. The outlets still refuse simulated and real extraction. Tick 69 releases them. Compare each saved inventory to **its own** delivered stacks, including counts and components. An order gives 256 gravel, 256–512 redstone grit and any chance bone meal. Independent rolls can differ.

| Trial | Intervention | Measured result |
| --- | --- | --- |
| Local sealed mill | None | All four lots released on tick 69. No working water or heat. |
| Native Kindled boiler and 14 shafts | 10 mB/t metered feed, then cut the water | Release on tick 69. A 70-tick sample including one idle tick cost 31,500 J and 700 mB. In the next 110 dry ticks the shaft came to rest but the enabled receiver spent another 49,500 J. |
| Metered drive and 14 shafts | Remove shaft seven immediately after the roll. Restore it after ten ticks. | The open valve burned 200 mB during the cut. Propagation and release took two ticks after repair. Order plus interruption cost 1,600 mB after startup. |
| Same drive at the plant and a Cog pair | Unlink immediately after the roll. Relink after ten ticks. | Same 200 mB idle bill. Release one tick after relinking. 1,580 mB after startup. |
| Stocked drive at the face | Disconnect delivery **before** startup. Fill the exhaust on the roll. | The line paid 1,360 mB in 68 ticks. Freeing 19 mB of exhaust space held the products and charge for another ten ticks. Freeing the twentieth allowed exactly one paid tick and released every saved stack. |

These are different faults. The transmission controls measure the cost of leaving the upstream valve open. The stocked line measures independence after charging. Moving the source to the face also removes a transmission dependency. All finite drives paid 20 mB to start in the two six-case runs. There is no credit for holding idle machinery at speed.

## How the bills reconcile

1. A fresh 12 MJ cartridge delivered three 24 kJ steps. One shell, no completed fuel XP, 11,928,000 J remaining. Disable the reactor and break the heat link before a test meter can draw from the reinforced cell.
2. Four 400 mB batches at ten-tick intervals spent 48,000 J and all 1,600 mB of feedwater. Three intervening idle steps cost 375 J. At the last withdrawal the cell had **23,625 J**. This is a snapshot. The isolated cell continues to cool.
3. Start with the intake rejecting commitments. Then open it. Twelve 125 mB receipts at five-tick intervals delivered 1,500 mB in 57 and 60 ticks in these runs. The first opportunity depends on phase. Disconnect with 100 mB still upstream.
4. After delivery of the order, the 1,600 mB consists of **100 upstream + 100 at the drive + 1,360 captured + 40 vented**. The 40 is startup plus deliberate venting. The last stroke filled the space opened by venting. Vent the captured balance, leave the drive armed and it spends the last five ticks without making another item. No FE, heat refund or second shaft payout.
5. At the trial rate of 30 J/mB the 69 working ticks represent 41,400 J. Startup brings that to 42,000 J. The native boiler sample alone costs 31,500 J for 70 ticks. In these two runs native commissioning before the sample took another 4,500 J and 60 mB. Its water comes from a measured test feed. The [ordinary conduit example](../../steam-audit.md) has a different cadence and cost. Never infer consumption from a boiler gauge.

**Bound on a return loop.** Even an ideal condenser returning all 1,360 mB captured at delivery could only refill the inlet with water. Together with the two 100 mB unspent balances, that leaves a 40 mB water deficit. Returning the entire 1,400 mB spent, including the two vents, would require catching both vents too. Recharging that water would still require 42,000 J at this rate. This is arithmetic, with no measured heat recovery or implemented condenser.

## What has to be installed

Each line feeds **four [Paired Roll Crushers](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/paired_roll_crusher.json)**. Their final assemblies use eight wheels, four chutes, four gearboxes and four andesite casings. Every 64 RPM source also drives a [two-stage compound gearbox](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_2.json) with its fast face toward the first crusher. It multiplies shaft speed by four. The resulting 256 RPM costs 4,096 SU per crusher, all 16,384 SU on one network, even if the input queue runs dry.

| Arrangement in the test | Extra installation beyond that common work |
| --- | --- |
| Local [Industrial Compact Water Mill](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/industrial_compact_water_mill.json) | One sealed mill at 256 RPM, no compound gearbox. Its final assembly takes four advanced compact mills, four gearboxes and a water bucket. No working feed. |
| Native [Kindled boiler](../../steam-audit.md) | One Compact Reactor, receiver, four Create tanks in one column, one Steam Engine and its shaft, then 14 shafts. Metered water enters at the top. Pumps and water preparation are outside the test. |
| Finite drive at the source | One trial drive with a prefilled inlet. Run 14 shafts or span those 14 positions with an [Ender Cog](../../../coppermine/src/main/resources/data/coppermine/recipe/remote_cog.json) and an [Ender Drive](../../../coppermine/src/main/resources/data/coppermine/recipe/ender_drive.json). The pair costs two cogwheels, a brass ingot, pearl, amethyst shard and brass casing using the recipes shown. |
| Finite drive at the face | One Compact Reactor, heat conduit, [reinforced cell](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/reinforced_thermal_cell.json), isolated test exchanger and two test ports, two [Ender Conduits](../../../coppermine/src/main/resources/data/coppermine/recipe/remote_conduit.json), one trial drive and a bounded exhaust. The cell takes five insulated cells, two quartz and two redstone. The remote pair takes two conduits, a brass ingot, pearl and amethyst shard. |

These are final assembly inputs and fixture counts. The linked recipes retain their existing prerequisites. Test equipment has no price, recipe, player entry, placement claim or release path. No new profile advantage or return on investment is implied.

## Replay and limits

The hosted [GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamQuarryGameTests.java) run in the Normal `works_lot` fixture. Find `steam_quarry:0` (six cases) and `STEAM_QUARRY` in the full Actions log. Check the required total, per-batch minima and offline authoring before accepting the run. The [line](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamQuarryLine.java) and [outlet](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamQuarryTransfer.java) reproduce these positions.

- From a finite plant at (2,3,3) run south. Use shafts at offsets 1–14, or an Ender Cog at 1 paired to an Ender Drive at 14. Put the fast-face-south gearbox at 15 and four east-facing integrated housings at 16–19.
- For the native control use tanks at (3,2…5,2), a Kindled receiver beneath and reactor to its west. Mount the engine on the east face of the third tank from the bottom. Leave piston room. Place a Z shaft at (6,4,2) and repeat the 14-shaft line south from it.
- At Z = 3 and Y = 3 put the cell at X = 2, outlet at 4, Ender Conduits at 5 and 17, intake at 18 and drive at 19. Charge through the cell’s south face. Put the gearbox one south of the drive, then all four crushers. Use a separate mill at (14,3,5) driving its own four crushers directly to the south.

One payment control rejects an attempted 125 mB commit, accepts only 39 mB on the next offer, spends one tick and retains 19 mB. A separate inlet accepts just its last 1 mB. Replacing its attachment while both conduits stay paired prevents the old handler drawing into newly available space. Raw execution drains, foreign water, modified stacks, unrelated receivers and fabricated fills have no purchasing power.

The marker is a testmod-only fluid with no block, bucket or recipe. Its two guarded handlers project the real test balances. [The #691 outlet](https://github.com/zekenaulty/Coppermine/pull/691) calls the receiver synchronously and debits the accepted amount. No steam leaves a Create tank. Both ends stay loaded in one dimension. The [reserve](../steam-reserve-681/README.md) and drive last one placement. Persistence, cold-section recovery, interoperability with ordinary tanks, packing and disassembly need separate verification. Those remain open on [#681](https://github.com/zekenaulty/Coppermine/issues/681).
