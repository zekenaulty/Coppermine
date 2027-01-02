# Rotor Harness activation and its keys (#997)

Before: main `d0d3183f2c3f8aecbba6fc981fcd0c050b803ddf`. After: `d927544f7eec27dc1ffd02ce623729a13b4d5474`, jar SHA-256 `1267722d20b04104980b893b06d9140ddb77142db5e793e4e10c24cdf69962bd`. One disposable single-player client, a flat world, Survival, GUI scale 2 at 1280×720. The harness was given by command, already wound. Scenario: `tools/mcbotty/scenarios/harness_activation.py`.

| Check | Before | After |
| --- | --- | --- |
| Wound harness, default H | Engages, rises, descends, disengages | The same, and names the up, down and speed keys |
| None worn, unwound, nearly unwound, worn out, in water | One message for all five | [Each names its own next step](refusals.webp) |
| Riding | No answer | "Dismount before engaging" and nothing fires after the dismount |
| Engage saved as G, as before #535 | Curios opens. The rotor engages behind it | The same, and [chat names the clash](shared-key.webp) once a session |
| Search Controls for "coppermine", "flight" or "fly" | Nothing of ours | [Our keys](search-coppermine.webp), 13 for "coppermine" |
| Tap V for less than a tick | Lost on the harness and the chopper. A hold works | [Both count](gears.webp), and no tap carries from one to the other |
| X in both flight modes | Works on the harness | Works on both |

In each picture the earlier state is on top, where both are shown. Before frames of the refusals are omitted because chat covers them.

Controlling 19.0.7 matches plain text against a key's own name and never its category, so "Coppermine Flight" could not be found.

**Not covered:** crafting, winding and equipping a harness by hand, a dedicated server, other GUI scales, gliding, and which of these causes Zeke met. The half-second cooldown message is checked in `EquipmentGameTests` only. Crouch + fire in flight is unchanged.
