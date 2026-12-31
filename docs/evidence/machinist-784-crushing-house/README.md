# Crushing House • directed engineering check for #784

Keep this run separate from discovery and blind play. See [player instructions and exact bill](../../crushing-house.md) and [starter drawing](../../../coppermine/src/main/java/dev/zythis/coppermine/CrushingHouse.java). The public work is `wheel_house` (`WHEEL_HOUSE`). The generated village crusher uses a different ID. The six existing upgrade paths, Paired Roll Crusher, quests and recipes are unchanged.

![Survival view from the front, hopper over inward-turning wheels, chute and Copper barrel below](player.png)

## Disposable Survival • observed

Client source `4255ec773dfedc833bf0351889faa53d77d4b898` on `2b73189518ecdf857f59b48881ab943f32d2a427`. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Java 21, singleplayer, flat peaceful, seed 784123. All images are original client frames. No claim of a blind playthrough, hand-crafting every fitting or testing a public build.

A local test probe staged level ground, daylight, bell, board, farmer, player positions, supplies and the fittings from the actual anchored drawing. It used the board's server listing and acceptance, selected the issued item, and used resident inspection on the server. It drove client use on the crosshair, opened the real containers and used their menu transfers. Later stress cases filled and drained inventories directly. The probe set one source and left the flow and gap to the game. It supplied no rotation, controller, recipe results, completion flags or rewards.

1. Accept **Crushing House** under Public works by a village bell. The board reported `AVAILABLE` and issued one `coppermine:construction_blueprint`. Face south. My first use hit (3,−61,6). I recovered the unfinished sheet via `/coppermine village board recover` and placed it at (3,−61,7). The [guide](plan.png) showed 101 outstanding checks on grass. The 180 drawing cells include 79 clear spaces, 99 fittings including one source and two states supplied by flow and the wheel pair. See [bill](../../crushing-house.md).
2. Fit the drawing, with cobblestone paving. At tick 4968 the drive read 8 RPM and the controller read `facing=down,valid=true`. No mismatches remained. From (1.5,−60,6.5) I opened the [hopper](input.png) at (1,−57,9), moved one gravel in and opened the [barrel](loot.png) at (1,−60,9). The player collected one each of iron, copper and zinc fines, clay dust, flint and coal dust. Health stayed at 20. The [gravel recipe](../../../coppermine/src/main/resources/data/create/recipe/crushing/gravel.json) guarantees the three fines and clay dust. Flint (10%), clay ball (5%) and coal dust (70%) vary.
3. Fill all 27 slots with 64 stone each. Use one Copper Storage Upgrade with the barrel closed. The kit disappeared and all 1,728 stone stayed. A second single gravel produced the four guaranteed items in [slots 28–31](copper.png). I moved those into the inventory before filling the rest with stone.
4. Feed a third gravel with 2,880 stone in 45 slots. I inspected while blocked at tick 6660. The sheet was learned and the job paid. I saved to title, waited for the integrated server to save all dimensions and reopened the same save. Compare the same batch before and after, including its random coal dust. No second input, kit, barrel or payment.

| Server tick | Stone | Chute | Wheel controller inventory | Barrel products |
| --- | ---: | --- | --- | --- |
| 6971 before exit | 2880 | Iron fines | Copper and zinc fines, clay dust, coal dust | None |
| 7231 after rejoin | 2880 | Iron fines | Same four items | None |
| 7316 after removing seven full stacks | 2432 | Iron fines | Same four items | None |
| 7401 and 7685 | 2432 | Empty | Empty | [Slots 39–43](delivery.png), one of each held item |

The same paid and learned flags, valid downward controller and 8 RPM were present on return. The feed emptied. The five-block search around the barrel found zero loose items at each checkpoint. [Selected probe readings](observations.txt) omit inventory dumps and settlement IDs.

## Space for later upgrades • geometry only

Measure **right, up, depth** from the clicked block, starting at zero. The lot spans −2…6, 0…11, 0…8. The shed occupies 0…4, 0…5, 0…5. The entrance stays at (2,0,0), wheels at (1,3,2) and (3,3,2), and Water Wheel at (3,3,4). Keep the first two rows open at the centre. Both later stages fit the same lot without moving the entrance, wheels, barrel or roof.

