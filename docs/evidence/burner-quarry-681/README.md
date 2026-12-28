# Three coal, a boiler and a quarry

[Scope](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8138607590) · [Estimate](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8138575256) · [Earlier four-crusher order](../steam-quarry-681/README.md) · [Fixture](fixture/BurnerQuarry.java) · [First log](initial.txt) · [Repeat log](repeat.txt)

**Three coal got the first order through.** The quarry then ran two more orders, including a full destination, on its own coal and a measured water supply. The sealed Industrial Compact Water Mill finished the same work with all nine crafted coal left over and no working water. Keep the mill when a local installation fits. This gives an existing native boiler a useful alternative job where the boiler, water and transfer equipment are already available.

The fuel comes from crushing the gravel a second time. That costs a second pass, consumes the entire gravel output and depends on a Deepslate Core, a sealed Cobble Crucible and chance rolls. The setup returns no heat or steam to a reactor or cell. Three successes on each rig in each of two trials cannot guarantee a perpetual fuel supply.

## Reproduce the comparison

Normal, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Java 21. Use a clean disposable checkout with the [verification prerequisites](../../../.agents/skills/copperline-verify/SKILL.md). The [init script](measure.gradle) adds the fixture only to this explicit measurement. Neither the shared GameTest catalog nor the shipped game loads it. Follow the repository's local-suite guidance. The isolated run here measures an extended, instrumented cycle outside the ordinary hosted test set.

```sh
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests -PgameTests=burner_quarry \
  -I docs/evidence/burner-quarry-681/measure.gradle \
  runGameTestServer --console=plain
```

Require `burner_quarry:0` with two tests and `All 2 required tests passed`. Search for `BURNER_QUARRY`. The excerpts retain each measurement in server order without its logger prefix. `t` measures simulated game ticks from the assembled rig, separate from wall time. The two plots have distinct networks and stores. Do not expect matching random products, stack counts or startup phase.

- **Fire.** Place four vertical tank blocks above a captured Blaze. Mount one east-facing engine on the third tank and a Z shaft three blocks east. Insert exactly three ordinary coal through Create's burner interaction at tick zero. No creative heat, motor, reactor or auxiliary generator. Starting on tick one, withdraw 10 mB each tick from a 120,000 mB test tank into the real upper boiler port. Check both the debit and acceptance. Compare the burner timer with 1,600 times cumulative coal inserted less elapsed ticks.
- **Mill.** Use the sealed industrial mill on Z with no water feed, fuel or burner. Its sealed chamber and the crucible's contents are part of the installation. Both plots use the same material handling and load.
- **Selector.** From the engine's 64 RPM source, put two-stage compound gearboxes immediately north and south, fast faces out. Use straight shafts there on the 256 RPM mill. Move one Z shaft between the gaps at distance two. Put the east-facing Deepslate Core crucible at north three and four integrated east-facing Paired Roll Crushers at south three through six. Check actual network membership, speed and stress under load. The fixture moves the coupling directly. There is no second power source during a switch.
- **Operator.** Withdraw four real stacks of 64 from the stopped drill's bottom port, one stack per tick into the powered rolls from above. Collect through the bottom ports into four real barrels, one stack per tick. Match every extraction against that roll's saved products. Move each barrel's actual gravel back to that roll and repeat. Consume 24 dust using three consecutive eight-dust crafting recipes, one per tick. Recheck the world inventories before unlocking the three earned coal. The burner can take one earned coal at 500 ticks remaining. Only prior orders can supply it.
- **Refusal.** After all four first-pass payouts are available on order two, fill one destination with 27 full stacks of granite. A rejected simulated insertion prevents extraction. Compare the four committed stocks with their original snapshots for 100 elapsed ticks. Recover the original blockers and collect once. This checks a full destination before commitment. It does not test a late refusal or an unloading path.

The operator schedules real inventory, recipe, fuel and fluid calls. The comparison excludes player travel, pump cost, conveyors, manual building time and the design of an automatic selector. All counts stop at delivery. Both drives are still running then.

## Repeat ledger

[Initial fixture](https://github.com/zekenaulty/Coppermine/commit/d37995ed2c348a075aee1dc163589227b7f6b435) and [repeat fixture](https://github.com/zekenaulty/Coppermine/commit/ed68b9e22f3555937c6c16992ccd505f17db39e1) on [3bfac62f](https://github.com/zekenaulty/Coppermine/commit/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3). The first deposited each craft directly and all four refills occurred during later drilling. The repeat withheld all three crafts until the barrel comparison and sampled water after each debit. The following counts are from the repeat.

| Finish | Elapsed ticks | Order ticks | Water used, mB | Coal fed | Burn ticks left | Earned coal on hand |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Fire 1 | 3,272 | 3,272 | 32,720 | 3 | 1,528 | 3 |
| Fire 2 | 6,638 | 3,366 | 66,380 | 5 | 1,362 | 4 |
| Fire 3 | 9,903 | 3,265 | 99,030 | 7 | 1,297 | 5 |
| Mill 1 | 3,267 | 3,267 | 0 | 0 | 0 | 3 |
| Mill 2 | 6,633 | 3,366 | 0 | 0 | 0 | 6 |
| Mill 3 | 9,899 | 3,266 | 0 | 0 | 0 | 9 |

The burner accepted four earned coal at ticks 4,300, 5,900, 7,500 and 9,100. At delivery 7 × 1,600 = 9,903 elapsed + 1,297 remaining. Nine crafts minus four refills leaves five coal. The supply held 20,970 mB. A longer blockage can burn down that margin. No run stalled.

**Startup and switches.** Both rigs assembled within tick zero. Fire reached 16,384 SU and coupled the drill at tick 6. The mill did so at 1. The first drill progress arrived two ticks after each drill coupling. The drill drew 1,024 SU at 256 RPM for 3,072 working ticks per order. The rolls were ready one tick after each switch from drilling. They drew all 16,384 SU and took 69 ticks per stack including release. The four staggered feeds made 72 ticks from first insertion to last release. Six coupling events comprise the initial connection and five changes.

**Check the first 3,272 ticks.** Fire coupled at 6, drilled from 8 through 3,079 and fed the first roll at 3,080. The last payout opened at 3,152. Sixteen collection moves finished at 3,168. The gravel pass ran from 3,169 to 3,241. Another 28 collections and three crafts finished at 3,272. That is 62 ticks above the ideal 3,210 for drilling and two simultaneous-feed passes. The blocked order held from 6,418 through reopening at 6,518. Timer loss was 100 ticks and water use 1,000 mB during the hold. The last fire order needed one fewer collected stack, explaining the one-tick difference from the first run's 9,904. The mill finished at 9,899 both times.

| Gross products | Redstone grit | Bone meal | Flint | Clay balls | Coal dust | Dust after three crafts |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Fire 1 | 300 | 63 | 19 | 12 | 178 | 154 |
| Fire 2 | 308 | 70 | 21 | 15 | 185 | 161 |
| Fire 3 | 300 | 66 | 25 | 5 | 179 | 155 |
| Mill 1 | 298 | 58 | 20 | 15 | 186 | 162 |
| Mill 2 | 310 | 65 | 17 | 11 | 177 | 153 |
| Mill 3 | 298 | 70 | 20 | 15 | 180 | 156 |

Every row also delivered 256 each of iron fines, copper fines, zinc fines and clay dust. Each consumed 256 newly drilled cobbled deepslate and all 256 intermediate gravel. The fire barrels retained 470 coal dust in total and the mill barrels retained 471. The only crafting debit on either side was 72 dust. No stock was counted as both fuel and retained output.
