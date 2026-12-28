# One shaft, three coal and a powered pump · #681

**The Survival operator crafted three replacement coal in 3,902 ticks with 898 burn ticks left.**
One shaft moved from the drill to four paired crushers. The pump had a separate drive.
At 20 ticks/s the order took 195.1 s and had 44.9 s to spare. Use that margin to budget for handling delays.
One automated player completed one order. Human timing, repeated cycles, blocked outlets and other profiles remain untested here.

| First order | 256 rocks ready | From rocks to coal | Total ticks | Burn left | Water to bank |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Earlier fire fixture](https://github.com/zekenaulty/Coppermine/blob/85078ede9c1f893f86977dcbbfcf7e849d8c62b2/docs/evidence/burner-quarry-681/repeat.txt#L1-L29) | 3,079 | 193 | 3,272 | 1,528 | 32,720 mB at handler |
| Survival trial | 3,136 | 766 | 3,902 | 898 | 61,456 mB from tower |

The fixture fed 10 mB/t directly and switched blocks. Here the pump drew 16 mB/t at steady speed.
The extra 630 ticks (+19.3%) include 57 before the rock was ready and 573 after.
Start sequence, controls, transfer paths, samples and screen captures all contribute. This comparison cannot isolate a shaft penalty.
The tower lost 28,736 mB more than the fixture supplied by this point. It measures source debit, including the pipes and startup.
The earlier sealed mill took 3,267 ticks without running water or fuel under fixture control.

## Rebuild the staged setup

Tested [a5bf38ee](https://github.com/zekenaulty/Coppermine/commit/a5bf38ee2aad2653969b5c1042862cad3b18f7a4) on Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. Mod SHA-256
`87d055244776a84ecd9ba2bd8e3623d0e139590e258070ade67457b9d1bb31a4`.
Use a fresh [disposable McBotty pair](../../../.agents/skills/copperline-playtest/SKILL.md), flat seed 681,
Normal industry, Peaceful mobs, fixed daylight, Survival. Positions below are offsets from the powered shaft at (8, −57, 7).
South increases Z. Floor surface is Y = −3 relative to that shaft.

| Assembly | Staged placement (X, Y, Z) |
| --- | --- |
| Steam | Occupied smouldering burner (−3, −3, 0), four tanks up to Y = 1, east-facing wall engine (−2, 0, 0), driven Z shaft at origin. |
| Selector | Two 4× compound cases at (0, 0, ±1), fast ends outward. Leave gaps at ±2. One movable Z shaft. East-facing deepslate-core Cobble Crucible at (0, 0, −3). |
| Collection | East-facing integrated paired crushers at X = 0, Y = 0 and Z = 3 through 6. Under each put a downward Precision Chute set to 64 and an empty barrel facing west. Bench (0, −2, 2). |
| Water | 27 tanks from (−7, −1, 0) up, charged with 216,000 mB. Two straight pipes at X = −6 and −4 join them to the boiler through an east-facing mechanical pump (−5, −1, 0). |
| Pump drive | Ordinary Compact Water Mill (−7, −1, 1), X axis, 32 RPM. Put water at (−9, −2, 1) flowing east under the mill in a floored, walled channel ending at X = −7. A north–south channel failed in setup. X clutch (−6, −1, 1), adjacent X cog (−5, −1, 1) meshing with pump. Lever (−6, −1, 2) starts powered to disengage. |
| Aisle | Walk at X = −1.5 between Z = 1.30 and 4.70. Bottom slab (−2, −3, 0), glass bumper (−2, −1, 0) to keep the operator off the slab, solid stop (−2, −3, 5). Aim below the glass for the drill. |

Commands staged the build, water, starting position and stock. The operator placed and recovered the shaft once before calibration.
With both gaps empty the calibration drew 1,392 mB, including 640 in 40 steady ticks. Wait for residual power to stop.
Place the shaft north by hand. Check zero burn, empty drill, crushers, chutes and barrels, 214,608 mB in the tower and a single installed selector.
At tick 8,887 the player had a book, a wrench and [three coal](05-three-coal.png) in normal inventory. No rock, dust or spare shaft.

## Run with player controls

After staging, use the client's aim, movement, hotbar, use key, sneak and mouse clicks. Server observations used time queries,
block/entity reads, tests, roster and zero-quantity item counts. The first drill camera target hit glass after startup.
The aim check halted before a click. Custody was confirmed and the lower edge targeted while the server kept ticking.
Stop if the shaft count across both sockets and player differs from one, drops appear or inventories fail to settle.

| Server tick | Action and checks |
| ---: | --- |
| 8,906–8,927 | Feed three separate coal. The first reading of 1,600 is time zero. After the third, 4,779 remain. |
| 8,942–8,944 | Toggle the clutch lever empty-handed. By 8,973 the −64 RPM engine drives the drill at −256 RPM using 1,024 of 16,384 SU. Boiler supply rises from 9 to 16. The −32 RPM pump takes 128 of its own 1,024 SU. |
| 12,042–12,054 | At 256 rock, sneak-use the wrench on the north shaft. North empty and [shaft in inventory](09-recovered.png) by 12,046. Confirm both gaps clear, no drops, 256 rock plus 512 of 3,072 work retained. The five earlier samples fit 12 ticks per rock. |
| 12,092–12,093 | Sneak-place the shaft against the first pair's north face. [South connected](10-reconnected.png), empty hand slot, north empty. All four pairs reach 256 RPM in magnitude, drill stopped. All 16,384 SU are committed. Keep the pump separate. |
| 12,157–12,324 | Shift-click [four full stacks](11-four-stacks.png) from the drill. Walk south. Use a stack on each pair. Wait for empty rollers and chutes. Barrels now contain 256 gravel, 313 grit and 67 bone meal. |
| 12,367–12,620 | Shift-click [64 gravel per barrel](12-gravel.png). Feed one stack back to each pair. Check zero gravel and empty paths. The four barrels gained 194 coal dust in this draw. Yield varies. |
| 12,661–12,808 | Take [51 dust](13-dust.png) from the first barrel and walk back. Right-click three into each [outer bench slot](14-three-recipes.png), collect the result three times and close. Three coal reach inventory with 898 ticks left. |
| 12,826–12,843 | Feed one earned coal. Remaining burn reaches 2,480 instead of 880. Toggle the pump off. Source settles at 152,592 mB. |
| 12,902–15,306 | Pump and loads stopped with 2,404 burn ticks remaining. Leave the server running to observe [burnout](20-burned-down.png). Readings of 2, 1 and 0 on consecutive ticks confirm continued fuel use while idle. |

The clutch interval spans 3,898–3,901 ticks. Pump stress was sampled under load. The 62,016 mB order and shutdown debit
includes 560 after banking, equivalent to 3,876 full-flow ticks. Startup and shutdown prevent an exact count of driven ticks from volume alone.

## Reconcile after disconnect and clean stop

- Three seed plus three crafted equals four burned over 6,400 ticks plus [two carried](17-two-left.png). Deliberate idle burn includes the refuel. Only three seed coal were needed to reach the first payout here.
- 194 dust equals 143 in barrels plus 27 carried plus 24 crafted. Four barrels held 1,589 items total, including 256 each of iron, copper and zinc fines and clay dust, 313 grit, 67 bone meal, 24 flint and 18 clay balls.
- Checked the unlocked save at world time 15,365. Survival, three coal crafted, inventory, tower, empty process inventories, drill progress, zero burner and single south selector agreed. The lifetime three shaft uses and two wrench uses include setup. Only one switch was timed.

[Server readings](readings.csv) include calibration. Start and read ticks bound groups of queries where available.
Blanks mean unsampled. Supply is the boiler field. The roll column samples the first pair.
[Use-key clicks](uses.csv) cover the order, excluding mouse slot clicks, movement and later inspection.
[Barrel counts](barrels.csv) give live dust before withdrawal and the full stopped inventory by lane.
[Original captures](frames.csv) have client tick ranges and SHA-256. Client times can differ from server observations.

See the [assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8141628401),
[fuel risk analysis](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8140129192)
and [build costs by profile](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8141613230).
