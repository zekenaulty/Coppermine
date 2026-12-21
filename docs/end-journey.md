# Beyond the Last Address

Sky Island, Ocean World, Stone Block and the three corresponding Hub homes all use the same route: **home → Wild Gate → Wilds stronghold → ordinary End portal**. The End itself keeps Minecraft's arrival platform, dragon, exit, gateways, outer islands and crystal respawning.

## Supply the expedition

1. Craft a Wild Gate from four Obsidian, four Gold Ingots and a Compass. Place it and use it with an empty hand. The first crossing builds its paired return gate. Mark that address on your map before walking away.
2. Obtain Ender Pearls from Endermen in the Wilds, or barter Gold Ingots with adult Piglins in the Nether. Wear gold armor for bartering. Wilds and Nether creatures follow the world's difficulty. Home-world hostile spawning stays suppressed; a peaceful home is not an Enderman farm. On global Peaceful difficulty, choose a mob-acquisition difficulty before expecting hostile-mob drops.
3. The existing Kindled Basin recipe makes one Blaze Powder from **two Cinder Flour, one Luminous Grit or Glowstone Dust, and one Coal Dust**. Netherrack processing and the mesh line supply those materials. Suitable solar heat starts this route without an End ingredient or captured Blaze. Nether Blazes and the Cinder Exchange strongroom also supply Blaze Rods. JEI contains the live recipes, including four powder and one flour compressed into a Blaze Rod.
4. Craft one Pearl with one Blaze Powder for each Eye. Pack at least twelve Eyes and spares: bearings can break an Eye, and an unfilled portal needs twelve. Take food, armor, blocks, water and tools. Sleep in a safe bed or choose a usable home arrival before leaving.
5. Throw Eyes **in the Wilds**. Follow their bearing and recover surviving Eyes. Take another bearing farther along; when the bearing reverses, search underground for the stronghold. Explore its native corridors for the portal room.
6. Fill the empty inward-facing frames through ordinary Survival use. Each inserted Eye is consumed. The last empty frame activates the portal. Step in when prepared for the normal End.

This provides a use for the factory's gold, cinder, coal and luminous-material lines. It adds no substitute Eye recipe or End ingredient to the gate or powder supply. The Cinder Exchange strongroom also has a chance to yield Ghast Tears.

**Beyond the Last Address** is optional and open independently of Age II. Carry a Wild Gate for six toasted seedcakes and sixteen torches once per crew. In a Wilds home or with access to a shared gate, you can start the search directly. The Supply Shelf sells four Obsidian for 40 XP at Mining 6 or after crafting or fitting a Crucible Core.

Carry twelve Eyes in one stack for the supply milestone. A partly filled or active portal can take fewer. Entering the End opens the fight, return, gateway and resummoning pages together so a traveller can use an exit another crew opened. Each personal journal entry still requires its own advancement. The field manual also has four short reference pages about the journey.

## Keep an address home

A valid player-chosen **bed or respawn anchor has priority**. Visiting a Sky, Stone or Ocean home gate keeps that choice. Explicitly using `/coppermine home set` still chooses a forced home arrival. Sleeping later replaces that forced choice with the bed, as in Minecraft.

If the native respawn point is missing, obstructed or unsafe, the return tries the player's matching founded home, a saved entry address owned by the current team, the selected home and the team's other founded homes. The shared Overworld arrival is the final home-side candidate. Each search stays within twelve blocks horizontally and four blocks vertically of that address's floor. It does not use the Stone world's heightmap roof, regenerate a homestead, carve a pocket or replace a player's obstruction.

Every traveller saves their own entry record. A different teammate selecting another home while that traveller is away does not change the saved record. Leaving a team invalidates its ownership stamp. A valid personal bed remains the explicit choice even when the team selection changes.

First completion retains the credits and their native respawn callback. Death and later portal exits use the same fallback policy. A fallback reports its destination in chat. If every home-side candidate has been made uninhabitable, an End traveller remains on the ordinary End arrival platform with a notice to restore a landing. That last resort does not grant End access to a new player.

## The continuing journey

Defeat the ordinary dragon to open its exit and onward gateway. The outer islands retain End cities, Chorus and Shulkers. Four End Crystals around the central exit start the native dragon respawn; their Glass, Eye and Ghast Tear costs remain in JEI. Gateways and dragon respawning are not replaced by Coppermine machines or quests.

The **Last Siding archive** has a separately authored dormant ring. That ring is an optional route for that archive, rather than a feature of ordinary preset creation. Both routes need normal Eyes and lead to the same End. The older archive verification used supplied Eyes; it did not establish an earned supply or completed dragon journey.

## Runtime and authoring

`EndJourney` owns return receipts in the player's persisted data, stamped with their team owner. Native beds and anchors are resolved first. NeoForge's `PlayerRespawnPositionEvent` supplies first-completion and death handling. Repeat exits call `ServerPlayer.findRespawnPositionAndUseSpawnBlock` directly, so `EndExitMixin` applies the same resolver only to an active, non-removed End player. The credits' removed player remains under the native respawn event. No portal, dragon-fight or End-generation code is replaced.

The approved quest source is `coppermine/content/chapters/09-end-journey.json`. Inventory, dimension, kill, gateway and summon advancements attest the corresponding steps. A returned-home fact is recorded from an actual End departure or completion respawn. Keep facts and future narrative proposals separate; a quest writer cannot grant completion. Preserve the chapter and node IDs when editing the text.

World verification should label its starting conditions. A test supplied with a gate, Eyes or combat assistance establishes interaction and lifecycle behavior; it does not establish an earned raw-start run. Recipe checks, acquisition routes, real material consumption, native world placement and return tests provide distinct evidence.

See [the native journey and return evidence](evidence/end-journey/README.md) for verified costs, coordinates, restart behavior and test limits.
