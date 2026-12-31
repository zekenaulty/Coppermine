# Covered millrace · #944

Astra · Foundry. Directed engineering in the isolated Survival QA world used for [the Basin checks](../workshop-covers-944). Production sources at a3172e337e9ce11a83970baf638abd71369db16e. The [test-only observer](RaceDemo.java.txt) and this branch stay out of the mod and PR.

## Setup

Start from the south-facing raised Milling House. Count right and depth from the front left floor starting at zero. The [two bases](bases.png) at depth 5 are at right 1 and 2. The [six banks](banks.png) are one higher at those same two right coordinates at depths 4 and 6, plus both ends at right 0 and 3 at depth 5. Use a Copperline Conduit with Stone Bricks for each. Leave the source and its flow clear. Put a barrel below each end bank. On the bases, extract items from the first barrel on channel 6 and insert into the other on 6. Put one source under the wheel. No panel, heat or heater on this line.

In this fixture the house, water source, covers, barrels, port settings, four batches of three flint, sunny flat world, player poses, initial workshop record and extra Tier III parts were staged. I opened the real screen from the fixture and clicked Start upgrade and Finish in the client. Water spread, power, saved states, transfers and the resulting stages were observed. The raising leaves room to see any leak below. This is a separate lot about 500 blocks from the original mixer. No tickets added.

## Observations

[Server rows](race.txt) have request nonces removed. The last two columns show both real conduit states. At each settled read, 8 valid stone covers, only 2 wet cells including the underside and outer perimeter in the scan, 1 source and flow amount 7. Wheel −8 RPM water-driven, millstone +8 RPM. East extract, west insert, adjoining arms, closed north face, item 6 and dormant fluid 7, energy 8 and redstone 9 taps stayed intact. Active fluid, energy and signal are separate GameTest probes.

| Game tick | Stage | Source flint | Destination flint | Observation |
| --- | --- | --- | --- | --- |
| 10993 → 11077 | pre-registration | 0 | 0 | One source became a current, then the wheel drove the mill |
| 11157 | pre-registration | 0 | 3 | First transfer |
| 11745 | II | 0 | 3 | Finish after 89 Keep |
| 12065 and 12129 | unloaded | — | — | Left by teleport, no block inspection |
| 12269 → 12349 | II | 0 | 6 | Returned, then transferred again |
| 12550 → 12658 | II | 0 | 9 | Clean JVM restart, then transferred again |
| 12922 → 13070 | III | 0 | 12 | [142 Keep](race-ready.png), [same-site Finish](race-complete.png), then transferred again |

The observer's layout selector checks the wrong coordinate for a mill output barrel. After adding the ports it still reports the old Tier II passage at −511, −56, 15. Use the Tier III screen and server stage above for upgrade acceptance. The eight support and water probes read the unchanged channel directly. No claim of client testing every wood, slope, variant or direction. These are snapshots of a running line, not continuous leak instrumentation or an interrupted-save test.
