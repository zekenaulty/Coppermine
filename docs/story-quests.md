# What if the factory kept a field journal?

**Playable in 0.3.0.** The [Copperline journal](../coppermine/PLAY.md) now links real discoveries to an authored mystery, personal station pages and freight records. The [authoring guide](authoring.md) shows how a future Terra writer can propose another branch for review. The original experiment is preserved below.

While a batch of stone is smelting, the player opens a notebook. *Where did the builders of the old quarry load their freight?* They can follow the clue, take a nearer lead, or close the book and keep building. Later, when they run a lift down that same quarry wall, a journal entry can recall where they first stood. The useful reward is being able to move between two places they now care about.

This is an experiment in giving downtime a purpose. It assumes no particular starting world, abandoned civilization, or ending. A quarry built by the player can serve as well as a ruin. All of the text and decisions in the first trial can be written ahead of time.

## What BookForge contributes

BookForge's local [README](file:///C:/Users/Zythis/source/repos/bookforge/README.md) describes planning a scene, checking it against continuity, and advancing state. Its [scene card](file:///C:/Users/Zythis/source/repos/bookforge/schemas/scene_card.schema.json) carries a goal, required callbacks, and start and end locations. Its [location registry](file:///C:/Users/Zythis/source/repos/bookforge/schemas/outline_location_registry.schema.json) gives places stable identities. Its [state schema](file:///C:/Users/Zythis/source/repos/bookforge/schemas/state.schema.json) retains recent facts and open threads. Those are existing writing tools inspected at revision `cb9191c7`.

Bridge's [reviewed Book acceptance contract](file:///C:/Users/Zythis/Documents/Raistlin%20Bridge/contracts/book-task-acceptance.md) and [BookWorkExecutionService](file:///C:/Users/Zythis/Documents/Raistlin%20Bridge/apps/companion/Conversation/BookWorkExecutionService.cs), inspected at `187b203c`, distinguish a returned result from the decision to accept it. For a pack, the useful analogy is that a writer can suggest what might be interesting at the next landing. The save supplies the facts about what happened there, and the pack defines what earns an unlock. No BookForge-to-Minecraft integration was identified in these sources or assumed for this plan. No writing service or provider is needed for the trial.

## A short quarry story

| Moment | What the player sees or does | What may be recorded |
| --- | --- | --- |
| Offer | With the first furnace working, open the optional journal page *The lower landing*. It gives directions from a visible landmark and offers a sketch of the loading bay. | Opening the page means the player has seen the lead. The quarry remains accessible if they ignore it. |
| Discover | Reach the lower landing. There is a loading ledge facing the old shaft and another possible worksite near the stairs. Choose which to survey. | Record the visited site and the player's chosen landing separately. Walking into a region cannot establish that the visitor inspected the shaft or preferred it. |
| Return | Take a signed field note back to the workshop. A later page can refer to “the landing you marked beside the stairs.” If another teammate made that choice, it says “your crew marked the stairs.” | The note records a location and a choice. If it is lost, the site can be surveyed again without repeating the reward. |
| Put the discovery to work | Carry lights and tools to the site. Later, the mechanical age can let the player build or retrofit a freight lift. A second trip carrying a sample demonstrates why the route matters. | Reveal the appropriate route sketch on survey completion. Reserve any future mechanical age unlock for the pack's engineering milestone. A found sample alone cannot establish that a lift transported it. |

Two trips with different histories should read differently. Someone who already built the lift gets a prompt to mark its lower stop and use it on an actual supply run. Someone who explored first gets a reason to build one. Both can reach the same next milestone. One callback and a shared ending keep the amount of writing manageable.

## What would tell the story the truth?

- **Places.** In the trial, select a quarry, a workshop, and the landings in one disposable world. Give each a short identifier and a dimension and position. Another seed needs real sites bound before offering directions. If a structure or landmark changes, the journal can recall a past visit while withholding directions until the site has been checked again.
- **Discoveries.** Keep three kinds of evidence distinct. A world event can establish that a named player reached a bounded location. A button can establish which landing they chose. A test observer can establish that a working lift arrived with the marked cargo. Each supports different language. The existing First Workshop quest's final checkmark records a player's report.
- **Player and team history.** Keep discoveries on the individual journal and shared construction milestones with the team if testing co-op. A returning player gets their own previous choice. A new teammate can use shared infrastructure without inheriting a firsthand memory. A second visit, quest reopen, or reconnect should never grant an unlock twice.
- **Unlocks.** A survey can reveal an optional page, waypoint coordinates, or a schematic clue. Mandatory recipes and mechanical ages stay under pack-controlled rules. If there is no reliable construction check, a playtester can verify a run while the age gate stays disabled. A future generated passage would have the same limited role as the handwritten one.
- **Idle time.** Put a “While the furnace runs” entry in the quest book. Offer one lead on request, with no progress penalty for declining and no timer that watches whether the player is AFK. If the machine is finished, the notebook can wait. This adds something to do without making the machine take longer.

## Cheap first test

Budget **one test world, two named sites, two landing choices, four journal entries, one callback, and one practical unlock**. Start with a furnace, a chest, signs and a written book. Mark the quarry ledge in the existing terrain. Place the sketch at the workshop and have the facilitator reveal it when the player returns with the surveyed landing recorded. A ladder is sufficient for this test. Test the full Create lift later if the destination itself proves interesting.

As a first-pass estimate, allow 30 minutes to choose and mark the sites, 45 minutes to write and place the entries, and two 20-minute test runs. One player follows the lead and the other ignores it or finds the site first. Record whether each can continue normal progression, whether the callback agrees with their actual trip, and whether either visits the landing again without being prompted. These are planning estimates, with no custom mod, procedural world generation, paid calls, or new structures in the budget.

If both players forget the destination immediately, change what they can do there before writing a second story. If they return because that landing has become useful, the next trial can ask a scientific question. For example, two marked gravel deposits might differ in what a sieve recovers. Only offer a geological explanation if the pack actually implements different drops and the player's measurements support it. Otherwise, let the journal report the observed yields and leave the question open.
