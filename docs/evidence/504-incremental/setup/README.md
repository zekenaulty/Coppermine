# Ender Conduit camera setup for #665

This is a new, labeled reconstruction from Claude’s [versioned one-block scenario](https://github.com/zekenaulty/Coppermine/blob/30432d8d130202dd004e5efb1e27ecba0495702e/tools/mcbotty/scenarios/one_block.py). It cannot recover undocumented settings from the earlier stills. This exercise uses a dedicated client and a single new world. Keep other evaluations separate.

## Recreate a capture

Use a clean disposable McBotty profile per [the repository guide](https://github.com/zekenaulty/Coppermine/blob/07fe98a8eb0a78afed4f3209a4eeaee169e362db/tools/mcbotty/README.md). The bridge is the locally source-built 1.1.8 at `d825eb5eac204f25d0fc26a8b4c774247658ac0a`. No bridge patches are needed. Use the approved camera recording client, a free loopback port and unique profile name. Only the client uses the game directory. Do not reuse a played world. Do not accept a server EULA.

The 0.41.0 mod was locally compiled from `07fe98a8eb0a78afed4f3209a4eeaee169e362db`. The game files, build configuration, lockfiles and required bridge helpers are identical at `3b8de3bcc8043bb59a04a617e808f2a4aa375588`, which includes the recording scenario. Check out the scenario and its supporting modules together. The scenario file still has SHA-256 `924648d14a4f3613b2438e2aef1678e554b22ef9a7b82832baf0067ca7ec548e`. Minecraft Java 1.21.1, NeoForge 21.1.268, Java 21, no shader pack, Linux Mesa llvmpipe, 4 mip levels, view distance 6 and simulation distance 5. No third-party resource overlays beyond those in the labeled load record.

In a shell at the QA checkout, set `QA` to a unique short name, `PORT` to a free loopback port, `BRIDGE_JAR` to the built bridge, `SCENE` to the scenario file, `SETUP` to this directory, `OUT` to a new scratch directory and `DIGEST` to the local mod build digest staged with McBotty. Supply the ordered pack paths reported with the capture, lowest priority first. For example, the baseline-only run uses the first path. The two-pack run uses the baseline and then the overlay. Launch on a private display.

```sh
python3 tools/mcbotty/coppermine_client.py prepare "$QA" --bridge-jar "$BRIDGE_JAR" --port "$PORT"
cp "$SETUP/options.txt" "runs/qa-client-$QA/options.txt"
python3 tools/mcbotty/coppermine_client.py packs "$QA" "$BASELINE"
python3 tools/mcbotty/coppermine_client.py launch "$QA" "$DIGEST" --window 1280x720 --heap 5G --log "$OUT/client.log" --offline
```

While the launch shell remains open use a second shell. Use `--new-world` once per fresh profile. For subsequent passes close the disposable client, change its pack order using `packs`, and relaunch. Omit `--new-world` to reopen the same dedicated scene.

```sh
python3 tools/mcbotty/mcbotty.py --game-dir "runs/qa-client-$QA" --evidence "$OUT" wait-ready
python3 "$SETUP/record.py" --scenario "$SCENE" --game-dir "runs/qa-client-$QA" --evidence "$OUT" --new-world
python3 tools/mcbotty/mcbotty.py --game-dir "runs/qa-client-$QA" --evidence "$OUT" close
```

The recorder passes `--block coppermine:remote_conduit --item coppermine:remote_conduit --name conduit --zoom 3` to the original scenario. It uses the same game and evidence directories, records pose and lighting, toggles the HUD and adds two calibration images. Setup records use the filename suffix `-setup.json`. Never publish raw logs, actions, account fields, absolute local paths or credentials.

## Framing and controls

Use Creative Superflat seed 665, Overworld, daytime fixed at 6000 and clear weather. No weather or day cycle and no new mob spawning. Set random tick speed to 0, teleport to the shot, and set the floor from (247, −61, −201) to (253, −61, −196) to grass before each pass. This prevents a dirt patch under the removed wall. Command feedback is disabled until the zoom data check. First-person standing, empty hand except the hand view, no effects, stationary, no bobbing or dynamic FOV, FOV option 0.0 (70° vertical), GUI scale 2. No crop or resize. Each PNG covers the whole 1280 by 720 framebuffer. HUD hidden except for the held view. Minecraft centers the integer X and Z arguments in the scenario’s teleports. Every shot gets two additional game ticks after the scenario’s waits.

- The close and hand views start at feet (250.5, −60, −199.5), yaw 0°, pitch 15°, facing south. A stone wall spans x 249 through 251 at z −197, y −60 and −59. The placed block is at (250, −60, −198). A fixed north-facing item frame with the same item hangs next to it at (251, −59, −198). The two-block wall provides a known size. The scenario waits 2 seconds after placement and 1 second after selecting hotbar slot 1.
- The far view moves six blocks back to (250.5, −60, −205.5), yaw 0° and pitch 8°, and waits 1.5 seconds.
- The zoom view removes this setup. Feet are (250.5, −60, −199.5), yaw and pitch both 0°. The stationary camera is at eye height 1.62. A separate item display with default item context, zero yaw and pitch, brightness sky 15 and block 15, and a uniform 3× display transform is summoned at (250.5, −58.38, −196.5). Wait 2 seconds. This is model scaling. The selected FOV remains unchanged.
- For the calibration view the display is removed. At the same eye position, five concrete blocks across and two high occupy x 248 through 252, y −60 through −59, z −197. The first three columns are white and last two are black. The camera looks straight at the near plane 2.5 blocks from the eye. Capture after 2 seconds, clear the wall, wait 1 second and capture the empty view. Compare the reference and empty images at their original pixel dimensions.

For independent verification reconstruct the camera and expected size before reading any measurement script or prior findings. Use your references to report the effective field of view and explain the display's apparent size. Distinguish ordinary placement, an item in a frame, a held item and a scaled display. Record what cannot be inferred from the earlier screenshots.

## Reference input

Use the **single Full64.zip** in inputs.json as BASELINE, with no overlay for this setup check. Confirm its digest and that the reload log ends in the identified pack. The display entity’s default transform context is `none`, its billboard is `fixed` and its item is `coppermine:remote_conduit`. Verify the actual positions and entity state from your own run. If a client is unavailable, reconstruct the camera from the setup inputs, explicitly separating calculated predictions from live observations.

If repeating on an assigned existing disposable profile, first check that it is idle and has the prescribed marker and world, and omit the prepare and copy steps. Omit `--new-world` in that case. Keep the evidence output directory unique. New evaluators should create their own fresh profile where available.
