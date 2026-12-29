# WorldEdit

WorldEdit is Coppermine's in-game building tool. Use it to select regions, fill and reshape them, copy and paste with an
adjustable preview, and save **structure templates** for village and dungeon generation. It began as MazeQuest's
MazeEdit editor, ported to Minecraft 1.21.1 and renamed.

## The wand and access

Craft a **WorldEdit Wand** from three sticks in a vertical column. The recipe unlocks when you pick up a stick.

Carry the wand anywhere in your inventory to use `/worldedit`, or the short alias `/we`. Without a wand, the commands
are absent from your suggestions and the server rejects them. Selection clicks, preview buttons and the commands all
check access the same way.

The server config `serverconfig/coppermine-server.toml` has a `[worldEdit]` section:

| Setting | Default | Meaning |
| --- | --- | --- |
| `permissionLevel` | `0` | Command permission level a wand holder also needs. Set `2` to restrict WorldEdit to operators who also carry the wand. |
| `maxBlocks` | `1048576` | Largest selection, clipboard, shape, stack or move a single operation may use. Larger requests are refused before any block changes. |
| `export` | `true` | Allows `template save --export` and `template pool add` to write into a source checkout. |
| `exportRoot` | empty | Absolute path to a resources folder for exports. When empty, the first `coppermine/src/main/resources` found above the game directory is used. |

Commands run from the server console or a function need operator level 2. `/we wand` gives a wand holder a spare wand.
Type `/we` or `/worldedit` for the same overview as `/we help`. Use `/we help <topic>` for `selection`, `region`,
`shapes`, `terrain`, `clipboard`, `brushes` or `templates`. Type `/we shape` for the shape guide, or press Tab after
`/we shape cy` to see both cylinder names. For walls around a selection, use `/we walls <pattern>`.

To edit the shipped village buildings, use [the Proving Ground](proving-ground.md). It is a flat Creative dimension that shows every building on its own plot, and its `/coppermine qa` commands select, export and publish templates.

## Selecting

| Action | Cuboid mode | Poly or convex mode |
| --- | --- | --- |
| Left-click a block with the wand | Sets pos1 | Adds a point |
| Right-click a block with the wand | Sets pos2 | Adds a point |

The wand never breaks or uses the clicked block.

| Command | Effect |
| --- | --- |
| `/we sel mode <cuboid\|poly\|convex>` | Changes the selection mode. |
| `/we sel pos1 [x y z]`, `/we sel pos2 [x y z]` | Sets a cuboid corner to the given position, or to the block you are looking at. |
| `/we sel expand <amount> [north\|south\|east\|west\|up\|down]` | Grows a cuboid on all six faces, or only on one face when a direction is given. |
| `/we sel contract <amount> [north\|south\|east\|west\|up\|down]` | Shrinks a cuboid on all six faces, or only on one face when a direction is given. Refuses if an axis would become empty. |
| `/we sel shift <amount> [north\|south\|east\|west\|up\|down]` | Shifts a cuboid, poly or convex selection (defaults to your facing) without moving blocks. |
| `/we sel inset <amount> [--h\|--v]` | Shrinks a cuboid on all axes, horizontally only (`--h`), or vertically only (`--v`). |
| `/we sel outset <amount> [--h\|--v]` | Grows a cuboid on all axes, horizontally only (`--h`), or vertically only (`--v`). |
| `/we sel size` | Reports dimensions, total blocks, non-air blocks and bounds of the selection. |
| `/we sel point add`, `/we sel point undo`, `/we sel point close` | Adds, removes or closes poly and convex points. Closing requires at least three points. |
| `/we sel y <minY> <maxY>` | Sets the height of a poly or convex prism. |
| `/we sel clear` | Clears the selection. |
| `/we sel show [on\|off\|toggle]` | Shows or hides the selection outline. It renders through terrain. |
| `/we looking [on\|off\|toggle]` | Outlines the block you are looking at. |

A poly selection is a vertical prism over the polygon through its points. A convex selection uses the points' convex
hull. Their height comes from the points unless `sel y` overrides it.

