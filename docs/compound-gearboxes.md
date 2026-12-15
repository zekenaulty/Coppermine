# Compound Gearboxes

A Compound Gearbox packs a chain of ordinary large-to-small Create cogwheels into one andesite case. Each stage doubles speed. All six variants are ordinary crafting recipes, available as soon as you can make the component gears and an Andesite Casing.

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

## Craft and upgrade

Craft the first gearbox from **one Andesite Casing, one Large Cogwheel, one Cogwheel and two Shafts**. Craft each later tier from **the preceding gearbox, one Large Cogwheel, one Cogwheel and one Shaft**. The preceding case is consumed, retaining all of its paid stages in the result.

Existing **Mill Gear Stages** can replace the large cog, small cog and shaft in either recipe. A **Five-Stage Gear Train** or **Six-Stage Gear Train** combines directly with an Andesite Casing and one Shaft to make the matching gearbox. These routes cost the same underlying parts. JEI lists the recipes and an information page for every tier.

No brass, Precision Mechanism, drawing or quest completion is required. Create's Rotation Speed Controller still provides freely selected speeds and direction; a Compound Gearbox has a fixed mechanical ratio.

## Connect it

The two shaft connections are on opposite faces. **LOW** is the larger gray bearing marked **L**; **HIGH** is the smaller cyan bearing marked **H**. Drive LOW to multiply speed, or drive HIGH to reduce it. A five-stage case driven at 256 RPM on HIGH provides 8 RPM on LOW. Either side can connect directly to another gearbox, shaft, wheel or machine.

The block can face in any of the six directions. Use a Create Wrench on an end to swap LOW and HIGH, or on a side to rotate the axle. Crouch-wrench to pick it up. Engineer's Goggles show the ratio and the actual speed at both ends.

The gearbox adds **zero stress impact** and creates no capacity of its own. Faster machines still consume their usual stress at their new RPM. Four ordinary waterwheels still provide 1,024 SU through the five-stage case; four large waterwheels still provide 2,048 SU through the six-stage case at the pack defaults. Create handles overstress, incompatible drive directions, and attempts to exceed the server's configured maximum RPM.

For **The Millwright's Ledger**, put a Speedometer or Stressometer on the fast output and inspect it as usual. The gearbox remains part of the waterwheel network, so the existing wheel-count, water-power and speed requirements still apply. The quest does not require an exposed gear train.

## Omni Gearbox frame repair

The Omni Shaft Gearbox and Omni Gearshift Gearbox keep their six 1:1 shaft connections. Their frame rails now meet at clean joints, removing overlapping exterior corner faces that could flicker while the camera moves. This affects the static case geometry, including both redstone appearances; it does not change their gearing.

## Verification

See [the implementation and verification receipt](evidence/compound-gearboxes/README.md) for native kinetic checks, recipe coverage, build results and the limits of the visual check.
