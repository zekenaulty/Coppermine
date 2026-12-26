# Fusion waterline pilot (#579)

Moss at the waterline on cobblestone, using only resource-pack files and the Fusion mod the game ships. The result
and the rule are in `../notes/seams.md` ("Fusion waterline pilot").

- `probe/` is the temporary marker pack that found which neighbours a face can see. It isn't for players.
- The accent pack is built, not kept here. From `scripts/`:

      PYTHONPATH=. python -m art.waterline OUT --edition EDITION_FOLDER_OR_ZIP --zip ZIP

  Put it above the main edition (and Varied Surfaces) in the game's pack list.
- McBotty's `scenarios/waterline.py` builds the test bank and runs the water states.
