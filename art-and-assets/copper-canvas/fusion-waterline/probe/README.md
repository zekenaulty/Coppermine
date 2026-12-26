# Fusion waterline probe (#579)

A temporary pack, not for players. It asks which neighbouring water a visible cobblestone face can detect through
Fusion's block model modifiers (`fusion/model_modifiers/blocks`, `append_models` with `match_block` offsets), with no
Java. Each test lights a small square on cobblestone's north face, seen from the north:

| Square | Colour | Lit when |
|---|---|---|
| upper left | red | water directly in front (0, 0, -1) |
| upper right | lime | water in front of the block below (0, -1, -1): the face just above the waterline |
| lower left | blue | water in front of the block above (0, 1, -1) |
| lower right | yellow | water directly below (0, -1, 0) |
| middle | magenta | a waterlogged stone slab in front of the block below (0, -1, -1) |

McBotty's `scenarios/waterline.py` builds a cobblestone bank and fills and drains the pool in front of it.
