# The Clockmaker’s bench

Make your first **Precision Mechanism** in a [Tier II pressing house](workshop-tiers.md). The water wheel can run the original press and a single Deployer at the same time. You supply the parts by hand. Later, the Mechanical Assembly Golem can take over this job.

Shift + right-click the original Mechanical Press with your Omni-Tool in Smart mode and choose **Clockmaker**. Check each layer and open **How to** for the working sequence. **Workshop** returns to the main plan. This optional page leaves your tier and any current guide in place. You can keep the bench through Tier V or skip it entirely.

## Gather two sets of parts

| For the bench | For each attempt |
| --- | --- |
| 1 Deployer, 1 Depot and 1 Lever | 1 Gold Ingot to press into a Golden Sheet |
| 1 Cogwheel, 1 Large Cogwheel, 2 Shafts and 2 horizontal Gearboxes | 5 Cogwheels and 5 Large Cogwheels |
| 7 Stone Bricks and up to 4 solid floor blocks | 5 Iron Nuggets |

Craft the Deployer in one vertical column with an Electron Tube on top, Andesite Casing in the middle and a Brass Hand underneath. Keep the two drive cogs installed for every attempt.

## Fit the hand behind the wheel

Stand in the street facing into the shop. Count **(right, height, depth)** from the original clicked floor block at `(0,0,0)`. The hand hangs over a second Depot. The wheel stays at `(5,2,2)`.

```text
Looking in from the street at depth 6

Height     Right 3       Right 4        Right 5
  4                      stone cap
  3        lever         Deployer ───── small cog
  2        stone         air gap        clear
  1        stone         Depot          clear
  0        floor         floor

Looking down at height 2

Depth      Right 4       Right 5        Right 6
  7        upright
  6        air gap       clear
  5        stand here    large cog ──── Gearbox
  4                      clear             │ Shaft
  3                                        │ Shaft
  2        to press ──── wheel ──────── Gearbox
                 street
```

1. Check the floor below the standing space, Depot, switch post and rear upright. Fill any gaps with cobblestone. Stack four Stone Bricks at `(4,1,7)`. Extend the top block one toward the street to make the cap.
2. Hang a Deployer from the cap at `(4,3,6)`. Point the fingers down and run its axle left to right. Put the Depot at `(4,1,6)`, leaving one clear block between them.
3. Build a two-block Stone Brick post left of the Depot. Put the lever **on top** and turn it **ON to pause** the hand. Leave the three blocks above the standing space clear.
4. Fit the small cog at `(5,3,6)` and the large cog at `(5,2,5)`. Their axles run left to right. The small cog is one block higher and one farther back. Leave the other seven spaces clear at right 5, heights 1–3, depths 4–6.
5. Put a horizontal Gearbox beside the large cog at `(6,2,5)`. Run two Shafts toward the street. Connect the last horizontal Gearbox at `(6,2,2)` to the outer hub of the wheel.

Reopen the guide to check for **Bench powered**. With stock parts expect 8 RPM at the press and 16 RPM at the hand. With just those two machines the drive uses 128 of the wheel’s 256 SU. The lever pauses new strokes while the axle keeps spinning.

You can keep a [geared press or Compact Water Mill](workshop-tiers.md#upgrade-the-drive). Both branches must turn from the same hub. Bench gears point HIGH toward the rear. Check each speed separately. A 16 RPM mill with one 2× box on each branch turns the press at 32 RPM and the hand at 64 RPM, using 512 SU.

## Five rounds on one sheet

1. Press one Gold Ingot on the **original** Depot. If you use a Basin for compacting, fit the Depot first. Stop any incoming supplies. With the automatic outlet filtered to Copper Sheet, pick up the Golden Sheet yourself.
2. Stand at `(4,1,5)` facing the bench. Put just the Golden Sheet on the **bench** Depot. Keep the Deployer’s filter clear and its fingers open in **Use** mode.
3. Use one Cogwheel on the brass fingers. Turn the lever **OFF to run**. Wait until the hand is empty and the sheet has become an Incomplete Precision Mechanism.
4. Feed one Large Cogwheel, wait for the hand to empty, then feed one Iron Nugget. That completes one round. Leave the work on the Depot.
5. Repeat **small cog → large cog → iron nugget** four more times. Collect the result after stroke 15. Create’s standard recipe gives an 80% chance of a Precision Mechanism. If you get salvage, start another attempt with a Golden Sheet.

**Wrong part?** Turn the lever on and let any stroke finish. Use an empty hand on the brass fingers to take the part back. Offer the next correct part and turn the lever off. Check the item’s tooltip if you lose your place.

**Hand stopped?** Check the lever, the gap over the Depot and the diagonally meshed cogs. You can isolate the bench by removing a Shaft between its Gearboxes. Keep the work on the Depot and the next part in the hand while you reconnect the shaft. The original press can keep running.
