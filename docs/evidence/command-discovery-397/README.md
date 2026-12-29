# WorldEdit command discovery for [#397](https://github.com/zekenaulty/Coppermine/issues/397)

A player carrying the wand gets the same overview from either command root. The shape guide gives both cylinder names, the sizes in argument order, and a runnable example. The client suggested the names only while the wand was present.

| Check | Client evidence |
| --- | --- |
| Type `/we shape cy` without a wand | [Unknown command](without.png) |
| Give the player a WorldEdit Wand and submit each root | [Short name](overview.png) · [Long name](longname3.png) |
| Type `/we shape cy`, `/we shape py`, `/we help sh` | [cyl and cylinder](cyl.png) · [pyramid](pyramid.png) · [shapes](help3.png) |
| Submit `/we shape` | [Sizes and example](sizes.png) · [Expanded chat](pyramid.png) |
| Run the example at a fixed origin and undo | [Origin](origin3.png) · [192 blocks](example3.png) · [One undo, 192 blocks](undo3.png) |
| Remove the wand, wait for the command tree refresh and type the same prefix | [Unknown command again](removed3.png) |

The ordinary chat overlay shows the last ten lines here. Opening chat exposes the earlier lines for the arch, line and curve. [Frame records](frames.json) give action IDs, game ticks and SHA-256 values for the original captures.

## Reproduction

- Built the manual export from `5cb76ae5ecee9517769ff915279c53e8688ab97c` with Java 21. Coppermine 0.41.0 runtime SHA-256 `a79fc5fba1397ab2fb11a7ca29401748a630a25f6cf64dca425345a7267a47d0`. Export SHA-256 `1bac943263889b58d2f3aaad8cc224b12b7e1dfb611e4589aa74d0b8940dd742`.
- Staged with `check_demo_export.stage` and the pinned files. Minecraft 1.21.1, NeoForge 21.1.268, MineClient Bridge 1.1.8+drag1 in the disposable client only. Mesa llvmpipe, 854×480, GUI scale 2. Fresh Creative Superflat seed 397520, commands enabled, no other players.
- Test the command prefix before giving the wand. Use `/item replace entity @s hotbar.0 with coppermine:worldedit_wand`. Wait at least ten ticks. Open chat with T, clear the field, type each command or prefix, then use Enter to submit a command or Escape to dismiss suggestions.
- For the pictured example, stop random ticks, stand at `0.5 -60 -4.5` looking south at pitch −6°, then run `/we ctx origin set 0 -60 9`, `/we cyl stone_bricks 4 4 6 --hollow` and `/we undo`. Use `/clear @s coppermine:worldedit_wand`, wait for the command tree refresh and repeat the prefix.
- During the first attempt, the client retained unfinished chat text. This invalidated the help prefix and origin entry. The cylinder ran at the player and was undone. The captures marked 3 use a cleared field and confirmed origin. The earlier dirt patch visible before the example is outside its footprint. Both placement and undo counts are server messages. No claim of a full world comparison. The client saved and exited normally.

## Server checks

[Focused run excerpts](gametests.txt) compare the new assertions on `afa2c09d` with the patch in fresh GameTest worlds. The original dispatcher rejected bare `we` at position 2. The patched run passed all six tests. They cover the actual dispatcher for a permission-zero wand holder, the alias, topic and shape completions, missing-wand rejection, walls, both cylinder names, pyramids and undo.

Run the offline test profile with `runGameTestServer -PgameTests=directionallinethicknesstoplevelaliasesandhelpwork,linescurvesaliasesandhelprespectlimits,thewandunlocksworldedit,wallsandbothcylindernames,thepyramidcommandbuilds,pyramidrespectslimits`.

This checks command discovery in the shipped client and the focused server cases. It leaves the owner's assessment of shape sizes on a real build, wider command coverage and the separate wand progression discussion open.
