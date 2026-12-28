# Five tools in the field · #504

**Try the 64× cut first.** The brass rim is continuous and the survey receiver keeps
its aerial. The 128× items show more of the split grain and chipped slate when held
close. Keep those five as a separate resolution trial. The 64× version has the
cleaner control result in the rest of the scene.

### Test 28 · 64×

![Original survey lens, field bag, hammer, receiver and spring anklet](stock.png)

### Five new drawings · 64×

![Same lineup with the hand-painted contours retained at 64 pixels](paint64.png)

### Five new drawings · 128× over the 64× world

![Same scene with sharper cutouts and fine highlights on the slate and leather](paint128.png)

| [Chest and inventory at 64×](chest.png) | [Hammer in hand at 128×](held.png) | [Real drops at 128×](drop.png) |
| --- | --- | --- |
| ![The chest still has the field bag](chest.png) | ![First-person grip and head](held.png) | ![Five dropped items, mid-rotation](drop.png) |

## Why the old edges stepped

We screened 1,040 item PNGs in [the verified 64× build](../504-incremental/). For this
count, take only static, top-level items with binary alpha, a 16×16 source, a 64×64
output and a matching single-layer generated or handheld model. Exclude state frames,
overrides, shared references and inherited uses. Across 7,428 model files in the locked
providers the remaining 553 cutouts split as follows.

| Provider | Eligible items | Alpha identical to expanding each source texel to 4 × 4 |
| --- | ---: | ---: |
| Minecraft | 338 | 325 |
| Create | 81 | 80 |
| Coppermine | 134 | 134 |

This comparison tests only the outline. It says nothing about the originality of the
colours or whether a shape should be square. A script cannot establish every custom
renderer or whether an item is obtainable.

Count the interior transitions between opaque and clear neighbours on the hammer.
All 224 of 224 fell on a grid line of the source. Cutting the old painting along its
own contour gave 66 of 242 on that grid, but a dark spur remained on the lower grip.
Drawing a new hammer gave 56 of 232 at 64× and 59 of 466 at 128×. The remaining
steps follow the target texels. The counts measure alignment, not visual quality.

## Inputs and in-game checks

The [brief and commands](../../canvas-items.md) describe the two transparent originals.
We used the project hammer and clockwork chopper as references, then the new hammer
and project chopper for the other four. No third-party pack art went into the requests.
The hammer filled one 1,254-pixel square. The second square split into four 627-pixel
cells. Each rendered at 16, 32, 64 and 128 from the original. The handle opening held
6, 19, 72 and 290 clear pixels respectively. The anklet held 24, 105, 399 and 1,622.
Only 64 and 128 were checked in this client. Each overlay adds a header and five
replacement PNGs. The private drawings and test ZIPs stay outside the repository.

| Private input or result | SHA-256 |
| --- | --- |
| Rebuilt 64× baseline | `dbb2bd2ee8181d9a16fcc229250e69e6d16eba4cf367448703d075d804a83ca7` |
| Hammer | `14cf0de48048c77a79af9e38607e1043631ab5a7caecd79998fada7cc47f84f7` |
| Four-item sheet | `c6f8aedbfb3e297cac7e60dd23310809a79a012eb7753d27446b8a54da029b31` |
| Combined 64× overlay | `9f7b411948f932dc71a5463cb1e66e760d69195a993575d90dc1179953572eac` |
| Combined 128× overlay | `42bb481d4d60da61dfb61dd1076f887c583e01cdfe9f43e14906217f31ea91d6` |

Disposable 1.21.1 Superflat, seed 723, NeoForge 21.1.268 and Coppermine
`07fe98a8eb0a78afed4f3209a4eeaee169e362db`. Noon, clear, fixed light. Full 1280 × 720
frames, 70° vertical FOV, GUI scale 2, Mesa llvmpipe, four mip levels. Same 8192 × 4096
block atlas throughout these comparisons. Install the baseline above mod resources,
then the hammer and four-item overlays above it. No shaders or model changes. The flat
lineup uses full-bright GUI displays three blocks ahead of the camera. The hammer is
enlarged. Feet at (100.5, −60, 100.5), yaw and pitch zero. The drop view looks down
32°. We compared 66 samples of real drops per stack and chose a broadside hammer.
Initial spins vary even with the same tick offsets. These stills cannot establish motion quality.

All five source icons changed in the chest. In the player rows the legacy bag became a
work belt. With the 64× overlay the belt slot and empty backgrounds stayed pixel-identical.
The 128× run also changed 154 pixels on the empty light wall, 85 on the dark wall and
1,383 on the empty floor out of 921,600 each, plus some belt pixels. No belt or floor
art is in the ZIP. The cause is unconfirmed. This is a local comparison of five items.
It does not establish performance on another GPU or change supported pack sizes.
