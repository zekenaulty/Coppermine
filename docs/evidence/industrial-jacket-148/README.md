# Industrial jacket · commissioning and recovery

[Installation and replay](../../compact-reactor.md) · [PR #674](https://github.com/zekenaulty/Coppermine/pull/674) · [mechanics and upstream sources](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8109780542)

One survival player, a starter Work Belt, a flat loopback server and an English client at 1296 × 960. All hardware in the screenshots is test equipment. The controls, item transfers and placements use the normal game client. The console supplies fixture stock, connections, camera positions, profile setup and precise timing. Each client used its server’s play JAR.

| Build | Profile | Proof |
| --- | --- | --- |
| [a6e206ce](https://github.com/zekenaulty/Coppermine/commit/a6e206ce224a428a594157f732cf3cf92d26c150) | Normal, scale 2 | Crafted two Headers and two Fins from supplied ingredients at the survival table. Checked the two JEI recipes from the worn belt. Placed both inward headers. The menu asked for a Fin on each before admission. During the [first run](normal.json) the mastery label was truncated. |
| [09d310cc](https://github.com/zekenaulty/Coppermine/commit/09d310cc394979df7d1c987764b6aec42d16c239) | Expert, scale 3 | Reopened the same save with corrected text and permission preview. [Restored gauges](reloaded-expert.png), [after mining and replacing](expert-replaced.png), [new controller run](expert.json). All screenshots here use this build. |

## What the aisle tells you

[Retaining clips seated with the switch off](latched.png) · [Supplying four receivers](active.png) · [Next sight-glass position](active-next.png)

![A Compact Reactor in service between two copper fin stacks. The amber sight glasses show delivery.](active.png)

## One inlet, four loads

The [driver](../../../tools/mcbotty/scenarios/reactor_jacket.py) fits left and right, switches power from the reactor screen, steps the server exactly ten ticks at a time and reads every receiver and both cartridge slots. The unchanged output routes reach four unrestricted receivers across the rear conduit. One fresh cartridge and one spent shell remained after every step.

| End of interval | Normal tick | Expert tick | Each of four receivers | Credit in both trials |
| --- | ---: | ---: | --- | ---: |
| [Enabled](supplying.png) | 10,690 | 19,470 | Seething | 11,952,000 J |
| [Fin removed](repair.png) | 10,700 | 19,480 | Cold | 11,952,000 J |
| Fin restored | 10,710 | 19,490 | Seething | 11,904,000 J |
| Disabled | 10,720 | 19,500 | Cold | 11,904,000 J |

The left row named (9, −59, 8), east of the north-facing reactor. Restoring it while enabled resumed on the same shell. Both release controls stayed unavailable until local shutdown. Ten ticks at 96 kW cost 48,000 J. Zero was spent during the broken or disabled intervals.

## Restart and removal

After the Normal check I refitted the left side, supplied heat and disabled at 10,080,000 J. A clean server stop and the Expert restart preserved the entire block record. Both installer IDs, the two inventory stacks, paid credit and switch matched before the player rejoined. The same player mined the controller with a diamond pickaxe. Both headers and both fins remained in place. The held attack also reached a rear conduit, which the test setup replaced for the next run. Exactly one controller was collected. Placing it again restored fuel, shell and 10,080,000 J at the compact 48 kW rating, disabled with no fitted sides. The test harness moved that witness aside intact before installing a fresh controller for the Expert replay.

## Four profile checks

In Expert, Easy and Extreme at scale 3, I opened the [Header](expert-jei-header.png) and [Fin](expert-jei-fin.png) recipes from the worn Work Belt with **R**. I opened [Blue beneath the cut](expert-blue.png) by ID after the test harness marked its prerequisite complete, then scrolled to the installation paragraph. The two recipe grids and the last paragraph matched pixel for pixel across these three profiles. This is a directed read. The only quest change is an extra paragraph, with the same tasks, prerequisites and rewards.

I repeated the two recipes and the same card after returning to Normal at scale 2. The [corrected mastery label](normal-recheck.png) fit at both scales. After the Expert replay and a further timed run for the animated sights, the disabled unit had 10,752,000 J. Its two installer bindings, both stacks, credit and switch matched across the Easy, Extreme and Normal restarts. The separate compact retained 10,080,000 J.

## Would a second compact do the job?

Yes. On Normal I put four fresh, unfitted controllers in a separate test rig. [Measured intervals](comparison.json) include the first ten ticks and the next ninety for each configuration. The readings below sum both intervals at each setting. Seconds refer to game time at 20 ticks per second.

| Enabled compacts | Receivers | Each receiver | Delivered | Spent over 5 s |
| ---: | ---: | --- | ---: | ---: |
| 1 | 4 | Kindled | 36 kW | 180,000 J |
| 2 | 4 | Seething | 96 kW | 480,000 J |
| 4 | 4 | Seething | 96 kW | 480,000 J |
| 4 | 8 | Seething | 192 kW | 960,000 J |

At four loads two compacts and the two-sided jacket both spend 48,000 J in the first ten ticks. Two compacts can stop separately. The jacket needs just one controller and one fuel feed. Four units have capacity to spare until the load grows.

To repeat, freeze a disposable flat server. Use Y = −60 throughout. Place four disabled north-facing compact reactors at X = 3…6, Z = 2. Supply one fresh cartridge each. Run conduits at X = 3…10, Z = 3 and unrestricted receivers at X = 3…6, Z = 4. Use no other connected devices. Enable the first, then the first two, then all four. Finally add four more receivers at X = 7…10, Z = 4. For each setting record the sum of open credit and the number of spent shells before stepping, after 10 ticks and after another 90. Each new shell adds 12,000,000 J to the initial credit. Subtract ending credit for the actual cost. Check each receiver’s heat after both steps. Disable all and resume ticking.

## Scope of the evidence

Ordinary first-time discovery, independent multiplayer play, a live chunk-boundary unload and a long-running factory remain separate checks. The hosted [GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ReactorJacketGameTests.java) cover concurrent menu guards, redirected headers, all four fronts, actual claim transfer across dimensions and an unloaded chunk probe.
