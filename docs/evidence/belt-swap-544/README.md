# Swapping the worn belt (#544)

McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player. `belt_notices.py` passed all five of its checks on `8e33b0bd`. That commit was later rebased onto main as `740e00cd` with the same change.

`swap.webp`, left: a starter belt on the cursor was clicked onto the worn refinery belt, with that belt's Workbench open. The Workbench closed, and Minecraft's inventory opened with the refinery belt on the cursor. Right: the starter belt is now worn, and its own empty screen opens. The refinery belt is in the hotbar.

Swapping again put the refinery belt back on, and its Workbench opened as before. One spare belt was in the bag after each swap.

- **GameTest:** `anotherBeltOnTheCursorSwapsWithTheWornOne` covers five belt screens, a placed table and Curse of Binding, and checks both belts' contents.
- **Not checked:** networked play. The swap at a placed station was only checked by the GameTest.
