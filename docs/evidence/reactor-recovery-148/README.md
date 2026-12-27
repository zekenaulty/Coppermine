# Two operators at one reactor

[Operator controls](../../compact-reactor.md#read-a-service-stop) · [First jacket trial](../industrial-jacket-148/) · [Assignment](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8116666749) · [Full bag](https://github.com/zekenaulty/Coppermine/issues/148#issuecomment-8117111056) · [Harvest loss](https://github.com/zekenaulty/Coppermine/issues/148#issuecomment-8117136121) · [Chunk edge](https://github.com/zekenaulty/Coppermine/issues/148#issuecomment-8117238488)

**On [19961c92](https://github.com/zekenaulty/Coppermine/commit/19961c92af1eb78dc7ce1b8365febf478df7b149), disable and use a pickaxe.** An empty hand could destroy the controller and its entire rack. Two players sharing the controls could service and move it safely with a pick. A sleeping bank stopped heat delivery, with a short return to accessibility on the first dark tick.

All observations below refer to this build. McBotty release JAR SHA-256 `a4610587d2dbb2c34b49abf7c3b7969c376cf5162a970efdc09106eb25cc23e3`. Use [two disposable clients and a loopback server](../../../tools/mcbotty/README.md), a fresh flat Overworld with seed 148674, Normal industry, Survival, Peaceful, noon, view distance 8, simulation distance 6, no claims. Keep the starter kit. The second connection retried before the test. Both clients ran at 1280×760 and GUI scale 2. See [frame actions and hashes](frames.csv). All stock and the buildings were seeded. Use the local switches and ordinary inventory actions. No quest, acquisition, hostile play, private claim or forged packet test.

## Clear both products without losing the open cartridge

Place a north-facing Compact Reactor at (8, −60, 8), a west-facing Reactor Header at (9, −60, 8) and a Reactor Fin above it. Behind the controller, place three Coppermine Conduits at x 7 through 9, y −60, z 9. Put three unrestricted Solar Heat Receivers at the same x and y, z 10. Leave the front clear. The controller's starting command in this disposable world was equivalent to

```mcfunction
setblock 8 -60 8 coppermine:compact_reactor[facing=north]{Completed:6,Cycle:3,Credit:3000,Slot0:{id:"coppermine:verdant_cartridge",count:2},Slot1:{id:"coppermine:drive_cog_core",count:1},Slot2:{id:"coppermine:spent_verdant_cartridge",count:64},Slot3:{id:"coppermine:uranium_fleck",count:64}}
```

1. Alpha fits **Jacket → Fit left**, returns to Gauges and closes. Fill all ordinary slots with the starter book and 35 stacks of stone. Both players open the controller with empty cursors. Alpha selects **Enable**. Check [Clear the Spent slot](01-full.png).
2. Freeze this QA server with `tick freeze`. Alpha Shift-clicks both output stacks. Advance with `tick step 10`, waiting for ten ticks on `time query gametime`. Nothing leaves the machine.
3. Bravo Shift-clicks the shells. Step ten ticks. Alpha now sees [Clear the Bonus slot](03-bonus.png). Bravo Shift-clicks the flecks. Check both bags and the machine before stepping again.
4. Step ten. Bravo sees [72 of 80 kW](04-paid.png). Three Seething receivers consumed 36,000 J. The 3,000 J tail and one 12,600,000 J cartridge left **12,567,000 J**. The completion count rose from six to seven and cycle three wrapped to zero. One spare, one new shell, one new fleck. Bravo disables and steps ten. Alpha sees Disabled. Always run `tick unfreeze` after the check.

[Server readings](service.csv) cover the controller rack, both outputs moved to Bravo and all three receiver states. Compare `data get block`, player inventories, `clear <player> <item> 0` and nearby item entities. Alpha kept all 2,240 stone. There were no loose items at the sampled rows.

## Close an old view and account for the cursor

With a full bag Alpha picked up the new shell on the cursor. The controls went inactive. Bravo mined the controller with a diamond pick. Alpha's menu closed automatically. The shell and packed controller dropped separately. The held attack also broke the middle conduit. Bravo collected all three, placed the same link and controller back and reopened [the gauges](08-restored.png). The header and fin stayed where they were. The new installation was disabled and unfitted, rated at 56 kW with the core and mastery. One fresh cartridge, 12,567,000 J, seven completions and one fleck stayed inside. Bravo held 65 shells and 64 flecks. No extra drops. The old menu stayed closed.

**Separate harvest control.** Repeat on two unused sites at (2, −60, −8) and (8, −60, −8) with the same initial rack as the command above except three shells and four flecks. Fit left on each. Leave disabled, no rear conduit and no loose items. Use the same player with space in the bag and empty offhand. Hold attack through the actual break, check entities within 12 blocks, move onto the spot and check both players.

| Held item | Result on the tested build |
| --- | --- |
| Diamond pick | One packed controller. On placement the four rack counts, 3,000 J, six completions and cycle three matched. Disabled and unfitted. |
| Empty hand | [Before](hand-before.png) → [after](hand-after.png). Air, no drop and no controller in either bag. The header and fin stayed. The previous 65 shells and 64 flecks were unchanged. |

[Selected server responses](harvest.txt) omit the installer UUID. The line `items` alone records an empty result from the nearby dropped-item query. Elapsed ticks include input and sampling delays. The [Survival loot table](../../../coppermine/src/main/resources/data/coppermine/loot_table/blocks/compact_reactor.json) copies cargo only if the block yields loot. A direct component-copy test bypasses that decision.

## Distinguish a cold bank from a quiet machine

At y −60 and z 1032, place a receiver at x 1048, conduits at x 1049 through 1070, a north-facing controller at x 1071 and its left bank starting at x 1072. Use a fresh controller with `Cycle:1,Credit:12000000`, one fresh cartridge and one shell. No core. Use an independent furnace to show whether the receiver's chunk is still ticking. Compare its `BurnTime` between samples. It decreases each tick until refueling. No smelting output was measured.

```mcfunction
setblock 1048 -60 1036 minecraft:furnace{Items:[{Slot:0b,id:"minecraft:cobblestone",count:64},{Slot:1b,id:"minecraft:coal",count:16}]}
```

1. In the disposable Overworld only, check `forceload query` starts empty. Run `forceload add 1024 1032` and `forceload add 1040 1032`. Fit left and enable locally. Return both players to spawn and let travel tickets expire.
2. Measure ten-tick steps. For each frozen sample, run `execute if block 1072 -60 1032 coppermine:reactor_header[facing=west]` first. Read the controller with `data get block 1071 -60 1032`. Check the receiver with `execute if block 1048 -60 1032 coppermine:solar_heat_receiver[blaze=seething]` or `blaze=none`. Read the furnace and game time. Repeat the header check, then test `execute if loaded` at the controller and header. Both header reads agreed on every row. A failed `execute if loaded` alone cannot show that the header is inaccessible.
3. Remove the second ticket with `forceload remove 1040 1032`. Leave several ticks between block reads. Compare the same steps. Add the second ticket again while frozen and wait for the header. Check credit before and after the next ten ticks.
4. On return, disable locally. Unfreeze, remove both fixture tickets and verify the original empty ticket list. Both clients and server exited normally.

[Chunk states](chunks.csv) are selected Overworld columns from two short vanilla `perf` reports. The diagnostic writer logged crash-report preparation and negative-index warnings during capture. Both reports completed and the same server continued. Keep full diagnostics private. In the one-ticket snapshot the bank was in memory at level 34 but was inaccessible to the simulation.

| Tickets at z chunk 64 | Receiver 65 | Controller 66 | Header 67 | Measured debit per ten ticks |
| --- | --- | --- | --- | ---: |
| 64 and 65 | Entity ticking | Block ticking | Accessible border | 12,000 J |
| 64 only | Block ticking | Accessible border | Inaccessible | 0 J |

The [51 samples](boundary.csv) include both running-clock spot checks and exact frozen steps. With one ticket, the furnace ticked and the cold receiver stayed at zero output. The controller held 10,584,000 J from ticks 17,771 through 18,357. Restoring access cost zero at the same tick. The next three steps each cost 12,000 J. The nearby redstone safety check can independently pause the same controller. This setup measures the combined hold.

### The act of checking can change the result

- At `continuous-probes`, checking the header every tick immediately after removing the ticket kept it readable through two more paid steps. That attempt did not establish an inaccessible bank.
- For `short-gap`, remove the second ticket just after a settlement at a game time ending in 1. Step eight ticks without touching the header. At 19,199 it was inaccessible. At 19,200 the receiver went dark without a debit, yet the header was readable again. Probing it each tick kept it available for another 12,000 J at 19,210.
- Repeat with space between probes. At 19,969 inaccessible, at 19,970 briefly readable, at 19,975 inaccessible again. No debit through 19,990. Skipping the transition probe altogether also gave zero debit. An already dark settlement at 20,360 left the header unavailable.

Treat the brief wake as a separate regression target. The [lit-state update](../../../coppermine/src/main/java/dev/zythis/coppermine/CompactReactorEntity.java) can propagate shape checks into neighbors. A successful block query can refresh a temporary chunk ticket. These measurements do not isolate every caller or establish repeated unattended consumption. A repair should preserve observers and direct and through-block comparator changes while keeping cold neighbors inaccessible.
