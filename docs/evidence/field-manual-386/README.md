# Millwright's Field Manual in a client (#386)

`tools/mcbotty/scenarios/field_manual.py` on main `a751dd72`, in a fresh "Coppermine Hub (multiplayer)" world (seed 386). The player is switched to survival, as a visitor would be. The craft is the one exception: it runs in Creative at a crafting table placed for it.

[pages.webp](pages.webp) shows the first and last page of each copy. Every one opens on "Page 1 of 41, THE MILLWRIGHT" and pages with Page Down to "Page 41 of 41, FIND THE NEXT PAGE".
- **starter**: the copy the Hub's welcome hands out on the first visit, used from the hotbar.
- **lectern**: the entrance lectern at (0, 64, 27), used with an empty hand.
- **guide**: a copy from `/coppermine guide`, after clearing the starter copy.
- **crafted**: a book and a copper ingot in a crafting table's grid, then shift-clicking the result.
- **rejoined**: the crafted copy again after Save and Quit and rejoining.

The starter copy also opens when used while aiming at the plaza floor.

[gallery-lecterns.webp](gallery-lecterns.webp) shows page 1 of the other five Hub lecterns, at (-20, 64, -15), (23, 64, -15), (-23, 64, 23), (23, 64, 23) and (14, 64, 12). Each opens a lectern screen on the same first page.

[report.json](report.json) records each copy's screen class and the held item's id, read back with `/data get`.

**Two notes on the test setup**
- **Creative operators can't open the lecterns.** Coppermine's own lectern reader skips Creative operators, so FTB Chunks' claim protection refuses them. Survival players are not affected.
- **The Hub blocks the Work Belt.** A survival player wearing the starter Work Belt can't open any inventory in the Hub. E opens nothing there, though it opens the belt in the Nether. This is why the craft runs in Creative. It's reported separately.
