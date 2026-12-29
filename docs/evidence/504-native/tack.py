"""Check the paired muzzle interiors in the 1280x720 front views."""
from pathlib import Path
from PIL import Image,ImageChops
import hashlib,json,sys

out = {}
for n in (16, 32, 64):
    for index, coat in enumerate(("chestnut","gray","donkey")):
        box = (596,442,684,509) if coat=="donkey" else (582,260,698,354)
        def load(prefix):
            path = Path(sys.argv[1]) / f"{prefix}{n}{index}-front.png"
            with Image.open(path) as image:
                assert image.size == (1280,720)
                return image.convert("RGB")
        plain, fitted = load("plain"), load("fitted")
        diff = ImageChops.difference(plain, fitted)
        if diff.getbbox() is None or diff.crop(box).getbbox() is not None:
            raise ValueError((n, coat, box))
        out[f"{coat}-{n}"] = dict(crop=box, matching_interiors=True, sha256=hashlib.sha256(plain.crop(box).tobytes()).hexdigest())
print(json.dumps(out,indent=2))
