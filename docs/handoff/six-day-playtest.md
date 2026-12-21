# Six days with the Copperline

**Start with one question. After the first drill takes over, what does the player choose to do with their time?** The owner built a working quarry out of wheels, millstones, chutes, belts and barrels. They enjoyed designing it. They also had to ask how to get the first andesite and why two signed barrels mattered. The next six days can answer those questions inside the game and give the finished factory a customer.

## What to preserve

- Teach the process in a visible build. Let the player demonstrate it, make a compact version, retrofit it and use it somewhere else. The original installation should remain worth keeping.
- Give the player choices about where to build, which grade to run and how to spend the first useful output. A working route, a diagnostic tool or enough parts for the next install makes a good reward. The owner explicitly welcomed occasional useful mining finds and a shop using ordinary XP. That updates the older design notes about currencies. There is no request for a second token economy or random quest boxes.
- Give Ada a mystery the player can investigate in their own workshop or along a real route. An optional lead during smelting can fill a quiet minute. Lengthening the smelt to force the errand would spoil it. Keep a discoverable hint and leave the solution available to players who want it.
- The owner likes tech and magic, and likes seeing a real assembly work in Minecraft. A screenshot of the actual inlet, outlet or failed interaction is useful. For a throughput claim, count the physical outputs as well.

## Recommended order

Use a separate copy of **The Last Siding**. The rows are priorities for six days of support, not an assumption that the owner will play six sessions. An active save-loss or duplication report takes precedence. Keep the same playthrough across days when feasible. A supplied fixture answers a particular mechanical question and gets its own evidence entry.

| Day | Session | Decision at the end |
| --- | --- | --- |
| 1 · The first mill | Try the fresh-island opening in ordinary survival without the walkthrough open. Record time to food, cobble that renews, first pocket, first successful hand sift, and first sand from a cranked mill. Record the first place a hint was necessary. Can the player find the right hands and water without building a special target? | If the player knows what to build and is waiting, examine the cost or yield. If they have enough and cannot tell what to do, fix the quest hint or interaction first. The previous opening reached iron fines in a scripted client with accelerated ticks. It supplies no human timing baseline. |
| 2 · Buy time | Follow **The gravel measure** (`quarryworks.mill_trial`). Compare saving for the drill with buying a meal or andesite while working. Log cobble mined, XP earned and spent, when the drill becomes affordable, and when it actually collects its first regenerated cobble. Include a short natural-ore or Ultimine test in a terrain copy if desired. | Keep the 48-XP price provisional. The [balance model](../mining.md) puts the median at 36 mining XP from 36 single cobble breaks, plus 16 XP for the first sift and mill drawing. Note whether hunger, paper, shaft power, collection or XP was the real delay. A player who can afford a drill may still need a way to drive it. |
| 3 · Give the factory a customer | At the second siding, leave a small job chosen by the player, such as lighting the landing or replenishing food. Hand-carry the first supplies. Try the same job using freight. On the next trip observe whether the player chooses the line, walking or a passenger ticket. Check the recipient’s inventory. | Does the player voluntarily use either site or service again? If the receiver is confusing, compare guidance at registration, first dispatch and passenger travel. If the route has no ongoing use, try a real restocking need before adding another fare or quest gate. |
| 4 · Commission the plant | Use the open mill and rolls, then their compact equivalents. Select Gravel with a mesh installed and a fresh receiving barrel. Repeat across an order change with old goods present. Then run Full line, route fines to a washer and dry goods to storage, fill one output, and clear it. Capture settings, RPM, inputs, new output counts and where old goods remain. | Improve the junction only if a repeatable routing problem remains. Compare the [working quarry](../quarry-works-tour.md) and [mesh contracts](../refinery-meshes.md). A blocked lane should be visible and recoverable. Keep paid stock through reload. |
| 5 · Give Ada one optional case | Try **The Lost Postmark** in normal terrain. Check the island separately for both required specimens before promising that branch there. For a new case, draft one clue at a named worksite, one action the game can witness, one truthful callback and one practical benefit. Try ignoring the clue and arriving at the site before reading it. | Both players should remain free to progress. A team’s delivery should never become another player’s firsthand journal memory. If an ordinary freight repair or a bit of clue text solves the problem, ship that small improvement. |
| 6 · Test a late claim and leave a receipt | Choose the largest outstanding survival uncertainty from the week. Good candidates are the first brass batch from island materials, or a continuous route from the island through blaze and pearl acquisition to the End. Record exact missing ingredients when time runs out. Re-test the week’s most important change on a fresh copy and a copy of an existing save. | Mark the last personally reached step. The existing End test supplied twelve Eyes. A live portal, a modeled recipe chain and a survival run earning those Eyes are different results. Preserve the next actionable step even if no new mod or chapter ships. |

