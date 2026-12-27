# Four arms on the same server tick

[Why measure this](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8116666749) · [Seven conservation controls](../../conduit-discovery-639/handlers.md) · [Paired item-loop measurements](../README.md#measuring-the-combined-transfer-code)

These are headless GameTest server ticks on a shared cloud host. There are no players. The server runs accelerated game time. The measurement covers the server thread between early Pre and late Post callbacks. It excludes test stock setup, verification and reporting. It includes other activity on that thread, so report tail times as well as typical costs. Do not infer production TPS or a price from the samples.

Four independent extracting arms face placed 126-slot Netherite barrels. Choose the positions from their packed coordinates so every arm comes due on the **same** tick of each five-tick period. Leave the real block-entity tick, world capability lookup and scheduler in charge. Inject stock before a due tick. Check every slot including components, source debit, receiver credit, cursor and actual scheduler calls after **every** tick. Stop on drift or a skipped turn.

- Mixed load has one 64-item stack, one source with 64 separate items, a full destination facing 113 different offers, and a destination that has room for one item of only the final offered type. Expect 129 items each due tick.
- Fragmented load has four sources of 64 single items. Expect 256 items each due tick. This is deliberately hard on handler resolution.
- For each load, measure the same positions with three transfer loops. The [dispatch patch](dispatch.diff) selects one loop per five-tick period. Rotate all six orders. Use 12 warm-up and 50 measured periods per loop. No extra deliveries in the other four ticks.

The parent is the [shared discovery build](https://github.com/zekenaulty/Coppermine/commit/e32f416b688aeaad479b5956254b0054a8e537ca). Live adds [the handler repair](https://github.com/zekenaulty/Coppermine/commit/339b18991853d00d6ce898029e5f632291697b6a). Native adds the physical storage check. Only the item transfer loop changes within this comparison. All arms have their original free allowance. The hardware and station controls remain separate.

## Results

[First process](first.csv) and [repeat](repeat.csv). The table gives the two active-tick p95 values in milliseconds. Each variant delivered the listed totals in each process, with no extraction calls on the 200 idle ticks. Times are whole server ticks, including four coincident pulls.

| Load | Items in 50 turns | Parent | Live | Native |
| --- | ---: | ---: | ---: | ---: |
| Mixed | 6,450 | 9.36 / 32.47 | 8.67 / 23.14 | 5.30 / 12.70 |
| Fragmented | 12,800 | 3.46 / 3.60 | 6.48 / 5.43 | 6.03 / 4.62 |

**Fragmented success costs more after the safety repair.** On the four fragmented arms, active-tick p95 allocation grew from 490,160 to 528,464 bytes in the first process, and 490,496 to 528,888 in the second. Both runs preserve 256 items per active tick. The native storage check does little when every insert succeeds. Keep the [per-slot cost and seven conservation tests](../../conduit-discovery-639/handlers.md) beside this result.

On the mixed line the native change cut the time spent on full or narrowly constrained destinations in both processes. Comparing p95 across **all** mixed ticks, the values in milliseconds were 5.57 → 6.17 → 2.82, then 13.96 → 16.03 → 11.81. The higher handler cost matters even though the mixed active-tick p95 alone went down. These small samples do not support a guarantee on the longest tick.

Two ticks exceeded 50 ms among the 3,000 measured ticks. The parent had one 136.40 ms mixed active tick in the first run with 3.88 ms server-thread CPU. Live had one 305.21 ms mixed **idle** tick in the repeat with 2.42 ms server-thread CPU. Native reached 49.61 ms on a fragmented active tick in the first process. These timings do not isolate a cause for the outliers.

The hashes below cover the original sample lines, in order, with LF endings. The verifier emits the linked summaries.

| Run | SHA-256 |
| --- | --- |
| First | `4812d8b9a7664126b66d85283620288a5762a337ea0026ec6bbecaa83e8ba820` |
| Repeat | `d1e99246bac8e28a6b4d622db6aa7f34987fb0ae112ff11442a328db0acd8154` |

## Replay

Use Java 21, a verified build cache and a fresh extraction. Run this probe separately from other workloads. The recorded comparison used the same disposable testmod setup as the [conservation proof](../../conduit-discovery-639/handlers.md), with the combined transport sources. Each alternate loop is the original source with only its class name changed. Test helpers stay in the testmod. The changes to the scheduler stay in the temporary directory.

```bash
set -euo pipefail
root=$PWD
e="$root/docs/evidence/conduit-capacity-638/combined"
parent=e32f416b688aeaad479b5956254b0054a8e537ca
live=339b18991853d00d6ce898029e5f632291697b6a
j=coppermine/src/main/java/dev/zythis/coppermine
t=coppermine/src/testmod/java/dev/zythis/coppermine
trial=$(mktemp -d)
echo "$trial"
for rev in "$parent" "$live"; do
    git cat-file -e "$rev^{commit}" || git fetch origin "$rev"
done
git archive HEAD | tar xf - -C "$trial"
mkdir -p "$trial/.local"
cp -R .local/mod-cache "$trial/.local/"
git show "$parent:$j/ConduitTransfer.java" | sed 's/ConduitTransfer/LegacyTransfer/g' > "$trial/$t/LegacyTransfer.java"
git show "$live:$j/ConduitTransfer.java" | sed 's/ConduitTransfer/ReferenceTransfer/g' > "$trial/$t/ReferenceTransfer.java"
cp "$e/CombinedTickCosts.java" "$trial/$t/"
cd "$trial"
git apply "$e/dispatch.diff"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runGameTestServer -PgameTests=combined_cost > cost.log 2>&1
grep 'required tests passed' cost.log
grep '^COMBINED shape=' cost.log > combined.ticks
python3 -B "$e/verify_combined.py" combined.ticks > combined.csv
sha256sum combined.ticks
```

[Validator](verify_combined.py) checks the full 1,860 records before summarizing the 1,500 measured ticks. Compare quantities and work counts exactly. Timings, raw hashes, tick origins and allocation counts can vary. Each row for due ticks covers 50 samples. Each row for all ticks covers 250 and includes those same 50. Do not add the totals twice.
