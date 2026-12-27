# One Foundry inside a seven-block room

[Room brief](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8097941031) · [Footprint request](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8109923141) · [Original two-player setup](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8099467451)

**One direct-drive Foundry works in 7 wide × 7 deep × 5 high.** The two one-block aisles let one player charge and unload the machine. The shaft, wheel and water stay inside the walls. The wall opening and landing beyond it remain clear. Each side has room for a player **or** a line of buffers. Keep a separate service allowance for an automated Hall.

![Looking back from the landing at the front aisle and controller](11-landing.webp)

## Placement

The clear volume inside glass runs from (37, −60, 36) to (43, −56, 42), including the editable floor. Walls are outside these measurements. The two-wide landing beyond the front wall occupies (40..41, 44..45) in plan. A two-wide, three-high opening through the wall leads to it. The assembly and shell were supplied by [fixture commands](layout.txt). No extra shaft or external heat feed.

```text
             x 37…43
rear    z36  .......    passage
         37  .......
         38  ...W...    wheel over recessed water flowing east
         39  .##A##.    axial shaft
         40  .I#C#O.    input, controller on hearth, output
         41  .##.##.
front    42  .......    clear sightline
wall     43  ===  ==
landing  44     ..
         45     ..
```

## McBotty · Normal Survival

Fresh disposable Superflat seed 61. Release JAR from `49ac0223cb88355a8017d4b3d8d62ff74452babe`, SHA-256 `e500e864c71dd289e7f5c69251c9aa79b49034584c7c75624ac0ef00f2a97651`. The machine matches `d26db8d9` and predates #677. This checks the earlier controller in the Overworld. Review the bounds again with any change to ports, collision or drive.

1. At [the front](01-front.webp), form the frame, then use the Bed Mold. At [the left support](02-input.webp), supply four iron blocks and a water bucket. The controller held four iron blocks and 1,000 mB. The player kept one empty bucket.
2. At 8 RPM the [loaded menu](Pour.webp) showed both “Ready for a one-piece bedplate” and “Cold”. Two attempts to find an active Pour button missed it. One intermediate widget read had Pour enabled. The next active click [began melting](pouring.webp) without changing the setup. No claim about the cause or frequency of that transient state.
3. After quenching, IDLE held one casting, zero iron and no water. Using [the right support](05-support.webp) once [collected the plate](06-outlet.webp). The mold stayed in the machine. The casting left the controller.
4. The fixture positioned the player separately for each action. For the walking check, start at the controller and strafe east, walk north, cross [the back passage](08-rear.webp) and walk south along the other side. Use movement keys throughout. Reset position at the front once, then back through the opening onto the landing. The plate and bucket stayed in inventory. [Measured crosshairs, positions and receipts](observations.txt) · [Frames](frames.json).

This was a fit and access check with supplied equipment. It leaves hand construction, the geared alternative, pipes, the proposed Hall, actual folded boundaries and native room loading to other checks.
