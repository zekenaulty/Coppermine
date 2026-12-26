# #397: dome and helix in a client

McBotty built each shape with its command in a disposable client running `2d83c24d`, in a cloud container with software rendering. The scene is `tools/mcbotty/scenarios/worldedit_dome_helix.py`.

[shapes.webp](shapes.webp), left to right and top to bottom:

| Frame | Shows |
| --- | --- |
| dome, dome-top | `dome 8 --hollow`: round from the side and from above, with no gaps |
| cut-dome | The same dome with its south half cut away: one block thick, open at the base |
| flat | `dome 9 6 4`, solid: longer east to west, four layers high |
| ramp, ramp-top | `helix 5 5 15 --hollow 2`: three even turns around an open well |
| stair | `helix 4 6 12 ccw`, solid: steps around a center post, turning the other way |
| tower, tower-up | The domed tower from `docs/worldedit.md`, cut open: the ramp follows the wall, and the dome sits flush on it. tower-up looks up from the floor |
| undone | After eight undos, every shape is gone |

[report.json](report.json) has the chat replies. Four undos report fewer blocks than were set, because the cutaways had already removed the rest.

This was singleplayer, and nobody walked the ramp: a GameTest checks that its steps join. The GameTests also cover limits, permissions and geometry.
