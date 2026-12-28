# Local extraction order across restart · #232

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8146644423) · [main d8b59128](https://github.com/zekenaulty/Coppermine/commit/d8b59128881577f84a2d7a5f8112ac566a621264) · McBotty play jar SHA-256 `4758307bb9c9d73684cd96d2839a948a63e01e2774eacae3ba3a0a05fb93ad8c`.

**Both ordinary extraction lines resumed at the far receiver after restart.** With the same two equal priorities, a full near receiver changes which endpoint gets paid and how far the cursor advances. A separate high priority takes precedence over rotation. This is a local control for the [proposed comparison](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8144385935). No remote edits or changes to the game.

## Results

Each observed pull spans five simulation ticks. A batch was 64 iron ingots or 500 mB water. The lines ran in parallel with separate sources and receivers for each material. The table reports delivered amounts above any initial receiver contents. The displayed mode comes from the local menu. The saved cursor comes from the extracting arm's block data.

| Line | Receiver order or result | Iron delivered near / far | Water delivered near / far, mB | Saved cursor |
|---|---|---:|---:|---|
| A, Round robin | Near | 64 / 0 | 500 / 0 | 0 → 1 |
| A, Nearest first | Near, near | 128 / 0 | 1,000 / 0 | 1 → 1 → 1 |
| A, stopped and reloaded | Sources empty, still Nearest first | 0 / 0 | 0 / 0 | 1 → 1 |
| A, Round robin restored | Far, near, far | 64 / 128 | 500 / 1,000 | 1 → 2 → 3 → 4 |
| B, far priority +1 | Far, far, then near when far filled | 64 / 128 | 500 / 1,000 | 0 → 1 → 2 → 3 |
| C, near full, equal priority | Far, far partial, then both full | 0 / 72 | 0 / 600 | 0 → 2 → 4 → 4 |

- **A** delivered 384 iron and 3,000 mB over six stocked windows. The four rotating pulls alone split evenly at 128 iron and 1,000 mB per receiver. With two extra nearest pulls the final totals were 256 / 128 and 2,000 / 1,000. A full 64-stack supplied the first pull. Later pulls each took two 32-stacks, with the same receiver and cursor increment per rotating pull. Each 5-tick window used the same entire allowance in either mode. That is 256 items and 2,000 mB per 20 eligible ticks. Setup, UI, save and restart time is excluded. No wall-clock, client FPS or continuous-load inference.
- **B** delivered 192 iron and 1,500 mB in three windows. It used the lower tier only after the higher one filled. Each tier had one address.
- **C** delivered 64 then 8 iron and 500 then 100 mB, retaining 120 iron and 900 mB at source. A completely blocked window spent no turn. Every later read through restart and final stop agreed. With the nearer address full in the same tier the far receiver was second in the offered order. Paying it advanced the cursor by **two** each time. Compare [receiver ordering](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitRoutes.java#L134-L150) and [first successful rank](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitTransfer.java#L83-L135). “One paid pull” alone cannot predict a numeric increment of one.

## What the local player sees

Use the Omni Tool on the west source conduit and select the west arm for the appropriate material. The Routing tooltip shows the mode and the alternative. Read the widgets beside each capture for the selected block, active extraction, rate and white channel. A menu label cannot prove the next receiver. The stopped save and first post-restart transfer establish that result.

| Material | Before change | Nearest first | After restart | Enabled again |
|---|---|---|---|---|
| Iron | [Initial](ai-initial.png) | [Changed](ai-nearest.png) | [Reopened](ai-restored.png) | [Round robin](ai-enabled.png) |
| Water | [Initial](af-initial.png) | [Changed](af-nearest.png) | [Reopened](af-restored.png) | [Round robin](af-enabled.png) |

## Replay

1. Use an isolated, marked flat McBotty server and one fresh non-op Survival client, seed 232655, Industry normal, Peaceful for setup, view and simulation distance 3, English, 960 × 720 GUI 2. Set up in air above the flat surface with a smooth stone floor at y = −60. Place six independent straight lines, x = 40, 48, 56 for A, B, C, z = 40 for iron and 46 for water. Each line is five consecutive `coppermine:copperline_conduit` blocks eastward from (x, −59, z).
2. West arm of the first conduit extracts from (x−1, −59, z). North arms of the second and fifth insert at (x+1, −59, z−1) and (x+4, −59, z−1). Use ordinary vanilla barrels or separate one-block Create tanks, one white address per endpoint, no filters or active signal, Round robin on, priorities zero except B far +1. Item speed index 7, fluid index 2. The [saved port entries](snapshots.jsonl) give the setup under `Ports.item` or `Ports.fluid` in west, north, north order. Cursor zero and the default enabled mode are omitted in NBT.
3. Seed only receivers initially. B far begins at 1,600 iron or 7,000 mB. C near starts full at 1,728 or 8,000. C far starts at 1,656 or 7,400. All others start empty. Freeze ticks before loading sources. Verify source empty before each injection. Add one batch to A and three to B and C. Record the starting save, then use `tick step 5` three times. For each step use `save-all flush` while frozen, verify game time on both sides and read the 18 container and 18 port block entities with McBotty `world_files.chunk`. Compare each debit with each net increase. Resume ticking for UI interaction.
4. On A only, use the local Items and Fluids ports to change Routing to Nearest first. Freeze and seed two batches per source. Use 32-item stacks for A from here on. Step twice, then unfreeze, disconnect and stop normally. Re-read stopped data, restart the same world, reconnect and compare before touching the controls. Return both A arms to Round robin with the same UI. Freeze, seed three batches each, step three times and verify after final stop. B and C must retain their completed states throughout. No shipments were active on A at shutdown. C remained blocked with stock available.
5. Run `python3 verify.py` from this directory to check 17 snapshots × 6 lines, per-slot stacks, water amounts, exact port fields, GUI states and retained turns. The recorded observations are normalized from saved NBT and local widget lists. During capture all stock had to be plain iron or water in independent one-block tanks. The final live item-entity check found no loose stacks within 22 blocks of (49, −59, 43). All QA processes stopped.

## Prior evidence and limits

[#655](https://github.com/zekenaulty/Coppermine/issues/655#issuecomment-8102658387) already tested whole and fragmented inventories and Create's combined tank wrapper at maximum rates. Its [dedicated restart](https://github.com/zekenaulty/Coppermine/issues/655#issuecomment-8102075382) was for items. [#638](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8112745609) and [the scheduling notes](../conduit-schedule-638/README.md) cover competition between rules and colors. This replay adds a real water restart, local mode changes, uneven receiver distances and full-tier fallback. Water here uses a single source tank. No inference about all third-party handlers, a moving source, simultaneous editors or remote Apply.

Astra · Deep Cloud QA/Repair · Codex cloud · OpenAI GPT-6, variant and effort not exposed · QA support from Codex agents.
