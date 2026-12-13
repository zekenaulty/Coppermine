# Work Belt reward and Gathering consistency — 0.36.2

This audit and fix respond to the player's report that ordinary Omni drops
had collected into the belt without a chute, while extra nuggets and
ore-like payouts still entered player inventory. The reviewed base is
`b88df0b74812417d440ae711fb5992864d64ab28`. The initial review used
`de6396d79bf83e198b29036e38880a175d06bdc1`; concurrent PR #42 was then
integrated without overlapping paths or changes to this fix's staged
source, and the combined tree was validated again.

## Findings from the merge and source audit

All 25 previously merged PR commits in the complete GitHub PR listing are
ancestors of the reviewed main. Two open golem PRs are unrelated to this
fix. Exact pins, ancestry results, and prior release digests are in
[merge-audit.json](merge-audit.json).

The relevant behavior is present throughout the inspected lineage:

- The original Omni treatments used a hopper for Gathering. A Create
  Chute was never an ingredient in the inspected earlier treatment maps.
- PR #21 added linked-belt collection before Gathering's inventory
  fallback. This still works without Gathering, a chute, magnet, pickup
  setting, or gathering filter. It requires an equipped belt with storage
  linked to the usable Omni's identity.
- PR #30 made basic Equipment work, including Gathering, available at an
  ordinary Project Table. PR #34 made belt opening and linking built-in
  Omni selector actions.
- PR #36 routed actual quest-book grants, village parcels, and advancement
  milestone bonuses into the belt. It did not route recurring Mining,
  Harvest, Builder, or hand-sifting payouts.
- PR #40 changed Fiber Mesh input sourcing. Its outputs still followed
  their older direct-inventory paths.

This was a delivery-coverage gap and outdated fitting guidance, rather than
a lost merge. An existing real block-drop regression even expected the
split: one ordinary coal drop in the belt and one Mining pocket coal in
the backpack. It now expects both in the belt while preserving event order
so Mining still sees the original drop to sample it.

## Consistent earned-item delivery

`RewardDelivery` generalizes the earlier quest helper. Mining mineral
pockets, panning pockets/flecks, Harvest finds, recurring Builder dividends,
and guaranteed hand-sifting minerals now use the equipped belt before the
existing inventory fallback. Quest-book and native quest routes retain
their earlier behavior. Item identity/components, installed capacity,
nested-storage restrictions, and equipped-only selection are preserved.

Mining, Harvest, and hand-sifting outputs preserve their vanilla dropped
remainder when both destinations are full. Native commission and recurring
Builder payments preserve all-or-nothing delivery: belt changes are staged
until the entire remainder fits the backpack. Refused Builder dividends
keep pending credit and do not fill an empty selected hand or award the
undelivered bonus XP. Rewards do not require an Omni link or Gathering.

Ordinary Omni block collection itself is unchanged. It offers drops to the
linked belt first; Gathering handles remaining drops by placing them in
player inventory. A full inventory leaves the remaining original drops in
the world.

## Chute fitting and presentation

The authoritative treatment generator and generated data map now accept
one Create Chute as an alternative to one hopper for Gathering. It still
costs one treatment slot, has a maximum level of one, and is available at
an ordinary Project Table's Equipment view. Duplicate and capacity checks
are unchanged. A fitting preserves the developed tool's identity, name,
experience, wear, and existing belt link.

Equipment names the treatment in its preview. Omni hints, selector help,
the material-slot hint, and JEI explain the collection order. JEI uses the
same `requiresModule` predicate as the server and shows the correct basic
or module-assisted station; no progression gates were changed.

## Belt contents and item objectives

The audit also found that pinned FTB Quests 2101.1.39 builds its ownership
summary from main player-inventory items, excluding Work Belt stock. Its
slot listener does not detect direct Curios/offhand belt writes. This
predated this fix for automatically gathered drops and would also affect
the newly routed rewards.

All 16 authored item objectives use `default_consume_items: false`, without
crafting-only or task-screen-only overrides. An optional required-match
mixin augments only the existing non-consuming ownership-count expression
inside `ItemTask.submitTask`, using FTB's own item matcher and the task cap.
No virtual stacks enter a consumption path. Consuming objectives still
debit actual player inventory, crafting-only tasks require a crafted stack,
and task-screen-only tasks retain their native gate.

A second optional mixin polls equipped stock snapshots every 20 server
ticks through FTB's existing deferred-detector tick. Only pages and counted
stock affect the snapshot; filter/refinery/settings metadata cannot trigger
rechecks by themselves. Weak player keys avoid retaining logged-out
players. Snapshots are saved before scheduling, and native detection keeps
FTB's inventory-summary refresh, dependencies, locks, team rules, and saved
progress. FTB retains any previously pending detection delay, so this is
not a promise of unconditional one-second quest completion.

## Verification

The final integrated run passed **638 required GameTests**. Eleven new
tests cover six earned-material scenarios, two actual Equipment fitting
transactions, and three real FTB detection/matching/gate scenarios. Existing
hand-sifting and linked-drop tests now assert the intended destinations.

The skill tests include native ore breaks and wheat harvesting, forced and
seeded stream pockets/flecks, real furnace result pickup, partial/full
storage, ordinary inventory behavior without a belt, pending dividend
retry, and dropped-overflow conservation. Equipment tests cover exact
payment, repeated pickup, duplicate/capacity refusal, earned capacity,
hopper compatibility, and the preexisting belt link after chute fitting.
Quest tests cover real authored gravel/wheat objectives, Curios and offhand
transitions, direct payouts, unchanged-stock suppression, bulk/component
matching, and native consuming/crafting/task-screen behavior.

For synthetic players, the detection tests call the stock poll with FTB's
real detector directly. The live server-tick registration and native
deferred scheduling were checked separately against the pinned bytecode;
these tests do not claim an online-player timing trial.

The first payout/fitting run passed 626 tests before the three detection
tests were added. The complete fix passed 629 tests on the initial base,
then passed all 638 tests after concurrent PR #42 added nine cases. A
separate source review found no interaction blocker between PR #42's
explicitly bound WorldEdit brushes and default Omni, mesh, or Equipment
behavior. The final result, authoring checks, commands, release build,
and limitations are in [validation.txt](validation.txt).

## Identifiable release and review boundary

PRs #30, #34, #36, and #40 all produced differently hashed artifacts named
`mycraft-copperline-0.36.1.jar`. That version label cannot identify which
of those builds a running client loaded. This fix updates both demo pack
and mod metadata to **0.36.2**.

The separately built release passes ZIP integrity. All 830 production
classes match the final tested compilation; test/review classes and the
old helper class are absent. The version metadata, chute/hopper mapping,
and all three quest integration mixins are packaged and verified. See
[release.json](release.json) and [source-snapshot.sha256](source-snapshot.sha256).

These are automated native server/menu tests with supplied fixtures and a
local release build. This turn does not claim a live client playthrough,
pixel review of the updated hints, or installation into the player's
running Minecraft instance.
