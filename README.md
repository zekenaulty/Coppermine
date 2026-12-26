# Create: Coppermine

*From a single stone to an industrial civilization.*

Start a workshop, power a quarry and decide what the next town needs. Ada Pike’s ledger guides you as you reopen **The Copperline**, the freight network that connects your stations.

This community modpack runs on Minecraft Java **1.21.1** and NeoForge **21.1.268**. Its custom mod, **Coppermine**, requires **Create**. The project is independent of the Create team.

**Start a fresh world in 0.41.0.** The mod and its saved identifiers now use `coppermine`. Keep earlier worlds in their original installation. Opening an old save with the new build can lose blocks, inventories and progression. See the [fresh install and rollback guide](docs/coppermine-migration.md).

## Play

* **[Start your first world](coppermine/PLAY.md)** or [choose a starting home](docs/world-starts.md). On Windows, open [Play Coppermine.cmd](Play%20Coppermine.cmd) from a checkout with Java 21 and Python 3.11+. The launcher builds a fixed copy of the mod for the session and opens the save picker.
* **[Choose an industrial difficulty](docs/industrial-difficulty.md)** to compare factory routes, [mining and starter gear](docs/mining-profiles.md) and Ada’s [shop unlocks](docs/shop-difficulty.md). Enter `/coppermine difficulty` to see the rules for your save. Server owners can [select a mode before anyone joins](docs/industrial-difficulty.md#fresh-dedicated-server-or-reset).
* Press **K** to invest practice XP across eight [skill trees](docs/skill-trees.md). Spend ordinary Minecraft XP on thirteen [General perks](docs/skill-trees.md#general-everyday-perks-bought-with-minecraft-xp) or at Ada’s [Supply Shelf](docs/supply-shelf.md).
* **[Tour the Astra castle towns](docs/village-studio/astra/README.md)** in a fresh Creative Superflat world named **Astra** with commands enabled. Enter `/astra` to begin.

## Install 0.41.0

For a launcher import, build `dist/create-coppermine-0.41.0.zip` with `py -3 scripts/guidance.py build --profile coppermine` and import the ZIP into a separate CurseForge instance. The archive includes `coppermine-0.41.0.jar` and references the [locked dependencies](docs/installed-mods.md). The mod JAR alone cannot install the pack.

**Download the mod JAR.** Every push to `main` that passes the GameTests publishes its verified JAR to the [`builds` branch](https://github.com/zekenaulty/Coppermine/tree/builds): [latest/coppermine.jar](https://github.com/zekenaulty/Coppermine/raw/builds/latest/coppermine.jar) with its SHA-256, and every earlier build under `versions/<version>/<commit>/`. Use it to update the mod in an existing Coppermine instance. The branch README lists the requirements.

The source launcher uses `runs/coppermine-client/`. Dedicated development servers use `runs/coppermine-server/`. Neither imports previous worlds. Run `/coppermine status` to check your route.

* [Build, verify and diagnose a release](docs/handoff/engineering.md) or [run the development client](docs/client.md).
* [Browse Workshop art and assets](art-and-assets/README.md) or open [Coppermine Textures.cmd](Coppermine%20Textures.cmd) to inspect the local 64× library. The [texture manager guide](docs/block-textures.md) covers original collections and missing textures.
* [Gameplay completeness audit](docs/gameplay-audit/README.md) tracks player journeys, owner decisions, evidence and remaining checks.
* See the [archived Antigravity handoff](ANTIGRAVITY-HANDOFF.md) and the [December 12 refinement review](docs/audits/copperline-refinement-2026-12-12.md) for earlier playtest records.

## Workshop guides and release history

**Version 0.40.0** gives the [village workshops](docs/village-workshop-houses.md) proper houses: a gabled mill annex, a real crushing-wheel hall and Crusher profession, and a Presswright in a converted toolsmith's house. Existing washhouses, forges and industrial buildings gain architectural detail, and four golem workshops regain their obstructed rear drives. Older commissioned layouts remain supported.

**Version 0.39.1** adds the [Clockwork Flintlock](docs/clockwork-flintlock.md): an early single-shot pistol with belt-fed cartridges, a moving chamber cog, its own combat ranks, copper repair and investment, and three Equipment bench fittings. Shared player Marksmanship develops through bows, crossbow arrows and the pistol. The same pistol develops through the flintlock phase; energy conversion remains future work.

**Version 0.39.0** develops [Clockwork armor](docs/clockwork-equipment.md) into a persistent mechanical suit: five visible stages, material-colored faceplates, moving cogwork, visible fittings, and a dedicated Defense skill tree. Armor and accessories explain their compatible fittings in tooltips and JEI. The Work Belt uses the linen bag artwork and appears on the player with its fitted magnet; legacy field bags migrate with their contents.

**Version 0.38.0** adds [passive skill trees](docs/skill-trees.md): seven disciplines, visible prerequisite paths, skill-XP purchases and refunds, monster fighting, swordsmanship, shared bow/crossbow marksmanship, and repeatable mastery with diminishing returns. Press **K**, use the inventory **Skills** button, or run `/coppermine skills`. Existing practice funds the trees without lowering earned ranks or spending vanilla XP.

**Version 0.36.5** adds [early gunpowder and alternate washing lines](docs/powder-and-washing.md): charcoal/flint crafting, efficient mixing, zinc-washing powder, and new tin/gravel and gold/sand washing. The Advanced Refinery offers four processing routes and a dedicated Products export role.

**Version 0.36.4** adds [Metals & Gems](docs/materials-shelf.md) to Ada's chat and quest-book shop. Each of ten ingots and ten sheets unlocks independently when first obtained, as does diamond; emerald is available immediately. Five new sheet forms use ordinary one-ingot pressing recipes.

**Version 0.36.3** adds a shared [storage transfer slot](docs/storage-transfer.md) to Project Tables, both refineries, storage-upgraded Work Belts, and storage-bearing golems. Insert a packed storage item, choose Import or Export, and move the supplies that fit without placing or dismantling the donor.

**Version 0.36.2** sends quest and skill material rewards into the equipped Work Belt before player inventory, including mining pockets and hand-sifting yields. A Create Chute or hopper can fit Gathering at a plain Project Table; ordinary Omni drops already collect into an equipped belt without that treatment. See [belt collection and rewards](docs/belt-workshop.md).

[WorldEdit](docs/worldedit.md) is a wand-gated building editor that saves structure templates and adds finished houses and workshops to survey-village pools.

[The Proving Ground](docs/proving-ground.md) is a flat Creative test dimension, reached through a cheap Proving Gate. It holds the largest village and a showcase of every village building, with exports for agents and live template replacement.

[The Village on the Clock](docs/village-industry.md) adds specialist building commissions, ore plants, shared village advancement, and mobile worker dispatch.

[Village works and the Work Belt](docs/village-works.md) adds native merchant parcels, construction commissions, and portable counted storage with a terminal and three magnet tiers.

[The portable belt workshop](docs/belt-workshop.md) puts belt access in the Omni's normal mode selector and fits a Project Table or Toolmaking-gated refinery onto the belt. Belts and packed companions accept compatible workshop upgrades through Equipment.

[Beyond the Last Address](docs/end-journey.md) teaches the End expedition from Sky, Ocean, Stone and Hub homes: supply a Wilds stronghold trip with your factory, fill a normal portal and keep a dependable address home.

[The Millwright's Exchange](docs/world-starts.md#the-hub) is a clockwork hub with floor gates, a working waterwheel lesson and a field manual. Teams can keep a base in every home-world type, craft direct travel gates, and move portals with a crouching Omni-Tool. The [refinery heat bay](docs/advanced-refinery.md#heat-below-or-a-hearth-inside) accepts a fitted Solar Hearth to free its bottom connection.

[Clockwork equipment](docs/clockwork-equipment.md) adds persistent armor, accessory slots, windable spring cells and a wearable Rotor Harness derived from the Chopper.

Sky Island, Ocean World and Stone Block now have working settlements, wild landforms and guarded vaults in fresh terrain. Pick a [survey route](docs/exploration-sites.md), pack a [field bag](docs/garden.md), or build the [boat-hulled Clockwork Chopper](docs/clockwork-chopper.md).

[Advanced Refinery and benchhands](docs/advanced-refinery.md) adds the complete twin-source production workshop, shared Project Table storage, Mixer and Press Golems, and green precision-fitting accents. Version 0.36.1 adds golem-requested ingredient heating and permanently remembers earned fabrication drawings.

The [clockwork machine art guide](docs/clockwork-machine-art.md) shows the signed-RPM drill, exposed drive sockets, service plates and material silhouettes in the native client.

The [docked golem guide](docs/docked-golems.md) covers naming, paint and the five tool sets. [Mobile golems](docs/mobile-golems.md) add rear-coupled docks, spring batteries, separate engine fittings and registered supply runs. The [workshop production guide](docs/workshop-production.md) explains how to protect materials, maintain part stocks and dispatch station orders to a crew.

[Machine visual refresh](docs/machine-visuals.md) gives the precision fittings Create-sized profiles, adds RPM-driven inspection gears and fans, and fixes kelp and carbon pellets under kiln fan heat in 0.35.0.

[Compact direction controls](docs/shift-transmissions.md) add an Inverted Gearshift, a Gearshift Gearbox and an Inverted Gearshift Gearbox. Turn shaft power around a corner and choose the default direction in one block. Create Wrenches rotate the gearbox plane.

[Compound Gearboxes](docs/compound-gearboxes.md) pack one to six paid cogwheel stages into a single andesite case. Fixed ratios from 2:1 to 64:1 boost or reduce shaft speed: a five-stage case takes 8 RPM to 256, and a six-stage case takes 4 RPM to 256. The wheel bank keeps its original stress capacity. Existing Omni Gearbox frames also have clean, non-overlapping corner joints.

**[Precision extraction](docs/precision-extraction.md)** adds a Precision Funnel and Chute with JEI ghost samples, fair selection and complete recipe orders. Feed belts and Mechanical Arms in exact ratios, or point the same inlet into Coppermine Conduits and enable insertion faces at your destinations.

**[The Last Siding](docs/skyblock-trial.md)** is a separate skyblock trial. Use a map built for this release or choose a new [Sky Island](docs/world-starts.md). Work your first minerals out of the stream, build a Create Millstone, and earn the crushing wheels. [Six cumulative mesh tiers](docs/refinery-meshes.md) sift cobblestone, sand and gravel by hand and fit the existing refinery line, opening quartz, glowstone, lapis, amethyst, tin and reliable gold. Concentrated **Solar Thermal Panels**, **Coppermine Conduits**, **Insulated Thermal Cells**, and a **Solar Heat Receiver** let you focus nine mirrors into Kindled heat to alloy **Brass**, press **Diamonds**, boil steam, or fire an **Integrated Kiln** without hunting a Blaze. Once you enter the Precision Age and build a Mechanical Arm, a shaft-powered **Mechanical Assembly Golem** stationed behind your **Project Table** lets you drag any Sequenced Assembly product from JEI into its ghost target slot and assemble Precision Mechanisms, Train Tracks, and Sturdy Sheets directly out of the Project Table's supply drawer.

[The Quarry Works](coppermine/PLAY.md#compact-your-existing-quarry) adds a three-pass Milling Column and a [single-block Paired Roll Crusher](docs/evidence/single-block-crusher.md). Earn the drawings on your existing Create machines. Set the column to two passes for pure gravel. Feed that gravel into the crusher for mixed metals and clay. The crusher's gearbox drives both rolls from either side collar. Older paired installations keep working in place. If you have yet to find lava, a [two-stick Fire Starter and Stone Crucible](coppermine/PLAY.md#make-your-first-bucket-of-lava) will make your first bucket from cobble and logs. Once you have a Mechanical Drill, you can seal a drill, lava bucket, water bucket, hopper or chute, and barrel into a one-block **Cobble Crucible** that buffers 27 stacks and feeds machines below automaticallyâ€”and fit swappable **Deepslate**, **Nether**, or **Obsidian Crucible Cores** once you press your first Basin samples of Netherrack and Obsidian to supply Cinder Flour, Nether Quartz, Soul Sand, Blaze Powder, and Sturdy Sheets on a Sky Island.

For a built example, visit [The Quarry Works workshop](docs/quarry-works-tour.md). This separate singleplayer save has a working cobble drill, two-pass column, paired rolls, filtered wash line, kiln and a neighboring first-brass foundry. You can walk up to each machine and try the controls.

[The Fanworks](coppermine/PLAY.md#retrofit-the-wash-house-and-kiln) adds a four-fan **Hydraulic Washing Chamber** and a one-fan **Thermal Exchanger** for the underside of an existing Integrated Kiln. Work a real sample on a fan depot and read the plate with paper to earn the drawing. The fluid stays inside each machine, the shafts supply power, and Create pumps can fill and drain the front coupling. [See the working machines.](docs/evidence/fanworks-client.md)

In [The Assay Office](docs/assay-office.md), two clerks disagree on what a measure of iron fines is worth. A Millstone can turn cobble into sand, sand into gravel, then sift gravel for iron. Crushing Wheels recover copper and zinc as well. Wash a sample before firing it to get two nuggets from the same starting material. The quest book pays out a first wheel pair for a working mill and a weighed batch.

The [Quarry Refinery](docs/quarry-compaction.md#run-the-quarry-refinery) mills cobble twice and crushes the gravel inside one block. One standard compact water mill at 32 RPM is enough for the dedicated line. Both the refinery and the standalone column offer sand-only and gravel-only bottom output. The column also accepts an inventory sample for custom sorting in Pass 3.

Crushing gravel also gives one **Clay Dust** alongside the three metal fines. Four dust make one clay ball. Crushing sand still gives a whole clay ball per sand. The [quarry guide](docs/quarry-compaction.md) covers the compact machines. The [island resource plan](docs/island-resources.md) lists the remaining gaps for a bare-island start.

Gravel has a **70%** chance of one Coal Dust in the Crushing Wheels or an **18.75%** chance in the Millstone. Eight dust make one coal. A mechanical press over an unheated basin compacts two stone and one gravel into cobbled deepslate. The wheels return the gravel plus one redstone grit, with an independent **20%** chance of a second grit and **25%** chance of bone meal. Four grit make one freight fare. Four cycles guarantee enough grit using eight stone and a reusable gravel; bonus grit can finish the fare sooner.

[The Millwright’s Ledger](coppermine/PLAY.md#bring-water-power-to-the-quarry) pays out a Speedometer and Stressometer for a running water wheel. Measure the fast end of a four-wheel drive to earn the Project Table drawing for a one-block water mill. A bank of four large wheels can earn both drawings at once. Either compact machine can power the quarry millstone for Ada’s glazing sand. Right-click a mill with an empty hand to choose its output gear. A standard mill can run a press at 128 RPM or leave room for another machine at 64 RPM. [See the two mills on a working flume.](docs/evidence/hydraulics.md)

In [Postage from the quarry](coppermine/PLAY.md#send-the-quarrys-first-shipment-home), Ada asks the quarry to pay its own way. Crushing four cobbled deepslate guarantees four redstone grit and four gravel, with a chance of extra grit and bone meal. Craft the grit into one Quarry Redstone and use it at the Field station to send a load home. Its first successful delivery earns a signed manifest and a comparator for the receiving barrel.

For longer runs, [pack nine matching fines into a pile](coppermine/PLAY.md#save-coal-with-piles). A kiln fires the whole pile into an ingot in ten seconds. A water fan doubles a dry pile into two washed piles, and a lava fan can fire the shipment using rotation alone.

Once you have run a working kiln or sent freight in both directions, you can fabricate its one-block counterpart at the Project Table. A compact kiln can feed a freight station through an ordinary hopper. Existing machines, addresses and milestones stay useful. See the [machine integration checks](docs/evidence/integrated-machines.md).

Mine your Project Table or Integrated Kiln to move it. The dropped block carries its inventory, upgrades and settings. Place it to resume a pinned recipe or a half-finished smelt. [Moving and resetting workshops](coppermine/PLAY.md#move-or-reset-a-workshop) explains when machines stack and how to recover fitted upgrades.

Scroll over an expanded Project Table drawer to turn the page. **Find** searches every drawer page. In the table’s **Sides** panel, choose **Output** on the face touching a hopper or extracting funnel to make the pinned recipe on demand. The kiln’s **Sides** panel lets you put an outlet where your workshop needs one. A [tested Create layout](docs/evidence/create-workshop.md) feeds the kiln through a chute and sends ingots to the bench through an andesite funnel. The [workshop screenshots](docs/evidence/workshop-controls.md) show both controls in the game.

Fieldwork introduces the Project Table from the opening page. Signing home earns the barrel and copper for its drawer. Completing the four-stone trial pays for one full compact kiln, so you can keep the old furnace working. The press earns three paper fares for the commissioned line. Each supply can be claimed once by the crew.

For a first meal, gather wheat seeds from grass, press two into a patty in your inventory and toast it on a campfire. A reusable mess tin lets a home kitchen supply a working mine. The Survey Cord measures the horizontal span between proposed station sites before you build.

An early Project Table keeps your unfinished grid, pins a recipe for repeat crafts and starts with 27 different supplies. All matching dirt, for example, shares a single slot showing its total. Each slot starts with room for four normal stacks of its item; [Storage Matrices](docs/advanced-refinery.md#storage-matrices) increase that depth. Withdrawals have the normal Minecraft stack size. Fit [Barrel Drawers](coppermine/PLAY.md#when-the-supply-drawer-fills-up) to add 27 slots at a time. The upgrade limit scales with the registered item count, including installed mods.

See the [quest authoring guide](docs/authoring.md) and earlier [server gameplay checks](docs/evidence/demo-server.md), [passenger round-trip test](docs/evidence/passenger-service.md) and [ZIP verification](docs/evidence/release-check.md).

## Legacy development profiles

These earlier experiments are separate from the shipping game. For the complete pack, use the [Coppermine profile](docs/client.md#run-create-coppermine).

### Guidance pilot in the NeoForge development client

Open PowerShell in this folder. On this PC, Java 21 is installed alongside Java 23. These commands select the development JDK for this shell and start the quest pilot.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\gradlew.bat runClient -Pguidance
```

Create a survival world in the pilot, open the inventory, click the quest book and select **First Workshop**. The book walks through making a furnace, feeding its output into a chest, and checking a batch of four stone. The final checkbox records the player's observation. The kiln stays useful afterward for stone, glass and other furnace recipes.

| For this session | Gradle command |
| --- | --- |
| Clean Minecraft and NeoForge | `.\gradlew.bat runClient` |
| Pack with the first quest chapter | `.\gradlew.bat runClient -Pguidance` |
| Local dedicated server with the same mods | `.\gradlew.bat runServer -Pguidance` |
| Local dedicated server without gameplay mods | `.\gradlew.bat runServer` |

No launcher import or Microsoft sign-in is needed for the development client. Each client and server uses its own directory under `runs/`. The launcher’s existing worlds and profiles are separate. The first run downloads missing game and tool files, then Gradle reuses its cache. The default build skips Minecraft source decompilation. Add `-PfullSources` if you want matching Minecraft sources for debugging.

The server uses `127.0.0.1:25565` and a development identity. Use it on this machine only. To stop it, type `stop` in its terminal. A new server directory needs its operator's [Minecraft EULA](https://www.minecraft.net/eula) acceptance in its own `eula.txt`. Singleplayer works independently of the dedicated server.

### What is in the earlier guidance profile

Minecraft **1.21.1**, NeoForge **21.1.268**, and Java **21** are pinned in [pack.lock.json](pack.lock.json). The development build uses the [NeoForge Mod Development Kit](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle) and [ModDevGradle](https://github.com/neoforged/ModDevGradle). The 0.2.0 guidance profile includes JEI, FTB Chunks and FTB Quests with FTB Teams, FTB Library, Architectury and MezzConfig. Its fetch helper needs Python 3.11+ and curl for a fresh download. Use the shipping profile for Create, Coppermine and the freight network.

Press **E** and use the JEI search at the bottom right. Search for "hopper" and click its icon to see the recipe. Press **M** in the world to open the map. Right-click a location to add a waypoint. Press **C** with the map open to manage chunks. Left-click to claim, then Shift + left-click to force-load. Shift + right-click removes the loading ticket and right-click releases the claim. Singleplayer worlds must remain running for their machines to tick.

## Pack planning

* [Mod shortlist and opening playtest](docs/mod-roadmap.md) records the suggested build order and the question each addition should answer.
* [Pack-owned quests and rewards](docs/quest-system.md) is the primary plan for authoring new quest lines independently of the mod list or ages.
* [Optional story and field-journal experiment](docs/story-quests.md) explores how a discovery could change a later quest.

### Add or change pilot content

* **Try a mod locally.** Close the game, put its NeoForge 1.21.1 jar and required dependencies in `runs/guidance-client/mods/`, then rerun the guidance client. Use a fresh world for experiments. For a multiplayer mod, test the corresponding server files in `runs/guidance-server/mods/` too. Client-only mods stay on the client.
* **Keep a mod in the pack.** Add its verified file to [the guidance mod lock](pilots/guidance/mods.lock.json) for mods that belong on both sides of this pilot. Remove the duplicate loose copy **that you added** before relaunching. Gradle loads the exact locked files and verifies their hashes. Preserve a backup before changing a world that matters.
* **Edit the quest book.** The versioned source is in [the quest overrides](pilots/guidance/overrides/config/ftbquests/quests/). The run task seeds the game directory and preserves files edited in-game. Copy intentional edits back into the source, then compare both trees before packaging. If source and local edits disagree, Gradle prints the two file paths.
* **Export the pilot.** `py -3 scripts/guidance.py build --profile guidance` writes an optional CurseForge import ZIP under `dist/`. It contains file references and our quest chapter. Development runs use the Gradle commands above directly.

The [design brief](docs/design.md) explains the proposed ages and a candidate freight-lift milestone. The [utility guide](docs/utilities.md) covers quest guidance, recipe lookup, mapping, chunk-loading budgets and age enforcement, along with what to test before adopting each.

### Pilot verification history

The guidance client opened **First Workshop** in the fresh survival world **Mycraft Workshop Test**, with commands off. The first task is available, the next two have prerequisites, and the player starts with no quest rewards or pre-completed tasks. [View the first quest in-game](docs/evidence/first-workshop-in-game.png).

In 0.2.0, JEI displayed the hopper crafting recipe, the map drew the terrain and the saved waypoint survived reopening. In a pair of remote claimed chunks, the FTB-loaded furnace made three stone while the control made zero. After releasing the loading ticket, the first furnace stopped advancing as well. [Chunk-loading evidence](docs/evidence/chunk-loading.md) · [Recipe screenshot](docs/evidence/jei-hopper.png) · [Map screenshot](docs/evidence/ftb-terrain.png).

On December 6, 2026, the clean development client reached the title screen. The 0.1.0 local dedicated server started with all four original pilot mods, reopened its world on a second launch, and returned Minecraft protocol 767 on loopback. FTB Quests loaded one chapter with three quests and no reward tables, including after a reload. In a temporary server test, a furnace smelted four cobblestone and a hopper delivered all four stone to the chest. The test removed its blocks and force-load ticket, saved the world and shut down the server cleanly. This checks the machine the final quest describes. Its checkbox is still a player report.
