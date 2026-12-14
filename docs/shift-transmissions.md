# Compact direction controls

Copperline 0.34.0 adds three Create-compatible transmission blocks. They keep the same RPM and stress capacity through the transmission. The combined cases use the shaft arrangement of an ordinary Create gearbox.

| Block | Without redstone | With redstone | Recipe |
| --- | --- | --- | --- |
| Inverted Gearshift | Reverses rotation through a straight shaft | Passes rotation normally | Create Gearshift + Redstone Torch |
| Gearshift Gearbox | Ordinary Create gearbox behavior | Reverses its outputs relative to that behavior | Create Gearshift + Create Gearbox |
| Inverted Gearshift Gearbox | Reversed gearbox outputs | Ordinary Create gearbox behavior | Inverted Gearshift + Create Gearbox |

You can also craft the inverted gearbox from a Gearshift Gearbox and a Redstone Torch. Either Create gearbox item, horizontal or vertical, is accepted as the gearbox component. JEI lists each recipe.

**Copperline 0.34.1 adds dedicated Vertical Gearshift Gearbox and Vertical Inverted Gearshift Gearbox items.** Put either horizontal combined gearbox by itself in a crafting grid to convert it to the upright item. Put the upright item in the grid to convert back. No extra parts are consumed. Recipes using Create's Vertical Gearbox component now return the upright combined item directly.

Use the inverted versions anywhere you currently leave a lever permanently on. They still accept redstone if you later need to switch direction. The cyan marks identify the versions that reverse by default. The red gearshift panel shows when the internal reversing stage is engaged.

## Turning a corner

For a compact change in **speed**, use a [Compound Gearbox](compound-gearboxes.md). Its two opposite shaft ports provide fixed ratios from 2:1 through 64:1. The direction controls on this page remain 1:1.

**Omni Shaft Gearbox** exposes a shaft on every face. Craft it from two Create Gearboxes. Power one face to drive the other five at 1:1. Add a Create Gearshift to make an **Omni Gearshift Gearbox**. A redstone signal reverses its outputs. Both use the same Create rotation convention as the planar cases. Up, down and the four horizontal directions are available from either item.

The horizontal gearbox items begin with four horizontal shaft connections. The vertical items begin with up, down and two opposing horizontal connections. They align to a nearby horizontal shaft, or to the direction you face when there is no clear shaft to follow. Put power into any connected face. The other three can drive the next run, including a right-angle turn. A Create Wrench can still rotate either form. The two faces perpendicular to the selected plane have no shaft.

Mining or picking an upright gearbox returns its vertical item. Wrenching it into the horizontal plane makes it drop the horizontal item instead. The normal and inverted versions retain their respective redstone behavior in both orientations.

A gearbox redirects shaft power between belt runs. Each belt run still connects its pulleys in a straight line. These compact cases remove the separate gearbox, gearshift and permanent lever from the drive layout.

Output signs follow Create's gearbox convention. A corner shaft can have a different numeric sign from a straight shaft even when its belt moves the way you expect. The inverted version flips every outgoing port relative to the ordinary case. The input shaft keeps its source rotation.

## Support evidence

The native suite compares every valid source face in all three planes with a real Create gearshift and gearbox assembly. It checks unpowered, powered and unpowered again. Separate checks use a real Create Wrench, craft the component recipes, and confirm that vertical cases drop their own item.

The client screenshot uses supplied parts in a disposable world. [The verification receipt](evidence/shift-transmissions-receipt.txt) records the suite and released pack results.

![Three compact direction controls running in Minecraft](evidence/transmissions-idle-034.png)

The [0.34.1 receipt](evidence/vertical-transmissions-receipt.txt) records 214 passing native tests and a successful exported-pack boot. Both upright items were placed through actual client/server item use on the disposable workshop.

![Dedicated upright gearbox items placed in Minecraft](evidence/vertical-transmissions-0341.png)
