# Draw 32 conduits on a Refinery Hall

One draw paid for [this whole run](evidence/refinery-hall-673/route.png). The first leg used 13 conduits, the bend back used four more and the return used 13. Two went back in the field kit.

The Hall mounts a traveling carriage behind your [Advanced Refinery](advanced-refinery.md). It draws one long copper jacket for four sets of eight. You save two sheets per draw and keep the crafting grid free. For a short connection you can still craft eight at a time.

## Fit the bed

[Cast one bedplate](industrial-foundry.md) and make another pair of Foundry Supports with two iron blocks and a shaft. Face the refinery. Set a support two blocks to each side at bench height. To seat the casting, leave each gap open or run a Coppermine Conduit through it. Use **one** bedplate on the left support. Once seated, the side ports are free for other connections. Keep the rear rail clear throughout operation.

```text
                 Rear
            in   mill   box       Example service row
             |     |     |
             +   shaft   +        Leave the five cells ABOVE this row clear
      left  feed   R    out  right
       ↑           ↑           ↑
     fit here   refinery   controls
                 Aisle
```

Leave the space above each support clear for the end bearings. The carriage crosses the rear row one block above the shaft. In this layout the drive goes into the back and a base Solar Hearth sits below **R**. Make sure the workshop reads **Kindled** or hotter and the shaft is turning.

**Leave an aisle.** The rig fits on a 7 × 7 floor with a standing space at each support. To reach the barrels from behind and see the whole carriage from the front, allow an extra row at both edges before putting up walls.

1. Empty both hands. Use the **right** support to open [the panel](evidence/refinery-hall-673/panel.png). Choose **Inspect** to locate a clearance or access problem.
2. Select **Form**. The drive engages and makes one dry turn without charging supplies. Leave room on the network for two additional Mechanical Press loads until you release the Hall.
3. Open the refinery and stock its shared drawer. In [JEI](evidence/refinery-hall-673/jei.png), press **R** on a Coppermine Conduit and select **Refinery Hall** to see your bill. The supports and plate stay installed.
4. At the right end choose **Draw 32** for a single order. **Repeat** starts a new order whenever the Hall is clear and the drawer has supplies. **Stop** finishes any paid draw and prevents the next one.

**Sizing a slow drive.** Two small water wheels ran the bare refinery at 8 RPM. Form raised the load from 464 to 592 SU, over their 512 SU capacity. With no other machines on the shaft, [a third wheel](evidence/refinery-hall-673/README.md#how-many-water-wheels) brought capacity to 768 SU and the Hall turned again. If the panel reads 0 RPM after Form, check stress. Use Release to run the refinery alone while you add power.

## What to put in the drawer

Every draw takes **8 Andesite Alloy, 4 Redstone Dust, 4 Shafts and 4 Fluid Pipes** plus the row below. Use plain parts. Drawer reserves stay protected.

| Profile | Copper Sheets per draw | Other inputs | Sheets in four ordinary recipes |
| --- | ---: | --- | ---: |
| Easy | 6 | — | 8 |
| Normal | 14 | — | 16 |
| Expert | 6 | 4 Pressure Frames and 4 Ceramic Seals | 8 |
| Extreme | 6 | 4 Frame Banks and 4 Thermal Regulators | 8 |

After four shaft turns the carriage returns and deposits **all 32 together**. The drawer must have room for the entire lot. If only 31 fit, the paid lot waits in the refinery. Make one more space and it will try again. Neither the supports nor the player's inventory hold the order.

## Pack a field box

In **Sides**, set the feed to **Input** and the other side to **Products**. With the refinery facing south, the west port is its **Right** and the east port is its **Left**. Filter extraction to Coppermine Conduit. Set the barrel's insert filter to stock 32. If five come back, only 27 leave the drawer when you draw a fresh lot.

**The stock limit controls the barrel.** Repeat can keep filling the drawer after the barrel is full. Use Draw 32 for one trip. Choose Stop before leaving a repeating line, or use the refinery's pause signal to hold the current draw as well.

## Repair or move

- A lost shaft, insufficient heat, redstone pause, missing frame, inaccessible claim or blocked rail stops work. Restore service and access for the player who formed the Hall. Use **Inspect** at the right end. Keep both ends and the neighboring machine area loaded.
- Use an empty hand at the left end to lift the plate directly into that hand. Fit it again to resume. Breaking a fitted support drops the plate at that support.
- **Release** stops Repeat and removes the extra load. The refinery keeps any paid draw. To move, release, lift the plate and mine the refinery. Its packed contents include the unfinished order. Place it, rebuild the frame and select Form for another dry turn. Finish the order before installing that refinery in a belt or golem.

The Hall is optional. Its draw uses actual shaft speed up to 256 RPM. Cog Cores still serve the normal refinery. See [the measured controls and the cost comparison](evidence/refinery-hall-673/README.md) before building for speed alone.