## Patterns and masks

A **pattern** is a comma-separated list of block ids. Each entry can have a relative weight: `stone`,
`25%stone,25%granite,25%diorite,25%andesite`, `1%diamond_block,99%stone`.

A **mask** is a comma-separated list of block ids and `#tags`, such as `stone,#minecraft:logs`. An empty mask matches
every block.

## Editing a region

These commands use the current cuboid, poly or convex selection. Each one can be undone.

| Command | Effect |
| --- | --- |
| `/we set <pattern>` | Fills the selection. |
| `/we replace [mask] <pattern>` | Replaces only blocks that match the mask. |
| `/we walls <pattern>` | Places only the vertical shell. |
| `/we faces <pattern>` | Places all outer faces. |
| `/we outline <pattern>` | Places only the edges. |
| `/we hollow <pattern> [--air <pattern>]` | Makes a shell and fills the interior, with air by default. |
| `/we overlay <pattern>` | Replaces the top solid block of each column. |
| `/we center <pattern>` | Places at the exact center block(s) of the selection's bounding box (1–8 blocks depending on odd/even axes). |
| `/we size` | Reports dimensions, total blocks, non-air blocks and bounds (alias of `/we sel size`). |
| `/we count <mask>` | Counts blocks matching the mask inside the selection. |
| `/we distr [--top <n>]` | Shows block distribution sorted by count (default top 10). |
| `/we stack <count> [direction]` | Repeats the selection, its full size each time, in the facing or given direction. |
| `/we move <distance> <direction> [--leaveAir]` | Moves the blocks. `--leaveAir` leaves the original blocks in place. |
| `/we smooth [iterations] [--mask <mask>]` | Softens terrain heights across the selection using 3×3 height-blur passes (default `1`, max `10`), preserving trunks and block entities. |

Block entities are preserved. Replacing a chest clears it rather than spilling its items. Undo restores both the chest
and its contents. Stacks and moves copy chest contents, sign text and jigsaw settings. Pattern fills connect fences and
panes to their neighbors. Copies place blocks in their copied states, so wall torches and doors are not knocked off
midway.

## Shapes

