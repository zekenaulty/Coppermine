# Crouch + fire in flight (#997)

Revision `3cc745a4d355e60f9b2f0b526068cbe281876c6b`, jar SHA-256 `228c648deafbb2cd4d4a36e6189545bc55ffc604b9b71f1ef760daf7a67ad873`. One disposable single-player client, a flat world, Survival, default keys. The gun, harness and Chopper were given by command. Scenario: `tools/mcbotty/scenarios/firearm_bosses.py --phase flight`. Before is [the same scenario for #998](../solar-firearms-998/README.md#in-flight).

| | Before | After |
| --- | --- | --- |
| On foot, crouch-click, two loaded | Both barrels | Both barrels, 109.8 damage |
| Chopper, the same | Dismounts, both fire while falling | [Both barrels](chopper.webp), 109.8 damage, still aboard after letting go |
| Rotor Harness, the same | One barrel | [Both barrels](harness.webp), 109.8 damage, height unchanged at -54.06 |
| Load both barrels aloft | Not checked | Works in both, still flying |
| Chopper, hold crouch without using the gun | Dismounts at once | Stays aboard and [says how to climb out](climb-out.webp). Letting go climbs out |
| Chopper, crouch with bare hands | Dismounts at once | The same |
| Harness, hold crouch without using the gun | Height unchanged | The same |

`ChopperGameTests` also covers an offhand gun, a pull during the cooldown, an empty pull, putting the gun away mid-crouch, a single barrel, a plain pistol, a Clockwork Magazine pistol and another vehicle.

**Not covered:** a dedicated server, the toggle setting for crouch, a rebound crouch key on this revision, solar rays on this revision, and crouching while the harness is moving.
