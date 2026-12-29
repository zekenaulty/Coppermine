# Walking Foundry · disposable server trials

- [Inert deck (#719)](#inert-deck-719) moves just blocks.
- [One copper sheet (#613)](press.md) adds a single fixed glow frame that travels with the deck. The old controls cannot drive a press job.
- [Powered bend and interrupted saves (#613)](powered.md) drives the same deck from a Create gantry. A private GameTest checks the bend and both save orders at handoff.

## Inert deck (#719)

This dedicated-server add-on belongs only in a new [McBotty](../../README.md) QA world. It registers no blocks, recipes or client content. The inert trial moves existing block states one cell at a time, without moving entities. Use an empty, bare test track. The test has one owner and one installation per world. Discard the world afterwards.

## Reproduce

Use Java 21, the locked mods and matching client and server release digests. Prepare the local NeoForge server classpath once through an offline McBotty launch. Stop it cleanly. Use a fresh name, the operator's accepted EULA file and free loopback ports. Run from the checkout root, with `DIGEST` set to the McBotty build digest.

```sh
qa=tools/mcbotty/coppermine_client.py
trial=tools/mcbotty/fixtures/walkingfoundry
world=runs/qa-server-pennant
python3 "$qa" prepare-server pennant --eula-file "$EULA_FILE" --level-type minecraft:flat --seed 719613
python3 "$trial/build.py" --moddev build/copper-play/moddev --output "$world/mods/walkingpilot.jar"
python3 "$qa" launch-server pennant "$DIGEST" --offline
```

Run the launch line alone for restarts. Preparing again erases the test. Use a regular matching QA client with no add-on. Set Peaceful, disable mob spawning and make the builder a non-operator. No player or loose item can occupy the moving box. Stay within 48 blocks with the route and its neighbors loaded.

## Lay out the test

Place two fixed lodestones at (9, −60, 7) and (25, −60, 7). Have a player build [Conductor’s pennant](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120338791) in Creative. Read each cell west to east, x=9 through 11. A dash means air.

| z | y=−58 | y=−57 | y=−56 |
| --- | --- | --- | --- |
| 7 | gold block, oak log (axis x), blue wool | yellow concrete, —, — | —, —, — |
| 8 | iron block, glass, oak planks | —, —, — | —, —, — |
| 9 | —, iron block, red concrete | —, —, white wool | —, —, orange concrete |

Use a temporary support under the gold and place the log against its east face. Remove scaffolding, including any perches. Move off the selection. Leave the layer above, the gap below and all 16 empty cells clear. Switch to Survival. A second player may observe from a safe distance.

The selection is an explicit box, with a single gold datum at its minimum corner. A different face-connected shape fits within 5 × 4 × 5. See [Deck.inert](Deck.java) for permitted vanilla materials. Only the independent measuring script below assumes this specific drawing.

## Drive and check

Use player chat. The server console can also run `execute as PLAYER at @s run walk719 …`. The executing player must be present. The commands need no operator rights.

1. Before binding, put a stone on the orange at (11, −55, 9). Try `/walk719 bind 9 -58 7 3 3 3`. Expect a refusal and no change. Remove the test stone only. Repeat with a north-facing wall torch on the gold at (9, −58, 6). Clear it and bind the free deck. The last three arguments count X, Y and Z cells.
2. Use `/walk719 step` to go one block east, `/walk719 back` to reverse and `/walk719 status` to read the pose. Measure between steps. Complete two trips from 0 to 16 and back. For a separate visual run, `out` and `home` take an immediate step then advance every ten server ticks. Use `stop` to hold. A refusal stops automatic travel.
3. At +4, test the fifth step with a foreign FTB claim starting at x=16. Release it and test a stone at (16, −58, 9) separately. Leave the stone, disconnect, flush saves, stop normally, restart and rejoin. Expect the same stopped pose and refused forward step. Walk back with the stone still there, then remove it.
4. At +4 with a clear forward path, individually remove the western lodestone, obstruct the cleared path with stone at (9, −58, 7), and introduce a second gold datum at (25, −58, 7). Require refusal in each case. Restore each control before the next. A different player must also be refused. Check a clear return by the original builder.

For the foreign claim, create a server team with `ftbteams server create WalkingWitness`. Allow team data to save before testing. Read its short name with the [server team lookup](../../scenarios/wand_protection.py#L96-L102) using `WalkingWitness` as the display name. Use the actual first eight ID characters for `XXXXXXXX` in these two console commands. Require one claimed chunk (1, 0), do the refusal check, then require one released chunk. Do not use a forced save while clients are loading. For a normal restart disconnect first and use `stop`.

```text
execute in minecraft:overworld positioned 18 -58 9 run ftbchunks admin claim_as WalkingWitness#XXXXXXXX
execute in minecraft:overworld positioned 18 -58 9 run ftbchunks admin unclaim_as WalkingWitness#XXXXXXXX
```

From another terminal, read the stationary world independently of `walk719`. Pass the expected pose, and only the controls actually placed.

```sh
python3 tools/mcbotty/fixtures/walkingfoundry/observe.py runs/qa-server-pennant 0
python3 tools/mcbotty/fixtures/walkingfoundry/observe.py runs/qa-server-pennant 4 --control fifth
```

The reader uses English vanilla command responses. It checks all 735 cells from (8, −60, 6) to (28, −54, 10), including the 285 route cells, an outer layer and both fixed markers, and the absence of loaded item entities. Use `--help` for named interventions. It cannot prove the absence of copies in unobserved chunks or establish claim ownership. Check claim creation and release separately.

## Limits

The two pads, eastward vector, empty rectangular clearance, short reach, strict exclusion of every claim and single saved journey simplify this trial. They set no progression rules. A matching saved receipt authorizes comparison with the live build. It never generates a replacement deck. The heading is transient. Avoid externally changing files, killing the server during a write or making unrelated edits in this world. Clean reloads do not establish crash atomicity across chunks and saved data. The inert trial excludes machinery and inventory. Both trials exclude passengers, terrain removal, custom permissions and arbitrary mod callbacks.
