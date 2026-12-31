**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

# #935 · Directed engineering, separate from independent play

[Claude’s change](https://github.com/zekenaulty/Coppermine/commit/9f971aac66ab518501b1dd2a6f160a38b7a6bcee) integrated at `caf64eb960ed8e08d3e9ed46a14f9681716cf4d4` on #943. Release jar SHA-256 `45bee8d8d03e58cf5ce5eef90d5cf6c9687231e0a9b9b7e3d69f4b58fa78cdef`. Disposable McBotty client in English, 1280 × 720, GUI scale 2. One fresh local Survival character. Staged a flat site, positions, motors, machines and stock as described below. No advancement grants, simulated credit, played save or live freight.

[Checks](checks.json) are selected samples in order from client inventory and server command responses. Sample numbers refer to the local sequence. Empty slots and placement diagnostics omitted. Actor and production stamp identifiers replaced consistently. For each named advancement the query was `execute if entity @s[advancements={coppermine:<name>=true}]`. “Test failed” means that record was absent. No timing guarantee is inferred from the sampling intervals.

## An order can teach pressing

1. Supplied one Copper Sheet and one paper sample. [Held but locked](sheet-locked.png) at zero completions. Staged a Press Golem beside a Project Table at 16 RPM. Selected paper with the real menu and returned the sample to inventory. [Waiting](order.png) with the player as issuer, recipe `create:pressing/sugar_cane`, zero batches and no pressing credit.
2. Staged one cane in workshop stock. The golem consumed it and [completed one order](complete.png). Samples 5–8 show “Pressing learned”, one batch, one paper in the table drawer and the original sample still in inventory. Only `works/pressing` became true. No signed press, kiln, survey, second age or tuned freight.
3. Added 16 XP for shop checks. [Shop](shop.png) refused the unheld Iron Sheet and sold a Copper Sheet, taking copper sheets from 1 to 2 and XP from 16 to 8. All purchase probes used the actual `coppermine shop buy` command.

## A working press signs independently

Placed a Mechanical Press in Survival at 16 RPM above a staged Depot. Attached a Precision Funnel filtered to Iron Sheet, feeding an empty barrel. A side click left the supplied iron ingot in hand. Top use loaded it. [Press result](press-output.png) and samples 24–28 show Bonk, a signed press before kiln or survey, the operator’s completed batch, empty Depot and buffer and one sheet in the [barrel](iron-barrel.png). No pause to collect from the press. The shop still refused iron. After the kiln and tool checks, moved that actual sheet from the barrel into inventory by hand. [Iron purchase](collected.png) then succeeded, iron sheets 1 to 2 and XP 32 to 22. Barrel empty. Samples 47–50.

## Automated extraction and tool controls

Placed a smoker in Survival. Staged one potato and fuel. Took the cooked potato by hand through the smoker screen. One in inventory, zero in the barrel and no kiln record. Replaced the support with a Create chute and supplied a second potato and charcoal. [Chute](chute.png) and samples 29–36 show an empty output and chute, one baked potato in the barrel, the first still in inventory, one charcoal left and the kiln signed. Survey, second age and tuned freight stayed absent.

With credit already earned, staged north-facing tool targets. Sneak-use with the Omni-Tool turned the standalone smoker and furnace south. The plain furnace over a hopper and chest stayed north and reported the existing record. Copper on the smoker also reported the record. These checks distinguish inspection from wrench handling. Ownership transfer, saved-state compatibility, packing, team knowledge and other extraction variants have focused server coverage. No live multiplayer, offline relog, real legacy world or companion job was exercised in this client.
