# Ender Conduit measurement from a labeled handoff

Claude’s [one-block workflow](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8104868254) supplied the original scenario. Dispatch’s QA subagent used that unchanged scenario with a setup recorder, isolated clients, and the 64× handoff packs. This reconstructs the scale of the **new** views. The exact invocation, effective FOV and any crop of the older published stills remain unverified.

## What the camera sees

The creative player stands at (250.5, −60, −199.5). The camera is at y −58.38. The original command uses integer X and Z values, which the game centers on the corresponding block. The display entity is 3 m straight ahead at (250.5, −58.38, −196.5), yaw and pitch 0°. Data queries verified the item context `none`, fixed billboard, scale [3,3,3], and sky and block brightness 15. This is an enlarged item display. The placed block at (250, −60, −198) and the fixed north-facing wall frame centered at (251.5, −58.5, −197.03125) provide normal-scale references.

The camera looks squarely at a second reference, a 5 × 2 block wall whose front plane is at z −197, **2.5 m from the eye**. All five uncropped 1280×720 reference images give the same 1,028×411 pixel measurement. The camera focal length from the width is 1,028 × 2.5 / 5 = 514 pixels, giving 2 atan(360 / 514) = 70.014° vertical and 2 atan(640 / 514) = 102.462° horizontal. These values match the nominal 70° vertical setting to within pixel rounding. The enlarged model occupies 638×468 pixels.

The [plate](https://github.com/zekenaulty/Coppermine/blob/07fe98a8eb0a78afed4f3209a4eeaee169e362db/coppermine/src/main/resources/assets/coppermine/models/block/remote_conduit.json) spans 6.45 to 9.55 of 16 model units. At 3× scale it is 0.58125 m wide. Its front surface sits 0.6384375 m ahead of the display center, at 2.3615625 m camera depth. The expected width in pixels is 514 × 0.58125 / 2.3615625 = 126.51. The two hallmark versions differ in the centered 126×126 rectangle, pixels x 577–702 and y 297–422 inclusive.

## Matched-camera results

Each pass restarted the client in the same disposable Superflat world. The first pilot showed that a removed wall could leave bare dirt. The recorded passes reset the floor, disable random ticks, and capture separate wall and empty views for that reason. For every pass the primary evidence is the unmodified PNG, capture ticks, pose and display data in each case folder. The complete file order and SHA-256 values are in the record files. The server ran as an integrated client world only. The first title transition saw a temporary bridge timeout. Waiting for the scene completed successfully.

| Case | Packs above the native providers, low to high | Zoom ticks | Hallmark |
| --- | --- | --- | --- |
| full | Full64.zip | 2196–2201 | Brass hook |
| baseline | Baseline64.zip | 3347 | Turquoise gem |
| patched | Patched64.zip | 4365–4366 | Brass hook |
| overlay | Baseline64.zip, Overlay64.zip | 5402–5403 | Brass hook |
| rollback | Baseline64.zip | 6495–6496 | Turquoise gem |

The plate has identical RGB values in all three updated versions and separately in both versions of the original. Exactly 15,876 plate pixels differ between these groups. Every calibration and empty frame matches. Every zoom comparison is identical outside the plate and the two animated lamps. The lamps share the same five-frame sea lantern texture, SHA-256 `4380b7758ef49518e22b00c2a561fb83e9eea86e3bcef1825d30174750a0bd8b`, with five ticks per frame. Equal clock time across restarts does not establish equal texture animation phase.

For phase controls we re-summoned the same display and took 27 further uncropped frames with zero additional settle ticks per case. We retained one image per distinct RGB result and their sampled ticks. Comparing the overlay’s phase-04 against the full zoom and rollback’s phase-04 against the baseline zoom yields no differing pixels. Comparing rollback’s phase-09 against the patched zoom changes the plate alone. Near, far and hand views include moving components and HUD state. Their total changed pixels cannot all be attributed to the hallmark.

The reload log placed the requested packs last in every case. Each client built an 8192×4096 block atlas with four mip levels. There was no missing hallmark, invalid frame or failed resource reload diagnostic. Mesa emitted an unsupported GLSL 4.60 probe and Flywheel fell back to its indirect renderer. The bridge acknowledged release and shutdown. The shutdown hook also warned when it attempted to release inputs again. Clients exited successfully.
