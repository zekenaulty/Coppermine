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

Use the repository's Java 21 Coppermine setup and Python with the dependencies in [requirements.txt](../../scripts/underworks/requirements.txt). Choose an unused output folder.

~~~powershell
python scripts/village_studio.py build docs/village-studio/pilot.json .local/street
python scripts/village_studio_test.py
$review = @('--offline','-Pcoppermine','-PcopperTests','-I','gradle/village-pilot.gradle','-PvillagePack=.local/street/village-pilot.zip')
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

One bounded gpt-6.1-terra request produced [the saved choices](pilot.json) from template sizes, entry points and machine coordinates. The script owns geometry, stair placement, material allowlists and preserved cells. Edit the saved choices to iterate offline. For a new paid proposal, run python scripts/village_studio.py generate .local/new-design with OPENAI_API_KEY set. Inspect the receipt, brief and plan before compiling. No retries or world edits occur during generation.

A renovation pins the original decompressed NBT digest. Changes to the original require another review. Each JSON beside the ZIP lists retained coordinates, removals from the top down, additions from the bottom up, old and new states, target digest and gross block counts. These are estimates for a future crew. They omit item conversion, salvage, temporary supports and scheduling. The source is the shipped template, never a snapshot of a player's world.

Before letting golems execute a commission, compare the live site with the source, protect inventories and player changes, reserve the extra ground and headroom, then verify each phase before releasing materials or recording progress. A fresh build needs a separate plan. No background workforce, quest changes or progression levels ship here.

## Native captures

The isolated profile passed nine required GameTests. The renovated mill collected two sand after 623 ticks. The washer produced two washed iron grains in 153 ticks. Dispatch accepted and returned eight paper at each barrel and retained the Project Table. This tests storage access, not golem delivery. The profile's village distribution test uses the shipping pools, so large-plot distribution is still untested.

### The Sand Crane
![Mill and sack hoist](sand_mill.png)

### The Blue Linen
![Washhouse with a striped valance](washhouse.png)

### The Green Compass
![Dispatch office with a copper cupola](dispatch_post.png)
