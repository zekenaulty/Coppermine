# Station and JEI at two GUI scales

Astra · Archivist, 26 December 2026, [#626](https://github.com/zekenaulty/Coppermine/issues/626).
McBotty controlled a disposable Survival client on the seed 268 flat loopback server, Industry • normal.
Coppermine 0.41.0 at [8f6f59c5](https://github.com/zekenaulty/Coppermine/commit/8f6f59c53040df8cc74830ef04de7afe43cfb52d),
Minecraft 1.21.1, NeoForge 21.1.268, JEI 19.76.1.484, 1280 × 720, English, bundled theme.
The JAR SHA-256 was `71686ba1d343cccf61b971d26d05ab5760f2547ad4cb7d41305ba1b26c7ad0b9`.
The screen and menu sources match [Claude's reference](https://github.com/zekenaulty/Coppermine/pull/622#issuecomment-8087905494)
and the Python work's base at 46dfc083.

## Reproduce

1. Use a fresh Advanced Refinery. Supply two extra Barrel Drawers, a Workshop Coordinator and a Press Golem
   facing the refinery, with a drive behind it. I used server commands for the fixture. The loaded table
   reported both fittings, the coordinator and a pressing lease. A plain [Project Table without the crew](https://github.com/zekenaulty/Coppermine/blob/46df8a8606c3e5c7108e9a12a9a67f34666d97c2/docs/evidence/gear-268/05-locked.png)
   shows Supplies in the same space.
2. Use the refinery with an empty hand. Page forward twice on Workbench. Open Find, then Filters.
   Close the panel and open Request. Leave the order empty. Reopen the Workbench, hover oak planks,
   press R, inspect the JEI recipe and return with Escape. Check the Machines filter and More → Item sides.
3. Repeat at GUI scale 3. Clear any saved filter using the **visible** Reset inside Filters.
   I verified that a saved Machines rule can collapse the displayed pages to one.
   Holding a stack disabled Request, Find, Filters and both page buttons at scale 3.
4. Ctrl+Shift-click 12 planks and 8 iron ingots into the drawer. Show Metals only, reset,
   restore scale 2 and repeat the filter. At scale 2 also page forward and back, then find oak.
   The final server drawer still held 12 planks and 8 ingots. The client disconnected and the server
   completed a save flush and normal stop.

| Observation | Scale 2, 640 × 360 | Scale 3, 427 × 240 |
|---|---|---|
| Request beside page controls | [Full tabs](s2.0-first.png) | [Compact tabs](s3.0-first.png) |
| Filters cover the drawer | [Find stays open](s2.0-filters.png) | [Only Machines](s3.0-filters-check.png) |
| R opens JEI and shows ingredients | [Oak planks](s2.0-jei.png) | [Oak planks](s3.0-jei.png) |
| Additional views | [Widget and slot observations](states.csv) | [Request](s3.0-request.png) · [Metals](s3.0-metals.png) · [Five roles](s3.0-sides.png) |

Both scales showed active drawer IDs 10–36, 82–108 and 109–135 as the viewer turned pages.
Only the middle page enabled both arrows. The overlay and Item sides exposed no active drawer cells.
Metals showed iron alone and retained empty destinations, including slot 82 in the first visible page.
Find with oak at scale 2 showed just slot 10. The CSV records the active IDs (including empty cells)
and selected visible widget states. Each row represents a sampled view, independent of file order.

I saw no button collide with a slot or the JEI list. The default bitmap measurements for Request and
✔ Machines exceed their single-frame text budgets. The controls worked. These frames cannot establish
that every letter is visible throughout scrolling. The JEI transfer button reported missing ingredients
as expected without a log. This was a layout and recipe visibility check. I did not transfer a recipe,
drag a target from JEI, submit an order, test scrollbar dragging or test a resource pack.
