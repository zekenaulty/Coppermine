# Reopening an overhead conduit · #834

Directed engineering evidence for Zeke. Keep separate from independent play.

[Same end before](fixed-end-before.png) · [after one crouch-use](fixed-end-after.png) · [after a cold restart](after-restart.png) · [readbacks, hits and digests](checks.json)

## What I staged

One disposable McBotty Superflat world (seed 834834), stone floor, time and weather, no mob spawning, empty offhand, supplied Omni Tool and Create Wrench. Two copies of the actual village lumber mill template at (0,79,0) and (17,79,0) via the template command. No played save or generated Stone Block village. I placed the camera by command and used game keys in Survival. For a separate collision check I supplied four conduits, placed all four with normal use on temporary supports, then removed the supports by command. I never wrote conduit data to repair a gap.

I used the #909 JAR first, then Claude's production changes integrated on #909 at 60733a8a6a389fbf42a8cd26734894c9d5ee8d02. The test and guide follow-up at e1d2c2b62a8fa2aaaa1ae2692bd12938d3612f45 has identical production sources. The digests in checks.json identify each launch. I saved and exited between builds and restarted again after repairing the runs.

## What happened

1. First overhead pair, (5,82,11) south to (5,82,12) north. Crouch-use empty-handed left both links open. Crouch-use on the arm with the Omni Tool [left a gap](old-gap.png). Both blocks stayed. On #909 [hitting the closed end](old-end-after.png) switched only the near half to clear casing. Both sides stayed closed across the save.
2. The candidate saw the same closure and both original casing settings. The identical south hit with the Omni Tool opened both ends. The joined run adopted the newer clear setting at revision 1. No new casing click was needed.
3. Second mill, x=22. The first wrench action on the arm [closed the pair](wrench-arm-after.png). Crouch-use on the [opposite north end](wrench-end-after.png) reopened it in copper. A deliberate [hub click](wrench-hub-after.png) changed the connected run to clear.
4. Player-built pair at (-3,82,-6) and (-3,82,-5). Walk east from x=-5.5 along z=-5 at y=81. The player stopped at x=-3.066 intact, passed through to x=-0.539 [with the arms closed](built-arm-after.png) and stopped at x=-3.066 [after reconnecting](built-end-after.png). Ordinary Omni Tool use still [opened the port screen](plain-omni.png). All three pairs had both links after a full restart. The same walk stopped again at x=-3.066.

## How to read the data

Each sample contains client inventory, position and server responses in order. After enabling command feedback the server returned both block entities, the south and north link predicates, player inventory including the empty Work Belt and an item-entity check within six blocks of the player. “Test failed” on a link means it was closed. On the last predicate it means no loose item was found. The inventory matched across all 16 samples. The post-restart hand-built pair was read while still at the second mill, so that specific item query covers the mill. The placement and change samples were taken beside the hand-built line. A gap frame on the old build can still target the far hub. Use the recorded hit location. The exact same end hit in old-end and fixed-end is the control.

The server checks include 13 required reconnect tests (11 general, two claim cases), also included in 203 passing tests selected by conduit,omni,wrench. Those tests exercise machines and opposed drives. The mill views do not establish live throughput. With opposed drives Create broke the adjacent segment and dropped one item. Check speed and direction before reconnecting. This repair needs the blocks to exist. Zeke's exact original interaction and the state of that world are still unknown.
