# When a stage leaves its host

[#638](https://github.com/zekenaulty/Coppermine/issues/638) · [#641](https://github.com/zekenaulty/Coppermine/issues/641) · [Transferability decision](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8136857848) · [Clean restart](../conduit-recovery-638/README.md)

A canceled item spawn can mean either an unaccounted pair or successful redirection. Keep purchases disabled. Neither retry nor confiscate on an uncertain outcome. A total alone cannot identify the recipient or distinguish generations.

## What happened in the game

[Test-only patch](probe.patch) · [Receipts](observed.txt) · [Verifier](verify.py). The isolated run used Java 21, Minecraft 1.21.1, NeoForge 21.1.268 and [a0191ba1](https://github.com/zekenaulty/Coppermine/commit/a0191ba12ec4419e7232e5850d8585dcb467da92) with its Normal recipe. The earlier standalone probe ran on the same game code at 93dbd3df. Synthetic Survival server actors on distinct personal teams crafted four plain stages from injected Normal ingredients. Pickups used repositioning and no delay. The recipient installed two. At each observation the fixture compressed and reread NBT for the two main inventories, the local hardware and nearby drops within the host AABB expanded by four blocks. Both cursors had to be empty. Only counts and host presence leave the test. No progression, client timing or global deletion claim.

| Case | What the fixture did | Measured disposition |
| --- | --- | --- |
| RECOVER | Return one at a time, give both back, reject replay | Four stacked with maker |
| ORDINARY | Mine with a return pending, pick up the pair | Two loose, then four with maker |
| BREAK_VETO | Cancel the break before removal | Two with maker and two still installed |
| SPAWN_VETO | Cancel the join after removal | Two with maker, two unaccounted for in scope |
| REDIRECT | Insert a copy in the maker's bag, then cancel that join | Four with maker |

The listeners are synthetic, scoped and removed in finally. In the four mining cases the probe counted stage join attempts only during the break. The recovery row uses zero as a non-mining placeholder. The last two cases both attempted one two-stage spawn. The removed host refused the pending return twice. The caller sees no distinction between veto and redirect. A blind retry would duplicate the redirected pair.

## Detached process exits

[Writer](cuts.py) · [Cold reader](reader.py). This is a proposed acceptance rule for a quiescent fixture, demonstrated on synthetic files derived from the observed records. No Minecraft save is opened or changed. The test does not simulate a power loss, approximate crash frequency or demonstrate a live recovery system.

For each outgoing and incoming gift, both installs and returns, mining and pickup, write the two affected domains in both orders. Each independent trial begins with four small prior records. A separate child writes an intent, the two changes and a completion marker in that order. Each write uses a temporary file, file sync, replacement and directory sync. Exit the child without unwinding after each file sync or directory sync. Also run through without interruption. The marker follows a successful reread. A receipt identifies the operation and expected domain generations. No player binding or component is added to a stack.

Two new interpreters inspect each result. Each receives only the operation ticket and an independent fingerprint of the intended transition. Both must find the exact intent, completed seal and four matching records with no leftover file. The parent checks that neither inspector changed a byte. HOLD is a refusal to infer delivery. SEALED recognizes a recorded result. Neither issues an item or authorizes another exchange.

| Measured units | HOLD | SEALED |
| ---: | ---: | ---: |
| 2 | 12 | 0 |
| 3 | 8 | 0 |
| 4 | 100 | 40 |
| 5 | 8 | 0 |
| 6 | 12 | 0 |

Of 160 exits, 20 followed a durable seal. The other 140 held, including 100 with balanced counts. All 20 uninterrupted controls sealed. The reader also held 120 individual file changes and six veto cases with or without a completion marker. A coordinated alternate intent for the same ticket and redirected stock held with the original fingerprint. **Replacing the independent reference too made it pass.** The parent provides that reference in this experiment. An actual system still needs a trusted reference outside the rollback set, exclusive access while reconciling, and evidence of who owns each pending transfer before ordinary play can resume.

## Reproduction

For the recorded events and all process exits on Linux with Python 3.11, from this directory run

```sh
python3 -B verify.py
python3 -B cuts.py
```

Expect five cases, 34 stock images and the counts above. The writer creates and removes private temporary directories. No server, game files or external services are required. The Linux run took about 20 seconds including inspector startup.

For the optional in-game control, use a new disposable export of the pinned tree with the [verification prerequisites](../../../.agents/skills/copperline-verify/SKILL.md). The probe deliberately cancels a spawn. Keep it isolated from any other run. Set `proof` to this evidence directory and `fixture` to a new empty directory outside the checkout. From a repository containing the pinned commit run

```sh
git archive a0191ba12ec4419e7232e5850d8585dcb467da92 | tar -x -C "$fixture"
cd "$fixture"
git apply --check "$proof/probe.patch"
git apply "$proof/probe.patch"
sh gradlew -Pcoppermine -PcopperTests --project-cache-dir .gradle/copper-tests compileJava
sh gradlew -Pcoppermine -PcopperTests --project-cache-dir .gradle/copper-tests \
  runGameTestServer -PgameTests=breakprobe638 > trial.log 2>&1
python3 -B "$proof/verify.py" trial.log
```

Compare the receipts before discarding that export. The cloud replay used a private copy of the locked mod cache, offline Gradle and four active processors. Batch order can vary. The verifier checks every event within each case. The test room supplies all relevant blocks and stock, independent of world seed.

## What would make activation safe

Treat split stacks as transferable. During an installation identify a new operation on the server. Bind it to the world and host generation, physical key, expected prior and resulting inventory and fitted counts. An unrelated menu nonce, actor identity alone or matching totals cannot establish that the effect succeeded. Record successive fitted units independently even when their item form stacks. For release, bind the actual destination and keep pending ownership unambiguous until a verified handoff. Do not equate a spawn attempt with delivery.

The current game still stores pooled hardware counts and has no independent intent or admission gate. Unrestricted inventory moves, chunk and player saves, other mods, contraption movement, simultaneous workers, hostile file changes and restoring every copy together remain outside this proof. Before activation, qualify a recoverable handoff without an ambiguous drop, or establish a verifiable hold before public stock can move. Recheck actual stopped files, restart, ordinary gifting and stale confirmations. Leave any ambiguous outcome for explicit review.
