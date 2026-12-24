# Rebindable grid gestures (#535)

`scenarios/grid_keys.py` in a McBotty client, single player, GUI scale 2.

| Build | Keys | Result |
| --- | --- | --- |
| A | Belt storage and Crafting grid both on Left Alt | `both-on-alt.json`: fill, one and other passed |
| B | Crafting grid on Y, Belt storage on its default | `grid-on-y.json`: the same three passed, and Alt-click no longer fills the grid |

Both are local builds of this change, made before it was rebased onto `2e855dd5`, so their commits aren't on GitHub. Build B has the merged code. The builds differ only in the binding's label, which was shortened because it ran into its button, and in a release test.

| Frame | Shows |
| --- | --- |
| `both-on-Alt-ingredient.webp`, `both-on-Alt-square.webp` | The hints name Alt for both gestures |
| `grid-on-Y-ingredient.webp`, `grid-on-Y-square.webp` | The hints name Y and Ctrl |
| `default-keys.webp` | With no saved key, the harness uses H, Curios keeps G, and the harness tooltip says H |
| `saved-keys.webp` | With G already saved, the harness keeps G and its tooltip says G |

Controls still marks some keys red. Create and FTB Ultimine also use Left Alt, and the harness shares X and V with vanilla and the Clockwork Chopper. None of these is Curios.

The pack's shipped defaults in `config/defaultoptions/keybindings.txt` replace the ones in code. Changing only the code left the harness on G in the first client run.
