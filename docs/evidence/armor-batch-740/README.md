# Long Shift purchases and price changes

[#764](https://github.com/zekenaulty/Coppermine/pull/764) · candidate [0bdfce59](https://github.com/zekenaulty/Coppermine/commit/0bdfce59ef590106bafcfff1a75bb2ef97a2f76d) · disposable test overlay only. A focused local run compared an unchanged single price with a changed bulk price, then exercised the server-work bound under unusual settings. This harness is outside the shipping source and the reserved suite.

## Observations

At default settings one copper block covering nine loose units offered four steps and one returned ingot. Changing price growth from 0.5 to 1.0 kept the single price at one with eight returned, but reduced Shift to three steps with three returned. An immediate click with the old revision was refused, leaving the workpiece, inventory and block unchanged. The refreshed quote matched the new cost.

I then set price growth to zero and falloff to one temporarily. Two tier-9 copper blocks were injected one at a time. Each represents 3,486,784,401 ingots. Each click consumed one physical block to buy 256 upgrades and returned exactly 3,486,784,145 ingot equivalents. The second click resumed on the same equipped piece. The harness checked payment count, maximum durability, enchantability, identity, serialization, replay refusal and total physical change after each click. The in-memory config was restored in `finally`. This is deliberately outside normal game balance.

| Cumulative payments | Cumulative change | Input and quote (ns) | Read and apply (ns) |
| ---: | ---: | ---: | ---: |
| 256 | 3,486,784,145 | 36,957,876 | 14,493,097 |
| 512 | 6,973,568,290 | 18,219,044 | 6,384,765 |

One sequential observation per row on one worker, Java 21, four active processors, tiered compilation limited to level 1. The first interval surrounds setting the slot, including server replanning. The second includes reading the quote, assertions and applying it. These figures exclude network and rendering. They establish a bounded operation, without guaranteeing a tick budget.

## Reproduce

Use a private archive of the candidate in a repository with the pinned dependencies cached and the Java 21 toolchain selected. No listener, played world, external service or shared config is needed.

```sh
set -eu
d=$(mktemp -d /dev/shm/batch740.XXXXXXXX)
git archive 0bdfce59ef590106bafcfff1a75bb2ef97a2f76d -- . ':!art-and-assets' ':!docs/evidence' > "$d/source.tar"
tar xf "$d/source.tar" -C "$d"
mkdir "$d/.local"
cp -R .local/mod-cache "$d/.local/"
cp docs/evidence/armor-batch-740/ArmorBatch740.java "$d/coppermine/src/testmod/java/dev/zythis/coppermine/"
cd "$d"
export COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests --console=plain -q runGameTestServer -PgameTests=foundry_batch_740
```

Expect only `foundry_batch_740:0`, both `ARMOR_BATCH_740` lines and `All 1 required tests passed`. Retire the private export after exit. Use the separate [committed armor tests](https://github.com/zekenaulty/Coppermine/tree/0bdfce59ef590106bafcfff1a75bb2ef97a2f76d/coppermine/src/testmod/java/dev/zythis/coppermine) for the map, cap and core-tier cases. The [earlier arena results](../armor-candidate-740/) remain pinned to the original candidate.
