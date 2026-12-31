# Quests that leave something behind

**Playable in 0.3.0.** The [playable pack](../coppermine/PLAY.md) implements the two-site test in a survival Overworld. The kiln records any real smelt that automation carries out (#935). The [authoring guide](authoring.md) describes the current quest and reward format. The following was the original design proposal.

**Workshop commissions in 0.7.1.** A useful physical reward can pay for the player's next idea. A kiln that empties itself earns the exact components for a second kiln in a compact casing. The original stays available to smelt glass while the new one goes to the mine. Price these first builds once per crew and leave later copies at their normal cost.

**Give the player a reason to return to a second worksite.** The workshop teaches them to process a batch while they do something else. A survey gives them a choice of destinations. Later, their first field notes help them decide where a freight route would pay off. Each part is useful on its own, even if the pack never adopts a particular machine, quest mod, or age system.

This is a content plan. The only part already in the [guidance pilot](utilities.md) is **First Workshop**. Its final checkbox records the player's observation. The [existing test](../README.md#pilot-verification-history) exercised the furnace and hopper separately from that checkbox.

## What the pack owns

Write the player-facing problem, the evidence of success, and the consequence first. Then choose how this version of the pack presents, detects and saves them. FTB Quests is a useful book for the pilot. A sign, paper map, book and quill, advancement, or different quest interface could communicate the same assignment. A promised effect still needs a working implementation before it appears as a reward in the book.

| Keep separately | First Workshop example |
| --- | --- |
| **Quest content** | “Run a kiln that sends its finished batch into storage. You should be able to leave it alone while you work nearby.” |
| **Implementation for this build** | FTB Quests checks possession of the required components. The player checks off observing four stone delivered. The furnace, hopper and chest perform the work. |
| **Age rules** | No age requirement or age award. A later age could recognize a verified capability. Its rules would decide which demonstrations qualify, including alternative routes. |

A dependency between quests can carry forward a real discovery, such as the location of the quarry. Leave unrelated stories open to players who have the means to attempt them. Access to equipment, a journal entry, and a change of age are three separate decisions.

## An authoring card

Keep one short, versioned card per quest in the pack workspace. The proposed fields below can live in Markdown until multiple chapters make a structured catalog worthwhile.

| Field | What the author writes |
| --- | --- |
| Identity and place | A permanent pack ID such as `coppermine:survey/choose_a_site`, the arc it belongs to, and whether a player, a team, or the world owns its progress and physical site. |
| Player brief | A title, a reason to care, an observable finish condition and one optional hint for a likely failure. Reveal a suggested solution only on request. |
| When it becomes available | The prior discovery or capability it actually needs, any allowed alternatives, and what to do if the player already achieved it. |
| Evidence | What the book can detect automatically, what a player or playtester must witness, and a plausible false positive to test. |
| Reward and next use | The exact effect, who receives it, whether it can be collected again, and a later situation in which it matters. A finished structure can be the whole reward. |
| Delivery and maintenance | The concrete task, identifiers and text for this build, the check for successful delivery, and the handling for replacement, restart or an older save. |

Give rewards their own identifiers when several quests can grant the same thing. Track who earned an entitlement separately from whether it was delivered. For example, a survey note stays readable after the player closes the book. If the chosen map tool disappears, display the recorded directions in text. If a reward is a physical supply, define what happens to a full inventory and never hand out a second batch just because a teammate opens the book. The first trial avoids these delivery complications by awarding a usable machine and new information.

For maintenance, keep a short index with pack ID, authoring status, current implementation ID and latest playtest result. Review a change in one place before copying it into the playable book. Preserve the stable IDs when rewording or moving quests. When a goal changes substantially, retain past credit, give the replacement a new ID, and test an old save alongside a fresh one. Verify eligibility, reward delivery, team membership and a restart before publishing a chapter update.

## Three quests in a continuing arc

| Quest | Player choice, evidence and lasting result |
| --- | --- |
| **First Workshop** | Turn four cobblestone into four stone in a separate chest while doing another nearby task. The tutorial suggests one design, and any furnace, product or transport counts. Owning stone proves little about the route it took, so the game watches the item leave. The reward is the kiln they keep using for glass or other materials. A later job can use its output without demanding more stone to fill a progress bar. |
| **Choose a field site** | Compare two reachable locations for a small worksite. Record one useful feature and one drawback of each, such as exposed stone at a cliff with a steep approach versus an easily reached cave with poor lighting. Pick one, mark the return route and describe it well enough to find the place again. On another trip, follow the directions from home. For the trial, a player records and verifies that trip. A waypoint alone cannot establish that they explored both sites. The reward is their own reusable route and a field note that carries the chosen location into the next assignment. A sign and written directions suffice without mapping mods. |
| **Deliver to the landing** | Return to the chosen site with materials for a lit loading area, then bring a sample home. Hand-carry the first delivery to learn what is awkward. Later, if a lift, rail line, or other freight method is available, compare it on the same trip and leave the player free to choose. Check loading, arrival, and return with the actual cargo. Seeing a rail in inventory cannot demonstrate delivery. The standing reward is a usable landing and freight route. The next expedition can start there. This is one possible use for the [freight-lift experiment](design.md), independent of when an age changes. |

The survey remains relevant as the settlement grows. Return visits can add a newly exposed seam, a safer entrance or an abandoned route to the original entry. Keep discoveries and earned credit when a build is dismantled. Describe its *current* condition separately. A team can revisit or relocate a damaged site without replaying its entire history. In co-op, one member may survey while another runs the kiln. The team shares the route and landing, while each member can still keep personal observations.

## Reward and pacing choices

- **Useful information** can be a measured property of a deposit, directions to a site, or a tested operating range. Show what decision it helps the player make. Revealing the result before they run the experiment would spoil the discovery.
- **Changes to the world** include a callable lift, a lit landing, and a workshop rig. Make them immediately usable and leave them in place. If a later quest offers a scarce supply, match the quantity to a particular job and give a clear choice. Loot boxes, quest currency and passive material income are outside this trial.
- **Keep active alternatives available.** While one small batch runs, the player can plan the outlet or sketch a nearby route. A field trial requiring daylight can also accept an existing observation or a second controlled experiment when those demonstrate the same thing. Let players resume in a short session without keeping the server loaded overnight.
- **Measure the lull.** Record time spent making decisions, building, travelling deliberately, and waiting for a counter. If the only sensible action is to idle, shorten the batch or change the evidence. Let an already-working installation demonstrate a fresh sample. Do not require its owner to tear it down and craft it again.

## First playable slice

Keep the existing three-node workshop and add just **Choose a field site**. Use an ordinary test world, two reachable points of interest and written directions. An underground trial can compare two tunnels just as easily as an overworld trial can compare a cliff and a cave. For this pass a tester may keep the field note on paper and mark the return trip manually. It needs no world generation, map mod, chapter lock, random reward, or offline chunk loading.

Start a short survival session, commission the outlet, and let the player choose their site. Save and reopen before the return visit. Give the player a concrete follow-up, such as lighting their landing, and observe whether they can reach it using their note. Ask which part they would use again, whether the book gave away a solution they wanted to discover, and where they had nothing useful to do. If the chosen location makes no difference to the return trip, improve the two site choices before writing another chapter.
