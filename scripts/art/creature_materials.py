"""Coppermine's creatures in the pack's painted materials (#504): one painted sheet, no paint per creature.

The golems, the crews' trims, the dungeon bestiary, the work belt and the clockwork armour are banks of flat material
cells, which the mod's renderers sample cube by cube. Each cell keeps the mod's colour and takes the relief of a
seamless swatch, as the earlier collection did (art/crew_materials.py, reviewed against these exact layouts). The
swatches are this pack's own: nine `tile` cells painted on one sheet (plans/creature-materials.json), in the old
sheet's order, which the layouts index.

- Material banks (the chopper, the bestiary, the work belt, the clockwork armour) stay the game's size in every
  edition: each cell takes its swatch fitted to the cell.
- The slag warden's trim, worn over the iron golem, stays the game's size too.
- The assembly golem and the marksman's and axeman's trims are built at four times the game's size (the 64x
  edition), the assembly golem with its studs, back gears and visor, then resized for other editions: box-averaged
  below 64x, enlarged pixel for pixel above it (an upscale). No renderer draws assembly_golem.png at present (the
  golem blocks use the bench golem's renderer), so it is built but not seen.

Left as the mod draws it (checked in game, Dec 26, scenarios/creatures.py): the bench golem. Its renderer tints white
cells per material and samples each cube from a texel or two, so the grain is finer than a texel on screen, and
it only dulled the lens rims' white glint. A source whose bytes changed since its layout was reviewed is left too.
"""
import hashlib

import numpy as np
from PIL import Image

from art import crew_materials
from art.collection_render import materialize

PREFIX = "copper_canvas:material/"
# The old Workshop sheet's order: the layouts index swatches by position.
SWATCHES = ("copper", "brass", "steel", "iron", "wood", "leather", "teal", "fabric", "stone")
# Each creature's reviewed source, by sha256 prefix: the earlier collection's.
REVIEWED = {f"coppermine:{name}": digest for (namespace, name), digest in crew_materials._REVIEWED.items()
            if namespace == "coppermine" and not name.startswith("entity/zombie_villager/")}
NATIVE_FITTED = {"coppermine:entity/slag_warden"}
FITTED_SCALE = 4  # the earlier collection's 64x masters, which the assembly golem's details are placed on


def swatches(library):
    """The nine painted swatches as PIL images, or None until every one has a master."""
    paths = [library.master_path(PREFIX + name) for name in SWATCHES]
    if not all(path.is_file() for path in paths):
        return None
    return [Image.open(path).convert("RGB") for path in paths]


def reviewed(resource, data):
    """Whether DATA (the source's bytes) is the layout reviewed for RESOURCE."""
    want = REVIEWED.get(resource)
    return want is not None and hashlib.sha256(data).hexdigest().startswith(want)


def creature(resource, source, swatch_images, size):
    """RESOURCE's texture in the painted materials for the SIZE edition (16 for the game's own size)."""
    name = resource.split(":", 1)[1]
    source = source.convert("RGBA")
    if name in crew_materials._BANKS:
        return crew_materials._bank(source, crew_materials._BANKS[name], swatch_images)
    if resource in NATIVE_FITTED:
        return materialize(source, source.size, swatch_images, atlas=True)
    side = source.width
    master = materialize(source, (side * FITTED_SCALE, source.height * FITTED_SCALE), swatch_images, atlas=True)
    if name == "entity/assembly_golem":
        master = crew_materials._assembly(master, source)
    width, height = source.width * size // 16, source.height * size // 16
    if (width, height) == master.size:
        return master
    resample = Image.Resampling.BOX if width < master.width else Image.Resampling.NEAREST
    art = master.resize((width, height), resample)
    alpha = np.asarray(source.getchannel("A").resize((width, height), Image.Resampling.NEAREST))
    rgba = np.array(art)
    rgba[..., 3] = alpha  # the game's cut-out, texel for texel
    rgba[alpha == 0, :3] = 0
    return Image.fromarray(rgba, "RGBA")


def creatures(sources, library, size):
    """{resource: image} for every reviewed creature, once the swatches are painted."""
    swatch_images = swatches(library)
    if swatch_images is None:
        return {}
    made = {}
    for resource in REVIEWED:
        data = sources.read(resource) if sources.has(resource) else None
        if data is None or not reviewed(resource, data):
            continue
        made[resource] = creature(resource, sources.image(resource), swatch_images, size)
    return made
