# #400: the wrench preview against placement on a dedicated server

`tools/mcbotty/scenarios/wrench_preview.py`, unchanged, on a disposable, loopback, dedicated server, from a separate client with an operator in Creative. Both were built from main at `b50563fc` and ran in a cloud container. [The earlier run](../wrench-preview-400/README.md) was singleplayer.

| Reading | Result |
| --- | --- |
| Clicks that landed in the aimed region | 99 of 99 |
| Clicks where the preview's colour matched what the server did | 99 of 99 |
| Wrench mode: green, and the block turned | 49 |
| Wrench mode: amber or red, and the block stayed as it was | 9 amber, 23 red |
| Ctrl in Smart mode, compared with Wrench mode | The same preview and result on all 18 |
| Compared with the singleplayer run | The same colour and final block state on all 99 |

The clicks cover the nine regions of a side, top and bottom face on a furnace, an upright log and stairs.

[furnace-side.webp](furnace-side.webp) and [stairs-side.webp](stairs-side.webp) show each region's preview beside its result. [report.json](report.json) has every click. The connection was loopback, so this doesn't show how the preview feels with real network delay.
