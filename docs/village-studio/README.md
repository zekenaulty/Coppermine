# Pilot Street

For the larger staged buildings, see [Four Ages](four-ages.md), [Three Wards](three-wards.md) and [Fort towns](fort-towns.md).

Three renovations for a disposable flat world. The existing workshops, village pools, contracts and quest progression stay in place. The originals line the second street, 32 blocks south.

| Plot | Existing → trial | New space | In-game check |
| --- | --- | --- | --- |
| 0 · The Sand Crane | 13 × 9 → 15 × 11 | Mill stores, a decorative sack hoist and a west jetty | Follow the original water race and drill. Look for sand in the collection barrel. |
| 1 · The Blue Linen | 8 × 10 → 10 × 12 | Drying loft, striped canopy and brick chimney | Place iron fines on the depot and watch the fan wash them. |
| 2 · The Green Compass | 9 × 9 → 11 × 13 | Map room with a wraparound upper floor and copper cupola | Walk in from the north. Check the Project Table, both barrels and the rear exit. |

Use the outside stairs to reach each loft. In spectator mode you can fly through the machines. Switch to creative to use them. This display rebuilds the six review plots and discards non-player entities there on each display command. Use only the isolated review save.

## Rebuild offline

From the repository root, use Python 3.11+ with [studio dependencies](../../scripts/underworks/requirements.txt) and assertions enabled. Choose a new output folder. The [authoring guide](../content-authoring.md) covers all four methods. Use `replay` for saved choices, `brief` to export a task and schema, or `agent` to submit a local JSON design with its author's identity. These three methods work offline. Only `provider` can send a paid request. It requires separate owner approval, an explicit model and `--allow-paid`. Missing inputs stop a replay.

~~~powershell
$env:COPPERMINE_OFFLINE = '1'
python scripts/author_content.py replay pilot --out .local/street
~~~

Inspect the three renovation plans and `village-pilot.zip` in `.local/street/compiled`. The candidate directory also records the brief, proposal and provenance. For [Four Ages](four-ages.md), [Three Wards](three-wards.md) and [Fort towns](fort-towns.md) use the same workflow with `landmarks`, `citadel` and `towns`.

### Native review

Use the Java 21 Coppermine setup with prepared caches and an isolated review save. These local profiles test a particular candidate. Record why you needed the profile and keep the [full PR checks](../../.agents/skills/copperline-verify/SKILL.md) separate.

~~~powershell
$review = @('--offline','-Pcoppermine','-PcopperTests','-I','gradle/village-pilot.gradle','-PvillagePack=.local/street/compiled/village-pilot.zip')
.\gradlew.bat @review runGameTestServer
.\gradlew.bat @review runClient
~~~

At the title screen, use the existing workshop review hook from a second PowerShell in the repository root. Each request needs a new first word. Wait until the world opens before sending the display request.

~~~powershell
$request = 'runs/village-pilot-client/village-workshop-review.request'
Set-Content $request 'first bootstrap' -Encoding ascii
# Once Copperline Pilot Street opens
Set-Content $request 'second display' -Encoding ascii
~~~

Use /village_workshop_review view 0 through 2 for renovations, 3 through 5 for the originals. Append back to the command for the rear view. The ZIP adds only coppermine:village_pilot templates. On a fresh empty plot use /place template coppermine:village_pilot/sand_mill with the origin one block below paving. The washhouse also has a buried trough. Dispatch starts at paving height. Placing a whole template over a working base can overwrite inventory and spawn an extra resident.

## Authorship and construction

One bounded `gpt-6.1-terra` request produced [the saved choices](pilot.json) from template sizes, entry points and machine coordinates. The script owns geometry, stair placement, material allowlists and preserved cells. For a new design, copy the brief's `example` object, which contains just the original plan's `buildings` value. The compiler supplies the source hashes. Preserve the original proposal and attribute the revision separately.

The original proposal records decompressed NBT digests from before the namespace change in #383. The [parent inventory](../../scripts/village_parents.json) pins the original `mycraft` and current `coppermine` versions. The [compiler](../../scripts/village_studio.py) checks all three templates as one edition. A changed or mixed set needs investigation. To compare an extracted original archive with the checkout, follow the [historical replay instructions](astra/README.md#check-the-original-parents).

Each renovation report beside the ZIP records the actual source and target digests, retained coordinates, removals from the top down, additions from the bottom up, old and new states and gross block counts. These are estimates for a future crew. They omit item conversion, salvage, temporary supports and scheduling. The source is the shipped template, never a snapshot of a player's world.

Before letting golems execute a commission, compare the live site with the source, protect inventories and player changes, reserve the extra ground and headroom, then verify each phase before releasing materials or recording progress. A fresh build needs a separate plan. No background workforce, quest changes or progression levels ship here.

## Native captures

The original isolated profile passed nine required GameTests. The renovated mill collected two sand after 623 ticks. The washer produced two washed iron grains in 153 ticks. Dispatch accepted and returned eight paper at each barrel and retained the Project Table. This tests storage access. Golem delivery and large-plot distribution still need their own checks.

### The Sand Crane
![Mill and sack hoist](sand_mill.png)

### The Blue Linen
![Washhouse with a striped valance](washhouse.png)

### The Green Compass
![Dispatch office with a copper cupola](dispatch_post.png)
