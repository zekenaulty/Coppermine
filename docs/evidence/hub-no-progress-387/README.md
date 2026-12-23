# Hub exhibits grant no progress; the same rigs outside the Hub do (#387)

`tools/mcbotty/scenarios/hub_no_progress.py`, run on `37a37a5f`, which has main's #387 gating (#408); the Hub and solar code are unchanged since. The world is a fresh "Coppermine Hub (multiplayer)" world, seed 387, switched to Expert with `/coppermine difficulty set expert` and reopened. `/coppermine difficulty` then reports "Industry • expert".

The facts read are the advancements every Hub-sensitive award goes through: `first_turn`, `geared_line`, `heavy_line`, `field_work`, `gear_train` and `solar_kindled`. Each was read with `execute if entity @s[advancements={…}]`.

[exhibits.webp](exhibits.webp): Hub exhibit on the left, its copy outside the Hub on the right. [omni-inspections.webp](omni-inspections.webp): the three Hub exhibits inspected with an Omni-Tool, the other tool #414 names.

| | Hub exhibit, survival visitor | Copy 100 blocks east, outside the claimed columns |
|---|---|---|
| Water wheel, crouch-use with copper, then with an Omni-Tool | "Hub exhibit · water wheel turning at 8 RPM", signs nothing; the Omni-Tool gets the same | "Water wheel witnessed at 8 RPM", signs `first_turn` |
| Stressometer, copper then Omni-Tool | "Hub exhibit · 256 RPM, 1024 SU from 4 working water wheels", signs nothing, with either | Two-stage gear train reading, signs `gear_train` and `geared_line` |
| Millstone, copper then Omni-Tool | "Hub exhibit · this millstone runs on its water mill and has milled a batch", signs nothing, with either | "Work for the works", signs `field_work` |
| Solar receiver, `blaze=kindled`, 9 of 9 panels | 60 s within its 24-block witness box: nothing. A visitor's hand use is stopped by the Hub's claim protection. With the visitor made its **owner** (`/data merge … {Owner:…}`) and 30 s more beside it: no Skyfire message, nothing signed | The clone carries the same owner. About 4 s after the visitor switched to survival, "Skyfire focused" signed `solar_kindled`: the same passive path the Hub refused |

**Facts:**
- **Before the Hub, after it, and after Save and Quit plus rejoining:** none held.
- **After the copies:** `first_turn`, `geared_line`, `field_work`, `gear_train` and `solar_kindled`. `heavy_line` needs four large wheels, and neither rig has any.
- **Quest toasts** ("Chalk on the rim", "Two figures on the dial", "Four times as fast", "Skyfire in the basin") appear only beside the copies.

**Why the owner.** The Hub's receiver has no owner, and a visitor's hand use never reaches it under claim protection. So the first two steps would pass even without the Hub guard (a Codex review of #495 caught this). Making the visitor its owner leaves only `HubContent.exhibit`, in `SolarThermalContent.passiveWitness` and `witnessIfKindled`, between them and the award. The copy outside the Hub, with the same owner, signs at once.

**About the copies.** `/clone` copies the flume's water without the current the wheels read, so the copied wheels first reported "Give the paddles a net water current". The scenario pours the copied flume's water again, clearing it and filling the source row, as a builder would.

**Not covered: other players.** This was one player. It doesn't cover an unrelated bystander or a teammate near someone else's Kindled receiver, or an owner in another dimension.
