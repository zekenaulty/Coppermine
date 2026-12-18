# Pots and the Gardener Golem

Grow crops and trees in pots instead of fields. A pot holds its own soil and water and grows its plant on a timer, so nothing spreads into the world and no tree needs room to grow.

## Pots

**Flax supplies string for your field gear.** Find two flax seeds in a new starter barrel, or craft a seed from wheat seeds and leaves in an existing world. Sow it on farmland or in a Crop Pot with ordinary crop soil. A ripe flax plant yields fibre. Your Gardener can harvest the pot and leave the flax planted. Craft two fibre into two string, then use string, leather and copper to make a Work Belt. The belt uses the linen bag's familiar pouch graphic and takes Barrel Drawers for storage. See [the Work Belt](village-works.md#work-belt).

Owned Linen Field Bags convert into Work Belts when carried, keeping their names and contents. A converted bag receives enough drawer space for everything it held. If an unusual stored item cannot enter belt storage, the old bag stays intact: empty it normally, then it can convert. There is no separate Field Bag recipe or shop listing.

| Pot | Recipe (crafting table) | Plants | Grows in | Yields |
| --- | --- | --- | ---: | --- |
| Crop Pot | 3 terracotta, a flower pot and 1 dirt | Seeds and crops (wheat, carrots, potatoes, beetroot, modded crops), sugar cane, kelp, bamboo, cactus, sweet berries, nether wart, cocoa, and melon and pumpkin seeds | 1 minute (30 seconds watered) | The crop's own harvest at full age; cane, kelp, bamboo and cactus give two; melon and pumpkin stems give their fruit. The plant stays for the next round |
| Tree Pot | 6 terracotta and 2 dirt | Saplings | 3 minutes (90 seconds watered) | 4 to 6 logs, plus the leaves' drops: saplings, sticks and apples |

### Soil and water

A pot needs soil in its soil slot before anything grows, and the soil has to suit the plant:

| Plant | Soil | Water |
| --- | --- | --- |
| Crops, berries, melon and pumpkin seeds, bamboo, saplings | Earth: dirt, grass, coarse or rooted dirt, podzol, mycelium, farmland, mud, moss | Optional: a watered pot grows twice as fast |
| Sugar cane, kelp | Earth or sand | Required |
| Cactus | Sand or red sand | None |
| Nether wart | Soul sand or soul soil | None |
| Cocoa | Jungle log or wood | None |

A pot holds one bucket of water, and plants never use it up: once a pot is watered, it stays watered. A pot with the wrong soil, or with no water for a plant that needs it, waits; its screen says what it needs.

### Filling a pot

By hand, use an item on the pot:

- A water bucket fills a dry pot.
- A soil block fills an empty soil slot.
- A seed or sapling plants an empty pot.
- Bone meal skips a quarter of a crop's growth, or a sixth of a tree's.

Use an empty hand to collect the harvest. When there is nothing to collect, or when crouching, an empty hand opens the pot's screen.

The screen has the seed, soil and bone meal slots, a six-slot output tray, and gauges for water and growth. Take the plant or soil back out from there.

A ripe pot harvests itself into its output tray, and the plant stays for the next round. If the tray is full, the pot waits ripe until there is room. Bone meal in the bone meal slot is used every 10 seconds while the plant grows.

### Hoppers, chutes and pipes

Pots work with hoppers, Create chutes and funnels, and anything else that moves items through the standard NeoForge item interface:

- **In:** soil, the seed and bone meal go into their slots from any side.
- **Out:** only the output tray can be pulled. Automation never takes the soil or the plant.
- **Water:** pipes, Create fluid pipes and spouts can fill the tank from any side, and nothing drains it.

A hopper above with dirt, seeds and bone meal, and a hopper below, makes a self-running crop pot.

### Locking a pot to one plant

Each pot has its own **Grow** slot. Click it with a seed or sapling, or drag one there from JEI. This requests that exact plant without spending the sample. Put the matching seed in the Project Table or refinery drawer for the Gardener, or plant it yourself. When you change species, the old seed and any ripe harvest go into the pot's tray. If the tray is full, empty it and try again.

Right-click **Grow** to clear the request. The planted seed keeps growing. To leave a pot fallow, clear its request and take the seed out. A Gardener leaves empty, unconfigured pots open for you.

## Gardener Golem

Fabricate it at a Project Table from a Crop Pot, a Tree Pot, an andesite casing, two shafts and a cogwheel. It needs the first kiln lesson.

Place it facing a Project Table or Advanced Refinery, then put pots anywhere in the 26 blocks around it: beside, above, below or diagonally. Power it at the rear or underneath. On each action, it does the first of these that applies:

