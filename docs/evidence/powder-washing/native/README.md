# Powder and washing: native client review

The bounded native review passed. The client saved the disposable world, quit normally, and the runner exited with code **0**. No production or review-helper source changed during this run.

## Scope and source pin

The actual reviewed base was **`ae2330eaba71c94b374c1d22217e9d1414205ad7`**, with the uncommitted powder/washing implementation on `lumina/powder-washing-lines`. Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10 ran through the existing isolated Xorg/native-input workflow. The review used the owning player in the exact **Omni Tool Review** save with `copperline.omniReview=true`.

After the client exited, the parent agent integrated upstream PR54 at `0a4a611806ff95a4bc7aef3c35ea72b0c01134ae`. It verified that all 34 non-language task source files were byte-identical and that the language merge retained the 13 new UI keys alongside the upstream additions. This native record remains pinned to the earlier base. The final integrated compilation also matches all 40 reviewed refinery/control class files byte for byte; [reviewed-control-classes.sha256](reviewed-control-classes.sha256) records those hashes. A subsequent fast-forward incorporated PR #55 at `fafd86e24f0cc779e448451a3ecd827e6a2e9cfd`; all 48 other task/evidence files were unchanged and the 13 task language entries were preserved alongside the updated wire hint. The same forty class hashes match the final build. Final integrated server and release qualification is recorded separately in [validation.txt](../validation.txt) and [release.json](../release.json).

## Supplied fixture and actual inputs

The helper supplied one Advanced Refinery with a 32 RPM creative motor, 1,000 mB each of water and lava, a charged Solar Hearth, four fitted meshes, and finished drawer goods. It also supplied an ordinary Project Table and seven sticks for the cursor check. Server readback confirmed rotation, Kindled heat, both fluids and initialized stock before interaction began.

The helper only created the fixture, opened workstation views, resized the QA viewport and captured state. It did not dispatch route or side-setting actions. Route changes, the Products selection, Item sides navigation, cursor pickup/return, Workbench navigation and save/quit operations used real native mouse or keyboard events.

## Observed behavior

- Native clicks selected **Gravel wash → Sand crush → Sand wash → Gravel crush**. Every client route matched the server route. Each nondefault route appeared in serialized module state; Gravel crush correctly used the omitted/default representation.
- While seven sticks were on the cursor, the route selector was disabled. Clicking it left the route on Gravel crush and preserved all seven sticks. Returning the stack restored normal interaction.
- A native click selected **Products** on the refinery's front face. Both client and server reported `front=products`, while the other five faces remained Storage.
- The ordinary table reported `supportsProducts=false` and displayed exactly **Store, Input, Output and Off**.
- Normal dimensions were 1,280 × 800 physical pixels, or **427 × 267 logical pixels**. The compact fixture used 960 × 720 physical pixels, giving exactly **320 × 240 logical pixels** at GUI scale 3. The new Plant controls, compact five-role picker, Transfer card and player inventory fit their areas.
- An actual **Save and Quit to Title**, followed by reopening the same saved world, preserved **Gravel wash** and the front **Products** role. The reopened Plant and Workbench client menus matched the server state. The viewport was restored to normal size before the final save and exit.

### Retained screenshots

![Compact Plant route selector](screens/lines-plant-compact.png)

![Compact refinery Products side picker](screens/lines-products-compact.png)

![Ordinary table retains four side roles](screens/lines-ordinary-compact.png)

The existing FTB operator toolbar overlaps the upper-left station navigation in this cheats-enabled QA world at minimum width. It does not cover the new Plant controls, side picker, Transfer card or inventory. View-opening fixtures avoided that unrelated navigation overlay during compact checks; the actual route and Products controls were still clicked natively. No production change was made for this fixture limitation.

## Evidence and limits

[native-readbacks.json](native-readbacks.json) contains 14 compact paired client/server observations, including the four route changes, held cursor, three compact screens and reopened state. [native-inputs.json](native-inputs.json) contains the 16 acknowledged native event payloads used for the meaningful interactions and lifecycle transitions. [native-review.json](native-review.json) records dimensions, reviewed source hashes, source base and clean exit. [native-log-excerpt.txt](native-log-excerpt.txt) retains only fixture and save/exit lines from the run.

This pass verifies the placed refinery and ordinary-table frontends. Exact extraction, full-output backpressure, reservations and portable-host behavior belong to the separate server regression suite. Supplied machines and stock establish UI integration rather than Survival acquisition or production rates. The complete local log was `/workspace/scratch/75a1f54ef5f0/refinery-lines-native-client.log`; runner session 98896 exited normally, and no native client or Xorg process was left running by the runner.
