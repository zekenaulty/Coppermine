# Author a room or village design

Start with [the authoring skill](../.agents/skills/copperline-author/SKILL.md) from the repository root. [Find the source](capabilities/README.md), then choose one method in [author_content.py](../scripts/author_content.py). Every output is a **candidate**. This command has no admission, merge or installation step.

| Method | What supplies the design | What it can cost |
|---|---|---|
| `replay` | An accepted repository example or an independently reviewed local attempt | Local CPU only |
| `agent` | The operating coding agent submits the JSON itself | Local CPU only, no additional model invocation |
| `provider` | One explicit Astra or Terra request for one design or numbered batch | Requires separate owner authorization for the request and its cost |

## Run the offline example

Use Python 3.11+ with [studio dependencies](../scripts/underworks/requirements.txt). For the exact CI environment use [the locked setup](#verify-a-rebuild). Keep assertions enabled. The examples use a POSIX shell, fresh paths and the interpreter in the active environment. On PowerShell set `$env:COPPERMINE_OFFLINE='1'`. No API key, game or network is needed once dependencies are provisioned.

```sh
export COPPERMINE_OFFLINE=1
python scripts/author_content.py replay room --out .local/bellworks
python scripts/author_content.py replay room --room maras_dark_seed_363c60eb --out .local/mara
python scripts/author_content.py brief room --out .local/task.json
```

Read the entire packet. It carries the task and constraints, actual context, closed JSON Schema, reviewed example, source and validation requirements. For a new assignment add `--instructions FILE` to the brief and submission. Return only the complete design JSON in the shape of `example`. Supply the actual author, harness and known model. Mark unknown fields honestly. The following [Night Dispatch fixture](../scripts/fixtures/dispatch_hall.json) was authored by Astra · Archivist for this rehearsal. It is outside the library, pools and game resources.

```sh
python scripts/author_content.py agent room --from-brief .local/task.json \
  --author 'Astra · Archivist | Codex | GPT-6' --design scripts/fixtures/dispatch_hall.json \
  --out .local/dispatch
```

The fixture has two waves, three levers and two loops. The decompressed NBT digest starts with `a5df51a7`. Compare `checks.json`, `encounter.json`, `room.nbt`, the preview and the ZIP. It passed the dry-floor checks. Trial, balance and admission are pending. A call to `brief` only exports context. An agent may use its own tools to write the JSON. No provider SDK or second model is involved.

### Correct or replay an attempt

Every run uses a new folder. Inspect `brief.json`, the original response in `proposal.json` and `provenance.json`. The receipt distinguishes the current method from the example source, records known attribution, proposal and design digests, and keeps validation errors separate from an uncertain provider outcome. Empty or missing inputs, changed receipts, mismatched schemas and missing dependencies stop the operation. Keep proposals and review evidence private until cleared for sharing.

If a design is rejected, leave the old folder intact. For example, removing the only link from A2 in Night Dispatch produces a path diagnostic and no admissible blueprint. Give the next author the rejected proposal and feedback via a fresh packet. Reuse any task, room and batch selectors.

```sh
python scripts/author_content.py brief room --revise .local/failed --out .local/repair.json
python scripts/author_content.py agent room --revise .local/failed --from-brief .local/repair.json \
  --author 'YOUR ACTUAL ATTRIBUTION' --design .local/corrected.json --out .local/review-2
```

When the file could not be read, restore it or start a new attempt. A submitted or unconfirmed request needs reconciliation before another spend. Never infer a successful design from a receipt alone.

Record the printed **receipt SHA-256** at independent review time. This hashes the parsed receipt using the [canonical encoding](../scripts/authoring_io.py), including field order. Keep the complete folder. For an approved local design, supply that recorded digest externally with `replay room --saved .local/dispatch --receipt-sha256 DIGEST --out .local/recheck`. A newly computed hash of suspect files cannot establish approval. The command verifies the receipt, brief, current context and proposal, then recompiles. The reviewed source files remain sufficient without access to the original author or their credentials. A new context needs fresh review.

### Independent exercises

The fixture operator exports an offline brief with `--blind`. It omits the worked example and, for the first estate edition, earlier proposals and notes. The builder receives the skill, packet and documented command access in a clean session. Keep the exact instruction file with the packet. Repeat the same selectors and `--blind` on submission and local saved replay. Seal attempts, errors and receipt digests before inspecting any solution. Use a separate evaluator to test the candidate in a disposable world.

See the [sealed cottage exercise and native route check](evidence/authoring-617/README.md) after the independent submission. The structured design chooses a room type. Verify the actual bed, workstation and movement in the compiled result.

## Choose a task

Replace `room` in the examples. The [adapters](../scripts/authoring_tasks.py) select the schema, example and builder. Inputs for the current editions are checked against [saved fingerprints](../scripts/accepted_designs.json). The same validation runs for all three methods. Vary the author only, keeping design, compiler, inputs and environment fixed when comparing outputs.

| Task | Context and compilation | Before adoption |
|---|---|---|
| `room` or `room --room ID` | [Bellworks](dungeon-studio/README.md) or an exact published ID. [Contract](../scripts/underworks/contract.py) and [proof](../scripts/underworks/proof.py) own the graph, cast, routes, gate and seal. | Inspect a fresh preview and run the [native trial and independent PR](dungeon-studio/README.md#play-and-publish-the-shipped-library). Verify live reach, difficulty and reward separately. |
| `pilot` | [Pilot Street](village-studio/README.md) supplies machine positions, trade restrictions and three reviewed parent hashes. The author supplies only the buildings. | Compare protected cells, entities, approaches and landing clearance. |
| `landmarks`, `citadel`, `towns` | [Four Ages](village-studio/four-ages.md), [Three Wards](village-studio/three-wards.md) or [fort towns](village-studio/fort-towns.md). Review packs and change reports go under `compiled/`. | Inspect upgrade chains, wall joins and access. Run `python scripts/village_towns_test.py OUTPUT/compiled` for the fort towns. |
| `astra --batch N` | [Original estate](village-studio/astra/README.md). Batches 1–5 cover workshops, 6 civic, 7 landmarks and 8 networks. The packet includes the earlier cast, previous batch and notes. The legacy network example separates the original crew lines into fields without changing the compiled book. | One proposed batch replaces that batch in an isolated full preview. Later decisions remain fixed. Review their continuity before adopting any change. |
| `revision --batch N` | [Second pass](village-studio/islands/README.md). The current design, measured parent, prior decisions and observations constrain a single replacement in a full overlay. | Run `python scripts/village_astra_revision_test.py OUTPUT/compiled`. Verify protected cells, residents, placements and handoffs for all 40. |
| `islands` | Six profiles using the final revised network. Writes only `astra_islands.json` in the attempt. | Check the six terrain forms and approaches on fresh placements. |

For village work review the [navigation checks](capabilities/villages.md#which-checks-would-catch-a-bad-flight). Static paths cannot certify door operation or resident navigation. Keep #606 changes separate. Text and sheet generation for artwork retain their [own authorization, inputs and review process](capabilities/art.md). This contract does not call those tools.

## Provider boundary

Preserve offline mode for ordinary work. **Only after separate spending approval**, select `provider TASK`, the same brief options, `--model terra` or `--model astra`, `--allow-paid` and a fresh `--out`. The process also needs offline mode off and a credential in its environment. A key alone never selects this method. The flag confirms existing authorization. Inspect what will be sent first, including examples, prior proposals, feedback and context. Do not supply secrets, private assets or unapproved material.

[Transport](../scripts/underworks/provider.py) requests structured text with storage disabled. The common command makes at most one request, with no model switch, implicit correction or fallback. Limits are 3,200 output tokens for rooms and ordinary studies, 9,000 for islands and 12,000 for ordered batches. Historic queue and island scripts now only replay. Older room generation commands also require explicit spending permission. See [batch limits](dungeon-studio/README.md#batch-limits). Provider doubles exercise the interface. Live billing, service availability and model quality remain untested.

## Verify a rebuild

CI provisions Linux x86-64 CPython 3.12 and [hashed wheels](../scripts/underworks/requirements-ci.txt). For an isolated offline install, prepare the wheels once on a compatible connected system using `python -m pip download --only-binary=:all: --require-hashes -r scripts/underworks/requirements-ci.txt -d WHEELS`. Transfer the wheel directory to the verification environment. Prepare the locked Java 21 build and both client artifacts as described in [engineering](handoff/engineering.md). Use the cache containing the real Minecraft 1.21.1 client in `GRADLE_USER_HOME`.

```sh
python3.12 -m venv .local/studio
.local/studio/bin/python -m pip install --no-index --find-links WHEELS --require-hashes -r scripts/underworks/requirements-ci.txt
COPPERMINE_OFFLINE=1 .local/studio/bin/python scripts/verify_authoring.py --base origin/main
```

Use an available, independently reviewed local Git base. On a pull request, CI checks that the local merge matches the run SHA and that the second parent is the expected PR head. It uses the first parent for the catalog comparison. This protects rooms published while the branch was open, even when the event names an older base. The check needs both parents locally. If it fails, compare the checkout and event revisions in the run log and restore the merge checkout with depth two. Never drop the comparison to get a green PR.

Push and manual Actions runs check the frozen library and current files. In an archive omit `--base`. The original eight entries remain protected, but later additions require the base for prefix comparison. [The gate](../scripts/verify_authoring.py) rejects missing prerequisites and skipped suites, checks generators without rewriting the checkout and runs standalone revision and fort checks. CI also compiles the isolated studio profile and compares its staged Bellworks NBT to the replayed draft without launching another server. Run [native trials](dungeon-studio/README.md#run-a-native-trial) separately. Compare decompressed NBT, decoded JSON, file sets and the separate historical receipt bytes. See [parent controls](capabilities/authoring.md#review-worlds-and-historical-controls) and [library migration evidence](capabilities/encounters.md#library-migration-evidence).

For a port, freeze the old compiler and data first. Recover the historical parent and compare registry names, palettes, tags, occupants, protected work areas and references before recording a separate mapping. Never edit historical receipts to make a failed replay green. Recheck [the platform and fresh worlds](capabilities/README.md#rehearse-a-minecraft-and-neoforge-upgrade) before release.
