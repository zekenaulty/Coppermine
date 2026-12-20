# Opening pacing matrix (#281)

Pinned source: 96a310b54c8e28d4c41a69e35dc2dfada7a0b95b. Source-derived expectations, not measured playtest times.

| Start | Provisioned foundation | Distinct risk to test |
|---|---|---|
| Sky | Shared Cobbleforge, crops, water, workshop and supply barrel | Falling, limited initial land and renewable materials |
| Ocean | Same shared foundation | Water access, expansion and safe transport |
| Stone | Same shared foundation in carved hollow | Excavation and usable machine space |
| Wilds homestead | Shared foundation with enclosed workshop | Hostile nights; shelter and food |
| Ordinary non-flat Overworld | WorldStarts.kind returns null; do not assume shared provisioning | Conventional mining, wood, water and crafting acquisition |

## Milestone measurement protocol

Record active minutes and elapsed minutes separately, world seed/type, difficulty, deaths, shop purchases, reward claims and prior knowledge. Measure first mesh, first successful sift, first pinned table craft, first fitted drawer and collected block, first powered processing batch, first refinery output. Record materials consumed and waiting time at each milestone. Run fresh saves with and without optional rewards; do not force a sibling specialization.

## Candidate bottlenecks

- Mesh: four sticks plus four wheat or string; four cobble per rinse. Preserve seed stock and flowing water access. Two-second cooldown is a theoretical throughput ceiling, not a playtest measurement.
- Belt: two leather, three copper and string; plant leather avoids compulsory combat. Drawer: barrel, copper and two iron nuggets. Existing Project Table operation rewards supply the copper and nuggets; teach this as an alternative, not a dependency.
- First powered processing: distinguish hand-cranked proof from sustained rotation. Record actual output, not merely crafted machine possession.
- Refinery: distinguish physical components and operation receipts; avoid requiring redundant intermediate machines where integration accepts alternative components.

## Sources

- [StartBuilder](https://github.com/zekenaulty/Coppermine/blob/96a310b54c8e28d4c41a69e35dc2dfada7a0b95b/demo/src/main/java/dev/mycraft/copperline/StartBuilder.java)
- [WorldStarts](https://github.com/zekenaulty/Coppermine/blob/96a310b54c8e28d4c41a69e35dc2dfada7a0b95b/demo/src/main/java/dev/mycraft/copperline/WorldStarts.java)
- [Acquisition audit](quest-281-start-acquisition.md)
- [Reward inventory](quest-281-rewards.json)
- [Mechanical audit](quest-281-mechanical.md)

No recipe, reward or quest changes in this checkpoint. Actual timings, fresh-save tests and multiplayer behavior remain outstanding.
