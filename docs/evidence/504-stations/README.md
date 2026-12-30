# Copper & Canvas · Station illustration review

The brass pipe under the Work Belt drawers is the top of the valve assembly. It travels with the illustration. It also appears in Reserves and Refinery Overflow. The lamp and the return pipe at the top of the drawers were sitting at the bottom of the drafting table.

![Work Belt, original at left and candidate at right](supplies.png)

[Six paired portraits](portraits.png) · [Station views](stations.jpg) · [Equipment, skills and tools](work.jpg) · [Connections and orders](connections.jpg)

## Which resource wins

I compared the 27 loose station PNGs in the 0.41.0 client with the corresponding files on [main at e42f02c6](https://github.com/zekenaulty/Coppermine/tree/e42f02c62b7bc5ec2a26d690468cb0be1c0aed46). All 27 match byte for byte. [Inventory](inventory.tsv) lists the hashes and the client references. The 16×, 32× and 64× ZIPs from [Test 0033](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0033) contain no station entries. The client supplies them. StationArt draws the square portrait and a centered crop for rectangles. StationUi adds parchment to backgrounds. The optional glints and level meter render over the portrait.

Reassembling the last nine PNGs in StationArt order exposes the original slicing problem. This is a reconstruction from the shipped files. The original unsliced painting was unavailable.

| Column | First cell | Second cell | Last cell |
|---|---|---|---|
| 1 | Table keeps 181 rows | Drawer recovers 11 rows from Table and keeps its first 170 | Ports recovers 22 rows from Drawer and keeps all 192 |
| 2 | Tooling keeps 180 | Coordinator recovers 12 from Tooling and keeps 170 | Watch recovers 22 from Coordinator and keeps 192 |
| 3 | Grid keeps 180 | Navigation recovers 12 from Grid and keeps 170 | Parchment stays unchanged |

Two existing art modules already record the six cut positions. A footer-only treatment would still lose the lamp, pipes, valve and watch crown. [The offline builder](plates.py) uses those source pins and existing trim primitives, then checks the packaged bytes. It keeps 1,514 rows of original RGB art exactly once across eight outputs. The only excluded strip is the 22 rows of paper at the foot of Navigation. The full-sized shared parchment is untouched. The first six squares use existing trim in their 10–12 spare rows. Ports and Watch use 214×214 with 11 repeated edge columns per side to preserve the entire 192×214 subject and keep circular features round. All editions use the same native GUI pixels.

## Reproduce offline

Use the review branch with Python 3.11, Pillow and NumPy. Point JAR at the released client mod from definition 88e181dc5563f3c211fdd163ac29f32ddfa80a6a, SHA-256 5395553bf7577c27c165f5f890e4fac3447b0122849fd9126cc19b5652de48b9. PACKS holds the three official ZIPs. Use absolute input paths and a fresh output directory.

```sh
export PYTHONPATH="$PWD/scripts"
export JAR=/path/to/coppermine-0.41.0.jar
export PACKS=/path/to/test-0033
python3 -m unittest discover -s scripts -p 'station_surfaces_test.py'
python3 -m unittest discover -s scripts -p 'interface_materials_test.py'
python3 -m unittest discover -s scripts -p 'canvas_patch_test.py'
python3 -m unittest discover -s scripts -p 'station_layout_test.py'
cd docs/evidence/504-stations
python3 -m unittest -v test_plates
python3 plates.py "$JAR" "$PACKS" /tmp/station-review > /tmp/station-proof.json
diff -u verify.json /tmp/station-proof.json
```

[Verification manifest](verify.json) pins every input plate, output PNG, pack and review ZIP. Each overlay adds only the eight station resources and carries over its matching pack metadata. Use the filename to distinguish it in the chooser. Extract the outer review bundle, put one matching inner ZIP above the matching Test 0033 ZIP in a disposable client, then remove it to roll back. No mod, menu, font, release or production pack was changed.

## In the client

I used a disposable local McBotty world with the released NeoForge 21.1.268 build at 2560×1440. Test 0033 is the initial selection in each edition. Each test adds its matching overlay through Resource Packs, reloads, reopens the views, then disables the overlay and reloads again. The log confirms each stack. The stock column in the full-screen pairs is the return to Test 0033 after disabling the overlay. The crops above use real client captures. The avatar, mouse position, chat, glints and world behind the GUI can vary.

[Three scales and the compact conduit map](scales.png) · [Frame measurements](frames.json) · [Offline comparison](check_frames.py)

- **64×, GUI 5** at 512×288 logical pixels. Seventeen paired views cover Supplies, Workbench, Reserves, Refinery Overflow, Refinery Fluids, Production, Craft grid, Equipment, Skills, Omni functions, Maintenance, Item sides, Channels, Kiln sides, worker order policy, Table Fluids and the wide Conduit map. Check the worker in Until depleted & clear, since a counted order displays a different illustration. The worn gear panel and navigation rail also use the shared artwork.
- **32×, GUI 4** at 640×360 logical pixels. Supplies uses a 60×60 GUI portrait here and at GUI 5.
- **16×, GUI 6** at 427×240 logical pixels. The compact Supplies portrait shrinks to 36×36 and the conduit map uses a separate 46×46 rendering. I also switched from the map to Samples. The native 16× interface and font are intentional. The 16× validator reserves the original station and sprite kits.

The checker projects GUI coordinates onto the physical window and compares the client image against both providers. It scores RGB channels where the predictions differ by at least 16, excluding ties at exact texel boundaries. A match is within 7 levels. The level meter hides the lower edge on Workbench and Item sides, so only the upper 72% is sampled there. On Workbench this leaves identical predictions. The ZIP and row checks cover the hidden repair. Background-only uses such as Skills and Omni functions were inspected visually. These checks cover the actual stack and the listed views. They do not certify every window size, mod combination, language or the multiplayer state in the original report.

All 40 frames with distinguishing samples agreed with their expected provider on at least 96.1% of those channels. For Supplies with the overlay enabled the results were 98.96% at GUI 4, 98.94% at GUI 5 and 96.14% at GUI 6. The other three measured frames are the Workbench control with its meter. Four recovery tests and 29 existing station, interface, patch and layout tests passed. The client returned successfully after saving and closing. The test bridge logged a held-input release timeout during shutdown after Minecraft stopped. No reload failed.

From this directory, with the previous output still available, recheck six pairs and the four rollback comparisons directly from the included lossless crops.

```sh
python3 check_frames.py --sheet "$JAR" /tmp/station-review
python3 legacy_check.py /tmp/station-review/CC-Station-64x.zip
```

## Integration after acceptance

The second command exercises the old GUI processors with the proposed artwork as input. Both interface portraits and four station crops are skipped because the source pins changed. The valves and watch are skipped because the old dimensions are fixed at 192×192. This checks the modules directly. A full release build remains untested.

I recommend correcting the eight source plates in the mod so the base game and all three pack editions inherit the same fix. Teach both GUI processors to recognize the approved output hashes and dimensions as complete, keep the original source hashes for older snapshots, and fail closed on unexpected changes. Recheck the final winning provider and real reload in all three packs before a release. This evidence branch leaves that decision to review.

## Approved integration in [#835](https://github.com/zekenaulty/Coppermine/pull/835)

[Packaged client](packaged.jpg) · [frame results](integrated.json) · [verify a JAR](check_jar.py)

Tested head `3b6f8a18457fafdc550be6af6812fa21d91bc04b` on `a24a4f520cbf5f30526d557dd630aa750b84b1db`. Local Coppermine 0.41.0 JAR SHA-256 `ce53335a5cf3732a03514de9a874dadac756959b63ff9431ac877be5c4e45a33`. Run the following with the old mod JAR, the new mod JAR and the directory of stock ZIPs. Use Python 3.11+ with assertions enabled.

```sh
python3 check_jar.py "$JAR" /path/to/new/coppermine-0.41.0.jar "$PACKS"
```

The eight PNGs came directly from the reviewed ZIPs. Both legacy processors preserve them byte for byte across 16×, 32× and 64×. The released prior JAR still takes the historical paths. A focused verification with the refreshed dimensions and source hashes passed the native layer checks for all 24 outputs. No Test 0033 ZIP changed.

In a new disposable client world the log showed only one stock Copper & Canvas ZIP at a time and no review overlays. Reopened all 17 views listed above at 64× GUI 5, reloaded to 32× GUI 4, then 16× GUI 6. Repeated Supplies on both and the compact map and Samples at 6. The same sampling method compared the actual previous and integrated JARs directly. All 15 distinguishing frames scored at least 96.67% for the integrated artwork. The additional Workbench control still hides the bottom trim. Supplies scored 99.03%, 98.84% and 96.67% in that run order. Minecraft saved and exited. The test bridge logged its input release timeout after client shutdown. The QA profile was restored.