## Ideas worth one experiment each

1. **An order slate.** Let the player request eight torches at their own siding. Show the outstanding quantity at home and strike it off when stock actually arrives. One voluntary refill would tell us more about the need for recurring orders than ten new quests. The existing [design notes](../design.md) explain how this could grow out of field kitchens and freight.
2. **A listening rod.** First use it to identify one useful machine condition, such as a full output. Later let it hear a fourth beat at a tuned station, with an equivalent text reading. Try the clue with ordinary sound and a journal page before adding a magic mod. Give the discovery meaning in the player's factory.
3. **A Terra-written case or a station porter.** These are two separate experiments. For writing, run `py -3 scripts/quest_context.py --around resonance.delivery`, draft locally, and use the [authoring guide](../authoring.md) to review what each sentence claims. For a [porter](../station-companion.md), give them one station. Ask what arrived. Then ask what is on the shelf now. Take an item out and reconnect. A character that can answer both from the right saved facts has earned a second job. Neither experiment needs an external model call for its first test.

## What to leave the next maintainer

For each session, write down the pack version, map or save copy, survival supplies or granted fixtures, start and stop times, and the action that established the result. Capture one concrete friction point and one thing the player chose to do twice. Keep observed behavior, the player’s explanation and proposed tuning separate. Check the same action after one small change. A useful closing line is “The next person should load this copy, stand here, do this, and expect this result.”

Keep story answers out of the player-facing notes. [The island test boundaries](../skyblock-trial.md), [the approved chapters](../../coppermine/content/chapters), [the story experiments](../story-quests.md) and the [maintainer-only playtest spoilers](../../coppermine/content/PLAYTEST-SPOILERS.md) give the next person a short route back to the evidence.

## After day six — four short return visits

