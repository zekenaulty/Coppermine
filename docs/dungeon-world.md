# The Underworks

The Underworks is a Minecraft expedition world of connected halls, stairs, working mechanisms and finite vault encounters. Establish a Dungeon Hold, explore with the equipment you have earned, read each room's clues, and leave conquered places behind you. A vault's guardians and shared cache do not reset for another payout.

## Prepare a return before a long expedition

Use a Dungeon Gate with an empty hand to reach your team's claimed Hold. Use the hub's gate or craft one from obsidian, copper and an amethyst shard. The Hold keeps its existing FTB team claim, crafting table, storage and exit gate. It uses the team's ordinary claim allowance; teammates share it, while separate teams begin at least 4,096 blocks apart. Keep the arrival floor and its headroom clear. Use the gate inside the Hold to return toward your recorded entry outside the Underworks.

Craft a Hearthstone from a compass, copper ingot and amethyst shard. A successful use returns to the team's claimed Dungeon Hold, including from another dimension. It requires an existing Hold, a valid team claim, a clear arrival, and a player who is alive, standing and dismounted. Try it near the Hold before depending on it deep underground. It is the Hold's gate that takes you back out to the wider world.

Food, torches, tools, armor and weapons retain their ordinary Minecraft uses. Players can mine, build, retreat and choose a route through real terrain. The quest chapter supplies guidance and witnessed milestones; it grants no equipment, materials, currency or workshop mastery.

### Keep the existing Copperline route useful

Name signed stops with `/coppermine name home <name>` and `/coppermine name node <name>`. After the press lesson, commission a new line by loading both stops and crouch-using a copper sheet at home. Transit Nodes let the line carry freight between worlds. Passenger service uses two stops in the same world. Existing commissioned lines remain open.

Once freight has travelled both ways, hold a Hearthstone in the main hand and sneak-right-click either signed station. One paper from the inventory pays for the ride to the other stop. Both stations must be loaded and the destination needs a clear landing. `/coppermine waypoint` lists the two stop names; `/coppermine waypoint <name>` also works from the departure station. Ordinary Hearthstone use in the air returns to the Dungeon Hold without spending paper.

## Find a place worth exploring

The Survey Compass keeps its existing Fieldwork survey requirement and Project Table replacement recipe. Crouch-use it in the air to select **Vaults**, then use it normally for a bearing. In the Underworks it asks the same deterministic room layout used by generation for a nearby vault court on the player's current deck.

The search examines at most 17 × 17 room candidates, eight rooms in each horizontal direction. Taking a bearing never force-loads or generates chunks. It points at the court's center; template placement and rotation determine where the actual seal stands. Follow connected passages, use the stairs to change decks, and take a new bearing when useful.

When all sixteen chunks of a candidate's 64 × 64 room are already available, the compass checks for an actual Survey Vault seal on the current deck. It skips a fully loaded room with no seal, including an ordinary room generated before the current layout and a claimed vault whose seal has become a barrel. A legacy seal still counts without encounter configuration or usable block-entity data. Seals on another deck do not confirm the bearing.

Missing or partially loaded rooms keep their unverified layout predictions. The compass has no complete persisted world index: a previously cleared court can be predicted again while its full room is unavailable, and a bearing does not prove that a place's contents are undiscovered or intact. It supplies no route or hidden trigger graph and awards no discovery. A conquered court with its seal still unopened remains a possible target.

The layout preserves reciprocal room connections and alternating stair sites across 23 decks, with floors from Y −48 to 304. It extends horizontally toward the world border as terrain is explored. In newly generated regions, a reserved Hold has a nearby vault selected one or two room connections away. Room purpose drives the local architecture: Hold, stairwell, vault court, junction, gallery, cistern, crypt and workhall. Neighboring rooms share material districts while their circulation and fittings differ.

## Read the caverns

Watch for a passage widening around the dark paving. A low tunnel can open into a rock chamber with a building across the floor. When the next deck has room, its walkway crosses overhead on a copper-edged bridge. If you reach a bridge first, look down for the roof of the hall below. Take a new compass bearing after changing decks.

