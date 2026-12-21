# Dungeon design lineage

This note preserves the game-design ideas used in the Underworks work. It contains no personal memory, private conversation transcripts or operational instructions. Historical design proposals are evidence of intent; they are not proof that a previous project shipped the feature.

## Source concepts

| Historical source | Date and status | Concept carried forward |
| --- | --- | --- |
| **MazeEdit → Maze Battle — Reusable Systems and Semantic Room Roadmap** | 11 October 2026, with a 24 October addendum; candidate reference derived from a 19-file MazeQuest/MazeEdit plans archive | Separate versioned templates, placed instances, authoring tools and player knowledge. Preserve local anchors and explicit transforms. Give room names meaningful affordances. |
| **magic redstone.md**, as summarized by that roadmap | Archived source proposal; no claim of a shipped runtime | Source → channel → target links; trigger regions; pulse, hold and toggle behavior; persistent mechanisms; puzzle target sockets distinct from structural doorway sockets. |
| **Maze Battle — 2D Puzzle Generator Catalog and Schematic Contract** | 17 October 2026; candidate architecture and feasibility catalog | Human authors and generators emit the same versioned data. Validate references, placement, solvability and persistent effects before admission. Keep guaranteed progression dependencies separate from random loot. |
| **Maze Battle — Environmental Causality, Observability & Memory** | 9 October 2026; revised design direction | The game owns effects; players observe lawful consequences. A remote mechanical sound can be a clue without revealing an unseen room's exact state. |
| **Maze Battle — Next Slices: Agent-Directed Play, Perception and Anchored Generation** | 9 October 2026; reviewed planning direction, implementation qualification still separate | Reaching an object and interacting with it are distinct actions. Arrival does not silently activate a lever or open a chest. Preserve this explicit-interaction rule in native Minecraft. |
| **Maze Battle — D1 Review Handoff: Module Topology, Safe Rooms, Dynamic Resize** and the **D1 repair plan** | 11 October 2026; structural review and proposed implementation defaults | Ordinary rooms are valid without a special reward role. Required targets remain reachable; safe rooms need an enforced local encounter policy. More spatial modules do not multiply loot, quests or other rewards. |
| **Maze Battle × MazeTileLab — Reference-Guided Asset Authoring & Semantic Room Generation** | 25 October 2026; design direction for review | Structural profile, purpose, gameplay role, material theme and instance state are independent. Architectural variety requires more than new textures or repeated pillars. Inspect at actual game scale. |
| **Maze Battle × MazeTileLab — Unified World Geometry & Agent Governance Handoff** | 26 October 2026; shared planning and acceptance brief | Named coordinate frames, shared doorway boundaries, explicit unit conversion, reserved clearances and realm-scoped addresses. A successful isolated preview does not prove placement works in the game. |
| **Maze Battle — Purpose-Driven Dungeon Generation, Empty Rooms & Stairwells** | 26 October 2026, source updated 27 October UTC; explicit owner corrections take precedence over earlier provisional room assumptions | Begin with usable empty rooms. Choose purpose and construction profile before geometry. Favor deliberate passages and junctions, with dedicated stairwell and landing spaces by default. Internal stairs remain an intentional option for suitable multi-storey halls. Avoid arbitrary pillars, partitions, clutter and reward objects. |
| **World Genesis, Persistent Narrative Continuity & Shared/Unique Guild Quests** | 26 October 2026; long-horizon design direction and future qualification brief | Separate a reusable quest template, one world opportunity, each participant's record and the actual resolution. Acceptance never duplicates the physical objective. A unique event can resolve cooperatively; exclusive one-winner resolution is a separate policy. |

The MazeEdit roadmap labels its archive-derived mechanics as **source proposals** and its Maze Battle translations as **design inferences**. Later authoring documents similarly distinguish candidates, reviewed assets and admitted instances. The 26/27 October purpose-driven correction supersedes earlier incidental room-size analogies and decoration defaults; it does not require reverting to a classic cell-carved maze. Its proposal for a corridor-oriented proof is a direction, not a fixed numerical room quota. This implementation adopts the useful interfaces while keeping Minecraft's native world, entities, inventory, redstone controls and persistence.

