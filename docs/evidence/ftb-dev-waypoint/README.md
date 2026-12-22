# FTB Chunks dev-mode waypoint (#459)

McBotty captures from a disposable client in a fresh Superflat world. Both use the same camera at (0.5, 200, -3.5) facing south, after a 300-tick settle.

- [before-fix](before-fix.webp): build `5f43d03f`. FTB Chunks' gray "Transient Dev-Mode Waypoint" beam rises at x 0, z 0, behind the oak target.
- [after-fix](after-fix.webp): this branch. No beam. The frame differs from before-fix only in the beam's column.
- [after-fix-nether-round-trip](after-fix-nether-round-trip.webp): this branch, after a teleport to the Nether, 100 ticks there and a return. Pixel-identical to after-fix, so the beam did not come back when FTB reopened the Overworld map.

The client log has no "Attempted to access MapManager before it was setup" warnings.
