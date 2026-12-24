# On/off buttons name the action (#548)

McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player, on `684bacd6`. `toggle_labels.py` passed 6 of 6 rows: two screens opened, and four buttons were each clicked on and off again.

| Screen | Before | Now | State shown by |
| --- | --- | --- | --- |
| Engines | Bank on / Bank off | Stop bank / Start bank | "Bank off", or the bank's SU |
| Conduit, shaft | Shaft on / Shaft off | Cut shaft / Link shaft | Lit while linked; tooltip |
| Conduit, face | Open / Closed | Close / Open | Icon, lit while open; tooltip |
| Companion | Garden, Mine, Compress + on / off | Stop / Start + garden, mining, packing | Lit while on |

`labels.webp` shows the conduit with its face open and closed, the stopped engine bank, and the companion packing.

**Left as they were:** switches named for a setting that light up while on (**Magnet 10m**, the refinery's lanes, **To block** and **From block**), and buttons that show the chosen mode (**Allow** / **Deny**, **Copper** / **Clear**, **Dir +**). The magnet's button has no room for an action and its range, so its tooltip now says what a click does.

**Not checked:** clicking the companion's garden and mining buttons, which need fittings. They were grey here, and share their label code with packing. The magnet tooltip, other GUI scales and networked play weren't checked either.
