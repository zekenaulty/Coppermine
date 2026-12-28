# Copper & Canvas · A field guide to the workshop

**Keep the shape a player recognizes. Let the brushwork tell them what it’s made of.**
Look at the door beside the planks. Both have the same long, warm grain. At the hinge the
line becomes heavy enough to show the weight of iron against wood.

Each pair shows the **game on the left** and **Test 28 at 64× on the right**.
The first six subjects follow [Lumina’s first three studies](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-7991906500)
and [the second three](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-7992027685).
Zeke approved those studies and the shared direction. These are Claude’s later pack textures.
The cogwheel and wrench are flat model layouts. Judge the teeth and the grip on the assembled models.

![Planks, door, copper ore, gearbox, cogwheel, lit furnace, pickaxe, bread, apple, wrench, book and diamond compared with Test 28](studies.png)

## Borrow a material

![Sixteen material pairs showing timber, forged metal, slate, copper, machine casings, brick, bark, wool, clay, gold, sand, netherrack, end stone, redstone and ice](materials.png)

| Look for | Carry into the next texture | Check in play |
| --- | --- | --- |
| [Honey oak](../materials/honey_oak.json) and [bark](../materials/bark.json) | Let thin strokes split around a knot. Open up the grain on a broad floor. Follow the trunk vertically on bark. | Tile a wall. A single memorable knot can make a visible grid. |
| [Slate](../materials/slate.json) and [copper](../materials/copper.json) | Keep cool, angular beds intact through the ore. Put peach glints on exposed copper and reserve turquoise for seams. | Stand back until the small lines disappear. The ore should still read against plain slate. |
| [Iron](../materials/forged_iron.json) and [brass](../materials/brass.json) | Separate cool grey planes from warm brass rims. Spend the strongest ink at joints and the brightest wear on the handled edge. | Compare adjacent casings, then turn the shaft. Keep holes, axles and moving edges clear. |
| [Wool](../materials/wool.json) and [clay](../materials/fired_clay.json) | Let the fibres cast soft broken shadows. Keep the fired surface broad and quiet. | Check a whole room in daylight and shade. Leave space for machinery to stand out. |

## Write a face brief

Start with the approved [version 2 style](../styles/copper-canvas.json), then the
[technical profile](../profiles.json), material, family and object. These reusable additions
describe a particular surface. Keep the private illustration separate. Mention an attached
reference only when that image is supplied and permitted.

> **[Oak planks](../descriptions/minecraft/block/oak_planks.json)** · Run the grain along the boards.
> Split a few fine ink lines around one small knot. Keep a long, quiet stretch of honey colour.
> Carry the seams cleanly across both edges of the tile.

> **[Gearbox](../descriptions/create/block/gearbox.json)** · Preserve the square opening and shaft
> centre exactly where the layout puts them. Seat the dark collar against planed wood.
> Catch a thin cool highlight on each bolt head. Leave the middle of each board quiet.

> **[Deepslate copper ore](../descriptions/minecraft/block/deepslate_copper_ore.json)** · Break the
> slate along short wedge-shaped beds. Set warm copper into a few clustered fractures.
> Leave the surrounding stone close enough to the plain tile to disappear into a wall.

## Check the result

For a held tool, follow the [transparent item brief](../../../docs/canvas-items.md). Paint the
outer contour as carefully as the grain. Check where a player's hand will meet the grip, where
two overlapping parts need a darker join and which openings must stay clear even at 16×.

Inspect a single face at game size, a repeated surface and the assembled object from play distance.
For an animation, watch at normal speed through the loop boundary. The images here show a single
square per texture and cannot establish timing. Compare [the workshop gallery](../../../docs/evidence/504-gallery-test-28/)
and [test a single change offline](../../../docs/canvas-patches.md) before considering more painting.

### Recreate the plates

Use [verified inputs](../../../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md)
for Test 28. The code pin is `f59803ec59b2669362ad728771b82bac112e4b43` and the
[corrected snapshot 4](https://github.com/zekenaulty/Coppermine/pull/726) pin is
`1768af80bb2ef52b5fddf30041f21e68f72f2830`. Build the 64× edition with the name
`Test 28`. In the checkout containing [Claude’s recovered script](../../../scripts/art/style_plates.py),
provide the same Minecraft 1.21.1 client and locked mods, including Create 6.0.10.
Use Pillow 13.0.0 and a new output directory.

```sh
python3 scripts/art/style_plates.py --zip "$PACK64" --out "$PLATES"
```

Require **16 of 16** materials and **12 of 12** studies and items. The script skips absent entries.
There are 28 positions with oak planks repeated. In this rebuild Minecraft supplied 23 left-hand
images and Create supplied five. These plates are comparison evidence. See the [source log](../source-log/families.csv)
for terms and replacement flags before reusing art.
