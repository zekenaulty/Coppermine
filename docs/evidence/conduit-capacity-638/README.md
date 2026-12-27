# Measuring paid extraction and backpressure

[Issue #638](https://github.com/zekenaulty/Coppermine/issues/638) · [Shared free allowance](../conduit-schedule-638/README.md) · [Finding destinations](../conduit-discovery-639/README.md)

**Simulation only.** These runs use the real scheduled transport on short, loaded lines, with injected stock and a test entitlement in place of installation. They cannot prove a crafting price, production demand, inventory exchange, persistence or permission checks. The patches belong in a fresh test build only.

## What to try next

1. Keep the [one-arm Hall](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8111675711) at base. Its 34-item Normal bill fits one pull and its 64 RPM repeat cycle needs about nine input items per 20 ticks. A held outlet is a destination limit. Raising the extraction budget cannot clear a full box. Compare upgrades against [the busy compact lines](../factory-limits-484/README.md) and independent physical contacts instead.
2. Charge for a larger possible batch. A paid channel gets no exclusive claim on scarce material. Test **turn** below with live settings. Keep same-channel copies on one entitlement. Do not set a permanent face ceiling from the saturated cases. A ceiling on delivered units saves no work when every receiver refuses.
3. Reject a hard stop after four failed receiver lists. Protect the rare last offer. Optimize the cost of proving a particular receiver cannot fit an offer. Continue polling at the usual interval.

## Replay

Use the [disposable loopback procedure](../conduit-observation-638/README.md#replay-the-server-measurement) with Java 21, a verified mod cache and previously accepted EULA. Use **one new extraction per row**. Keep the active checkout unchanged. Check ports 25638 and 25639 are free before each server. Never point these builds at a shared installation, played save or public server.

| Trial | Revision before instrumentation | Cases | Measured ticks per case | Sprint |
| --- | --- | ---: | ---: | ---: |
| [capacity](capacity.csv) | [eager](https://github.com/zekenaulty/Coppermine/commit/f9c296cde6f32e72f11185cbc4e8e3fe3e14436f) | 128 | 160 | 25,600 |
| [refusal](refusal.csv) | [adaptive](https://github.com/zekenaulty/Coppermine/commit/a6912a40ef086fd82fc303f04de90219e1f55e69) | 60 | 320 | 21,600 |
| [fair](fair.csv) | adaptive | 108 | 640 | 73,440 |
| [native](native.csv) | adaptive | 72 | 320 | 25,920 |

```bash
set -eu
root=$PWD
e="$root/docs/evidence/conduit-capacity-638"
trial=capacity
case "$trial" in
  capacity) rev=f9c296cde6f32e72f11185cbc4e8e3fe3e14436f ;;
  refusal|fair|native) rev=a6912a40ef086fd82fc303f04de90219e1f55e69 ;;
  *) exit 1 ;;
esac
git cat-file -e "$rev^{commit}" 2>/dev/null || git fetch origin "$rev"
work=$(mktemp -d)
git archive "$rev" -- . ':!docs/evidence' ':!art-and-assets' | tar xf - -C "$work"
cd "$work"
mkdir .local
cp -R "$root/.local/mod-cache" .local/
cp "$e/CapacityProbe.java" coppermine/src/testmod/java/dev/zythis/coppermine/
git apply "$e/capacity.diff"
if [ "$trial" != capacity ]; then git apply "$e/$trial.diff"; fi
python3 tools/mcbotty/coppermine_client.py prepare-server "contact-$trial" --eula-file "$EULA" \
    --port 25638 --rcon-port 25639 --level-type minecraft:flat --seed 637639
mv "runs/qa-server-contact-$trial" runs/coppermine-qa-server
touch runs/coppermine-qa-server/contact-disposable-ok
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runServer
```

Confirm no players. Use the earlier peaceful, gamerule and four-chunk forceload commands. Wait for the chunks. Send `contacts`, check the returned count against the table, then `tick sprint` with that count, without commas. Wait for `CONTACTS finished`, send `stop` and check both listeners close. Save the CSV **outside** the run directory. Verify before discarding the disposable directory.

```bash
cp runs/coppermine-qa-server/contacts.csv "$trial-raw.csv"
python3 -B "$e/verify.py" "$trial" "$trial-raw.csv" > "$trial-check.csv"
```

Each case warms 40 ticks. The probe places 12 conduits, the source west of the first, the near sink above conduit seven and the far sink north of conduit twelve. Stock is restored once per five ticks. The measured interval excludes replenishment and the independent post-tick inventory check. No humans, clients or paid hardware.

The verifier checks the full case set, sample order, cadence, no off-cycle work, source debit, receiver credits and per-color totals. `20` denotes a mean per 20 simulated ticks. Pull p95 uses active ticks. Tick p95 covers all measured ticks. Bytes count server-thread allocation. These are wall times from single runs on a shared machine. Compare counters first. `maxReceiverGap20` is the largest absolute difference between near and far receipts for one color, averaged over the sample. A fair rotation of turns need not equalize volumes when the batches differ.

## Capacity and cost

Each five-tick pull has one shared base allowance B per physical arm and transport. B is 64 items, 20,000 mB or 327,680 FE. A distinct extracting color with test factor F can spend up to (F − 1) × B extra on its own offers. Spend that extra first. Each actual debit above it reduces the remaining shared allowance. Also bound each individual offer by its configured rate times F and by remaining physical headroom. FE uses one uncolored key. This does not model the cost of buying, validating or persisting a fitting.

[Capacity](capacity.diff) uses 1, 2, 4, 8 and 16 colors at 1×, 2×, 4× and 8×. **whole** uses test handlers with 256 slots or 4,000,000 mB. Source items occupy 113 stacks of 64. **fragmented** splits the same stock across 226 stacks. **placed** uses three 126-slot Netherite barrels or three placed Project Tables with 32 tanks apiece. **mixed** boosts only color zero. **ordinary** keeps the base setting despite the hypothetical installation. **copies** uses several rules with the same channel. **empty** has dry supply and **blocked** has full sinks. **cap** is a physical multiple of B, with zero for uncapped. **supplyBound20** is a ceiling, not a promise that every real endpoint can receive it.

| Saturated at 8× | Delivered per 20 ticks | Constraint |
| --- | ---: | --- |
| 1 item color, placed | 2,048 items | One purchased increment in the simulation adds seven batches per pull |
| 16 item colors, placed | 28,928 items | 452 accepted stacks and 3,872 source probes |
| 16 item colors, fragmented | 28,928 items | 904 accepted stacks and 7,744 source probes |
| 16 fluid colors, high-volume test port | 9,040,000 mB | 113 base batches per pull |
| 16 fluid colors, placed | 1,024,000 mB | One source pool holds only 256,000 mB |
| FE, one test source | 10,485,760 FE | A synthetic 4,000,000 FE buffer refilled each pull |

Sixteen copied item rules still got only 2,048. Ordinary item settings still delivered 256. With full 256-slot test sinks, 16 colors at 8× still attempted 14,464 receiver checks per 20 ticks. Active pull p95 reached 863 ms. That pathological case spends nothing. Test actual refusal costs before setting a delivery ceiling. FE has no competing colors and the industrial fixtures here do not establish paid FE demand.

## Access to scarce stock

[Fairness trial](fair.diff) runs two or sixteen colors with the same physical debits under three ways of ordering the next turn. **debit** remembers only use of the shared allowance. **scaled** counts actual service divided by 1 + N × (F − 1), where N is the configured color count. **turn** counts actual units for equal tiers. For mixed tiers it charges up to one base batch for a positive transfer while shared headroom remained when the color began. Bonus-only deliveries after that leave the color waiting for its shared turn. The trial knows the tier mix from the fixture. A real policy must handle live rate choices, blocked routes and changes to those choices.

| 16 item colors | Debit | Scaled | Turn |
| --- | ---: | ---: | ---: |
| One upgraded, stock of one every other pull, colors missing all 64 opportunities | 3 | 3 | 0 |
| One upgraded, one unit every pull, longest wait in productive pulls | 128 | 126 | 15 |
| One upgraded, 14 absent routes, ordinary color per 20 ticks | 128 | 18 | 128 |
| All 8×, 16× face cap, min–max per 20 ticks | 130–432 | 248–264 | 248–264 |
| All 8×, 256,000 mB placed fluid source, min–max mB per 20 ticks | 55,000–72,000 | 61,000–68,000 | 61,000–68,000 |

**little** supplies one unit each pull. **stock** alternates one and zero. Both boost only the first color. **outage** leaves only the first two destinations available. **blend** alternates 8× and 2× behind a cap. **ceiling** uses the same cap with all at 8×. A two-color cap is 8×. For sixteen it is 16×. **longestProductiveMiss** counts consecutive productive pulls without a receipt, including either edge of the sample. The verifier reports failures of fairness even when all units balance. With saturated mixed demand, **turn** delivered 1,808 items and 16 to each of the fifteen others per 20 ticks. The trace supports another test of this policy. It does not prove a bound on all future waits.

## Full barrels

[Refusal](refusal.diff) and [native checks](native.diff) compare real Netherite barrels. Here **cap** selects an algorithm, with 0 meaning unchanged. **same** has 113 plain source stacks and **varied** gives every stack a distinct name. Both receivers are full. **last** leaves one space in the near sink and only the last occupied source slot matches. **refill** silently opens one space every fourth pull. **empty** has no stock. The native trial adds **through** with both receivers emptied before each due transfer.

- Refusal 1 skips exact consecutive repeats after a failed list, including count and components in equality. A possible write clears the shortcut. It cut the 16-color base case from 14,464 to 128 receiver attempts per 20 ticks on equal offers, with no reduction on varied offers. Refusal 2 additionally stops after four failed lists per rule and resumes at the next slot. That **missed 62 of the 64 possible last-slot transfers**. Reject the stop.
- Native 1 checks physical space after the first positive-room denial, only with exact native inventory wrappers over live tiered storage throughout the line and no pending loot. A full receiver can reject later offers cheaply. Native 2 also handles the case where all partially filled slots accept only one item and component combination. Empty slots or ambiguous stock fall back to regular checks. Both keep the filter and the original order, and abandon the shortcut by the first attempted write. Each rule starts fresh. These experiments rely on NeoForge 21.1.268 `InvWrapper.insertItem` and `ItemHandlerHelper.insertItemStacked` behavior. No equivalent guarantee is assumed for foreign handlers.
- On 16 colors at base, native 2 still evaluated all 14,464 offers against the full sinks. It made 128 insertion simulations (**tests20**) plus 16,128 slot reads for the added physical checks (**scans20**). Counts for ordinary slot reads inside NeoForge are excluded. Varied-stock pull p95 was 54.20 ms baseline and 3.40 ms with native 2. Last-slot delivery stayed 64 of 64, with 132 simulations per 20 ticks. Refill delivered all 16. The open base line made four simulations and zero added scans in each version. Every ordered productive or blocked pull in the native trial matched the control on source, both receivers, each color, near delivery by color, probes, attempts, commits, walks and visits.

## Measuring the combined transfer code

[The earlier synthetic comparison](#full-barrels) selected the narrowest useful check. This follow-up compares the actual item transfer loop with [the live-handler repair](https://github.com/zekenaulty/Coppermine/commit/339b18991853d00d6ce898029e5f632291697b6a) in the same JVM. The change avoids attempts that ordinary covered storage cannot accept. It grants no extra extraction, stores no state across pulls and never skips inspection of later source slots. Stop using the result at the first attempted write. A replacement inventory or a self-feed operation can create space.

[Paired fixture](NativePullCosts.java) · Real Netherite barrels on opposite sides of one conduit, 126 slots each. Offer up to 64 items. Alternate the order within each pair, warm up 120 pairs per case, then measure 500 pairs. Count only the call on the server thread. Check all slots, stack components, cursor and transferred quantity after each call. **Full** presents 112 distinct named stacks and a final plain stack. **Last** leaves room for one plain item in the last receiver slot. **Ambiguous** adds a second, differently named partial stack, requiring ordinary simulation. **Reopen** checks a full refusal, silently removes seven, then measures the next pull.

To reproduce on Java 21, start from a checkout containing this change and a verified build cache. Use a fresh scratch directory. The intentionally separate timing probe stays out of CI.

```bash
set -euo pipefail
root=$PWD
base=339b18991853d00d6ce898029e5f632291697b6a
trial=$(mktemp -d)
j=coppermine/src/main/java/dev/zythis/coppermine
t=coppermine/src/testmod/java/dev/zythis/coppermine
git cat-file -e "$base^{commit}" 2>/dev/null || git fetch origin "$base"
git archive HEAD | tar xf - -C "$trial"
mkdir -p "$trial/.local"
cp -R .local/mod-cache "$trial/.local/"
git show "$base:$j/ConduitTransfer.java" | sed 's/ConduitTransfer/ReferenceTransfer/g' > "$trial/$t/ReferenceTransfer.java"
cp "$root/docs/evidence/conduit-capacity-638/NativePullCosts.java" "$trial/$t/"
cd "$trial"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runGameTestServer -PgameTests=native_cost \
    > cost.log 2>&1
grep -E 'NATIVE shape=|required tests passed' cost.log
```

Parent → candidate. Each implementation made the same number of deliveries of each type with the same slot and cursor state. The isolated measurement used the transfer sources from this change on the private [handler test build](../conduit-discovery-639/handlers.md).

| Load | Items per call | Time p50 µs | Time p95 µs | Allocated bytes p50 |
| --- | ---: | ---: | ---: | ---: |
| empty | 0 | 4.33 → 10.98 | 12.59 → 14.65 | 96 → 96 |
| healthy | 64 | 10.40 → 10.38 | 34.59 → 33.05 | 3576 → 3576 |
| full | 0 | 1213.10 → 40.41 | 2941.00 → 208.92 | 14160 → 8008 |
| last | 1 | 1163.39 → 65.56 | 2616.37 → 433.06 | 16304 → 10208 |
| ambiguous | 1 | 1142.52 → 1159.16 | 3150.38 → 3129.40 | 21680 → 21800 |
| reopen | 7 | 43.37 → 43.29 | 92.11 → 99.47 | 3976 → 3976 |

On the full receiver the median cost of checking the varied stock fell by about 1.17 ms. The last compatible offer still arrived. Multiple incompatible openings forced the standard path, adding 120 bytes per pull here. The empty case had unchanged allocation but a higher median in the larger run. Timing on this host varies between processes.

The first process used 30 warm-up and 100 measured pairs. Retain it for comparison because the first healthy p95 prompted the longer repeat. To reproduce the smaller sample, change only `WARM` and `N` in the private fixture to 30 and 100.

| Load | Items per call | Time p50 µs | Time p95 µs | Allocated bytes p50 |
| --- | ---: | ---: | ---: | ---: |
| empty | 0 | 11.46 → 11.29 | 189.23 → 57.63 | 96 → 96 |
| healthy | 64 | 27.39 → 27.36 | 378.71 → 804.65 | 3576 → 3576 |
| full | 0 | 1778.70 → 121.38 | 3412.08 → 458.89 | 14160 → 8008 |
| last | 1 | 1861.31 → 130.25 | 2757.82 → 412.93 | 16304 → 10208 |
| ambiguous | 1 | 1332.55 → 1299.34 | 6301.75 → 5062.11 | 21680 → 21800 |
| reopen | 7 | 44.16 → 44.02 | 129.23 → 117.48 | 3976 → 3976 |

Treat these as measurements of the item loop. The [four-arm comparison](combined/README.md) measures whole ticks, including other active arms, the server and the workload mix. No rate or price follows from these timings alone.

## Recorded trace identities

Replays on another host will have different wall times. The recorded raw files have these SHA-256 digests.

```text
8959db34ae723d4299a3942fb9b6e679499c669e4ee6e8a4edf1c8780890b738  capacity-raw.csv
c7a725d897f2c0bc75b88b40238ad903c3107e0f69132237a25f373324a6c2fc  refusal-raw.csv
2276e3420004919d68ec156f77ee76913ec3af916bb9a0f114bad8fc6258f622  fair-raw.csv
53413f1d0f536c887c68466c43bcf5a1300acfccc3dd2f3cc91a6f9fb26ce994  native-raw.csv
```