The path circles each hall. Follow the copper arrows in the paving, with the light at the tail of each arrow. They lead to the entrance even if you arrive at the back wall. Look for a bell on the Bellfoundry Ring or a flame on the Cinder Exchange.

To change levels, look for a copper strip crossing the aisle into a stairwell. Both doorways face the same aisle. Walk up eight steps, turn around on the lit landing and climb the return flight. The railing on the other side of the top landing looks back down the first flight.

The terrain change appears in fresh territory on existing saves. If even one chunk of a 64 × 64 cell was already on disk when the save first opened after the update, all its decks keep their previous stairs and cave layout. The central five blocks of each open doorway connect across that boundary. The Proving Ground still displays each building in isolation so its survey markers enclose only the editable structure.

See the [in-game cavern and stair walkthrough](evidence/underworks/caverns.md) for views from both decks.

## Take an arena contract

Set the Survey Compass to **Vaults** and explore fresh Underworks courts. About half draw from the [eight library halls](../coppermine/src/main/resources/data/coppermine/underworks_library/v1/rooms.json). The rest draw equally from [six original courts](../coppermine/src/main/resources/data/coppermine/worldgen/template_pool/expedition/v1/underworks_courts.json), including the two arenas below. Partly explored cells keep their earlier selection. A bearing points toward a court of any kind.

In either arena a villager waits just inside the entrance. Use the steward to hear the offer. Sneak-use the steward to accept for the crew. You can walk the floor, check the cover and leave before signing. The entrance stays open throughout the fight.

| Arena | Fight | Champion's share |
| --- | --- | --- |
| **Bellfoundry Ring** | Clapper Jack opens with four little bell thieves. The second card pairs axemen with a gallery marksman. In the last round the Thirteenth Bell, an Escapement Colossus, winds both hammers. Step out of the ring of sparks before the blow, then close in during its recovery. | The **Last Bell of the Brass Watch** is a working bell for your base. The foundry pays in diamonds, gold, brass and machine parts. |
| **Cinder Exchange** | Madam Tallow auctions the strongroom in three lots. Dispatch the goblin runners, then use the two covered stalls to break the blazes' sightlines. The Gilt Bailiff, a hostile slag-plated iron golem, collects the final bid with an axeman at its side. | **The Auctioneer’s Last Call** is a playable goat horn. Its purse includes diamonds, emeralds, blaze rods and expedition supplies. |

The steward names each round and sparks mark the arrivals. Throw the ringside lever to call the later rounds. If the whole crew withdraws, the warning clock pauses. Defeated guardians stay off the card. On Peaceful, accept the contract, operate the lever, then show the steward a compass. A win opens the barred strongroom. Use the seal to turn it into a barrel. With Lootr installed, each player can collect a purse and trophy from that barrel. Without Lootr the crew shares its contents.

## Read the Counterweight Gallery

Across the aisle from the Moon, Bell and Sun balances is a stone relief from the original casting. Each red mark records where a weight once sat on its rail. Use the three handles and watch the real sticky pistons move their redstone weights under glass. The socket lamps tell you which weights are seated. The whole pattern has to settle for one second. You can move any weight back while experimenting. Once the seal accepts the pattern, it remembers it. Two gallery guards remain between the crew and a quiet strongroom.

### Inside the halls

These native client views show the authored rooms in a disposable review world. The champion and bidding-floor opponents were staged for the camera.

| The Bellfoundry champion | Crossfire in the market | The old assay balance |
| --- | --- | --- |
| ![The clockwork Colossus below the hanging bell](evidence/underworks/bellfoundry-colossus.webp) | ![Cinder Exchange firing lanes and market stalls](evidence/underworks/cinder-exchange.webp) | ![The brass balance above the three piston stations](evidence/underworks/counterweight-gallery.webp) |

## Complete a survey vault

The new Tide Pump, Relay Archive and Lost Foundry templates carry their own encounter definitions. Each has an entrance warning, native controls and indicators, two finite guardian waves, a barred cache niche and a completion output.

