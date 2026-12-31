# Compound Gearboxes

A Compound Gearbox packs a chain of ordinary large-to-small Create cogwheels into one andesite case. Each stage doubles speed. All six variants are Project Table plans. They open once you have built a real two-stage gear train and read it on a gauge (#268).

## Choose the ratio

| Gear stages | Fixed ratio | 8 RPM at LOW | 4 RPM at LOW | Total component cost |
| --- | --- | --- | --- | --- |
| 1 | 2:1 | 16 RPM | 8 RPM | 1 casing, 1 large cog, 1 small cog, 2 shafts |
| 2 | 4:1 | 32 RPM | 16 RPM | 1 casing, 2 large cogs, 2 small cogs, 3 shafts |
| 3 | 8:1 | 64 RPM | 32 RPM | 1 casing, 3 large cogs, 3 small cogs, 4 shafts |
| 4 | 16:1 | 128 RPM | 64 RPM | 1 casing, 4 large cogs, 4 small cogs, 5 shafts |
| 5 | 32:1 | 256 RPM | 128 RPM | 1 casing, 5 large cogs, 5 small cogs, 6 shafts |
| 6 | 64:1 | Exceeds the default cap | 256 RPM | 1 casing, 6 large cogs, 6 small cogs, 7 shafts |

RPM in the table is magnitude. Each meshing gear pair reverses rotation, so odd stage counts reverse the shaft's sign and even stage counts preserve it. The case follows this same convention in either direction.

## Open the plans

The case comes after the lesson. In **The Millwright's Ledger**, the card *Four times as fast* asks for two stages built in the open:

1. Drive a Large Cogwheel, **A**, from any source, such as a hand crank, a water wheel or a shaft.
2. Mesh a small Cogwheel, **B**, diagonally against A, with its Shaft parallel to A's. B turns twice as fast, the other way round.
3. Mount a second Large Cogwheel, **C**, on the same Shaft as B, the next block along. It turns at B's speed.
4. Mesh a small Cogwheel, **D**, diagonally against C. D turns four times as fast as A, the same way round.

Connect a Speedometer or Stressometer to D's Shaft. While it turns, crouch-use a copper ingot or a working Omni-Tool on the gauge. Coppermine follows Create's own drive path from the gauge back to its source. It records the lesson only when that path runs through A → B (−2×), B ═ C (1×) and C → D (−2×), with D at four times A's signed speed. These readings don't count:

- two cogs that only share a Shaft;
- a train driven from its small end, which slows down;
- a stopped or overstressed drive;
- a Compound Gearbox standing in for the cogs.

Hub exhibits give a reading but sign nothing. The lesson opens every Compound Gearbox plan, and the shop offers also need it.

Saves from before this gate keep the plans: anyone who had already crafted a Compound Gearbox gets the lesson when they next log in. Placed and carried gearboxes are unchanged.

## Fabricate and upgrade

Fabricate the first gearbox at a Project Table from **one Andesite Casing, one Large Cogwheel, one Cogwheel and two Shafts**. Fabricate each later tier from **the preceding gearbox, one Large Cogwheel, one Cogwheel and one Shaft**. The preceding case is consumed, retaining all of its paid stages in the result.

Existing **Mill Gear Stages** can replace the large cog, small cog and shaft in either recipe. A **Five-Stage Gear Train** or **Six-Stage Gear Train** combines directly with an Andesite Casing and one Shaft to make the matching gearbox. These routes cost the same underlying parts. The Easy, Expert and Extreme profiles keep their own part counts, such as the Mill Bushing on Expert. JEI lists every plan under Machine Integration and has an information page for every tier.

No brass or Precision Mechanism is required. Create's Rotation Speed Controller still provides freely selected speeds and direction; a Compound Gearbox has a fixed mechanical ratio.

## Connect it

The two shaft connections are on opposite faces. **LOW** is the larger gray bearing marked **L**; **HIGH** is the smaller cyan bearing marked **H**. Drive LOW to multiply speed, or drive HIGH to reduce it. A five-stage case driven at 256 RPM on HIGH provides 8 RPM on LOW. Either side can connect directly to another gearbox, shaft, wheel or machine.

**Turn it in place.** Stand upright with a working [Omni-Tool](metallurgy-and-tooling.md#the-omni-tool) in **Wrench** mode or hold **Ctrl**. The green **After turn** line shows the next axis and both ends. Right-click a side to change the axis or an end to swap LOW and HIGH. If both ends are covered, click the same side twice to swap them. The drive stops briefly between clicks.

For a Pressing House speed boost, face **LOW** toward the wheel and **HIGH** toward the lower cog. On a 2× case with an 8 RPM wheel, the press should run at 16 RPM. If it runs at 4 RPM, swap the ends. Engineer's Goggles show the actual speeds.

A Create Wrench can also turn the case. To pick it up intact with the Omni-Tool, fit **Engineering** first and crouch-use in Wrench mode.

The gearbox adds **zero stress impact** and creates no capacity of its own. Faster machines still consume their usual stress at their new RPM. Four ordinary waterwheels still provide 1,024 SU through the five-stage case; four large waterwheels still provide 2,048 SU through the six-stage case at the pack defaults. Create handles overstress, incompatible drive directions, and attempts to exceed the server's configured maximum RPM.

For **The Millwright's Ledger**, put a Speedometer or Stressometer on the fast output and inspect it as usual. The gearbox remains part of the waterwheel network, so the existing wheel-count, water-power and speed requirements still apply. The quest does not require an exposed gear train.

## Omni Gearbox frame repair

The Omni Shaft Gearbox and Omni Gearshift Gearbox keep their six 1:1 shaft connections. Their frame rails now meet at clean joints, removing overlapping exterior corner faces that could flicker while the camera moves. This affects the static case geometry, including both redstone appearances; it does not change their gearing.

## Verification

See [the implementation and verification receipt](evidence/compound-gearboxes/README.md) for native kinetic checks, recipe coverage, build results and the limits of the visual check.
