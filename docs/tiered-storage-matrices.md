# Storage Matrix pilot for chests and barrels

[Zeke approved the native slots and existing matrix costs](https://github.com/zekenaulty/Coppermine/issues/480#issuecomment-8140198567).
The first part of the pilot is the inventory model and its tests. [Placed storage](tiered-storage.md)
still uses ordinary stacks. It has no fitting interaction yet.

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
writes. The [exact Create case](https://github.com/zekenaulty/Coppermine/issues/480#issuecomment-8138223114)
therefore needs a whole-inventory transfer and a live check before enabling fittings.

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

Before connecting the model, verify player menus, automation, filters, the ordinary inventory
path and save recovery on both families. Ordinary movement of fitted storage requires emptying
the container and removing its matrices. Loaded portability and extra pages remain outside this pilot.
