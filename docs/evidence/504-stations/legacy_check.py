"""Probe the old station passes with corrected source rows, without changing the pipeline."""
from io import BytesIO
from pathlib import Path
import sys
from zipfile import ZipFile

from PIL import Image
import plates


def probe(archive):
    swatches = [Image.new("RGB", (1, 1), "gray")]*9
    with ZipFile(archive) as overlay:
        for key in sorted(plates.INPUTS):
            data = overlay.read(plates.path(key))
            size = Image.open(BytesIO(data)).size
            row = {"Namespace": "coppermine", "Category": "gui", "Animated": "False",
                   "Texture": "gui/station/" + key, "Width": str(size[0]), "Height": str(size[1]),
                   "SHA-256": plates.digest(data)}
            module = plates.interface_materials if row["Texture"] in plates.PORTRAITS else plates.station_surfaces
            output, reason = module.render(row, data, None, swatches)
            print(key, module.__name__, "skipped" if output is None else "rendered", reason, sep="\t")


if __name__ == "__main__":
    probe(Path(sys.argv[1]))
