# Measuring shared extraction on a physical conduit arm

[Player guide](../../conduits.md#sharing-an-extraction-arm) · [Owner decision](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8100218573) · [Earlier real inventory control](../conduit-observation-638/README.md) · [Required regressions](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitScheduleGameTests.java)

## What gets a turn

One physical arm carries independent item, fluid and FE allowances. Multiple addresses on the attached block still share that arm. The individual rule's redstone, rate, reserve, target, channel and filter apply. All grants expire at the end of the scheduled pull. The maximum base is 64 items, 20,000 mB and 327,680 FE per five game ticks. Colors 0–15 apply to items and fluids. FE has one uncolored allowance. The user settings, capabilities, generator pushes and priority tiers stay in place.

Within a color, try distinct due extraction rules in order until one delivers. Equivalent copies keep their settings, identity and observation endpoints. They get no additional vote. For example, rearranging an iron filter's samples or changing an unused insert priority cannot win more turns. The receiver order is fixed for the whole pull. Resume after the first successful receiver within its priority tier. A nearest-first delivery leaves the rotating position alone.

Between colors, only accepted amounts count against the base. Other colors can spend the remainder. Prefer lower recent service and rotate ties. The difference kept for ordering is bounded to one base batch. This history never increases a grant. If the rules inside a color use different intervals, keep the order for coincident checks separately. A five-tick fallback can otherwise win every opportunity on which its ten-tick sibling was absent. Preserve turn data on the destination across edits and in the save. Copies carry only settings.

In a [Supply observation](../conduit-observation-638/README.md), scheduled `pulses()` include disjoint counts of `signalBlocked()` and `deferred()`. A deferred check saw no stock, route or receiver evidence. Its contribution to `limit()` is zero. A partial grant contributes its actual allowance. Full use of an allowance by itself does not establish unmet demand.

## Why the tests combine conditions

The [first implementation](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8110645073) passed the separate color and rule controls. Combining them revealed starvation. Rotating only the first winner gave two large colors 30 and 2 turns after fourteen small ones. The next design gave both colors a turn but could leave two equal 32-item rules splitting each 33-item refill 32 to 1 indefinitely. The paired test now expects 198 each after twelve refills and includes an odd-turn save/reload.

The tests also check a channel competing with a second channel that has its own mixed intervals, a nearest-first rule alternating with a rotating rule, an iron-only receiver that refuses coal, local paste and recolor, two actual physical arms and two machine addresses. The scheduler tests use deliberately injected inventories. The multi-domain and 16-color cases exercise scheduled server ticks. Small counterexamples invoke the same scheduler directly at chosen due times. A block-entity serialization check does not cover an operating-system restart.

## Reproduce the real inventory comparison

Use the authorized disposable [server procedure](../conduit-observation-638/README.md#replay-the-server-measurement). The following checkout replaces the previous overlay setup. Keep the measured revision and its overlay together. `root` must be a checkout containing this evidence. Use Java 21 with the verified mod cache, an operator-accepted EULA and unused loopback ports.

```bash
set -eu
root=$PWD
e="$root/docs/evidence/conduit-schedule-638"
trial=$(mktemp -d)
rev=0795ac3c33c2dad7413eee79b6a815799cc76a51
git cat-file -e "$rev^{commit}" 2>/dev/null || git fetch origin "$rev"
git archive "$rev" | tar xf - -C "$trial"
cd "$trial"
mkdir .local
cp -R "$root/.local/mod-cache" .local/
git apply "$e/harness.diff"
harness=docs/evidence/conduit-observation-638
cp "$harness/ContactProfile.java" coppermine/src/testmod/java/dev/zythis/coppermine/
python3 tools/mcbotty/coppermine_client.py prepare-server schedule-qa --eula-file "$EULA" \
    --port 25638 --rcon-port 25639 --level-type minecraft:flat --seed 637639
mv runs/qa-server-schedule-qa runs/coppermine-qa-server
touch runs/coppermine-qa-server/contact-disposable-ok
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
COPPERMINE_OFFLINE=1 sh gradlew --offline --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain -q runServer
```

On the isolated server, confirm no players. Run the peaceful, gamerule and forceload commands from the earlier procedure. Wait for all four chunks. Run `contacts` and confirm `CONTACTS started 34560`. Run `tick sprint 34560`, wait for `CONTACTS finished` and issue `stop`. Use the patched verifier from inside the trial.

```bash
python3 -B "$harness/summarize.py" runs/coppermine-qa-server/contacts.csv > replay.csv
diff <(cut -d, -f1-12,19 "$e/summary.csv") <(cut -d, -f1-12,19 replay.csv)
```

Compare physical delivery, receiver credits, per-rule totals, successful writes, source probes, receiver walks and dequeues. The verifier checks 64 active pulls per 320 measured ticks after 40 warm-up ticks per case. Every warm-up and measured tick compares source debit with sink credits, per-rule delivery and the conserved quantities of water and lava. The 14-block case forks the short line. The 184 and 256 cases use 16-wide meshes. Both receivers are inside the visited prefix. The 256-position discovery limit is unchanged.

Timing spans server work between injected setup and the post-tick assertions. Report nearest-rank p95 across active pulls for wall time and thread-allocated bytes, and across all measured ticks for server time. JVM compilation, collection and shared host contention can affect short samples. Do not treat the measurements as end-to-end client latency. No connected player, paid capacity, standing route index or supply observation runs in this comparison.

## Measured on the disposable server

On [0795ac3c](https://github.com/zekenaulty/Coppermine/commit/0795ac3c33c2dad7413eee79b6a815799cc76a51), all 96 cases passed. The 30,720 measured ticks gave the same delivery, receiver credits, per-rule totals, probes, writes, walks and visits as the earlier [08f1e0e1](https://github.com/zekenaulty/Coppermine/commit/08f1e0e1) candidate. Those saturated cases cannot expose uneven refills, so keep the small GameTests alongside them. Changing one source delta in the CSV made the verifier reject the trace.

Here are the 184-conduit, 16-rule results. Counts are per 20 game ticks. The last two columns describe the 95th percentile of the 64 active pulls. See [all 96 rows](summary.csv) for the other shapes, amounts and per-rule totals.

| Source and receivers | Delivered | Receiver A / B | Walks | Nodes visited | Pull ms | Allocated bytes |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Whole item stacks | 256 | 128 / 128 | 4 | 736 | 1.255 | 91,184 |
| Split item stacks | 256 | 128 / 128 | 4 | 736 | 1.324 | 93,256 |
| Empty item source | 0 | 0 / 0 | 0 | 0 | 0.085 | 2,984 |
| Both chests full | 0 | 0 / 0 | 64 | 11,776 | 9.776 | 1,463,944 |
| Water | 80,000 mB | 40,000 / 40,000 | 4 | 736 | 1.377 | 99,816 |
| Water and lava | 80,000 mB | 40,000 / 40,000 | 4 | 736 | 1.790 | 99,832 |
| Empty fluid source | 0 | 0 / 0 | 0 | 0 | 0.030 | 4,776 |
| Both pools full | 0 | 0 / 0 | 64 | 11,776 | 7.099 | 1,563,016 |

At saturation every one of the sixteen distinct channels delivered 16 items or 5,000 mB per 20 ticks on average. With sixteen equivalent copies the first rule delivered everything and the other fifteen delivered zero. One whole-stack item channel and one water channel reached the same arm totals as sixteen. On the 256-position mesh a walk processed 254 nodes before discovery stopped. With both receivers full, one color made four walks per 20 ticks on all shapes. Sixteen made 64. This is a separate [routing investigation](https://github.com/zekenaulty/Coppermine/issues/639). No conclusion about factory size or paid tiers follows from these timings.

The measured `contacts.csv` SHA-256 was `e5d0ced1d8c49c649ede79041cf1731ed3cdcca148b871c56e2b51635ee48b97`. Ticks, timing and therefore this digest vary on replay. The archive used for the run omitted evidence and artwork directories and copied the patched contact probe into the testmod separately. The replay above includes those directories for convenience. The server stopped cleanly and both loopback listeners closed.
