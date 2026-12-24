# #250: page turns without the wait

McBotty timed a survival player at a Project Table on a dedicated server, with a relay adding 0 or 200 ms to each round trip. "Before" is main at `b50563fc`; "after" adds the page-turn change. Both ran in a cloud container with software rendering, from `tools/mcbotty/scenarios/click_latency.py`.

Median of five, in milliseconds from input to the first frame that shows a change:

| Action | Before, 0 | Before, 200 | After, 0 | After, 200 |
| --- | --- | --- | --- | --- |
| Turn the drawer page | 65 | **256** | 22 | **19** |
| Alt-click a log into the grid | 64 | 254 | 65 | 238 |
| Take the crafting result | 67 | 256 | 64 | 234 |
| Pick up or put down (four kinds) | 25–28 | 24–28 | 22–27 | 19–22 |
| Shift-click (both ways) | 27 | 25 | 23–26 | 21–22 |

Page turns no longer wait for the server. Alt-click and the crafting result still do.

In each run the player also made 72 rapid clicks, page turns included, while a hopper fed the table. Every item was still there afterwards, and the client showed what the server held.

If the server refuses a turn, the client goes back to the server's page after two seconds. A GameTest covers the refusal; nobody has seen it in a client.

[report.json](report.json) has every reading. In the "before" runs `sand_fed_during` used an earlier measure that counted only sand still in the drawer; the hopper was feeding then too.
