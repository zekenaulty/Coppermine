# A furnace's compressed fuel reserve, visible in play (#379)

`tools/mcbotty/scenarios/fuel_reserve_jade.py`, run on `ecbaccff` (#511). Superflat world, seed 379, creative. This answers the owner's clarity remark: the reserve and the return of unused fuel were hard to see in play.

[frames.webp](frames.webp):
- **1× Compressed Charcoal (9 charcoal).** Its tooltip ends with "Furnace fuel: burns one Charcoal at a time. The furnace keeps the rest in reserve and drops it if broken."
- **1× Compressed Block of Iron.** No fuel line, since iron doesn't burn.
- **Jade on a furnace that took the charcoal block.** It shows "Fuel reserve: 8 × Charcoal" and "Breaking the furnace returns the unused fuel."
- **Jade on a furnace lit by plain charcoal.** No reserve lines.

[report.json](report.json): `/data get` read the first furnace's reserve as `units: 8L, base: "minecraft:charcoal"`, and found none on the second.

The first run of this check found a bug before merge. Jade needs a config name for each provider, and without one a development client threw on every screen it opened. #511 adds the name, and its GameTest checks it.
