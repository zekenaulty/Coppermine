# When the first write changes the next offer

[Conservation report](https://github.com/zekenaulty/Coppermine/issues/639#issuecomment-8116118663) · [Regression cases](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitDiscoveryGameTests.java) · [Discovery measurements](README.md)

A single color can draw from multiple slots or tanks. The first receiver can change the world before the second offer. On [the parent](https://github.com/zekenaulty/Coppermine/commit/e32f416b688aeaad479b5956254b0054a8e537ca) a scripted first insert replaced a vanilla barrel at the same address. All 16 gold went to the removed block entity. A separate control used only a barrel, music disc, jukebox and nearby Create portable storage interface. The signal rose to 15 and the interface handler changed synchronously. All 16 gold stayed in the barrel. That control demonstrates invalidation. The loss cases require an injected callback.

## Conservation ledger

Each trial starts with fresh injected inventory. A detached reference lets the test detect a debit or credit after replacement. Only live stock and loose items count as recoverable. The scripted source replacement copies the remaining stack, without copying the iron already extracted.

| During execution | Parent | Required result |
| --- | --- | --- |
| Replace the empty vanilla barrel after 16 iron | 0 gold at source, 16 detached, 0 live | 16 gold live by the retry, 0 detached |
| Replace source after iron, preserving its 16 gold | 16 gold still live and 16 delivered | 16 total live, retired stack untouched |
| Replace source, reject 16 iron and close the next path | 16 iron credited to retired source and 16 gold crossed a closed edge | 16 iron returned live, 16 gold retained, zero spend of the turn, retry on reopening |
| Same refusal with the empty slot now full of coal | 16 iron detached, zero drops | One loose stack of 16 iron, 64 coal and 16 gold intact |
| Replace receiver during the first 250 mB water fill | Second 250 mB lava offer credited to detached tank | Live lava total 250 mB, retired tank empty |
| Ordinary fill takes 100 of 250 mB, swaps source | 150 mB returned to detached tank | 100 mB delivered, 150 returned to the live source. With full refusal, 0 delivered and all 250 returned live |
| Close the source arm on a refusal | Next color sent 64 items | 64 retained until reopening |

The first fluid return control measured partial acceptance. The final regression case runs complete refusal before partial acceptance, each with a fresh 250 mB source. Both offers must pass simulation and reach execution. The detached tank must remain empty in each pass.

After a write attempt keep the initial turn order. Recheck loaded source, then resolve only the visited receivers in that order. Reuse that checked prefix through read-only refusals. A missing capability keeps its place until the next attempted write. Cap the loop at the original slot or tank count and shrink if a replacement is smaller. Pooled offers keep their original type list and use live reserves and typed drains. A synchronous invalidation of the existing conduit topology map ends the rule, even for an unrelated edit in the level. The next scheduled turn can rediscover. No graph walk is needed to compare map identities.

This protects **subsequent offers and returns**. It assumes honest simulations, matching execution receipts and a live ordinary fluid source able to take back a remainder. It cannot roll back a handler that destroys its own contents, replace a destination mid-extraction atomically, or recover fluid when the source disappears and there is nowhere to return it. The finite output-only settlement path is unchanged.

## Repeat the checks

Start at the repository root. Use an isolated checkout, Java 21 and the [verified build cache](../../../.agents/skills/copperline-verify/SKILL.md). The seven permanent cases run in CI. For the deliberately failing parent and the paired timing control use two empty scratch directories. The latter adds private probes to the testmod only. No played saves or client required.

```bash
set -euo pipefail
root=$PWD
e="$root/docs/evidence/conduit-discovery-639"
parent=e32f416b688aeaad479b5956254b0054a8e537ca
j=coppermine/src/main/java/dev/zythis/coppermine
t=coppermine/src/testmod/java/dev/zythis/coppermine
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
export COPPERMINE_OFFLINE=1
game() {
    sh gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
        --console=plain -q runGameTestServer "-PgameTests=$1"
}
git cat-file -e "$parent^{commit}" || git fetch origin "$parent"
for trial in parent candidate; do
    dir=$(mktemp -d)
    echo "$trial $dir"
    git archive HEAD | tar xf - -C "$dir"
    mkdir -p "$dir/.local"
    cp -R .local/mod-cache "$dir/.local/"
    if [ "$trial" = parent ]; then
        git archive "$parent" "$j/ConduitTransfer.java" "$j/ConduitRedstone.java" "$j/ConduitSchedule.java" | tar xf - -C "$dir"
        if (cd "$dir" && game conduit_discovery) >"$dir/control.log" 2>&1; then
            echo "Expected the seven failures on the parent" >&2
            exit 1
        fi
        grep 'LogTestReporter.*failed' "$dir/control.log"
        grep -F '7 required tests failed' "$dir/control.log"
    else
        git show "$parent:$j/ConduitTransfer.java" | sed 's/ConduitTransfer/ReferenceTransfer/g' > "$dir/$t/ReferenceTransfer.java"
        cp "$e/RebindCostGameTests.java" "$dir/$t/"
        (cd "$dir" && git apply "$e/extra-handlers.diff" && game conduit_discovery,rebind_cost) >"$dir/probes.log" 2>&1
        grep -E 'REBIND |JUKEBOX |PREFIX |required tests passed' "$dir/probes.log"
    fi
done
```

## Measured cost

Private NeoForge GameTests in a disposable archive at `cd9b36d8` with the parent transport files matched to `e32f416b`, then the proposed transport files. One conduit, a 27-slot test source and one sink slot. Run 160 warm-up pairs then 400 measured pairs per shape, alternating which implementation goes first. Only the synchronous item pull is timed. Check moved amount and remaining stock every trial. Time is noisy in a shared VM. Use the allocation and lookup counts to interpret it. These figures are per pull, separate from the whole-tick [discovery profile](README.md).

Parent → candidate. All trials matched delivered counts and remaining stock.

| Source | Moved | Time p50 µs | Time p95 µs | Allocated bytes p50 | Source and sink resolutions each |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 × 64 | 64 | 8.00 → 6.78 | 12.71 → 11.25 | 2072 → 2072 | 1 → 1 |
| 4 × 16 | 64 | 6.14 → 9.69 | 12.64 → 21.19 | 2672 → 3032 | 1 → 4 |
| 16 × 4 | 64 | 13.56 → 23.88 | 46.66 → 128.58 | 5072 → 6872 | 1 → 16 |
| 27 × 1 | 27 | 33.72 → 60.52 | 126.83 → 192.38 | 7272 → 10392 | 1 → 27 |
| 27 × 1, sink holds 63 | 1 | 12.15 → 12.66 | 35.64 → 40.45 | 5776 → 5088 | 1 → 2 |
| 27 × 1, sink holds 64 | 0 | 18.59 → 18.13 | 103.55 → 90.37 | 5336 → 4496 | 1 → 1 |

Fragmented success has a real cost. Each additional successful slot here cost 120 allocated bytes. A nearly full receiver required two resolutions, one before and one after filling its last space. With a missing first receiver and 63 subsequent refusals, the second receiver saw **two** calls from route resolution over 64 offers. Counting every request for the capability initially gave three. The private probe limits the count to calls from `ConduitItemRouting.resolve`. That stack inspection is disabled in the timing cases. No timing threshold runs in CI.

The private suite passed 82 checks including the seven cases, the two injected probes and the paired measurement. The command above selects only the discovery batch and measurement. The broader local filter also included scheduling, observation, world fittings, pool, outlet, traffic, Explorer edits and individual routing and remote controls.
