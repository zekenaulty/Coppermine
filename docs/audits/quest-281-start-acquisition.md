# Issue 281 — Start-aware acquisition and portable collection

Static source review at e6400fb0ace034bab6522d5d20e1d32bb3105b8e; no live playtest. Supersedes the assumption in opening-foundations that Omni-Tool and Project Table must first be crafted.

## Shared starting infrastructure
StartBuilder.build provisions Cobbleforge, wheat/cane farms, springs, workshop and tree for SKY/OCEAN/STONE/WILDS. Workshop includes placed Project Table and furnace, barrel with stone pickaxe/axe/hammer/shovel/hoe, saplings, bread, seeds, kelp, bone meal, bucket, spring, companion and Omni-Tool. Wheat farm has 24 plants at varying ages, not guaranteed ripe. Default vanilla provisioning not established by this class. Teach use of existing equipment before replacement crafting. Do not require a new table or tool solely for quest credit.

## Material acquisition
Fiber Mesh: four sticks plus four wheat OR string. HandSifting requires main-hand mesh, genuinely flowing water, four units of one feed (offhand plus equipped belt), recipe match and permission to modify. Shared cooldown 40 ticks. Records first_hand_sift for any valid feed, not only cobble. MiningSkill adds two marks for eligible survival players; pocket dry limit and rank-dependent random flecks supply copper/zinc/flint/coal, not guaranteed copper every sift. Cobble fiber recipe guarantees andesite and iron nugget. Distinguish deterministic base products from probabilistic skill bonuses. At 20 TPS cooldown alone bounds throughput to 30 handfuls/minute; not a measured rate.

## Work Belt
Recipe: two leather, three copper ingots, string. Flax seed recipe uses wheat seeds + leaves; two flax fibres produce two string. Four fibres + dried kelp OR four rotten flesh produce one uncured leather; furnace cures one leather. Thus plant route for two leather and at least one string costs ten fibres and two dried kelp, plus furnace fuel; actual flax harvest and leaf acquisition still need checking. No forced hostile combat prerequisite.
BeltContent.gather requires usable Omni-Tool, equipped belt and storage pages > 0; no UUID link check. OmniTool.treatDrops calls gather before checking Gathering treatment; treatment separately enables inventory fallback. Do not instruct manual linking or Gathering fitting as prerequisite to ordinary belt collection at this revision. Teach installing a drawer, equipping belt, mining and checking contents; verify actual UI and drawer recipe before publishing. Existing GatheringEquipmentGameTests source is evidence of intended behavior, not a test run.

## Candidate opening graph
Common provisioned start: locate supplies -> renewable cobble + wheat/timber (parallel) -> fiber mesh -> first sift -> material choices. Existing Omni-Tool and Project Table are parallel use lessons, not mandatory crafting gates. Plant fibre and copper acquisition converge on belt + drawer -> equipped collection -> portable processing. Conventional mining and vanilla crafting remain alternative paths. Keep first_hand_sift stable; avoid hard dependencies on optional reference cards.

## Evidence
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/java/dev/mycraft/copperline/StartBuilder.java
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/java/dev/mycraft/copperline/HandSifting.java
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/java/dev/mycraft/copperline/MiningSkill.java
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/java/dev/mycraft/copperline/BeltContent.java
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/java/dev/mycraft/copperline/OmniTool.java
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/sort_flax_seeds.json
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/spin_flax.json
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/uncured_leather_from_flax.json
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/uncured_leather_from_flesh.json
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/smelting/cured_leather.json
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/work_belt.json
- https://github.com/zekenaulty/Coppermine/blob/e6400fb0ace034bab6522d5d20e1d32bb3105b8e/demo/src/main/resources/data/mycraft/recipe/sifting/fiber_mesh_from_cobblestone.json

## Remaining
Verify default-world provisioning, flax growth/leaf acquisition, drawer recipe and quest advancement triggers; reconcile against main before changing authored cards. No gameplay changes. Foldstone and broader domain audit remain open.

## Current source reconciliation

Pinned revision: 551ba755b1c52688f9865ff3c91aa3cdbc5dd64f. Barrel Drawer requires a barrel, copper ingot and two iron nuggets in a three-column grid. Flax loot returns one seed, plus 1–2 fibres at age 7 and a 50% chance of another seed. Ten fibres therefore require 5–10 mature harvests without bonuses; this is not elapsed-time evidence. BeltContent.gather precedes the Gathering treatment check in OmniTool.treatDrops. A usable tool, equipped belt and storage pages are required. Sneak-interact with a Project Table with fitting in main hand and belt in offhand; access and modification checks apply, and payment is consumed only on successful fitting. Ordinary drawer installation adds pages subject to maxPages; matrices require existing pages and depth thresholds, magnets require existing pages and sequential tiers. Crop growth, leaf acquisition and end-to-end fresh-start collection remain unverified. Sources: BeltContent.java, OmniTool.java, recipe/barrel_drawer.json and loot_table/blocks/flax.json at the pinned revision. All 1208 required GameTests passed at this revision; this is not a fresh-start playtest.
