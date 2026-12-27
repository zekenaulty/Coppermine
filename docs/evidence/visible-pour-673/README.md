# Watching a Foundry pour

[Play the 33.5-second pour](pour.mp4) · [Build the Foundry](../../industrial-foundry.md) · [Server readings](pour.csv) · [Reproduce the run](../../../tools/mcbotty/scenarios/foundry_pour.py)

Both pictures look north from the same spot during a paid pour. The old controller glowed behind two walls. Now you can see the iron leave the ladle and enter the mold.

| Before · Form button | After · Smart Omni-Tool |
| --- | --- |
| [![Brick shell during travel](before.png)](before.png) | [![Ladle tipping toward the long mold](tipping.png)](tipping.png) |

## Read the machine from the aisle

| State | Look for |
| --- | --- |
| [Loose](loose.png) → [formed](formed.png) | The left rack, pivot and tank seat together. The missing right support had refused Form. The dry test needs one turn of the drive before pouring. |
| [Loaded](loaded.png) → [melting](melting.png) | Four iron blocks feed from the left. Watch the melt rise under the bands and the blue tank stay full. |
| [Pouring](tipping.png) → [heat cut](paused.png) | A redstone block under the hearth stops the stream and drops the red arm. The angle holds. At server ticks 6,592 and 6,704 the same charge had 64 heat receipts, 1,128 of 2,400 RPM-ticks and 1,000 mB. |
| [Quenching](quench.png) → [ready](ready.png) | Restoring the floor allows the remaining travel. The tank drains at 25 mB per tick. The right end lifts the plate. |
| [Collected](collected.png) | One use emptied the outlet. The player had one plate and an empty bucket. The mold stayed in the machine. |

In the CSV, `plate` counts the item ID in the server charge. During paid work that is the reserved result. It becomes collectible only at IDLE. Each image falls between server samples, which include the time taken to request and save it. In the silent clip, look for the interruption about 16 seconds in and the quench near 30 seconds. The capture uses the game window alone at normal speed, 1280 × 720, nominal 12 fps, minimal particles. It starts late in the melt and ends at the lifted plate. No audio device was used to judge the sound cues.

## What does gearing buy?

[Rear drive](geared-drive.png) · [Second pour readings](geared.csv) · [Earlier direct-drive timing](../industrial-foundry-613/timing.csv)

Keep the small water wheel. Fit a large cog behind the controller's pinion, one block higher and one to the side, with parallel axles. In the test the rear shaft at (40, −59, 39) connected to the pinion at (40, −59, 38), the large cog at (39, −58, 38) and the wheel at (39, −58, 37).

| Drive | Load | Measured tip | Quench | Approximate total at 20 TPS |
| --- | --- | --- | --- | --- |
| Direct, +8 RPM | 64 of 256 SU | ~300 ticks | ~40 ticks | 49 s |
| Geared, −16 RPM | 128 of 256 SU | 150 ticks | 40 ticks | 41 s |

On the geared trial, the first click left the charge staged. After confirming it was intact, a second click started the pour. The first active sample was tick 8,417. TIP began at 9,050, QUENCH at 9,200 and IDLE at 9,240. The measured interval was 823 ticks. The same mold made two plates from two paid charges. Gearing saves about 7½ seconds of travel. It leaves the heat requirement and quench unchanged. Neither comparison includes time spent walking, fueling, staging or waiting on the interrupted run.

## Reproduction

Use one disposable flat server and matching client per run, seed 613, Normal pack profile, Peaceful world, clear daylight fixed at 4,500. The fixture supplies the blocks and ingredients. The operator uses the Survival controls for formation, loading, pouring and collection. The south-facing controller sits at (40, −59, 40). Feet at (40.5, −59, 44.5), yaw 180°, pitch 8°, FOV 70°, GUI scale 2, HUD hidden. Use the scenario's default Smart route or pass `--form` to try the button.

| Run | Source | Matching client and server JAR SHA-256 |
| --- | --- | --- |
| Original aisle, button | `d26db8d9` | `8829905c774ba7c6008c6cc13881da068840d498b1e89ee37a475235b1fc1091` |
| Geared prototype | `3ce48b25` | `bd14bf16efdcff8dde2d9de7759895c290093289c32e1b050d84ee340df66e56` |
| Revised aisle, Smart and video | `81b03c4d` | `92d3bdba9949a0c8269a13f2bc5a92bb6ea9a783b4b8bec7c3eb0e8eb3c62f63` |
| Button watch before the display fix | `266e9b7a` | `91b428dc0ac4a3832e3cf0453d4b5bd90bec87bfedc44417a4cb4525330c2f9b` |
| Button watch after the fix | `c3da494e` | `eb32885126cbc75c7df6f4a6f889a0ec00d0c3523fe63f5a5b1e507032f44003` |

## Is Pour available when the player reaches for it?

Run the scenario with `--form --watch`. At steady heat, [four of 28 reads](widget-before.csv) found Pour disabled on the earlier build. [All 23 reads](widget-after.csv) over 360 game ticks found it enabled after the display fix. Each row reads the world time before sampling the widget. The panel accounts for the pending heat window. Actual work still needs a current heat receipt.

On the [second button run](button.csv) the cut held the ladle at 1,024 of 2,400 RPM-ticks from ticks 5,378 to 5,430. After restoring heat the [quench showed steam](steam.png). One plate came out, the bucket came back and the mold stayed in place. After collection Creative Ctrl+pick returned a block-entity item without disconnecting the client or disturbing the source. An authorized Creative copy retains the server data, including operator and mold. Ordinary scene updates omit those fields.
