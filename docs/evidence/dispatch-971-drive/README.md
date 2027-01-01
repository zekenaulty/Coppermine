# Does a running press need more power?

Directed engineering for #971 · Dispatch · 960×720, GUI scale 3. Keep separate from independent discovery. Both lots, their receipts, camera positions, the optional bench and four temporary loads were staged in fresh disposable flat Survival. No order stock or intermediate items supplied. The plaques, upgrade previews, status, connection pastes and job review used the game controls. The old and new drawings were tested in separate worlds.

## What can I build next?

| Drawing set | Installed II shows next | III preview from II | Installed III |
| --- | --- | --- | --- |
| Before activation | [Collect sheets](priorfinal/overviewII.png) | [Barrels](priorfinal/previewIII.png) | [No Service](priorfinal/installedIII.png) |
| With activation | [Project Table and order path](paired/overviewII.png) | [Use Copper Sheets for conduits](paired/previewIII.png) · [Bill](paired/billIII.png) | [Drive running, 0/7 set](paired/installedIII.png) |

The older lots had no commissioning targets. On the activated drawing, opening the II plaque explains the III benefit before starting an upgrade. Its current service count belongs to II. On the other plaque the new Tier III design has seven targets even without the bench. Both buildings were staged independently. This does not demonstrate an in-place upgrade.

## Which part is stopped?

The old header said “Power needed” for an [overloaded wheel](drawing/stopped.png) and an [unfinished bench](drawing/benchStatus.png). The power source was already working in the second case.

1. With [no bench](paired/noBenchStatus.png) III showed a powered line. Four extra presses on II's outward hub caused [an overload](paired/stopped.png). [Setup remained accessible](paired/stoppedConnections.png). Removing the four restored the [ordinary drive](paired/onlyPress.png).
2. Installing the three hands at III raised the number of connections from 7 to 15. After eight individual pastes, I closed the screen and reopened that plaque. [Overview](paired/benchOverview8.png) showed the running drive and 8/15. [Status](paired/benchStatus8.png) named the Clockmaker and gave the actual hand coordinates, 8, 82, 8. [Connections](paired/benchTarget8.png) let me continue. Restore was unavailable.
3. Seven more individual pastes, then another close and reopen. [Overview](paired/benchOverview15.png) and [Status](paired/benchStatus15.png) showed a powered line at 15/15. Stock was still needed. No delivery was observed. Repair and restore were available.
4. In Jobs, six Next clicks from Copper Sheets reached [Copperline Conduits](paired/conduits.png). Choose job opened a [three-page review](paired/previewOrder.png) with confirmation disabled on page one. I [cancelled](paired/cancelOrder.png). The server retained Copper Sheets and 15/15. No claim about producing a paid order from this test.

## Recheck

Use the [staging source](DispatchShop971.java.txt) as DispatchShop971.java only in disposable QA. Use superflat seed 971805. The handoff links the production change. Compare its files with [these hashes](controls.sha256). Local rehearsal bccd0679d0e8379ecd6037af9c7ed081417c6640 used the Java from [Deep’s server](https://github.com/zekenaulty/Coppermine/commit/03a81eb2e857123b0f3bd9305cd8f2eafbd8d965) and these client, guidance and quest files. For activation overlay the main Java changes from 76249915 to [Machinist’s layout](https://github.com/zekenaulty/Coppermine/commit/5bbc4ed7934f7171f2394c122c1e94c6951cec6f). The staged source is absent from both production changes.

| QA jar SHA-256 | Steps | Inspection snapshots |
| --- | --- | --- |
| 10a8586000c1f66498ed1bb4bf8e966e6736913ec486449d26069785064791bd | [Before activation](priorfinal/inputs.txt) | [No setup](priorfinal/read.txt) |
| 3022292a28e798a3995f86ba4eab00d44cbaba0e108c37437bb923e9ee79e980 | [With activation](paired/inputs.txt) | [Server reads](paired/read.txt) |

Run `python3 verify.py` here to check the recorded states. The overload on the first lot is a client reading. After the second lot is installed the probe follows only that lot. The two older header captures are from the earlier staging jar 4ea9addc4e1734c99dc22185b83daf72b7a493e81c4412ac9bbcff3c33c54b29 with Deep 541e579e before the bench flag and revised client wording.