Shapes are centered on your position or on the build origin set with `/we ctx origin set`. Add `--at <x y z>` to use a
different position for a single command, and `--hollow [thickness]` to make a shell (default thickness `1`; stays solid
when `thickness` reaches or exceeds the shape's radius or height). Every shape command can also be run directly without
`shape` (for example `/we cyl`, `/we cone`, `/we pyramid`, `/we frustum`, `/we arch`, `/we torus`,
`/we dome`, `/we helix`, `/we sphere`, `/we ellipsoid`, `/we curve`).

| Command | Shape |
| --- | --- |
| `/we shape sphere <pattern> <radius>` | Sphere (also `/we sphere`) |
| `/we shape ellipsoid <pattern> <rx> <ry> <rz>` | Ellipsoid (also `/we ellipsoid`) |
| `/we shape cyl <pattern> <rx> <rz> <height>` | Cylinder, also `cylinder` (`/we cyl`, `/we cylinder`), rising from the base |
| `/we shape cone <pattern> <rx> <rz> <height>` | Cone rising from the base to a one-block tip (also `/we cone`) |
| `/we shape pyramid <pattern> <radius>` | Square 45° pyramid rising from the base (`height = radius + 1`; also `/we pyramid`) |
| `/we shape pyramid <pattern> <rx> <rz> <height>` | Rectangular pyramid rising from the base to a one-block tip (also `/we pyramid`) |
| `/we shape frustum <pattern> <radius> <topRadius> <height>` | Round frustum rising from the base, for chimneys and cooling towers; the top may be the wider end (also `/we frustum`) |
| `/we shape arch <pattern> <radius> <height> <depth> [direction] [--thickness <t>]` | Half-ellipse arch over an open span, `depth` blocks deep in the facing or given direction (also `/we arch`) |
| `/we shape torus <pattern> <radius> <tubeRadius> [x\|y\|z]` | Ring with a round tube, flat by default, or upright around `x` or `z` (also `/we torus`) |
| `/we shape dome <pattern> <radius>` | Half sphere rising from the base (`height = radius + 1`; also `/we dome`) |
| `/we shape dome <pattern> <rx> <rz> <height>` | Half ellipsoid rising from the base, as flat or as tall as `height` makes it (also `/we dome`) |
| `/we shape helix <pattern> <radius> <pitch> <height> [cw\|ccw]` | Spiral ramp climbing `pitch` blocks a turn, clockwise from above by default (also `/we helix`) |
| `/we shape line <pattern> <length> [direction] [--thickness <t>]` | Directional line in the facing or given direction with perpendicular disc thickness `t` (default `1`) |
| `/we line <pattern> [--thickness <t>]` | Selection line: exact `pos1 → pos2` diagonal for cuboids, or polyline through poly/convex points (open unless closed) |
| `/we curve <pattern> [--thickness <t>] [--closed]` | Smooth centripetal Catmull-Rom 3D spline through 3+ distinct poly/convex points (also `/we shape curve`) |

Solid is the default. `--hollow [thickness]` and `--at` can follow the size in either order, as in
`/we shape cone spruce_planks 5 5 5 --hollow 2 --at 10 70 -4`. `--thickness <t>` and `--at <x y z>` work in either order
on `/we shape line` and `/we shape arch`; `--thickness <t>` and `--closed` work in either order on `/we curve`.

| Shape | Origin and axis | Solid | `--hollow [thickness]` |
| --- | --- | --- | --- |
| Sphere, ellipsoid | Centered on the origin. Each radius counts out from the center block. | Every block whose center lies within the radii plus half a block, as in upstream WorldEdit, so the outline is round with no single-block nubs at the poles. | A closed shell `thickness` blocks thick (default `1`). Stays solid when `thickness` reaches or exceeds a radius. |
| Cylinder | The origin is the center of the bottom layer; it rises `height` layers. `rx` runs east–west, `rz` north–south. | Every layer is the full ellipse, measured to the radii plus half a block as upstream does (radius 2 is 21 blocks a layer, 3 is 37). | A wall `thickness` blocks thick (default `1`), **open at both ends**. Stays solid when `thickness` reaches or exceeds `rx` or `rz`. |
| Cone | The origin is the center of the base layer; it rises `height` layers. It is a stack of cylinder layers: the base matches a cylinder of the same radii, and the whole radii shrink evenly to a one-block tip on the top layer (a height of `radius + 1` steps in one block a layer). | Every block of every layer. | The roof surface `thickness` blocks thick (default `1`): every cell within `thickness` horizontal or upward steps of outside air. Closed from above and around, shallow cones step down without gaps, and the **base is open**. |
| Pyramid | The origin is the center of the base layer; `rx` runs east–west, `rz` north–south, rising `height` layers. The one-argument `<radius>` shorthand sets `rx = rz = radius` and `height = radius + 1` for a 45° slope; the top layer is a one-block tip for `height > 1`. | Every block of every layer. | The roof surface `thickness` blocks thick (default `1`): every cell within `thickness` horizontal or upward steps of outside air. Closed from above and around across steep, 45° and shallow slopes, and the **base is open** (a one-high pyramid stays solid). |
| Frustum | The origin is the center of the base layer; it rises `height` layers. Each layer is a cylinder layer, and the whole radii go evenly from `radius` at the base to `topRadius` at the top. A `topRadius` of `0` ends in a one-block tip. | Every block of every layer. | A wall `thickness` blocks thick (default `1`), **open at both ends**: every cell within `thickness` steps of the air around it, sideways or toward the narrow end. Shallow slopes step without gaps. |
| Arch | The origin is the middle of the opening at ground level, on the near face. The arch is `2 × radius + 1` wide and `height` tall, and repeats for `depth` blocks away from you. `direction` is north, south, east or west. | A band `--thickness` blocks thick (default `1`), measured inward, with the opening left as it was. A band as thick as the radius or the height fills the arch. | — |
| Torus | Centered on the origin. `radius` runs to the middle of the tube, so the ring reaches `radius + tubeRadius` blocks out. The hole runs along the axis: `y` lies flat, `x` faces east–west and `z` faces north–south. | Every block whose center lies within `tubeRadius` plus half a block of the ring's circle. | A closed tube wall `thickness` blocks thick (default `1`). Stays solid when `thickness` reaches `tubeRadius`. |
| Dome | The origin is the center of the base layer; it rises `height` layers. `rx` runs east–west, `rz` north–south, and the base matches a cylinder of the same radii. | The upper half of an ellipsoid. | The roof surface `thickness` blocks thick (default `1`), measured as for a cone. Closed from above and around, and the **base is open**. |
| Helix | The origin is the center of the base layer; it fits in a cylinder `radius` wide and `height` layers tall. The ramp starts at the bottom due east and climbs `pitch` blocks each full turn. A player needs a `pitch` of at least `4` to walk under the turn above. | Steps run in to a center post as tall as the helix. Close to the post they are steeper than one block. | Keeps the outer `thickness` blocks (default `1`) and leaves a **well** down the middle. Use `2` or more for a ramp to walk on: one block wide, some steps meet only at their corners. Stays solid when `thickness` reaches the radius. |
| Line, curve | Directional line starts at the origin and runs exact `length` blocks (no end-cap protrusion). Selection `/we line` and `/we curve` follow the placed points and do not require closing poly selections first. | Uses a perpendicular disc (`line`) or 3D ball brush (`selection line`, `curve`) of exact diameter `thickness` (default `1`). | — |

### Round tower with a pitched roof

Build a hollow cylinder, then a hollow cone on the same center, starting on the layer above the wall and one block wider
for the eaves:

```
/we shape cyl stone_bricks 4 4 6 --hollow --at 0 64 0
/we shape cone spruce_planks 5 5 5 --hollow --at 0 70 0
```

The eaves overhang the wall by one block, and the roof closes onto the wall without a gap. The inside stays open from the
floor up under the tip. Each command is its own undo step.

### Cooling tower, bridge and gate

A cooling tower is two hollow frustums, the upper one starting at the waist and flaring out again:

```
/we frustum smooth_stone 9 5 14 --hollow --at 0 64 0
/we frustum smooth_stone 5 7 6 --hollow --at 0 78 0
```

An arch two blocks thick and five deep carries a bridge deck, and an upright torus makes a gate:

```
/we arch stone_bricks 8 7 5 north --thickness 2 --at 30 64 0
/we torus copper_block 7 1 z --at 60 72 0
```

### Domed tower with a spiral stair

A hollow cylinder, a ramp two blocks wide that hugs the wall inside, and a hollow dome on top. Give the dome the wall's
radius: one block wider leaves gaps under the eaves at some sizes.

```
/we shape cyl stone_bricks 7 7 12 --hollow --at 0 64 0
/we helix spruce_planks 6 6 12 --hollow 2 --at 0 64 0
/we dome copper_block 7 --hollow --at 0 76 0
```

## Brushes

A brush paints at a distance. Hold any item except the wand, bind a brush to it, then right-click to stroke the brush on
the block you are looking at, up to 128 blocks away. The binding belongs to the item type, so every stick in your
inventory carries a stick brush. Brushes work only while you carry the wand, like the commands. Each stroke is one undo
step and is held to `maxBlocks`.

| Command | Brush |
| --- | --- |
| `/we brush sphere <pattern> <radius> [--hollow]` | A ball, or its one-block shell |
| `/we brush cyl <pattern> <radius> <height> [--hollow]` | A cylinder rising from the target block |
| `/we brush paint <pattern> <radius>` | Repaints only exposed surfaces: blocks with air beside them. Buried blocks keep their material. |
| `/we brush smooth <radius> [iterations]` | Softens terrain within a disc. Each column keeps its top block. Columns under tree trunks are left alone. The default is 2 iterations. |
| `/we brush tree <feature> <radius> [count]` | Scatters trees over the ground in a disc, at least three blocks apart. The default count is 5. |
| `/we brush mask <mask>` | Limits the held item's brush to blocks that match the mask, for example `grass_block,dirt`. Run it without a mask to clear the mask. |
| `/we brush info` | Shows the held item's brush. |
| `/we brush none` | Removes the held item's brush. |

Radii run from 1 to 32 blocks, and up to 48 for the tree brush. Brushes last until the server stops.

## Trees and forests

Trees grow through Minecraft's own tree generators, so they match the trees found in the world.

| Command | Effect |
| --- | --- |
| `/we tree <feature>` | Grows one tree on the block you are looking at. |
| `/we forest <feature> <density>` | Plants trees across the ground in the selection. `density` is the percentage of ground columns that get a tree. Trees stay at least three blocks apart. |

`<feature>` suggests every tree, huge mushroom and nether fungus. Examples are `oak`, `fancy_oak`, `birch`,
`super_birch_bees`, `spruce`, `pine`, `mega_spruce`, `mega_pine`, `jungle_tree`, `mega_jungle_tree`, `dark_oak`,
`acacia`, `cherry`, `mangrove`, `azalea_tree`, `huge_red_mushroom` and `crimson_fungus_planted`. Any other configured
feature id also works, such as a boulder or an ice spike. One undo removes the whole tree or forest.

## Terrain and fluids

Radial basin edits start at your position, at `ctx origin` if set, or at `--at <x y z>`. Each command respects
`worldEdit.maxBlocks`, aborts without changes if traversal reaches an unloaded chunk, and records a single undo step.

| Command | Effect |
| --- | --- |
| `/we fill <pattern> <radius> [depth] [--at <x y z>]` | Flood-fills air and replaceable blocks (including fluids) horizontally at the origin Y, filling each column straight down up to `depth` blocks (default `1`). Does not enter cavities under overhangs or overwrite block entities. |
| `/we fillr <pattern> <radius> [depth] [--at <x y z>]` | Recursive 3D flood-fill downward and sideways up to `depth` blocks below the origin (default `radius`), reaching cavities under overhangs while staying at or below the origin Y. |
| `/we drain <radius> [--waterlogged] [--at <x y z>]` | Removes connected water, lava, and bubble columns within `radius`. Starts at the origin or an adjacent fluid block (3×3×3). Add `--waterlogged` to also clear waterlogged block flags (preserving block entities and container contents) and remove kelp/seagrass. |

Flags and optional numbers can follow the required arguments in either order (for example,
`/we drain 5 --at 10 64 10 --waterlogged` or `/we fillr stone 4 --at 10 64 10 3`).

## Copy, paste and preview

| Command | Effect |
| --- | --- |
| `/we copy [--mask <mask>]` | Copies the selection, including block entities. With a mask, blocks that don't match are copied as air. |
| `/we cut [--mask <mask>] [pattern]` | Copies the selection like `copy`, then fills it with the pattern, air by default. With a mask, only matching blocks are copied and replaced. A chest goes into the clipboard with its contents instead of spilling them. One undo puts back the blocks and their contents. |
| `/we pivot set <selection_min\|selection_center\|player\|look\|target_block>` | Chooses where the clipboard's handle is. |
| `/we paste` | Pastes at your position or at `ctx origin`. |
| `/we paste --at here\|look\|pos <x y z>` | Pastes at your position, the block you look at, or exact coordinates. `here` and `look` shift the paste one block on X and Z away from the pivot, so it lands beside the anchor rather than on it; `pos` and `--at <x y z>` are exact. |
| `/we paste --skipAir` | Keeps the existing block wherever the clipboard holds air. After a masked copy or cut, this places only the matched blocks. |
| `/we paste --mask <mask>` | Places only clipboard blocks that match the mask. |
| `/we paste --preview [--at ...]` | Shows a translucent preview and opens the preview panel. The preview shows only what the paste will place, also after a `rotate` or `mirror`. |
| `/we paste confirm`, `/we paste cancel` | Commits or discards the preview. |
| `/we rotate <yaw90> [pitch90] [roll90]` | Rotates the clipboard about its pivot in quarter turns. A positive yaw turns clockwise when viewed from above. |
| `/we mirror <xy\|xz\|yz>` | Mirrors the clipboard across a plane through its pivot. |
| `/we revolve <count> [x\|y\|z] [--angle <degrees>] [--skipAir]` | Revolves the clipboard into `count` copies around `x`, `y` (default), or `z` through its pivot (default `360°`). Updates an active preview live. |
| `/we undo [n]`, `/we redo [n]` | Steps through your last 20 operations. |

Paste flags combine and can come in any order, as in `/we paste --at look --skipAir --preview`. The masks match
upstream WorldEdit's: `copy --mask` and `cut --mask` work like `//copy -m` and `//cut -m`, `--skipAir` like `-a`, and
`paste --mask` like the `-m` source mask.

On `/we revolve`, full-circle (`±360°`) divides evenly by `count` without duplicating the seam; partial arcs divide by
`count - 1` so both endpoints are placed. Flags work in either order (for example `/we revolve 3 y --skipAir --angle 180`).
Air never overwrites non-air blocks when copies overlap, and block-entity NBT is cloned for each copy.

Yaw turns, `y`-axis quarter-turn revolves, and the `xy` and `yz` mirrors also turn facing blocks: stairs, doors, logs and
jigsaws. Pitch, roll, `x`/`z` revolves, and the `xz` mirror move positions only, because blocks have no states for those turns.

The preview panel nudges the paste along one axis by 1, 5 or 10 blocks and turns it a quarter turn about that axis.
Hold **A** or **D**, and **W** or **S**, to rotate the view around the preview.

## Context and the 16-block grid

| Command | Effect |
| --- | --- |
| `/we ctx selection\|playerpos\|clipboard\|active-template [--format json]` | Reports state as text or JSON. |
| `/we ctx origin show\|set <x y z>\|clear` | Sets the build origin for shapes and pastes. |
| `/we slice16 select [--at here\|look\|pos <x y z>] [--y <0-15>]` | Selects the 16×16×16 cell containing a position. |
| `/we slice16 snap sel`, `/we slice16 snap pivot` | Snaps the selection, or the clipboard pivot, to 16-block boundaries. |
| `/we slice16 showgrid [on\|off\|toggle]` | Draws the 16-block grid around you. |

## Templates

A template is a vanilla structure `.nbt` file. Any size works.

| Command | Effect |
| --- | --- |
| `/we template save <category> <name> [flags]` | Saves the cuboid selection as `coppermine:<category>/<name>`. `capture` is an alias. |
| `/we template load <id>` | Loads a template into the clipboard, including its jigsaws and block entities. |
| `/we template paste <id> [--preview] [--snap chunk\|grid16] [--at [pos] <x y z>]` | Loads and pastes. `chunk` snaps X and Z to the chunk grid; `grid16` also snaps Y. |
| `/we template pool add <pool> <id> [weight]` | Adds an exported building to a survey-village pool, described in the next section. |

The category can contain folders, for example `village/homes`. Template paths use lowercase letters, digits, `_`, `-` and
`.`. An id typed without a namespace finds the Coppermine template first. Prefix `minecraft:` to load a vanilla piece,
such as `minecraft:village/plains/houses/plains_small_house_1`.

Save flags:

| Flag | Effect |
| --- | --- |
| `--export` | Also writes `data/coppermine/structure/<category>/<name>.nbt` and its metadata into the source tree, so the template ships with the next build. |
| `--entities` | Includes entities such as item frames and armor stands. |
| `--slice16` | Rejects the save unless the selection is exactly 16×16×16. |
| `--allowAny` | Accepted for compatibility with MazeEdit. Any size is allowed. |

Saving works like a structure block. Air is saved, so a pasted building clears its footprint. **Structure Void** blocks
are left out, so the terrain there stays as it is. Every save writes the template into the world's
`generated` folder, which takes precedence over shipped templates of the same id in that world. It
also writes a metadata file to `generated/coppermine/metadata/templates/`.

| Command | Report |
| --- | --- |
| `/we meta template list\|show <id>\|blocks <id> [--top n]` | Templates, their sizes and block counts |
| `/we meta template connectors <id>` | The template's jigsaws, and whether it is ready for a village pool |
| `/we meta template ascii <id> --axis xz --level <y>` | One layer as a lettered plan with a legend |
| `/we meta instance near [--radius n]`, `show <id>`, `entities <id>` | Templates pasted in this world |
| `/we meta rebuild <id>\|all` | Rewrites metadata files |

Every command in this group accepts `--format json`.

## Building for villages

Survey villages in Sky Island, Ocean World and Stone Block, and the village placed near a team's first home, choose
their houses and workshops from two template pools:

* `coppermine:expedition/v1/homes`
* `coppermine:expedition/v1/workshops`

The layout attaches each building to a street through a **jigsaw block**. To make a building for those pools:

1. Build it in a creative test world, in the base palette described in the next section. Keep its footprint close to
   the vanilla plains houses already in those pools. The layout does not check for overlaps. Compare sizes with
   `/we meta template show minecraft:village/plains/houses/plains_small_house_1`.
2. At the doorstep, on the street side and at street level, place a jigsaw block facing out toward the street. Set its
   **Name** to `minecraft:building_entrance`. Set **Turns into** to the block that should remain there, such as a path
   block or `minecraft:air`.
3. Optional: give the house a resident. Place a jigsaw at floor level inside with the **Name** `minecraft:bottom` and the
   **Target pool** `minecraft:village/plains/villagers`. A villager stands above it when the village is generated.
4. Select the building with its entrance and run `/we template save village/homes <name> --export`. Use
   `village/workshops` for a workshop.
5. Run `/we meta template connectors <id>` to confirm `village_building_ready=true`.
6. Run `/we template pool add coppermine:expedition/v1/homes <id> [weight]`. The default weight is 1, the same as each
   vanilla house in the pool. This command refuses a building without a horizontal `minecraft:building_entrance`
   jigsaw: an element without the entrance would stop the village layout from generating.

`pool add` writes a `minecraft:single_pool_element` entry into the pool file in the source tree. Run it again to change
the weight. The building appears in survey villages generated after the next build and restart. Existing villages keep
their buildings. Vanilla villages in the Wilds are unaffected.

Review exported `.nbt` and pool files with the rest of your changes before committing. An export overwrites the file of
the same id.

## World styles and palettes

Every survey village is repainted in its home world's **style** as it generates. This applies to the town center,
streets, houses, workshops, farms, the Fitter's Shop and street lamps. The industrial district keeps its own blocks,
because construction commissions check them exactly.

Author every building in the **base palette**, the vanilla plains blocks: oak wood, cobblestone, stone bricks, white
terracotta, glass panes, and yellow and white wool. The style turns that palette into each world's look:

| World | Wood | Cobblestone | Stone bricks | Yellow accents |
| --- | --- | --- | --- | --- |
| Sky Island | oak walls, spruce trim and roofs | stone bricks | stone bricks | yellow |
| Ocean World | mangrove | sandstone | smooth sandstone | cyan |
| Stone Block | dark oak | cobbled deepslate | deepslate bricks | orange |

A style has two layers:

1. **The biome layer:** one shared list, `coppermine:biome_style`, used by every world. Its first case that matches the
   biome at a building's origin repaints that building, so a building never splits along a biome border.
2. **The world layer,** which fills in whatever the biome case left alone.

Each block is repainted by the first layer that maps it. In a jungle, Sky Island cobblestone turns mossy. On the plains it becomes stone bricks. Both retain white terracotta. Blocks that no layer maps never change. These
include machines, chests, plain glass and other Coppermine blocks.

| Biome case | Biomes | Main changes |
| --- | --- | --- |
| cherry grove | cherry grove | cherry wood, pink accents |
| mangrove swamp | mangrove swamp | mangrove wood, mud bricks, brown accents |
| warped forest | warped forest | warped stems and planks, blackstone, cyan accents |
| nether | `#c:is_nether` | crimson stems and planks, blackstone, red accents |
| end | `#c:is_end` | end stone bricks, purpur, magenta accents |
| snowy | `#c:is_snowy` | spruce, blue accents |
| badlands | `#c:is_badlands` | dark oak, red sandstone, orange accents |
| desert | `#c:is_desert` | jungle wood, sandstone, orange accents |
| jungle | `#c:is_jungle` | jungle wood, mossy cobblestone and bricks, lime accents |
| savanna | `#c:is_savanna` | acacia, orange accents |
| swamp | `#c:is_swamp` | mossy cobblestone and bricks, green accents |
| mushroom fields | `#c:is_mushroom` | red accents |
| dark forest | dark forest | dark oak |
| birch forest | `#c:is_birch_forest` | birch |
| taiga | `#c:is_taiga` | spruce, brown accents |
| caves | dripstone caves, lush caves, deep dark | dark oak, cobbled deepslate, deepslate bricks |

Plains and oceans have no case, so they fall through to the world layer. The home worlds are single-biome flat worlds:
Sky Island and Stone Block are plains, and Ocean World is deep ocean. Their survey villages therefore show only the
world layer for now. The biome layer takes effect in worlds and dimensions with mixed biomes, and in WorldEdit previews.

The biome layer is `data/coppermine/worldgen/processor_list/biome_style.json`, a `coppermine:biome_palette` processor with
ordered `cases`. Each case has a `name`, `biomes` (a biome, a list, or a `#tag`), and `families` and `blocks` like a
palette. A world style includes it with `{"processor_type": "coppermine:include", "list": "coppermine:biome_style"}` ahead of
its own palette.

The world layer of each world is a processor list at `data/coppermine/worldgen/processor_list/village_style/<world>.json`. Edit the
file to change a world's look. Its `coppermine:palette` processor has two maps:

```json
{
  "processors": [
    {
      "processor_type": "coppermine:palette",
      "families": { "oak": "birch", "stone_brick": "polished_diorite", "yellow": "light_blue" },
      "blocks": { "minecraft:white_terracotta": "minecraft:white_concrete" }
    }
  ]
}
```

* **families** repaint whole block sets by name. `"oak": "birch"` maps oak planks, stairs, slabs, logs, stripped logs,
  wood, fences, gates, doors, trapdoors, buttons, pressure plates, signs and leaves. `"stone_brick"` also covers
  `stone_bricks`. `"yellow": "light_blue"` recolors wool, beds, carpets, concrete, terracotta and stained glass. A
  block whose counterpart does not exist stays as it is. The longest matching family wins, so `oak` never touches
  `dark_oak`.
* **blocks** map single blocks and override the families.

Facing, half, shape, axis and other shared properties carry over, so stairs, logs and doors keep their orientation.
Signs keep their text and containers keep their contents.

The same processor list can be named as `processors` in any template pool element. You can add vanilla processors to a
style as well, for example a `minecraft:rule` processor for random mossy blocks.

| Command | Effect |
| --- | --- |
| `/we palette list` | Lists the loaded styles. |
| `/we palette show <style>` | Shows a style's family and block mappings. |
| `/we palette apply <style> [--biome <biome>]` | Repaints the selection in place, as one building, in the biome at the selection's center or the named biome. One undo reverts it. |

Style ids without a namespace find Coppermine's, so `/we palette apply village_style/ocean` works. To preview a
building in each world's look, paste it three times and apply a different style to each copy. Add `--biome` to see
a biome's look without traveling there, for example `/we palette apply village_style/sky --biome minecraft:cherry_grove`. Changes to a style apply
to villages generated after the next build and restart.
