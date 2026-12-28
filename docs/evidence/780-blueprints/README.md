# Building from a handheld blueprint · #780

Disposable integrated client with the normal Coppermine mods, 1280 × 720. McBotty drove the board, right-click placement, shovel, table and crank inputs. Commands set up a test village and marker frame, supplied inventory, moved the camera and staged changes to the blocks. The test exercises manual guidance and validation. The guide supplies no blocks.

## Footpath lanterns

In the development build (JAR SHA-256 `5b23e58246dde95ea1d8123a69cf40bb22d9fbe55fe1d969fdc904a509bb62d2`), Accept issued a sheet. A shovel removed the clicked grass. After adding a row of planks, one wall and a soul lantern, the player moved over 500 blocks away and the game shut down. On [restart](reloaded.png) the guide was back with 17 outstanding cells including a red obstruction. Board recovery returned the sheet. Moving one block west kept the excavated hole and built row. Mixed planks, walls and soul lanterns passed after clearing the path. Two inspection commands gave one Survey Cord, 384 XP, 256 Mining marks, 100 reputation, 40 trust and one learned design. No printing supplies were used.

## Rebuilding and survey

The next run used commit `38162e95` (JAR SHA-256 `c1ef9c09f07cbf54e4d431a014fe1643d78696b352ecc1b858cf560e7c65f9d4`). The block tooltip now has its own space above the guide.

- After reconnecting another inspection gave nothing. [Print the learned design](printed.png) using one of three paper and ink pairs. Preview [east](preview-east.png) and [south](secondcopy.png). The latter view shows the second print after building.
- [Dig the clicked block](excavate.png). The site stayed at Y −61. Stone bricks, spruce fences and ordinary lanterns counted. An [obstruction](one-left.png) left one problem. [Removing a satisfied floor block](two-left.png) raised it to two. After clearing the path, placing the last cobblestone by hand [completed the personal build](personal-done.png) without awarding job credit. The second print used one more pair.
- [Four Survey Markers](roadframe.png) framed a three-wide stretch of road. The [private design](roadcard.png) contains three stone foundations, three polished andesite surfaces and three clear cells. The last pair printed it. [Target grass at Y 64](recessed.png), [dig out the anchor](recessed-hole.png), then [place the surface at 65](recessed-high.png). With base 63 and surface 64 the [extra layer at 65](recessed-clearance.png) still blocked completion. [Clearing the top](recessed-done.png) finished the road.
- Export and Go live at that same table produced byte-identical NBT in QA exports and the disposable world's generated structures. Both had SHA-256 `c451422704bba7198de3e260d680d6974e38d40ea3c3e85c27246f920ede7ead`. No shared server or played world was involved.