## Decisions for the native Underworks

**Conquer a place once.** A finite encounter keeps its outcome in the shared world ledger. Defeated guardians and a claimed cache are not reset by revisiting, reopening a quest or another player's arrival. Discovery and personal notes can be shared as experiences without duplicating the physical reward.

**Keep the shared outcome and personal progress distinct.** The Underworks adopts a cooperative resolution policy: one physical encounter and finite cache, with personal records for eligible participants. The historical exclusive merchant-item example is not the policy for these vaults. Claiming or joining a quest does not create another encounter, chest or copy of the reward. Competitive quest arbitration and a generated guild society remain outside this implementation.

**Build places with a purpose.** The layout selects holds, circulation spaces, stairwells, vault courts and ordinary room profiles before decorating them. A valid ordinary room can have only its floor, walls, clear headroom and entrances. Supports and furnishings need a structural or functional reason. A crypt, cistern and workhall should have distinguishable spaces and fittings. Stairwells and landings organize vertical travel as dedicated spaces. More rooms do not imply a reward in every room.

**Author bounded native mechanisms.** Data binds native inputs to typed conditions and retained state. The first rooms exercise a pair of levers, an ordered button sequence and a sustained signal. Native lamps expose the relevant feedback. The encounter runtime applies a bounded set of world effects; authored text alone cannot create a mechanic.

**Keep the route playable.** Mechanisms open a cache niche while the ordinary exit stays usable. A compass gives a bounded same-deck bearing without generating distant chunks. Actual discovery comes from reaching an encounter, and ordinary Minecraft movement, food, equipment, death, mining and building continue to matter.

**Require the player's interaction.** Entering the trigger region can warn the player and start the finite encounter. It does not operate the puzzle or collect the cache. Players use native levers and buttons to solve the mechanism, then explicitly interact with the conquered seal to reveal its shared barrel. In Peaceful, the restored seal requires compass-assisted interaction to release the ward. Opening the barrel and taking its contents remain ordinary player actions.

**Record what happened.** A successful trip, an actual entry, a solved mechanism and a defeated finite roster are different facts. Their native advancements feed the existing journal and quest system. The progression layer does not grant workshop mastery or invent a parallel class or economy system.

**Qualify geometry and state together.** Controls need reachable interaction positions, waves need valid spawn and navigation space, rotated structures need matching signal anchors, and solved states need persistence and replay safety. A connected floor plan alone cannot establish that an encounter is playable.

## External Minecraft references

These official project and author pages are design references. The takeaways below are our interpretation for Coppermine, not claims that these projects implement the Underworks contract. This change does not bundle their code, structures, textures or mod dependencies; the templates, mechanism definitions and quest text are Coppermine content.

| Reference | Design takeaway |
| --- | --- |
| [YUNG's Better Dungeons — official project repository](https://github.com/YUNG-GANG/YUNGs-Better-Dungeons), now part of [YUNG's Mods](https://github.com/YUNG-GANG/YUNGs-Mods) | Treat the dungeon as a recognizable built place with an architectural identity and a route worth exploring. |
| [When Dungeons Arise — official project page by Aureljz](https://www.curseforge.com/minecraft/mc-mods/when-dungeons-arise) | Use distinctive silhouettes and spatial variety to make destinations memorable. Size alone is not the design goal. |
| [Draylar's Battle Towers — official author repository](https://github.com/Draylar/battle-towers) | Keep an encounter's approach, escalation and useful endpoint legible. Coppermine expresses that progression through its own connected rooms and mechanisms. |
| [Mojang — Visit the Nether!](https://www.minecraft.net/en-us/article/visit-nether-) | Preserve preparation, food and equipment choices, player-marked routes and deliberate return travel as part of the adventure. This is an expedition reference, not a technical specification for current Minecraft behavior. |

## Scope retained for later work

The historical corpus also proposes active in-world template edit sessions, pushable puzzle bodies, generalized key dependency solvers, alternating barrier route puzzles, timer qualification, richer room libraries and AI-assisted authoring. Those are useful future directions, not implied features of this change. The current JSON definitions and shared runtime leave room to add qualified mechanisms without requiring a full editor or a general scripting language first.
