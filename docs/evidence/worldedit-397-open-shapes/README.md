# #397: frustum, arch and torus in a client

McBotty built each shape with its command in a disposable client running `2630c9e`, in a cloud container with software rendering. The scene is `tools/mcbotty/scenarios/worldedit_open_shapes.py`.

[shapes.webp](shapes.webp), left to right and top to bottom:

| Frame | Shows |
| --- | --- |
| chimney | `frustum 5 2 14 --hollow`: an even taper |
| cooling, cooling-top, cooling-inside | The cooling tower from `docs/worldedit.md`, two hollow frustums. Its waist joins without a gap, it's round from above, and both ends are open |
| bridge, bridge-oblique | `arch 8 7 5 north --thickness 2`, with a plank deck added by hand. The span is clear |
| gate | `torus 7 1 z`: upright, resting on the ground as the docs' example places it |
| rings, rings-top | `torus 6 2` solid, and the same with `--hollow`, half of it cut away |
| cut-tube | The cut end of the hollow torus: a closed wall around an empty tube |
| undone | After seven undos, every shape is gone. The planks weren't part of the edits |

[report.json](report.json) has the chat replies. The hollow torus set 464 blocks and its undo reports 220, because the cutaway had already removed the other 244.

This was singleplayer. The GameTests cover limits, permissions and geometry.