1. Enter the room to record its discovery, then cross fully through the marked encounter threshold. The room announces its first guardian wave and shows the approaches where guardians will appear.
2. Fight the guardians and inspect the room's clues. Its controls are actual Minecraft levers or buttons; nearby lamps show their state.
3. Supply the required signal. The mechanism's accepted solution is retained, and the second wave follows once the first wave has been defeated.
4. Finish the remaining guardians. The cache-niche bars open and the permanent completion output powers its adjacent lamp.
5. Use the seal to open the cache, then collect items from the resulting container. With Lootr installed, each player who opens it gets their own share.

The ordinary exit stays open during the challenge. Completion does not put loot into anyone's inventory. Personal quest credit and the world's one-time cache are separate: another player witnessing the clear can earn a field note without producing another reward container. With Lootr, that one container keeps a share for every player.

Warnings and signal delays use loaded simulation ticks. They pause when no eligible player occupies the room or any of the room's bound chunks are unloaded. Solved latches, sequence progress and the previous input levels are retained; saving and reloading while holding an input does not create a fresh button edge.

### The three mechanisms

The in-world clues are the intended way to solve these. This table also gives authors and testers the exact contract.

| Encounter | Native controls and clue | Accepted state and feedback |
| --- | --- | --- |
| **Tide Pump** | Levers at the **UPPER INTAKE** and **RETURN INTAKE** | Both on together latch the primed state. Each intake has an adjacent input lamp; the high lamp above the niche shows the retained solution. |
| **Relay Archive** | Buttons labeled **INDEX**, **READ**, **SEAL**; the clue says **READ → INDEX → SEAL** | Press and release each button in the stated order. A wrong order resets the sequence. Completion latches the filed state and lights the high indicator. |
| **Lost Foundry** | Draft lever; the clue asks for three full seconds of continuous heat | Keep the lever on for 60 simulation ticks. The live lamp shows power, the upper heat gauge shows the completed delay, and the final tempered state latches. |

These are data-authored uses of a common encounter runtime. Their controls and guardian rosters differ; none needs a bespoke player class, a new currency or a separate combat engine.

### Difficulty and conquered rooms

The world respects the server's Minecraft difficulty. On Peaceful, solve the mechanism without fighting guardians. In [Tide Pump, Relay Archive and Lost Foundry](expedition-settlements.md#at-a-ruin), use a compass on the iron bars beneath the high lamp. In the two arenas, show the steward a compass. Once the bars open, use the seal to reveal the barrel. Elsewhere, use a compass on the seal itself. In library halls, look for a viewing slit beside the gate.

The Hold's safe footprint and authored vault courts suppress ordinary ambient monster spawns so they do not obscure the authored challenge. Natural hostile spawning remains available elsewhere in the Underworks under normal Minecraft rules. An uncleared vault can still summon its own finite guardians on a hostile difficulty.

The shared encounter ledger remembers defeated guardians and completion. The gate opening and completion outlet have a one-time effect receipt: building new bars or replacing the outlet after victory leaves those player changes intact. A player's field notes are an account of what they witnessed, not ownership of the room's loot. The world remains available for exploration and building after conquest. Spawn wards control new ambient spawns; they do not form a movement barrier for creatures already present.

## Quest and journal evidence

[The authored Underworks chapter](../coppermine/content/chapters/09-underworks.json) compiles into the FTB quest book and native Copperline journal. FTB progress belongs to the team; native advancements and journal entries belong to the individual player.

| Fact | Recorded only after |
| --- | --- |
| `coppermine:underworks/hold` | Successful Dungeon Gate travel to the claimed Hold, or a successful Hearthstone return there. |
| `coppermine:underworks/return_hold` | Successful Hearthstone return. Carrying the item alone does not qualify. |
| `coppermine:underworks/bearing` | A Survey Compass successfully returns a bounded Underworks vault bearing. Visiting the site is a separate fact. |
| `coppermine:underworks/entered` | The encounter reports a real player entry at its seal. |
| `coppermine:underworks/signal` | The encounter reports the accepted mechanism state witnessed by the player. |
| `coppermine:underworks/conquered` | The encounter reports its completed finite challenge. This does not claim the cache. |

