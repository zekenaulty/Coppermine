# Equipment payment removal and replacement on matching and incompatible builds

For #750, [repair #754](https://github.com/zekenaulty/Coppermine/pull/754). Compare with the [failing baseline](https://github.com/zekenaulty/Coppermine/tree/7a297527194a34e99595b2bc9d497b8f0d6602c6/docs/evidence/armor-change-740/native). Evidence only. These sources are outside mod and GameTest source sets.

Run `python3 -B verify.py` here to check the [48 live server checkpoints](server.rows) against the [570 client callbacks](trace.rows). The verifier checks the order of controls, the returned helper strings, the hidden previews and server settlement. The [stopped save count](saved.json) and [two connection refusals](peers.txt) are separate checks. Identity comparisons happened privately. The public files cannot authenticate a save.

## Observations

One fresh non-op Survival player used a physical Project Table through ordinary key and mouse inputs on a dedicated loopback server. The permitted setup commands created the platform, station, module, seven distinct identified pieces, supplies and custody barrels. Staging and escrow ran with the menu closed. No fixture clicks, injected action packets, forced delays in packet delivery or modified balances. The player did not earn the setup stock.

| Case | Gesture | Accounted for after closure |
| --- | --- | --- |
| remove | Lift copper, put back in bag | Original placed piece and copper block |
| swap | Replace with quartz, take one | One quartz step, three quartz and retained copper block |
| quick | Swap, reverse, close | Original placed piece and both blocks |
| single | Take copper result to cursor | One copper step at 344 max durability and eight ingots |
| wornremove | Lift copper, put back in bag | Original equipped piece and copper block |
| wornswap | Replace with quartz, Apply | One quartz step, three quartz and retained copper block |
| worn | Shift Apply | Four copper steps at 391 and one ingot |

At client records 59, 135, 231, 249, 395 and 468, payment changed before a complete reply. Old raw state survived, while both previews were empty and the result inactive. After synchronization the helper returned the correct family and amount. The client remained connected through all seven closures. The stopped reader found the original seven unique identities in separate barrels with their exact gains and materials, no other carried stock, no loose item in chunk 50,20 and no active ticket. The entity region was zero bytes since before setup. RegionFileStorage.read opens a region with CREATE. The reader rejects a partial header, a changed empty file or an external stream.

Gear fields on the server denote units, max durability, invested copper and invested quartz. The client records units and max durability. Cost, change and preview pairs are single/bulk. Sequence numbers order observations within one side only. The observer at helper entry and return measures constructed text. It does not measure frame visibility or the length of an intermediate state. Synchronous observation may affect timing. Apply is a widget. Its modifier state at the transition and server settlement are available, without an outgoing packet capture. The automated stale action and partial delivery controls are in [ToolmakingQuoteGameTests](https://github.com/zekenaulty/Coppermine/blob/12d2a5cd5427cedd64906fbec3e3c1fc4dca452e/coppermine/src/testmod/java/dev/zythis/coppermine/ToolmakingQuoteGameTests.java).

## Repeating the comparison

Use the repository playtest procedure, Java 21, locked artifacts, a private display, isolated bridge input and an approved private EULA file. Only use fresh, independent marked disposable exports. Never use a played save or shared installation. Keep all raw logs, identifiers, screenshots, EULA and credentials private. In a new empty parent directory prepare two siblings.

| Export | Revision | Local jar SHA-256 here |
| --- | --- | --- |
| qa750a | `12d2a5cd5427cedd64906fbec3e3c1fc4dca452e` with observers below | `cc709d0b2a9ed1e93946f671a5a7603888a01aa447dfc1cf332f25348f2529f0` |
| compatold | `33b1115b1133ea83b548fbf44c7ee75191407894` unchanged | `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` |

In qa750a only, copy the Python drivers here to the export root. Under `coppermine/src/main/java/dev/zythis/coppermine/` place NativeTrial.java at the root, Arrival740.java in client/ and QuotePackets740.java in mixin/client/. Append client.QuotePackets740 and client.QuoteClicks740 to the client array of coppermine.mixins.json. Both classes are in the last source. Leave the published receipts behind.

Follow the [baseline build, preparation and launch steps](https://github.com/zekenaulty/Coppermine/tree/7a297527194a34e99595b2bc9d497b8f0d6602c6/docs/evidence/armor-change-740/native#preparing-a-fresh-run) with these revisions and drivers. Stage each jar only in its own export by its measured digest. Use the same bridge 1.1.8+drag1 (`fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`), English, stock controls and 1100×684. For both fresh servers turn off playtestEquipmentKit before startup (config SHA-256 `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d`). Prepare the same markers with the corresponding profile names. Check ports and directories are unused before preparing.

| Profile | User | Bridge | Game / RCON | Flat seed |
| --- | --- | --- | --- | --- |
| quote | QA_Quote | 38750 | 25750 / 25751 | 740750 |
| compat | QA_Old | 38752 | 25752 / 25753 | 740751 |

Launch only the quote pair first. At the title run `python3 -B join740.py A` from qa750a, then run the following once. Inspect each return before continuing. Stop on unexpected state or roster. Never replay a partially completed action on the same world. Keep the partial evidence and release held inputs safely.

```python
from native740 import *

check_client(begin("remove"))
require_view(remove_payment(), loose="")
record("remove.escrow", "stow")
check_client(begin("swap"))
swap("swap")
record("swap.escrow", "stow")
check_client(begin("quick"))
swap("quick", True)
record("quick.escrow", "stow")
check_client(begin("single"))
single_result()
record("single.escrow", "stow")
worn("wornremove")
worn_remove()
record("wornremove.escrow", "stow")
worn("wornswap")
worn_swap()
record("wornswap.escrow", "stow")
worn("worn")
take_worn("worn", True)
record("worn.escrow", "stow")
require_view(record("check"), menu="closed", free=36, loose="", stock="", case="-")
```

1. With the quote player idle and no open transaction, launch the compat client only (3G heap). From qa750a run `python3 -B compat750.py older` once. Expect ModMismatchDisconnectedScreen, unchanged roster and the first channel line in peers.txt. Close the old client through the menus.
2. Run `python3 -B -c 'from native740 import stop; stop()'` from qa750a to release the ticket, save and stop the quote server. After clean exit run `python3 -B disk750.py` there. Check only the matching player's data exists. Compare receipts/saved.json, receipts/server.rows and runs/qa-client-quote/arrival740/trace.rows. To check a new specimen, put copies of the two row files beside a fresh copy of verify.py in a private directory. Timing may change the trace.
3. Launch the compat server alone (3G). From the quote disconnect screen run `python3 -B compat750.py newer` in qa750a once. Confirm the second refusal, zero roster and no entry to play. Both directions here reported only coppermine:drawer_counts in NeoForge's channel mismatch log. The generic client summary mentions NeoForge 21.1.268, so inspect the actual channel error.
4. Save and stop the owned compat server over its private RCON. Verify zero player files. Quit the remaining client and private display. Verify clean exits, no listeners or live processes in the profiles and no retained forced chunk. Dispose only the marked scratch exports after preserving sanitized evidence. No raw worlds are included.
