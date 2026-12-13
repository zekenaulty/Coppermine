# Equipped-belt quest reward delivery

Quest item rewards use the equipped Work Belt's counted storage first, then
send the remainder through the originating reward's existing inventory
delivery. The belt's installed pages, stack depth, exact item components,
and nested-storage restrictions determine what fits. Gathering filters,
pickup settings, magnets, and Omni links are not prerequisites.

The implementation covers the authored FTB quest-book item rewards,
village construction commissions, industrial village work, and advancement
milestone item bonuses. XP and progression still belong to the player.

## Delivery and receipts

`QuestRewardBeltMixin` intercepts the actual player-delivery consumer in
the pinned FTB Quests 2101.1.39 `ItemReward.claim` implementation. The claim
and team receipt logic remain in FTB. Large grants still use FTB's legal
stack chunks; only the amount accepted by the belt is removed before
Architectury 13.0.12 handles the remainder. Nested item rewards in FTB's
table and choice rewards also delegate to `ItemReward`.

The hook uses exact descriptors and required injection matches so a future
dependency update cannot silently skip it. FTB's `only_one` check also sees
exact item/component matches in the equipped belt. The grant event is not
used as a replacement-delivery hook: it receives a copy and cannot replace
a successful grant without changing FTB's claim semantics.

Native village parcels retain their whole-parcel retry policy. Delivery
plans belt changes against a detached drawer, checks whether the rest fits
in the backpack, and only then saves the belt. If the parcel cannot fit,
neither destination receives a partial payment and the commission remains
claimable. FTB keeps its normal dropped-remainder behavior if both storage
destinations are full.

## Focused automated coverage

`QuestRewardGameTests` adds nine server GameTests:

1. A real Curios belt receives an earned FTB team reward once, even with
   gathering disabled, a rejecting filter, and no Omni link. An unearned
   claim fails, and the shared receipt survives team-data serialization.
2. No belt, a carried belt, a main-hand belt, and an equipped belt without
   storage all preserve normal inventory delivery.
3. A partly filled belt accepts its exact remaining capacity; the remainder
   reaches inventory once. A belt with all item groups occupied falls
   through to inventory.
4. A full belt plus a full backpack retains FTB's exact dropped remainder
   and one claim receipt.
5. A 130-item grant preserves names and custom components, remains distinct
   from plain items, survives belt serialization, and obeys `only_one` with
   exact component matching.
6. Container-bearing rewards, spare belts, and shulker boxes retain their
   complete contents/components in player inventory.
7. An already-open portable Project Table sees newly granted materials,
   consumes one recipe payment, and preserves the remainder on save/reopen.
8. A native parcel with insufficient combined room makes no partial belt
   payment, then succeeds exactly once after backpack space is freed.
9. A real village inspection defers a full-storage claim, then pays the
   belt, XP, marks, reputation, trust, and completion exactly once.

The tests use real FTB claim handlers and native server menus, with supplied
players, equipment, quest completion state, and commission structures.
They do not constitute live client mouse/keyboard testing or naturally
earned Survival progression. No UI or model files change in this task.

## Verification records

- [Validation](validation.txt) records the final server suite and release
  commands and results.
- [Release](release.json) records the archive digest, exclusion of test and
  review classes, and comparison with the tested production classes.
- [Source snapshot](source-snapshot.sha256) pins the changed implementation,
  test, configuration, and guide files. Evidence files are excluded.

This is repository implementation and local build verification. It does
not install the release into the owner's running Minecraft instance.
