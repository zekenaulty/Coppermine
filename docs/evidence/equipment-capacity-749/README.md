# Equipment capacity with an occupied pack

For #749, [initial PR #758](https://github.com/zekenaulty/Coppermine/pull/758) on `223ece952859ca87014980a0e333016bb78a33e3` before integration with #754. Compare the [earlier loose ingot](https://github.com/zekenaulty/Coppermine/tree/7a297527194a34e99595b2bc9d497b8f0d6602c6/docs/evidence/armor-change-740/native). This specimen tests server settlement and stock. It does not establish the final #754 interface or how clear players find the explanation.

Run `python3 -B verify.py` here on Python 3.10 or later. The verifier compares [58 live server observations](server.rows), [638 client callbacks](trace.rows), the [first stopped bag](before.json) and [final stopped storage](saved.json). It checks anonymized counts, ordered gestures, retries and the recorded results. The private fixture checked identities directly, including the actor and team. The verifier cannot inspect a deleted world. A different build or packet schedule can produce different callbacks.

## Results

All cases start with a fresh identified clockwork chestplate and a filled ordinary inventory. One non-op Survival player used a physical Project Table through real key and mouse input. The fixture created the station, module, barrels, platform, filler, pieces and payments. It moved test supplies into and out of the inventory only with the station closed. Dirt counts in the live receipts are physical items. Gear numbers on the server are units, max durability, copper paid and quartz paid. Preview, cost and change pairs are single/bulk. The observation hooks write synchronously and may affect timing.

| Case | Ordinary control | Accounted for |
| --- | --- | --- |
| one | Shift with one vacancy, close and restart | No charge. Original piece in slot 9 and two blocks in slot 10, 2,176 dirt on both sides of restart |
| merge | Same vacancy and 56 ingots | Four steps at 391, one unspent block and 57 ingots |
| two | Two vacancies | Four steps at 391 and one ingot |
| late | Split a filler stack after the quote, Shift, restore capacity and retry | Revisions 3 → 4 → 5. No payment while blocked. One result and one ingot after retry |
| full | Split the last vacancy away | Status 43, no change to the piece or payment. Restore a slot before closing |
| hotbar | Press 1 over the result with just hotbar slot 0 free | SWAP then full correction, state 6 → 7 at unchanged revision 4. Both original inputs retained |
| worn | Shift Apply with the chestplate equipped | Same worn identity at four steps, one ingot in the sole vacancy |
| single | Ordinary pickup with just one vacancy | One step at 344 on the cursor, eight ingots in the bag, one block left |

The first stopped disk check found one original unmodified piece, both blocks and all filler. The live records show the same addresses before and after restart. Final escrow contained eight distinct original identities with exact materials and gains. There was no loose stock at the observed checkpoints, no saved item in fixture chunk 50,20 and no forced chunks at either stop. The entity region was empty since before setup. The reader rejects any partial header, external stream or modified empty file.

Slot callbacks establish the attempted inputs. They do not establish that a withheld button action reached the server. The number-key trace includes the content correction. Equipped Apply is a button, with modifier state and server settlement observable here. The [separate GameTests](https://github.com/zekenaulty/Coppermine/blob/223ece952859ca87014980a0e333016bb78a33e3/coppermine/src/testmod/java/dev/zythis/coppermine/ToolmakingCapacityGameTests.java) exercise commit-time checks, action replay, the actual Belt destination, mixed repair change and compressed pistol payments. The live split after quote allows a refresh before clicking. Only the automated test forces a fill before that refresh.

## Reproduction

Follow the repository playtest skill and [baseline preparation and launch](https://github.com/zekenaulty/Coppermine/tree/7a297527194a34e99595b2bc9d497b8f0d6602c6/docs/evidence/armor-change-740/native#preparing-a-fresh-run) using this revision and the three Java sources here. Use only a new marked disposable export, local loopback, a private display, isolated input and a privately accepted EULA. Never point these files at played saves or shared installations. Keep private logs, credentials, markers, worlds and screenshots out of published evidence.

- Under `coppermine/src/main/java/dev/zythis/coppermine/` place NativeTrial.java at the root, Arrival740.java in client/ and QuotePackets740.java in mixin/client/. Append client.QuotePackets740 and client.QuoteClicks740 to the client list in coppermine.mixins.json. Copy join740.py, native740.py and disk749.py to the export root. Leave all captured receipts behind.
- Use Java 21, locked dependencies, English, stock bindings and MineClient Bridge 1.1.8+drag1 (`fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`). Use the newly measured jar hash. The observed instrumented runtime SHA-256 was `5f294fc4b70de58a3597fd06728dc1ba76585e40fd1a7d1307c0873a911ae7c0`.
- Prepare the quote profiles and permission markers as in the baseline. Use QA_Quote, flat seed 740750, port 25750, RCON 25751 and bridge 38750. Disable automatic equipment kit delivery before boot. The observed server config SHA-256 was `838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d`. Run a 3G server and 4G client, 1100×684. Confirm listeners belong to the two disposable processes.

At the title start `python3 -B join740.py A`. In a fresh Python process from the export root, run these once. Inspect each return before continuing. If interrupted, inspect the current state and stop safely. Never replay an uncertain command, stow an unaccounted case or issue settlement commands to recover an item.

```python
from native740 import *
one()
restart()
```

Wait for all dimensions saved and clean process exit. Run `python3 -B disk749.py before`. Leave the client running, click Back to Server List, relaunch only the same server with the same digest and run `python3 -B join740.py B`. Once joined, use a new Python process for the remaining controls. The stow operations move the observed non-filler stock into separate barrels after the outcomes have been checked.

```python
from native740 import *
returned()
for case in ("merge", "two", "late"):
    bulk(case)
    record(case + ".escrow", "stow")
begin("full")
full_result()
record("full.escrow", "stow")
hotbar()
record("hotbar.escrow", "stow")
worn()
record("worn.escrow", "stow")
single()
record("single.escrow", "stow")
stop()
```

After clean exit run `python3 -B disk749.py after`. In a separate private directory put verify.py beside copies of receipts/server.rows, receipts/before.json, receipts/saved.json and runs/qa-client-quote/arrival740/trace.rows. Check them before disposal. Quit the client and private display. Verify all three listeners closed, no surviving profile process and no fixture ticket. Dispose only of this marked scratch export after the sanitized checks.