| Height | Centre column at right 2, depth 2 | Behind the column |
| ---: | --- | --- |
| 11 | Free overhead | Access from the left |
| 10 | Later craftable Cobbleforge | Drill facing it from depth 3, rear axle through depth 4–5 |
| 9 | Hopper for cobblestone | Vertical Gearbox at depth 3, rear axle through depth 4–5 |
| 8 | Millstone 1, cobblestone to sand | Upright small Cogwheel at depth 3 |
| 7 | Hopper for sand or other compatible sand input | Upright Shaft at depth 3 |
| 6 | Millstone 2, sand to gravel | Upright small Cogwheel at depth 3 |
| 5 | Hopper through the existing roof port | Roof stays intact under the lower cog |
| 4 | Starter hopper for gravel, also usable directly | Front access below roof |
| 3 | Create's downward gap | Gearboxes and lateral Shaft at depth 3 |
| 2–1 | Chute over one barrel | Front pickup |

This refines the early sketch by lifting the future stack one block so both cogs clear the roof. The two mills can precede the forge. The [stationary drill](../../../coppermine/src/main/java/dev/zythis/coppermine/CobbleforgeBlock.java) supplies cobblestone only and advances Flywheel on successful collection. Keep excess in line and leave any future compatible sand and gravel entry at the respective downstream hopper. No additional bonus bins.

Reserve the rear coupling at (3,3,5), a turn at (3,3,6), and the riser at right 2, depth 6 from height 3 to 10. The riser can turn forward at heights 9 and 10. Leave right 1, depths 1…6, heights 6…11 open for servicing. The four-bearing test checks these 25 equipment, 36 service and eight front access positions against the operating starter and its bounds. This checks space only. It does not run the later drive, hopper transfers or drilling.

**Power estimate.** The installed starter measured 128 of 256 SU. At a proposed 1:1 ratio, two Millstones at 4 SU per RPM each add 64 SU at 8 RPM. A Mechanical Drill at the same rate adds 32 SU. The local Create configuration gives 224 of 256 SU in total, leaving 32 SU before any other loads. No extra wheel is indicated at that ratio. Measure actual downstream speeds and stress before supporting a different ratio or powered accessories.

## Focused local verification

Source `07984f36c7a6fe465180a087a2ac89de266c8a22`, refreshed through #906 `c45f24750d3a2fafba1486368fd7cf07fe8bff44`. Production sources are identical to the client run. Use a disposable checkout with the locked dependencies and Java 21.

```sh
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain \
  -PgameTests=crushing_starter,projectionsusetheoriginal,starterworkshopsturn,replacinganoldmillpaper,residentinspectstheissuedmill,notiercanmove,physicalpapercanberecovered runGameTestServer
python3 -m unittest discover -s scripts -p 'check_gametest_log_test.py'
```

[Four starter GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CrushingHouseGameTests.java) plus six regressions passed. All four pairs emptied a single gravel each into their own barrels within 43 game ticks of simultaneous loading, including any rolled extras. This measures one batch per workshop, without extrapolating a steady rate. The first test compares the guide to inspection on every bearing, verifies opposing 8 RPM and actual delivery, and checks the old mill cannot take the claimed lot. A sideways feed, a chest and an unpowered pair fail inspection. A Copper barrel fits from the outset. Inspection works before production and pays once. The personal print spends one paper and one ink sac. An Artisan places 89 supported shell blocks and leaves the machinery to the player. The blockage test compares actual mixed contents before and after draining. The other six cover projection, paper recovery, older mill layouts, payment, rotations and boundary checks. Five log validator tests passed. The offline run logged the unavailable authentication key service and an optional Mixin class warning but completed with `All 10 required tests passed`. Hosted gates are separate.

## Shared drawing check after #890 was proposed

At `6fa9f89644844c37ac2970e4932b37bfd3c3f9cf` the crusher's nine special characters changed to avoid the pavilion's numbered sockets. Comparing the drawing and switch cases after substituting the new legend gave the same 180 cells, block states, placement rules and labels. The Survival images above are from the earlier client. The sheet still selects `wheel_house`.

Running the command above with `-PgameTests=crushing_starter,projectionsusetheoriginal` passed all five tests. The four orientations delivered within 43 ticks in that run. The guide check now compares the shared lookup with the crusher's own block and label for every fitting.

