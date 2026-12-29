# Copper & Canvas · 97 approved repairs and the reload investigation

## How to check the packs

Download the three ZIPs from [Test 0032](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0032) into one directory. Put the three Test 0033 ZIPs in another. Keep this evidence directory alongside its two siblings. Run the check with Python 3.11 or newer.

```sh
python3 verify.py /path/to/0032 /path/to/0033
```

[verify.py](verify.py) checks each old ZIP against its recorded SHA-256, rejects duplicate paths, and hashes every decompressed entry in both ZIPs. It requires 95 [workshop digests](../504-workshop/candidates.csv) and two [botanical digests](../504-botanical/measurements.json) per edition. The only new entry allowed is the double-barrel fitting. The only change allowed outside those 97 PNGs is the version in pack.mcmeta. That check includes the existing font files, animation timings and Clockwork Armor.

The pipeline at `45972d314e9044cdfe01f56d4139e3178c6ae653` reads [Snapshot 6](https://github.com/zekenaulty/Coppermine/pull/826) from the separate art history. The reviewed revision `b1268478` and its squash `dea7d380` both have tree `a73285ad15e982b7b65a80b0a978a69a78b3155b`. Each repair retains the three approved native resolutions, with the original painting left intact. The reader checks provider, metadata and underlying edition pixels before overriding an entry. A missing set in an older snapshot keeps the original pipeline. A partial or inconsistent set fails the build.

[Local production build](local.json) with the reviewed tree ran the ordinary packer, ZIP inspection, PNG audit and GUI atlas check for every edition. All 291 approved PNGs matched byte for byte. Each 16× ZIP comparison preserved 3,851 entries. The 32× and 64× comparisons each preserved 4,414. Each size added one fitting, replaced 96 PNGs and updated the version label. The separately resolved release recipe pins the merged art commit. These measurements precede publication.

## Font reload control

[Six real menu switches](menu.jpg) alternate 16× Test 0032 and the game with only mod resources, left to right and top to bottom. The initial load and all six switches ended with an empty last-font cache and readable labels. The 16× edition ships no font overrides. This test has no player and does not exercise connected search indexing. The [earlier 64× stock control](../504-workshop/reload-control.jpg) did reproduce intermittent black labels in a connected client.

## Coverage after defect correction

[scan.py](scan.py) reads a clean Coppermine checkout and the downloaded 0032 assets, including manifest.json and SHA256SUMS. Run `python3 scan.py CHECKOUT RELEASE_DIR` at `45972d31` with first-parent history for [this census](coverage.json). The nearest main revision before the timestamp in Snapshot 5 is a proxy for identifying additions. The direct comparison against the actual 0032 pipeline is separate. These counts measure paths and references. They cannot establish appearance, model fit or coverage of every runtime screen.

* The three 0032 ZIPs override all 189 Coppermine block PNGs and 313 of 314 item PNGs. The double-barrel fitting accounts for the difference. The new Blast Grate and Construction Blueprint reference eight existing textures across their models. Inspect orientation, surfaces and seams on the assembled models at each edition.
* The client has 32 menu constructor references. Two additional screens opened directly by client code, MillUpgradeScreen and SchematicScreen, use Java fills and no station kit. Inspect those first. Adopting the station treatment there requires client work. Recheck the changed CoordinatorScreen on main `d9e0bda7` as well.
* The 32× and 64× ZIPs supply 33 of 61 GUI PNGs and the station theme. The shared station illustrations come from the mod. The 16× ZIP inherits the mod UI. Check the active Project Table renderer through StationUi and StationArt before painting any standalone background with a similar name.

[Connected reload investigation and reproduction](font/README.md) · [Options comparison](font/options.png) · [Creative inventory](font/inventory.png) · [measurements](captures.json)

[Optional cooked cod](cod/README.md) has separate in-game checks and stays outside the release.

## Guarded 0033 client and fitted coats

After the timed comparison on 0031, the guarded release client ran the local 64× 0033 pack through six ordinary F3+T reloads with another fresh player. All five areas retained the original bright-pixel counts. The glyph message rendered. The same run switched and rolled back one-item overlays at 64×, 16× and 32×. All 15 font applications including startup ended with an empty last-set cache, no traced worker font access and no closed glyph use. See the release case in [captures.json](captures.json).

A second, uninstrumented run cold-started 16× at GUI scale 1. It checked the cod overlay and its rollback, then the three plain 0033 packs with a fitted saddle and corresponding bridle. The [front views](front.jpg) show three groups in 16×, 32× and 64× order. Each group contains chestnut, gray and donkey, bare above fitted. The [three-quarter views](angle.jpg) have the same coats across each row, with the three sizes top to bottom. The 16× front detail is softer, especially on the dark horse. The bridle pieces stay beside the muzzle. No new correction was applied.

To repeat, use seed 50433, a cyan backdrop, fixed noon, night vision, three tame stationary adults facing north, horse variants 2 and 5 and a donkey. Set their positions to (3.5, −60, 10.5), (7.5, −60, 10.5) and (11.5, −60, 10.5). For each, stand at the same x and y with z 8.2 and camera yaw 0, pitch 4. Use the horse.saddle equipment slot and verify SaddleItem after fitting. Compare the matching [muzzle interiors](tack.json) with [tack.py](tack.py). All nine interior crops matched byte for byte between equipped and bare, while each full frame differed. The crop intentionally excludes the lateral cheek fittings. This covers stationary adults without riders. It does not establish every coat, horse armor, marking, pose or shader combination.

## Additional checks on the release tree

[Four static entity sheets](tall/README.md) have isolated review overlays with in-game checks. They are separate from 0033. [Shared models and screens](kit/README.md) records the updated census, actual empty library, grate and blueprint views, and remaining follow-up.