1. Empties a pot's output tray into the drawer. If the drawer is full, the tray waits.
2. Harvests a ripe pot into the drawer.
3. Gives a pot the soil its plant needs from the drawer. If the pot holds the wrong soil, the old soil goes back to the drawer.
4. Plants the exact seed requested by an empty pot when it finds one in the drawer. It also tends plants you put in by hand.
5. Waters a dry pot that uses water, once. The water comes from a Spring or fluid tank in reach first. Then it comes from an Advanced Refinery's reservoir, a bucket at a time and only while the reservoir holds at least 2,000 mB, so the refinery always keeps 1,000 mB. Last, it uses a water bucket from the drawer, and the empty bucket goes back.
6. Uses one bone meal from the drawer on a growing pot. The pots take turns, so a quick crop can't starve a slow tree.
7. Composts eight surplus plant items with one gravel into one dirt.

The Gardener also reaches chests, barrels and Item Vaults beside it. It fetches soil, seeds and bone meal from them when the drawer runs out, and puts harvests there when the drawer is full. See [Golem reach](golem-reach.md).

**Tools.** A hoe adds one main produce to each crop harvest. Shears add two leaves to each tree harvest. A Gardener prefers a working Omni-Tool with the right head and trains that function when it delivers the harvest. A single tool with both heads can serve both jobs from one socket. Supply the tool’s core metal for repairs in the drawer or in storage within reach.

**Automatic heads.** Fit a Toolmaking Module to the gardener’s table. Place the Gardener or open its dock after reaching the same Harvest rank the Toolmaking bench asks for. Leave an Omni-Tool and an ordinary hoe or shears in its drawer or nearby storage. The Gardener uses the physical donor to add the head for an assigned pot. It can use an ordinary tool already in its socket as the donor. It keeps named or enchanted tools intact. Without fittings, a Gardener can still tend pots and use or craft ordinary hoes and shears when needed.

**Harvest finds.** A harvest the Gardener makes with an Omni-Tool rolls the harvest find that the same harvest would give you (#259). Your own pot harvests earn finds only through an Omni-Tool, so a plain hoe or shears roll nothing.

- **The same roll as yours.** The odds come from the Gardener's Harvest practice at the rank yours would give (1 in 14 at first, 1 in 4 at the top), with the same guarantee: its first find within 10 harvests, later ones within 20 down to 11. A seasoned Omni-Tool shortens the guarantee.
- **The same yields.** A wheat find holds wheat and seeds, an oak find logs, sticks or apples, and so on.
- **Its own talents.** It buys Gleaner, Field Bounty, Timbercraft, Harvest Discoveries and the Woodland, Fieldkeeper's and Forester's Masteries with its own Harvest practice; see [golem talents](skill-trees.md#golems-and-the-skill-trees).
- **One transaction.** A find is stored with its harvest, so both land or neither does. A harvest that can't be stored keeps its roll for its next attempt. The pot rings when a find lands.
- **No Minecraft XP.** The Gardener keeps its own find ledger, separate from yours, and earns no Minecraft XP. Flax seeds never come as a discovery, because they need their owner's garden introduction and a golem has no record of it.

Planting, watering, bone meal and compost raise its Harvest practice but roll nothing, because a player earns finds only from harvests. That practice still sets its rank, so a Gardener's rank can rise faster than yours would from the same harvests. These deviations are open for review on #259.

While a Gardener is working, its pots leave their harvests to it, so the tools get used. A pot with no working Gardener beside it still harvests itself into its tray.

Composting only uses plant matter a vanilla composter accepts, and never takes any item below one stack (64). It stops once the drawer holds a stack of dirt. Each action takes 1,024 units of rotation: 32 ticks at 32 RPM, 4 ticks at 256 RPM.

Use the Gardener with an empty hand to open its tool slots and see its current work and harvest, planting, watering, bone meal and dirt tallies. One Gardener can tend wheat in one Crop Pot, carrots in the next and oak in a Tree Pot. Choose each species at its own pot.

New homesteads begin with a real oak, spare saplings, a sown wheat field and a cane channel. They provide no Crop Pots or Tree Pots. Fell and replant trees to build your Harvest skill; once you make an Omni-Tool, using it on those trees also develops its Woodcutting. In Stone Block, keep the lit planting pocket clear for regrowth and dig out more room when you want a larger grove.

Your first pots come from fired clay: mill dirt into Clay Dust, craft clay balls into clay blocks, then smelt the blocks into terracotta. The barrel holds four sand for cane or cactus when you are ready to expand. See [The Homestead start](world-starts.md#the-homestead) for the opening loop.

## Bone meal from deep stone

Crushing cobbled deepslate now also has a 25% chance of bone meal. An Advanced Refinery's deepslate lane, a Paired Roll Crusher or a pair of Crushing Wheels on a deepslate source will keep the Gardener supplied.
