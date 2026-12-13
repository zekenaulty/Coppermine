# Omni-Tool: a mechanism that grows with its owner

The Omni-Tool now has a slimmer, open-jaw silhouette, a dark inset grip, a swept
cutting beak, and small brass bearings. Its authored 32px hotbar icon and thin 3D
held model describe the same tool. Earned grades add visible collars, sleeves and
supporting hardware; fitted capabilities add their own working parts.

There is still one registered `mycraft:omni_tool`. Presentation parts are model
and texture resources, not inventory items, crafting ingredients or JEI entries.
Existing tool identities, materials, experience, treatments, names and
enchantments continue to drive the same item. No upgrade is awarded by this
visual change, and no appearance field is added to its saved components.

## What changes the shape

| Existing progression | Visible change |
| --- | --- |
| Common | Slim timber grip, copper collars, open multifunction head |
| Uncommon | Fitted steel grip sleeve and another collar |
| Rare | Braced neck, brass side link and inset grip detail |
| Very Rare | Open side guard and reinforced lower collar |
| Legendary | Second supporting rod and a finished pommel bearing |
| Engineering | Toothed ratchet around the head axle and jaw hardware |
| Geared Drive | Twin gear faces and an exposed connecting rod; subtle moving spokes |
| Honed I–II | A bright, sharpened cutting edge |
| Honed III–V | A slightly longer, refined bevel |
| Impact | A compact striking cap; Rare and later grades refine its housing |
| Counterbalance | A small weighted pommel |
| Saw Arbor | A fitted toothed wheel on the side of the head |
| Tilling / Shearing | Folded working blades along the neck |
| Worn out | Cracks and a damaged collar, retaining every earned fitting |

The five grades use the existing mastery-capped thresholds: 0, 5, 12, 22 and 35
combined function levels. Switching mode does not remove installed hardware.
Ordinary wrench behavior remains available on the base tool; the more elaborate
ratchet appears only when Engineering is actually installed. Impact currently
has one gameplay level: its refined housing is visual, not another damage tier.

Material tint still colors the working metal. Brass, grip, steel details and
bright edge highlights retain their own colors, so even a dark netherite core
keeps a legible outline. Enchantment glint and the vanilla durability bar remain
available. The drive's animation is cosmetic; it does not consume power or imply
that the tool is currently doing work.

## Rendering and compatibility

[`OmniToolAppearance`](../demo/src/main/java/dev/mycraft/copperline/OmniToolAppearance.java)
is a read-only projection of the existing components. Its bounded value excludes
UUID, name, exact experience, core color and entities. A creative/JEI example
can therefore be rendered without assigning it an identity or refreshing stats.

[`OmniToolItemModel`](../demo/src/main/java/dev/mycraft/copperline/client/OmniToolItemModel.java)
bakes sixteen reusable GUI/held part pairs when resources load. Immutable
perspective wrappers select the authored icon in GUI and physical geometry in
hands, item frames and dropped items. Each view keeps at most 256 immutable
appearance-to-pass selections; a resource reload creates a fresh model and
cache. No item stack or current perspective is retained in shared render state.

Optional GUI parts have a small, ordered depth offset. The four drive sprite
frames share the same alpha footprint; motion stays within the fixed outline.
The held drive uses a matching animated inset face under a physical axle and
teeth. This uses ordinary atlas animation and item passes, without an item block
entity renderer or per-item ticking system.

The old broken model resource and item predicate are retained for resource-pack
compatibility. The default model now assembles a broken overlay over the current
fittings instead of replacing an advanced tool with the original basic sprite.

## Authoring and verification

Original Copperline assets are generated with stock Python. Create's wrench
provided a reference for a thin mechanical tool with a separate visible gear;
no Create textures or model geometry were copied.

```bash
python scripts/art/omni_tool.py
python scripts/art/omni_tool.py --check
python scripts/metallurgy_tooling.py --check
python scripts/preview/render_omni.py docs/evidence/omni-tool/icon-study.png
```

The last command uses Pillow for a diagnostic plate. It composites the actual
authored GUI layers at enlarged and normal GUI scales; it is not an in-game
screenshot. The main art and metallurgy generators delegate to the same source
so regenerating assets cannot restore the previous sprite-only model.

Native tests cover uninitialized/legacy stacks, every grade boundary, the
post-mastery cap, real installed functions and combat treatments, independence
from mode and identity, worn state, serialization, and repair preserving the
tool's accumulated state. See the [review evidence](evidence/omni-tool/review.md)
for the verified run and native client captures.

The test-only `OmniToolPlayReview` helper supplies example tools in an explicitly
named disposable single-player world. Its XP and fittings are provided for
visual inspection; these captures do not claim a natural Survival playthrough.
The helper and all GameTests are excluded from the ordinary jar.
