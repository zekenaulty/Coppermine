# Storage Matrix pilot for chests and barrels

[Zeke approved the native slots and existing matrix costs](https://github.com/zekenaulty/Coppermine/issues/480#issuecomment-8140198567).
See [fitting, using and removing matrices](tiered-storage.md#more-stacks-per-slot) for the controls.
The first fitting converts a closed Copper or better chest or barrel in place. Each grade must
fill before the next one opens. Grades one through four each accept four matrices, the others
accept two. The same grade items, recipes and bonuses apply as at the Project Table. The first
four basic matrices bring a slot to 17 stacks. One Andesite matrix then takes it to 41.

## A delivery of two

A Copper container has 45 slots. A single first-grade fitting adds four stacks to each slot.
One slot can then hold 320 cobblestone, 80 eggs or five identical unstackable tools. A renamed tool
has its own place. The same material can fill every slot.

Suppose a slot holds 319 cobblestone and the player sends two more.

| Other slots | Request | Original slot | New slot | Still at sender |
|---|---|---:|---:|---:|
| One empty | Exactly two | 320 | 1 | 0 |
| All occupied by other items | Exactly two | 319 | — | 2 |
| All occupied by other items | Up to two | 320 | — | 1 |

A whole-inventory offer checks every matching slot before using an empty one, even when the
empty slot comes first. Nothing moves during the preview. A different input, another write,
a change of fittings or a replacement inventory invalidates the offer. The sender keeps the
actual remainder. A second attempt with the same offer moves nothing.

An explicitly addressed insert can fill only its chosen slot. An empty address declines while
another slot has matching room. Two independent simulations cannot see each other's hypothetical
writes. For the [exact Create case](https://github.com/zekenaulty/Coppermine/issues/480#issuecomment-8138223114),
the funnel previews the whole offer and decides whether to proceed. The actual insertion plans
again against current stock and returns any remainder. A simulation never reserves space.

## What must survive a save

- Keep existing physical addresses, including duplicates. Store one component-bearing item as the
  exemplar and a separate quantity at each occupied address. Show or withdraw at most one ordinary
  stack at a time. Use a wide sum across slots. At full depth a Netherite barrel can contain
  130,043,168,640 cobblestone.
- Record the nine paid counts. Recompute depth from the existing bonuses and sockets. Return the
  highest grade first, one fitting at a time. Refuse removal if even one address would overflow.
  An empty neighbour cannot silently take the excess.
- Treat an unreadable record as a failed conversion. Keep the original data for recovery.
  Never load a partial inventory or replace a failed read with an empty container. Only an
  in-place upgrade can carry the counted cells and paid fittings into the next tier.

The server saves either the old ordinary inventory or one versioned `TieredMatrix` record.
An unreadable record or conflicting inventory locks the block and retains the input for recovery.
Leave it in place and preserve the save for an operator. Do not remove tags or replace the block.
The break and movement checks cover normal play. Administrative replacement and third-party
tools that bypass block callbacks can still destroy data. Loaded portability and extra pages remain
outside this pilot.

## What automation sees

Each side exposes the same physical slots through NeoForge. A reader gets at most one normal
stack per occupied slot. Coppermine's stock counters use the matched cell's full quantity.
The vanilla `Container` exposes no slots while fitted, so fallback code cannot count a change
to a display copy as a delivery. Reacquire the capability after installing the first matrix,
removing the last one, reloading the block or using an upgrade kit.

The `tiered_matrix` GameTests cover the detached model. `tiered_matrix_use` checks loaded
blocks, upgrades, menu actions, refunds, failed reads and movement. `tiered_matrix_io` exercises
the real item handlers, hoppers, Create inventories, filters and precision limits.
The [dedicated server trials](evidence/tiered-matrix-480/README.md) include the player controls,
both screen scales, stopped inventory counts and a second withdrawal after a cold restart.
