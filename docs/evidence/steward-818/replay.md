# K2 · Paired player replay

Use a fresh, isolated McBotty QA client for each build. Keep the tester who has played K1 separate from a first-time tester. Hand over the **goal** and starting world before you show the predictions or the results.

**Goal for the player** — “The receiving table needs exactly four stone bricks. I also want to finish the four gaps in this path. Get one batch to the receiver. Change who gets the next one. How do I know I can leave?” Record the first thing the player tries, what they believe it changed, and which destination they think would receive four more after that.

## Counting

Count each deliberate change to who can receive the next batch once. Include reversals and cleanup. A server-accepted preference, switching a route, releasing a brake and assigning work are changes. Count an extra prerequisite if the candidate needs it. Log the control and the location. Keep clicks that only inspect or simulate a choice separate. Record travel and return visits even when using a teleport. Opening a menu, checking stock, supplying a test batch and staging the world are separate activities.

Do not assume a batch was delivered when work starts. Observe the drawer or the actual blocks. A trip in progress, paid output and the receiver gaining items are three different observations.

## Assisted setup

Use Java 21 and the repository's [McBotty client instructions](../../../tools/mcbotty/README.md). Choose an unused port, isolated input and a new disposable client name per run. Use the JAR digest printed by the build. Run the two clients sequentially.

```sh
python3 tools/mcbotty/coppermine_client.py build "$SHA" --offline
python3 tools/mcbotty/coppermine_client.py prepare "$NAME" --bridge-jar "$BRIDGE" --port "$PORT"
python3 tools/mcbotty/coppermine_client.py launch "$NAME" "$DIGEST" --offline --window 1280x720 --heap 4G --log "$LOG"
```

English, scale 2, new Superflat seed 818. Use commands for the platform, daylight, gear, items, power and test feeds. Play in Survival on Peaceful. Keep the whole comparison loaded. Permanent campaign progress and away service are out of scope.

1. Use a stone platform at Y 79 and the [construction fixture](../../../tools/mcbotty/scenarios/construction_golem.py) with the ground shifted to Y 80. Bell, farmer and board near (36,80,128). Accept Footpath lanterns. Anchor facing south at (38,80,133) with four floors empty, supply those four, then Inspect. At the Schematic Table (38,80,128) print a personal copy with paper and ink.
2. Anchor the personal copy facing south at (30,80,133). Its floor spans X 26–30 and Z 133–135. Use plain stone bricks, corner oak fences and lanterns. Leave air at X 26–29, Y 80, Z 134. All four gaps should be visible from a raised position north of the site.
3. Place a Project Table with Workshop Coordinator at (41,80,129). Put 64 plain stone bricks in Supplies and reserve one stack. Place an empty second Project Table at (47,80,129). Add no alternative sources or sinks.
4. Give the Artisan at (40,80,129) power from a default Creative Motor farther west. Both face east. Assign construction with paper and a clay brick in the offhand before adding the production order. Place a floor lever at (40,80,128) facing north. Start with power off for C and the candidate. For A and B only, power the lever to brake the assigned builder. Give a second Artisan at (41,80,130) its own motor farther south, both facing north. Keep 68 Stone Bricks at home with the four-stone recipe.
5. Face the courier at (42,80,129) east with an open exit. Fit a full Spring Cell in its normal two-slot inventory, plain Stone Bricks sample, Deliver off. Use Golem Link on the courier and again on the north face of the second table. Link anew in every build. Check the port identity and initial stock.

## Compare the controls

Use an initial gap in supply. Supply exactly four **stone** at each feed, never finished bricks. Only supply the next four after the courier has redocked and the player has made a prediction. This grants a window for changing course. Treat a continuously fed workshop as a separate test.

| Checkpoint | What to record |
| --- | --- |
| Start | Home 64 of 68, protected 64, zero free, zero paid. Empty receiver. Four gaps. Docked courier, route off. Builder assigned and running (braked only for A and B). Confirm the preview can see both jobs. |
| First decision | Predict what clicking Send will change. Inspect both jobs before any feed. Count the accepted decision separately from a what-if. Feed four stone. Verify receiver +4 and all gaps still air. |
| Passive control | Keep the first setting. Inspect the other forecast with no real control change. Does another four stone trigger another delivery? Record this as a separate trial. |
| Reversal | Restore the same starting quantities, eligibility and switch positions. Send one batch. While docked with no cargo or new payment, change the next winner to the path. Count every necessary change. Feed four stone. Verify the receiver did not gain another four, each gap became stone bricks and home kept 64. |
| Guard against a repeat | Without another route action give a further four stone. Check the destination, the drawer and the resting controls after a full trip interval. Do not confuse keeping 68 with a withdrawal. |
| Candidate | Record prior exposure and attempt the same player goal. If a one-batch decision exists, record its exact lifetime, which defaults it restores and whether cancellation before pickup affects the next payout. Mark tests with unlike prerequisites explicitly. |

For each comparison retain a screenshot of the decision and the immediate live state. Close the UI and use F1 for the site or courier. Examine the receiver's Supplies directly. Read TableDrawerGroups at each table, SupplyReserves at home, and the dock's Mobility.Enabled, Phase, Cargo and charge. Check the four positions individually. Use client tick intervals to identify the frames only. A short loaded hold does not establish unattended operation.

## Feed and check

In the disposable world only, after confirming there is just slot 0 with 64 stone bricks, stage each refill with the following command. Keep the player out of the workshop inventory. No bricks enter through this command.

```mcfunction
data modify block 41 80 129 TableDrawerGroups append value {Slot:1,Type:{id:"minecraft:stone",count:1},Quantity:4}
```

For a side view stand at (44.5,80,125.5) facing south, 15° down. For a path view use (28.5,85,130.5) facing south, 54° down, supported at Y 84. Check cargo and phase during transit. Base C sampled after a 140-tick client settle. If timings vary, follow the physical worker through its return. Do not inject another load solely because time has elapsed.

```mcfunction
data get block 41 80 129 TableDrawerGroups
data get block 41 80 129 SupplyReserves
data get block 47 80 129 TableDrawerGroups
data get block 42 80 129 Mobility.Enabled
data get block 42 80 129 Mobility.Cargo
data get block 42 80 129 Mobility.Phase
data get block 42 80 129 Mobility.Fittings.Items[0].components."minecraft:custom_data".DriveCharge
data get block 41 80 130 Batches
data get block 40 80 129 Batches
execute if block 40 80 128 lever[powered=true]
execute if block 26 80 134 stone_bricks
execute if block 27 80 134 stone_bricks
execute if block 28 80 134 stone_bricks
execute if block 29 80 134 stone_bricks
```

Score the running start against the running start. For a separate pre-pickup cancellation trial, restore the empty receiver, powered builder with four unfinished pavers, full charge, Deliver off and 64 protected at home. Arm, verify before funding, undo, close and reopen Trip. Give four stone. If the request really cleared, all four gaps should be paved, with no change to drive charge or receiver. If any result differs, save the controls, exact stock and cargo before intervening.
