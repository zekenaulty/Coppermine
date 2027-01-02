# Rotor Harness activation and its keys (#997)

Before: main `d0d3183f2c3f8aecbba6fc981fcd0c050b803ddf`. After: `d927544f7eec27dc1ffd02ce623729a13b4d5474`, jar SHA-256 `1267722d20b04104980b893b06d9140ddb77142db5e793e4e10c24cdf69962bd`. One disposable single-player client, a flat world, Survival, GUI scale 2 at 1280×720. The harness was given by command, already wound. Scenario: `tools/mcbotty/scenarios/harness_activation.py`.

| Check | Before | After |
| --- | --- | --- |
| Wound harness, default H | Engages, rises, descends, disengages | The same, and names the up, down and speed keys |
| None worn, unwound, nearly unwound, worn out, in water | One message for all five | [Each names its own next step](refusals.webp) |
| Riding | No answer | "Dismount before engaging" and nothing fires after the dismount |
| Engage saved as G, as before #535 | Curios opens. The rotor engages behind it | [Moves to H once and says so](key-moved.webp). H then engages |
| G chosen in Controls after that move | Not applicable | Kept after rejoining. [Chat names the clash](shared-key.webp) once a session |
| Harness G, Curios Ctrl+G | Not checked | Stays on G. G engages with no screen and no clash notice |
| Harness G, Curios G, H used by Golem Link | Not checked | Stays on G |
| Fresh install | H | H, with no message |
| Search Controls for "coppermine", "flight" or "fly" | Nothing of ours | [Our keys](search-coppermine.webp), 13 for "coppermine" |
| Tap V for less than a tick | Lost on the harness and the chopper. A hold works | [Both count](gears.webp), and no tap carries from one to the other |
| X in both flight modes | Works on the harness | Works on both |

Zeke's harness was on G, and he asked for H. The pack had shipped H since #535, but shipped defaults don't change saved controls. The three rows about G and fresh installs, apart from the clash notice, ran on `8f4b160acf1e5a0ea3b94dfed2f5c9d34f0b80b8`, jar SHA-256 `28120b73b1f45e6d113c1b92620c1c529689cd92ae20f04c26d972c1d2b2692c`.

Examiner's review found that the move and the notice also treated Ctrl+G as a clash. The Ctrl+G, H in use, plain G/G move, clash notice and later G checks ran on the correction, `cf229709c623ad4d432ce1b63772a66383d132bd`, jar SHA-256 `1413698848812fc1ac6cef9145c4a668cd01eae8793c438ff4bfd84d6ace69f3`, with phases `kept` and `shared`. The fresh install was not repeated on it.

In each picture the earlier state is on top, where both are shown. Before frames of the refusals are omitted because chat covers them.

Controlling 19.0.7 matches plain text against a key's own name and never its category, so "Coppermine Flight" could not be found.

**Not covered:** crafting, winding and equipping a harness by hand, a dedicated server, other GUI scales, and gliding. The half-second cooldown message is checked in `EquipmentGameTests` only. Crouch + fire in flight is unchanged.
