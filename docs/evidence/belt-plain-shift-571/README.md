# Shift-click on a Work Belt without a workbench (#571)

A real client in survival, wearing a Work Belt fitted with a Barrel Drawer only. E opens the belt's own supplies screen. Captured with [`belt_plain_shift.py`](../../../tools/mcbotty/scenarios/belt_plain_shift.py) on the build of `fc30a887`.

![Left: the tooltip on an oak log stack names Shift-click, Ctrl+Shift-click and Ctrl+Shift+double-click. Right: after storing, supplies hold 19 oak logs and 16 birch logs.](plain-belt.webp)

| Step | Main inventory | Hotbar | Supplies |
|---|---|---|---|
| Start | 20 oak, 14 birch | 6 oak, 20 stone, 2 birch | Empty |
| Shift-click 10 oak in the main inventory | 10 oak, 14 birch | 16 oak, 20 stone, 2 birch | Empty |
| Shift-click the hotbar's oak | 26 oak, 14 birch | 20 stone, 2 birch | Empty |
| Ctrl+Shift-click one oak stack | 7 oak, 14 birch | 20 stone, 2 birch | 19 oak |
| Ctrl+Shift+double-click birch | 7 oak | 20 stone | 19 oak, 16 birch |
| Shift-click the stored birch | 7 oak | 20 stone, 16 birch | 19 oak |

[`report.json`](report.json) has the player's counts for each step and the item types in supplies. The supply counts above come from the frame.

`belt_store_all.py` gave its expected counts on the same build, so the belt with a workbench still stores one stack, every match, and with a carried stack.

Not checked in a client: a rebound storage key on this screen, a held belt, and a second player. The key check is the same code the workbench uses.