`DungeonProgress` stores entry, mechanism and conquest notes in the existing personal `TravelAtlas`. A site's key includes its dimension and seal position. Repeating a callback or revisiting after reload does not increment its counter again. `/coppermine exploration` includes these counts alongside existing exploration rank and chunk discoveries.

Actual Underworks entries use the existing site-discovery XP award. Surface survey structures retain their existing persisted-center discovery award; the additional seal note does not pay a second discovery. Taking a bearing, solving a signal or receiving conquest credit grants no extra items or mastery. Creative and spectator inspection do not earn these survival notes.

## Authoring and implementation

You can edit all six courts in Minecraft. Use a Proving Gate or run `/coppermine qa dungeons`, visit a marked room, and use its Schematic Table and ledger to return a draft for review. The [dungeon review walkthrough](proving-ground.md#review-an-underworks-court) covers room selection, mechanism edits, export and publication in a test save.

The source definitions are in [coppermine/content/dungeons](../coppermine/content/dungeons). `scripts/expedition_templates.py` places native geometry, signs, controls and feedback, then embeds each accepted source definition in its survey-seal block entity under `Schematic`. The generated native structures live in `data/coppermine/structure/expedition/v1`.

New Underworks cells also draw from the [Underworks studio library](dungeon-studio/README.md#play-and-publish-the-shipped-library). Use `/coppermine qa library` for on-demand review plots. Existing cells keep the room selection they had when they were first generated.

The schema describes identity, encounter bounds, entry region, named native inputs, typed logic nodes, solution signal, finite waves, gate volume, indicators and a completion outlet. Positions are local to the seal. Rotation of the structure must rotate all of these together. The source does not contain arbitrary commands or executable player scripts.

Schema 1 supports Boolean AND, OR, NOT and XOR, latches, toggles, loaded-tick delays and ordered sequences. Sources sample neighbor redstone power at their authored anchors every five simulation ticks. Author inputs that hold their state across a sample; the shipped levers and stone buttons satisfy that contract. This is not an edge capture service for arbitrary one-tick redstone pulses. The runtime requires ready block data across the room and a two-block signal margin, covering native conductor reads without forcing pending chunks.

The validator bounds the graph, geometry and guardian roster, rejects unknown signal references and cycles, and allows a fixed set of native guardian types. Each placed encounter pins its source JSON in the shared ledger. Effects control the authored native lamp states, remove only the gate's remaining iron bars, and replace the reserved copper outlet with a redstone block once. These contracts are a small native mechanism system; they do not provide a wand editor or animated sliding-door assemblies.

`DungeonLayout` owns room selection and compass predictions. Placed structure data owns the specific encounter. The server's encounter runtime and shared ledger own signal transitions, guardian progress and the one-time reward. `DungeonProgress` projects actual events into personal advancements and notes. Geometry, current encounter state and personal knowledge remain separate.

The [design-source notes](dungeon-design-sources.md) explain the earlier MazeEdit and Magic Redstone ideas that informed these boundaries. They distinguish historical proposals from this native implementation.

## Validation and existing worlds

Quest authoring checks are offline and reproducible:

```sh
python3 scripts/quests.py build
python3 scripts/quests.py check
python3 scripts/quests_test.py
python3 scripts/quest_context_test.py
```

The testmod includes `DungeonProgressGameTests` for dimension-scoped persistence, repeated callbacks, witnessed advancements, surface-discovery reward preservation and the distinction between a bearing and a discovery. Runtime, layout and client qualification must additionally exercise actual controls, both guardian waves, save/reload and explicit cache use. Those checks have different scope from a raw Survival playthrough; release evidence should identify which was performed.

Explore a fresh 64 × 64 court to see the new halls in an existing save. During the first load of the upgraded Underworks, the generator records which courts already contain saved chunks. Every deck of those courts finishes with its original layout, even across a partially explored chunk boundary. Existing seals use their saved encounters and keep their previous claims. Fresh courts use the expanded pool.
