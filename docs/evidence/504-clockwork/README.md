# Clockwork armor · inventory icons

[Item study](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8138173040) · [Equipment stages](../../clockwork-equipment.md#five-visible-stages) · [Layer preflight](../../../scripts/art/armor_icons.py)

The helmet, breastplate, leggings and boots below all have the default copper core and Mark V training. The preview keeps the pointed guard and lit eyes readable, gives the chest a flywheel and carries its spoke pattern through the ankles. The character still wears the original equipment model.

### Test 28 · 64×

![Test 28 armor on a white wall](test28.png)

### Brass Kestrel · 64×

![Pointed helmet and dark blue articulated armor with brass ribs and teal lamps](kestrel64.png)

### Brass Kestrel · 128× icons on the 64× world

![The higher resolution gives the crown, faceplate and ankle drives finer edges](kestrel128.png)

### One durability remaining · same core and camera

![Lamps dim and fractures cross the shell and toes](worn.png)

## How the new icons fit

The drawings are original project work. A prior field kit supplied the material reference. Each stage has four transparent illustrations with the same pose, lighting and registration. Separate a grayscale core layer from each painting before applying the game's tint. Keep a neutral region on the faceguard, breastplate wings, knees and boot toes. Protect rivets, dark openings and straps. The larger plates change color with the Mark. A different core alone should recolor the reserved regions.

For each piece, use five fixed layers, five core layers and ten overlays. A grade replaces the preceding grade of the same fitting. Fit silver laminate ribs, teal lining bands and brass dampers in distinct areas shared by all five silhouettes. Use the final overlay for visible damage. A lens on one stage can occupy a hub on an earlier one. Check both before dimming it. Inspect the smallest slots after any change. A bright highlight in a large drawing can disappear between sample positions.

Keep the private sheets, ZIPs and reproduction inputs separate from public builds. Neither the resource pack nor the mod defaults change here. The [loader](../../../coppermine/src/main/java/dev/zythis/coppermine/client/ClockworkArmorItemModel.java) still uses the first fixed layer alone for particles. This can omit part of the metal face. Particle-only consumers were not exercised.

## Run the preflight

From the repository root with Python 3.10+, NumPy and Pillow, pass the small **icon overlay** with exactly the 80 registered PNGs and a format-34 pack header. Use a clean checkout of the target game version. The unit tests also run without a candidate pack.

```sh
python3 -B -m unittest scripts.art.armor_icons_test
python3 -B scripts/art/armor_icons.py --strict --size 64 "$ICONS64"
python3 -B scripts/art/armor_icons.py --strict --size 128 "$ICONS128"
```

Structural errors exit 2. Ordinary mode reports ties for investigation. Strict mode exits 1 on any pair of identical native or sampled states. An offset is the source pixel selected in each stride-sized square when reading a 16×16 view. The test tries each possible offset with both axes aligned across the icon.

For example, an earlier 128× preview lost the first laminate grade on a worn chestplate at offset (4, 6) of the 8×8 stride. The center check and full-size comparisons both passed. Moving the ends of the shoulder rails toward the sternum cleared all 193 sampled ties.

| Measured set | 64× | 128× |
| --- | ---: | ---: |
| Selections before tint | 880 | 880 |
| States across reachable rank and core combinations | 5,136 | 5,136 |
| Single fitting or wear changes | 11,496 | 11,496 |
| Offsets | 16 | 64 |
| Hidden changes over all offsets | 0 of 183,936 | 0 of 735,744 |
| Additional low-contrast check, no channel moved by 24 | 332 | 1,945 |

There were no identical native states or sampled pairs. The separate contrast diagnostic counts weak changes across offsets. Some marks remain subtle. The preflight models binary cutouts and multiplied color. It does not measure lighting, glint, depth, filtering or perceptual quality.

## In the client

![Chest and inventory show five tiers, cores, fittings and wear](slots.png)

Use the first four slots and the four after the center gap. From the top the chest shows I and II, III and IV, then V and worn V. The first two player rows pair cores with fittings, then fitted cores with worn fitted cores. The hotbar repeats I and V.

* Disposable Creative Superflat with Minecraft 1.21.1, NeoForge 21.1.268, [Coppermine 0.41.0](https://github.com/zekenaulty/Coppermine/commit/07fe98a8eb0a78afed4f3209a4eeaee169e362db), MineClient Bridge 1.1.8 at d825eb5 and McBotty. Software renderer llvmpipe, 1280×720, scale 2, vertical FOV 70°, midday, clear weather and no view bob. Display row in GUI context at scale 1.52 three meters from eye height against white or black concrete.
* Start the client separately with the [Test 28 rebuild](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8137684164) alone, each candidate above that base, then the base alone again. Check the actual loaded order. The observed block atlas stayed at 8192×4096 with four mip levels. Both candidates are item-only overlays.
* Set actual stack components for total training XP 0, 144, 576, 1,296 and 2,304. The contrasting cores use iron, diamond, netherite and bronze in equipment order. At Mark V compare three laminate, three lining, three dampers and a mix of one laminate and two each of lining and dampers. Repeat at one remaining durability. This bypasses earning upgrades. It does not test payment, saved gear migration or combat.
* Both candidates changed all 48 sampled 32×32 slots. Advancing a helmet damper from zero to three in consecutive steps changed 9, 13 and 12 pixels at 64× and 8, 10 and 11 at 128×. The values repeated across Marks III, IV and V. An unchanged repeat differed by zero.
* Inspect first-person holding, a fixed ground pose and a real dropped helmet independently. The broadest comparable drop pose came from 17 samples over 128 requested ticks. Each spawn rotates independently. Some observations were one tick off. Do not compare different angles as pixel matches.
* On the four armor stands, all 64× pixels matched the control. At 128×, 193 background pixels changed. The armor and stands had zero changed pixels against matched empty stages. Removing the overlay restored every sampled slot, equipped view and fixed ground control. The held view differed by at most one RGB level.

### At the smallest GUI scale

![Mark V helmet held horizontally while wearing the original equipment](hand.png)

Repeat at GUI scale 1, still at 1280×720. Inspect the original captures at full size. Each preview changed 24 of 24 occupied Work Belt slots and 48 of 48 occupied slots in the open chest screen. Move the damper through all four grades on a helmet in the same 16×16 slot, then repeat the final grade.

| Helmet at Marks III, IV and V | None → I | I → II | II → III | None → III | Unchanged repeat |
| --- | ---: | ---: | ---: | ---: | ---: |
| 64× pixels changed | 1 | 3 | 3 | 5 | 0 |
| 128× pixels changed | 1 | 2 | 2 | 5 | 0 |

The first damper step is easy to miss even with a strong color change. Use the tooltip to confirm the grade. The 128× item overlay gives finer detail in large views. It does little for this smallest slot.

In third person, use front view at pitch −11° and then −49°. The usual pose holds the helmet almost flat, edge toward the camera. From higher up, the face of each held icon is visible with the crown or top pointing toward the player. Compare against empty hands and the original game model in the same pose. Idle movement prevents exact pixel comparisons. The camera behind the player mostly hides the helmet.

### Private archive identifiers

| Comparison | SHA-256 |
| --- | --- |
| Test 28 64× | `dbb2bd2ee8181d9a16fcc229250e69e6d16eba4cf367448703d075d804a83ca7` |
| Kestrel 64× | `0f34483d1dd99ea06ce257e94023e0cfa2254c01fdda4a2b344a9e67a5810eb3` |
| Kestrel 128× | `58998a120918fe71b164f6050b1f1a511340cfe37c78791edaca9e2b678e55a4` |