A separate, disposable Java source overlay included Dispatch's #890 at `7b01dd29b0f3346a50a8893ee73b68069d536b35` and Deep's #884 at `1f137473705ab6a77be0d7edd429b234d5414234`. It retained both board entries and used a trial adapter for the single Tier I water record. The adapter exposed the same saved ID in the generic building view, left the lot in the workshop registry and skipped legacy structure recovery for that family. The local assertion checked plaque binding, one matching directory row, no upgrade list and persistence of the record and claim through registry serialization. The combined selection `crushing_starter,pavilion,noticeboardshowsonlyitsownsites,paidpublicplotrecovers` passed 12/12. The last of four batches arrived within 49 ticks. This was a compatibility experiment. Recheck against the actual integrated sources and repeat the client reload after adapting the plaque lookup.

## Survival fitting reach • separate server check

At `a0ef34a41bf8462741f3bb76ca0759cff8bf5808` a private GameTest checked the [assembly order](../../crushing-house.md) on four lots. The probe staged the floor, posts, guards, trough, temporary steps, player positions and supplies. It fitted the roof after assembly. It removed the temporary supports directly. It did not test walking, crafting or recovering the steps. This probe is outside the registered test count.

Use the same right, up, depth coordinates as above. Crouch to fit the parts. Trace from the player's eye to the support within Survival reach, using the first block face hit. Use the item normally and check that one item was consumed. Keep head and body facing the target. In an early run only the simulated body turned, which gave the wrong axle on east and west lots.

| Stand on | Action |
| --- | --- |
| Front edge of (2,0,0) | Fit the barrel on (2,0,2), then a Chute on top |
| One step, then two at (2,0,0) | Put dirt on the Chute, hopper on dirt, then clear dirt and steps |
| Rear trough wall (3,2,5) | Fit the right Gearbox on (3,2,3) |
| One step at (0,0,3) | Attach the Shaft to the left face of the right Gearbox and the other box to its free end |
| One step at (1,0,0), then (3,0,0) | Put one Crushing Wheel on the front of each box |
| Inner edge of (3,2,5), then centre of that block | Pour on (3,1,4), then attach a Water Wheel to the rear gearbox face |
| Front centre (2,0,0), standing normally | Open the hopper from below, then open the barrel from the same spot |

The crouched floor-level ray from the left hit the trough instead of the gearbox. The single step cleared it. All four bearings spent the nine fittings and one temporary dirt block per lot and returned an empty bucket. After the guide matched and the wheel reached 8 RPM, the test opened the hopper, staged one gravel inside, waited 110 ticks and opened the barrel. Each barrel contained one of each guaranteed product. Each player had 20 health. The 110 ticks were a sampling delay. The earlier timed test measures delivery.

## Board and entrance after #910

Source `003946d6e1d124ac69a59930666e26d7f9553f47` includes the #910 landing `3764216d19309821b2202c8adcfd1dedc3353693`. To replay in a disposable checkout, repeat the focused command above with `,pavilion,building_plaques` appended to the selector. All 24 required tests passed, including eight plaque tests with native placement refusal and the four starter tests. The last of the four gravel batches arrived within 43 ticks at opposing 8 RPM and 128/256 SU. All five log validator checks passed.

The paid starter test follows one building ID through the board directory, mounted plaque and saved workshop lot. The overview has operating instructions and no tier offers. Removing the structures key from a copy of the save exercises the old public plot recovery path. It must skip the paid crusher instead of creating another building.

In a new disposable flat Survival save with the same staging as above, accept the job on the board, use the sheet facing south and finish the drawing with a vanilla barrel. The probe called the listing, acceptance and resident inspection handlers, staged the 180-cell drawing's fittings and supplied one gravel. Normal flow and Create established the working drive. The client used the actual sheet, plaque, hopper and barrel. This was an informed check.

1. Inspection at tick 794 paid before processing. I opened the plaque empty-handed, then put one gravel in the hopper through its menu at tick 1159.
2. At tick 1253 before saving to title and tick 1468 after returning, the mounted plaque pointed to `f78993be-5339-4709-94f4-10fa25391803` and the far upper corner was still reserved. There was one building at this anchor. The drive read 8 RPM, the controller pointed down, and barrel slots 1–4 held the three fines and one clay dust. No loose items or rolled extras.
3. I reopened the [same overview](plaque.png) and collected all four items through the barrel menu at tick 1726. [Server and client observations](integrated.txt) are filtered to this check. The [front view](built.png) shows the hopper, two wheels, chute, barrel and plaque after pickup.

![Tier I overview after reloading the paid workshop](plaque.png)

![Crushing House after collection with its entrance plaque](built.png)
