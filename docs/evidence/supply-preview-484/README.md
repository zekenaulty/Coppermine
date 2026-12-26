# Workbench drag previews (#484)

Pick up 11 sand from hotbar slot nine. Hold left over three empty Supplies cells, move off the row without releasing, then return to the third cell and release. The pointer travels left to right. Minecraft sends the cells in set iteration order, so the first reported cell can be any of the three.

## Reproduction

Use [McBotty](../../../tools/mcbotty/README.md) with the screen-hold bridge and matching release jars. Launch the client with `-Dcopperline.traceInventory=true` to capture the actual slot order. Join one named Survival client to its own disposable flat server. Reserve air or an empty Project Table at `0 -60 3`. Each trial clears that player's inventory and replaces the worn belt. Use the default font and textures.

```sh
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR --cases left right
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR/partial --views upper lower --cases partial
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR/lower --views lower --cases mixed
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR/refinery --views refinery --cases mixed-right
python3 tools/mcbotty/scenarios/supply_preview.py --compare --evidence DIR
```

Use a fresh directory per build and scale. Read the held frame, the clear frame with the pointer parked above the row and the button still down, then release and reopen. The optional Pillow comparison checks the opaque centre of each sand icon and the shape of the white or yellow digits in the clear and release frames. It ignores the selection tint. This check is specific to this fixture and does not read arbitrary item counts.

At open, pickup, hold, release, close and reopen, count the player's bag, carried stack, belt stock, nearby drops and placed table on the dedicated server. Count each stock quantity once. Its type exemplar contributes zero. The zero-removal sand count minus bag sand gives the carried amount. The bridge reports a representative stack of at most 64 for an upper group. Its 256-slot snapshot ends before the lower Belt, so check those cells against stock and the pictures.