Target **Copperline 0.40.0**, starting from [ac6dc36](https://github.com/zekenaulty/Coppermine/commit/ac6dc36) with the companion travel changes in this update. Record the exact installed SHA. These are Survival checks. Start from a copy of a developed save with Create parts, a working shaft, a Project Table and an accessible settlement outside the Exchange. Save a checkpoint at the bell with the coordinates, seed and dimension recorded. Restore that copy to repeat a job on an unclaimed plot. In a fresh world progress through Quarryworks and Toolmaking first. Use JEI for current recipes.

### 1. Take a companion along (10 minutes)

Craft a [companion](../companion.md) with two spyglasses flanking an Electron Tube, two iron sheets flanking a Spring Cell, and two cogwheels flanking an Andesite Casing, in that row order. Place it, name and dye it. Use a Cargo Rack and Project Table on it. Open with an empty hand, count the extra nine slots, store three bread and select Explore. Walk out and back, switch to Assist and inspect the onboard survey. Crouch-use an empty hand to pack it, then place it again. Stop when one companion has the same name, paint, cargo and workshop.

**Disposable copy only.** Fit a rotor and try the [shoreline](https://github.com/zekenaulty/Coppermine/issues/74) and [dimension](https://github.com/zekenaulty/Coppermine/issues/75) checks. Keep the departure chunk ticking. Compare the bond and supplies on both sides. Pack before unloading the source. For recovery, let the companion die, leave the dropped item uncollected and destroy the drop in fire. Run `/coppermine companion`, leave an inventory slot free and use the listed `/coppermine companion reclaim <bond>` as its owner. Retry once. Expect one replacement with the original supplies and no second payout. Restore the checkpoint.

### 2. Light the footpath (15 minutes)

Find a bell where adults gather during the day. Record the coordinates and the resident's name and profession. Normal use opens trading. Crouch-use the adult by the bell and record reputation and trust. For [Footpath lanterns](../village-works.md), carry 15 full planks, four fences and four lanterns. Stand on the near left floor corner of a clear 5-wide, 3-deep site nearby, face down its depth and accept in chat. Recall `/coppermine village plan`. Fill the floor, put a post on each corner with a lantern above, and leave the passage clear. Return to the same resident with inventory space. Select **Inspect and claim**, fix any coordinates reported and inspect again. Stop after receiving the Survey Cord, 384 XP, Mining marks, 100 reputation and 40 trust. A repeat inspection must not pay again.

### 3. Compare who learned (10 minutes)

Before claiming the path, capture the specialist noticeboard's village, Civic district and resident profession values. Reopen after claiming. Compare XP even when rank stays the same. Record ordinary trade level separately. Check the resident's current job and use the same bell. On a [Gardener](../mobile-golems.md) record its discipline and the fitted tool's relevant XP. Register a productive crop pot, leave room for produce and run one real harvest. Compare the two readings and then move the filled tray. Carrying the harvest should give no extra harvest credit. Stop after the second comparison.

“Transfer learning” here means retaining the worker's experience and the fitted tool's own progress as they do work and move with their equipment. Village contributions train the settlement, district and resident separately. There is no demonstrated villager-to-golem skill copy. See [learning tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/GolemLearningGameTests.java).

### 4. Deliver eight shafts (20 minutes)

1. Crouch-use a Cartographer by the bell. Record village, Logistics and Cartographer progress. Choose **Village dispatch post** (starting village and profession rank 1). Check `/coppermine village industry dictionary` for the footprint. Stand on the near left floor corner facing into a fresh plot and accept. Use `/coppermine village industry plan` to build each layer, including the specified receiving barrel. Leave it empty and accessible. Resolve any structure mismatches.
2. Use a docked mechanical worker such as a Press Golem. Your traveling companion cannot take this order. Put a Coordinator-equipped Project Table behind the dock, leave its front clear and connect at least 32 RPM with stress headroom. Open **Stock → Power and routes**, insert a Spring Cell in Battery and charge fully. Wait for pending work to finish. Use your own idle worker or an unclaimed one.
3. Put eight unreserved Create shafts in the table drawer. Keep the entire short, walkable route loaded, in range and in the same dimension. Stand within use distance of the table and run `/coppermine village industry dispatch <dock x y z>` with the worker block coordinates. Check the reported destination. Watch the worker depart, inspect the barrel and compare the drawer debit with the eight accepted shafts. A blocked barrel earns no delivery credit. Clear space and retry only for the remainder after return.
4. Return to the Cartographer, inspect and settle. Record the payout, shared XP, Logistics progress and profession XP. Stop when the worker is back and the completed contract no longer pays. See [industrial contracts](../village-industry.md) and [dispatch tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageIndustryGameTests.java).

### Session log

The instructions describe implemented behavior. The linked tests are automated evidence. No hands-on result is claimed. Use PASS, FAIL, BLOCKED or NOT RUN. For a failure keep the save and the smallest repeatable action.

| Session | Status | Version / SHA | Save, coordinates and setup | Actual result | Next action |
| --- | --- | --- | --- | --- | --- |
| Companion | NOT RUN | — | — | — | Place the named golem |
| Path | NOT RUN | — | — | — | Crouch-use a resident |
| Learning | NOT RUN | — | — | — | Capture pre-claim XP |
| Delivery | NOT RUN | — | — | — | Open the Cartographer board |
