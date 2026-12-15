# Equipment and heart checks

These captures use the Copperline demo client at 1280 × 800 with JEI and the
normal HUD enabled. Bench and HUD checks cover GUI scales 2 and 3.

## Project Table → Equipment

| Check | What the client showed |
| --- | --- |
| [Single upgrade at scale 2](bronze-scale-2.png) and [scale 3](bronze-scale-3.png) | Mining 2, three paid bronze units. The fourth costs three ingots, changes the core, unlocks Enduring and raises maximum durability from 253 to 509. |
| [Shift-click preview](batch-2.png) | Eight ingots in the slot cover two more units for six ingots. The total reaches five units and 521 durability. Two ingots remained after taking the result. |
| [Ctrl history](history-2.png) | Three bronze units have a combined weight of 2.44. The tool gains 73.2 durability before rounding and 0.122 speed. A Clockwork Blade activates the 0.488 damage contribution. |
| [Shift on a bronze ingot](material-2.png) | The source, three sets of gains, repeating prices and each core's requirements match the equipment quotes. |

Default pricing starts over for each material. A fourth unit has weight
0.512, so the bronze core result is `round(420 + 30 × 2.952) = 509`.
The next unit adds another 0.4096 of the initial bonus. The material map
sets blade and flintlock damage, protection and toughness per material.
Clockwork armor and the flintlock get twice the tool's material durability.

## Monster Fighting

| Check | What the client showed |
| --- | --- |
| [Extra Hearts](extra-hearts.png) | All five talents fit at scale 3. The whole-heart talent stops at 20/20. |
| [Heart Strength](heart-strength.png) | All three Combat masteries fit. Tier 2 holds 120 HP. The next tier adds 30 HP and costs 1,152 Combat XP. |
| [Red at scale 3](tier-0-scale-3.png) | 55/60 HP, with a T0 marker beside three vanilla heart rows. |
| [Cyan at scale 2](tier-1-scale-2.png) | 85/90 HP, one HP in the last occupied cyan heart, with armor above the third row. |
| [Violet at scale 3](tier-2-scale-3.png) | 117/120 HP, one HP in the final violet heart. |
| [Poison and absorption](status-scale-3.png) | The cyan T1 cue stays visible while poison changes the hearts. Absorption and armor have their own space above them. |

A survival player entered and returned from the arena at 85/90 HP with tier 1
and the Skills screen closed. Reopening a saved world preserved tier 2 and
117/120 HP. GameTests also exercised save/load, the death clone, repeated
migration, resets, external modifiers and refusal at the health limit.

## Coverage

All 218 tests passed in the focused NeoForge GameTest server run. They
cover skills, practice, material prices, caps,
fittings, item identity, packet replay, block change and placed and equipped
purchases. All eight arena protection tests passed separately on the integrated
server so the custom dimension and FTB managers were available. Quest generation
retained all 23 existing Toolmaker's Bench quest records and added three
optional checkmarks without dependencies or rewards.

The checks used the default pack. They did not cover every third-party
datapack, custom HUD, resource pack or multiplayer latency condition.
