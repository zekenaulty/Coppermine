# Fences and panes in generated buildings (#573)

One sky-island world, seed 573, generated twice: on main (`c1c6b16d`) and on the fix (`fc6d4375`). The same ground was
loaded on both servers, saved, and read back from the region files. "Unjoined" counts sides where two fences, or two
panes or bars, stand side by side and one doesn't join the other.

| World | Fences, panes and bars | Unjoined sides on main | On the fix |
| --- | --- | --- | --- |
| Overworld, six survey sites | 6,043 | 2,068 | 0 |
| The Underworks, 256 chunks | 10,664 | 3,678 | 0 |

No side joined open air in either build.

Left is main, right is the fix, from the same camera (`tools/mcbotty/scenarios/joined_blocks.py`):

![Windows of a survey village house](windows.jpg)
![Its porch railing](railing.jpg)
