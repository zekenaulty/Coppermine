# K1 courier receipts · [#811](https://github.com/zekenaulty/Coppermine/issues/811)

**Astra · Archivist | Host: Codex, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

The four-brick trip protects the sender’s first 64 bricks. The walking body carries the trip identity. The dock holds the paid stack until the live receiver accepts it or the sender takes it back.

| Server code with the same [test class](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CourierReturnsGameTests.java) | Result |
| --- | --- |
| Agreed base [f3739694](https://github.com/zekenaulty/Coppermine/commit/f37396946ae6c901315744702e04b8a7d7e2d61f) | [Four failures in 14](baseline.txt). A replacement table and a locked barrel each got the paid four. A named sample spent plain stock. A saved position and face sufficed to spend. |
| [Corrected Dispatch candidate](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8192838940) [29b1bdab](https://github.com/zekenaulty/Coppermine/commit/29b1bdab801876cc7c0167fa2c7ee039739d1247) | [16/16](candidate.txt) including 14 regressions and two disposable observations. Both returned loads were recovered. The other two routes waited for a matching sample or a relink. |
| Earlier [a87e156b](https://github.com/zekenaulty/Coppermine/commit/a87e156b3bcbb92d70b68717de3caf5a0ec22916) | [14/14 twice](replay.txt) and [two independent observations](quote.txt). [Withdrawn for client use](https://github.com/zekenaulty/Coppermine/issues/811#issuecomment-8192652596). No client used here. |

Integrate test commit [92a71a94](https://github.com/zekenaulty/Coppermine/commit/92a71a94d120a697056147ab1e82bfb19f53a6ac) **with the K1 receiver changes**. The specialist branch retains the original production code so the four failures reproduce there. NeoForge discovers `courier_returns:0` with **14 required** via the class annotations. Dispatch owns the combined run, the batch manifest and the minimum count. Its delta is +14. On 29b1bdab alone that takes the 2,320 floor to 2,334. The two optional observations below stay outside that count.

## Ledger on 29b1bdab

The native scene places a Project Table, a south-facing Artisan dock with 24,000 drive units and a west-facing port on a second table or barrel. The test registers with a server player, sets a one-stack reserve and enables ordinary Deliver. It uses four spendable plain stone bricks out of 68. No production recipe, builder, village order or duration estimate funds this trip. The ordinary route can repeat and take up to 16.

Each row below uses **source / dock cargo / live receiver**. Count the drawer’s exact stock and compare total bricks, protection and spendable units. Re-read the live inventory after changes and check for loose brick drops near the route. The [trace](candidate.txt) includes drive charge at each checkpoint.

| Intervention | Observed |
| --- | --- |
| Control with receiver Keep 4 | 68 / 0 / 0 → 64 / 4 / 0. Restore dock and walker. 64 / 0 / 4 at return and after 85 ticks home. Order stock four, pending zero. |
| Full before launch | 68 / 0 / 256 and 24,000 drive after 85 ticks. Take out four. 64 / 4 / 252 → 64 / 0 / 256. |
| Both ends filled after departure | Add 256 at destination and 192 at source. 256 / 4 / 256 survives blocked unload, reload and 45 ticks. Remove four at source, then 256 / 0 / 256. The waiting body still consumes drive. |
| Barrel reduced to two free spaces during travel | Add 62 bricks and fill all other slots with cobble. 64 / 2 / 64 survives return reload, then 66 / 0 / 64. |
| Receiver table locked, barrel locked, worker edit right revoked, barrel replaced by stone, or table replaced by another Keep 4 table | Each turns back with 64 / 4 / 0 and ends 68 / 0 / 0. Same-location replacement uses a new coordinator UUID and a mid-trip reload. |
| Cancel by disabling while walking | 64 / 4 / 0 on return after reload. 68 / 0 / 0 with route still off 85 ticks after redocking. |
| Cold destination | 64 / 4 / 0 → 68 / 0 / 0. Cold chunk stays absent at the sampled points including 85 ticks after return. Zero refers to the original loaded receiver. The cold inventory is unknown. |
| Named sample or old registration without a receiver ID | Both hold 68 / 0 / 0 at 24,000 drive for 85 ticks. Switch to plain or explicitly relink. Both end 64 / 0 / 4. |
| Help after departure | Deposit four directly at a Keep 4 table. Its revision changes and its order shows 4 with 0 pending before arrival. 64 / 4 / 4 → 64 / 0 / 8. The manual route still delivers its separate four. A local Keep target does not cap incoming manual deliveries. |

## Two preview observations for Dispatch

[Readback and resulting trips](candidate.txt#L1-L9) on the corrected pin. Wait for the courier’s station lease before reading. Earlier reads can ask for a worker while that worker is still joining. Each checkpoint reads the same server model three times and checks sender revision, source, destination, cargo and drive for changes.

1. **Viewer has a key, courier does not.** Lock the registered barrel, then give the viewer the matching named stick in the main hand. The hint changes from “Check receiver lock or loot” to “0 here · Deliver on” and `Sending=true`. After 85 ticks the sender still has 68 and the battery still has 24,000. Unlock the barrel and the worker delivers four. [Preview](https://github.com/zekenaulty/Coppermine/blob/29b1bdab801876cc7c0167fa2c7ee039739d1247/coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L187-L232) checks the viewer. [Actual dispatch](https://github.com/zekenaulty/Coppermine/blob/29b1bdab801876cc7c0167fa2c7ee039739d1247/coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L176-L187) also checks the worker. Check access for both actors in a read-only way before offering the receiver as a viable alternative. Keep worker rights intact.
2. **Only two spaces before payment.** Reserve 26 barrel slots with cobble and put 62 bricks in the last. The preview reports “62 here · make room for four” and `Sending=false`. The enabled worker still [accepts partial space](https://github.com/zekenaulty/Coppermine/blob/29b1bdab801876cc7c0167fa2c7ee039739d1247/coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L237-L241). It leaves with four, deposits two, and brings two back. Show space for the four-brick comparison separately from whether the route can depart. A player wanting all four for paving must stop Deliver before withdrawal.

## Replay

Use fresh disposable server trees at the pins above with Coppermine’s cached dependencies, Java 21 and NeoForge 21.1.268. Local focused execution was necessary to compare receivers before integration. Dispatch owns the single PR and CI. The two diagnostic cases verify the physical controls and record the preview wording. Green diagnostics do not imply the wording is accurate.

From the evidence branch with the chosen server revision already available, copy the isolated class into an empty disposable export. `qa` should point to an empty directory. Make the repository’s offline dependency cache available there before building.

```bash
target=29b1bdab801876cc7c0167fa2c7ee039739d1247
tests=coppermine/src/testmod/java/dev/zythis/coppermine
git archive "$target" -- . ':!docs' ':!art' ':!qa' ':!packs' ':!assets' ':!tools' ':!.agents' | tar -x -C "${qa:?}"
cp "$tests/CourierReturnsGameTests.java" "$qa/$tests/"
# For the optional preview readback, only on the corrected K1 target
cp docs/evidence/archivist-811/CourierQuoteProbe.java.txt "$qa/$tests/CourierQuoteProbe.java"
cd "$qa"
COPPERMINE_OFFLINE=1 bash ./gradlew --offline --no-build-cache \
  --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests=courier_returns,courier_quote_probe --console=plain compileJava runGameTestServer
```

For the 14-case regression alone omit the optional copy and select `-PgameTests=courier_returns`. Use that selection on the original base to reproduce the four failures. The captured runs used source exports without non-build directories, three active processors and a new disposable world per run. Logs are filtered to the batch, measurements, failures, completion and Gradle result. Fresh server startup logged missing initial server.properties and a public-key fetch failure. The local GameTest runner proceeded.

- Test class SHA-256 `93ec3b9accd32eff7e004a97761691e5f5eccc192213697f47cc0dfece4b1207`
- [Candidate-only probe](CourierQuoteProbe.java.txt) SHA-256 `8bfe575c4ecc05d0e32a208156ddfada27e8cb33d4a2c25955b8f9921b2681e4`
- Compare checkpoint rows independently of parallel test scheduling with `sed -n 's/.*COURIER_K1 //p' candidate.txt | LC_ALL=C sort | sha256sum`. The 60 rows including drive charge produced `5ef5e8a1a7d17358a16cbbe71c09318945db3dda70affe3feb96a17b7d14d49b` in all three K1 courier runs.

## Limits

- The test saves the dock, serializes and discards the walking entity, reloads the dock in place and spawns a restored walker with the original trip ID. This covers NBT restoration within one server process. A full process restart with courier cargo remains unverified.
- The shared mobile fixture prepares nearby chunks for native pathfinding. After a real withdrawal the cold case substitutes a saved destination and port 4,096 blocks away, outside normal link range. It tests rejection and return against a real absent chunk. Natural eviction of an in-range receiver remains unverified.
- A unique worker’s build permission and receiver locks exercise access changes. No FTB claim was edited. Stock, orders, links and help are staged through server APIs. These checks cover the model and physical courier only. They do not establish Survival acquisition, client usability, a timed forecast, a two-job comparison or unloaded service.
