# Blueprint previews · directed engineering checks

For [#881](https://github.com/zekenaulty/Coppermine/issues/881) and [#882](https://github.com/zekenaulty/Coppermine/issues/882). Keep this material outside independent play. Compare [#878](https://github.com/zekenaulty/Coppermine/commit/ac484b6546afc23cc6fc327470c9c9ed428d5b31) with [the candidate](https://github.com/zekenaulty/Coppermine/commit/bc26ac8af178d1d204a36eac295209fb4d597388). [Build digests, server reads, receipt, focused test totals and image hashes](checks.json).

Disposable McBotty client, 1280×720, GUI scale 2, Create 6.0.10. The superflat world was created in Creative for staging and the player switched to Survival before accepting work. I supplied the platform, bell, board and two stationary residents, set camera positions, froze crop growth and placed the comparison states by command. I used the actual contact and board take/start paths, construction guide, inspection and payment. These are placement comparisons at rest. No claim about live production or uncoached discovery.

## East-facing garden

I saved the [accepted plot on the old build](base-accepted.png) and [reopened it with the candidate](rejoined.png). The following pairs use the same corner at (3,79,4), viewing position and targets. The short ends run along Z=4 and Z=8.

| Target | Before | Candidate |
| --- | --- | --- |
| Centre on dirt | [Outline](before-source.png) | [Source surface](after-source.png) |
| Dirt beneath wheat | [Floor](before-till.png) | [Till](after-till.png) |
| Bare farmland | [Floor](before-bare.png) | [Plant](after-bare.png) |
| Misplaced bricks | [Crop above paving](before-paving.png) | [Replace with dirt and till](after-paving.png) |
| Young wheat | [Wheat overlay](before-young.png) | [Let it ripen](after-young.png) |
| Mature carrots | [Before](before-mature.png) | [Keep them for inspection](after-mature.png) |
| Unfinished end opposite cobblestone | [Before](before-end.png) | [Floor still applies](after-end.png) |

At [30/45 on the board](progress.png) the guide had 15 left. I used planks at one end and cobblestone at the other, seven wheat and one carrot, with the last wheat staged young. [One left](one-left.png) → [all ripe](ready.png) → [45/45](board.png) → [one claim](paid.png) → [reopen](reopened.png). One Crop Pot entered the Work Belt. XP and Harvest marks rose by 1,024 each, reputation by 200, Farmer trust by 80. The learned design was recorded. The board no longer offered a claim and the seven server readings were unchanged on return. “Test failed” in each read is the negative check for loose items within 32 blocks. The red setup messages in some frames reflect attempts to set an already matching block or fill.

## Create parts

The three original guides used the right samples. The old static draw missed Create's kinetic components. Compare the same angle within each row. Other staged buildings, chat and experience can differ. Correct placements remove the relevant ghosts and outlines.

| Plan | #878 | Candidate | Real blocks in the candidate |
| --- | --- | --- | --- |
| East Milling House, layout 2 | [Housing only](before-mill.png) | [Millstone gear, upright cogwheel and crank on top](after-mill.png) | [31 → 28 left](after-mill-placed.png) |
| North Mixing House | [Empty drive](before-mix.png) | [Mixer gear, pole and whisk, upright cogwheel and crank below](after-mix.png) | [31 → 28 left](after-mix-placed.png) |
| West Pressing House | [Open shaft socket](before-press.png) | [Head, Z shaft and north crank](after-press.png) | [30 → 28 left](after-press-placed.png) |
| South Pressing House | [Gold replacement](replace.png) and [red clearance](clear.png) on candidate | [Head, X shaft and west crank](after-south.png) | [30 → 28 left](after-south-placed.png) |

The south test put a cog in the crank position and dirt in the clearance, then removed both. Crank handle and shaft alignment refer to the attachment and axis. Gear phase need not match an animated machine. In the first setup, taking work from outside resident range was refused. I returned to the resident before taking the mixer and press jobs. All workshop guides were recovered without claiming them.

Four new server tests and two adjacent checks passed. They include the learned garden print and actual Artisan placement, soil and crop stages, all four horizontal rotations, ultrawarm samples and directions, crank attachment and shaft alignment. Ultrawarm behavior was checked using plan and state inputs only. The large cogwheel uses its existing baked model but was not separately exercised in a client. The original player’s exact machine list and build are unknown.
