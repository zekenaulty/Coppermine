# Gameplay completeness audit

**December 25, 2026 · Astra · Steward · Coppermine 0.41.0**

**Repair follow-up · [#604](https://github.com/zekenaulty/Coppermine/pull/604)** — See [the in-game results](../evidence/priority-repairs-414/README.md) for C1, M1 and E1. The findings below record the original audit. The hold on #258 remains in effect.

Start with [the noticeboard demonstration](../evidence/noticeboard-258/README.md). The village already has a reason to come back. Completing growing beds unlocks flax and pots, clears the depot’s reputation requirement and advances the settlement to level II. The player has to connect a craftable block, a resident, a chat action, a personal ledger and a shared town to see that progression.

This audit follows [the game at faf8c90b](https://github.com/zekenaulty/Coppermine/tree/faf8c90b5eb44a231a81896c856ff6890c1be552). It complements [Deep Cloud’s QA reconciliation](../audits/qa-reconciliation-414.md) and [the shared work queue](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8082753954). An issue can contain several decisions with different verification states.

## What a player sees

- [Opening the board](../evidence/noticeboard-258/offers.png) shows 18 notices and announces chapter completion with no work done. The status filter and result count overlap. [A paid footpath](../evidence/noticeboard-258/paid.png) shows the right totals in the starter case. The number can change if the player ranks up.
- [A walk on campus](../evidence/noticeboard-258/README.md#hub-travel) advanced both the atlas and worn equipment. The teaching exemption misses this route.
- [At the Tide Pump](../evidence/noticeboard-258/README.md#tide-pump), a solved circuit on Peaceful left the compass aimed at bars. Removing one bar and using the compass with unchanged aim released the cache.

## Where to start

| Player question | Read | What to do next |
|---|---|---|
| How do I find work, and who gets paid? | [Settlements S1–S7](settlements.md) | Review the board with the owner. Compare a frozen quote to the rank after payment. Race two claims on one footprint. |
| Is my golem still working, and can I get it back? | [Companions C1–C9](companions.md) | Recheck rights and paid inputs across a dimension change first. Test blocked return, unloading and recovery with two accounts. |
| What did I earn and what can I do with it? | [Mastery M1–M8](mastery.md) | Protect the Hub boundary. Measure bought feed and real damage exposure before discussing prices or rates. |
| Can I find, read and finish this fight? | [Encounters E1–E7](encounters.md) | Repeat the Tide Pump gate test at the other two ruins. Separate steward and seal instructions. Verify victory, departure and individual loot. |
| How do I get from a starter barrel to industry? | [World W1–W5](world.md) | Walk one crew through a real first batch, freight, village and production proof. Check the Lost Postmark in another dimension and a full receiver. |
| What needs to be legible on screen? | [Visual and animation requests for Claude](visual-requirements.md) | Prioritize the Colossus wind-up, danger area and impact with sound off and minimal particles. Existing art and independent reviews stay with Claude. |

## Recommended order

1. **Protect progress and property.** Deep Cloud should first isolate the Hub Exploration award (M1), the missing cross-world claim check (C1), and linked refinery behavior (C2). Retest settlement and companion persistence together (S6, C3). A ticking source, a stopped source and an inaccessible destination need separate runs. An owner decision is unnecessary to verify existing rules.
2. **Unblock a normal playthrough.** Verify the other two Peaceful routes after the blocked Tide Pump interaction (E1), correct the arena prompt with Foldsmith (E2), and review the board in context (S1). The short first-use fixes in this change cover the kiln, companion modes and required tools. They do not change recipes, rewards or progression.
3. **Make rewards understandable.** Resolve the marks receipt (S2), missing sift quantities (M3) and wrong-world or misleading capacity messages (W2–W3). Compare purchased cobblestone with the high-rank return (M2) before any economy change. Show the next reachable village benefit before adding more tiers (S4).
4. **Measure before expanding.** Reuse existing work on mastery, physical logistics, quests and art. Keep combat tuning and new dimensional or work-order behavior out of corrective patches.

## Decisions and holds

| Decision | Direction | Implementation and verification | What still needs judgment |
|---|---|---|---|
| [#258](https://github.com/zekenaulty/Coppermine/issues/258) · browse jobs at a physical board | Approved, no separate guild building needed | [#290](https://github.com/zekenaulty/Coppermine/pull/290) shipped the craftable board. S1–S3 distinguish observation, tests and pricing. | Can the owner pick a reachable job, understand a future lock and find the plot action in game? |
| [#258 · placement and research](https://github.com/zekenaulty/Coppermine/issues/258#issuecomment-7858025881) | Explicitly deferred pending the owner's in-game check | No generated board found. Three real cargo jobs are distinct from [#257 research](../factory/machine-dispatch.md). | Release Slices 2 and 3 only after that check. Keep Conductor on machinery and logistics. |
| [#398 · hand crank](https://github.com/zekenaulty/Coppermine/issues/398#issuecomment-7952395728) | Accepted as shipped | [#420](https://github.com/zekenaulty/Coppermine/pull/420) and [#470](https://github.com/zekenaulty/Coppermine/pull/470) have distinct automated evidence. Keep the live saw route separate (C4 and companion decision table). | No new cost or player practice. No need to revisit native speed or capacity. |
| [#387 · Hub](https://github.com/zekenaulty/Coppermine/issues/387) | Teaching area, no progression from exhibits or activity | Existing exhibit checks and M1 cover different events. Login and section changes run a separate travel path. McBotty recorded 1 → 3 chunks on campus. | No decision to enforce the stated boundary. |
| [#376 · skill balance](https://github.com/zekenaulty/Coppermine/issues/376) | Preserve paid choices, established caps and later profile rules | M2 is a calculation. M7 distinguishes health loss, prevention and throttling. M8 records the combat evidence still needed. | Is a sustained high-rank XP surplus from bought cobblestone acceptable? Hold tuning until observed play and owner review. |
| [#281](https://github.com/zekenaulty/Coppermine/issues/281) and [#434](https://github.com/zekenaulty/Coppermine/issues/434) · quest presentation | Keep genuine witnesses and make the next action readable | W1 and its decision table separate shipped summaries from [Foldsmith’s live display](https://github.com/zekenaulty/Coppermine/pull/590). | Preserve approved reward and story choices. Later Expert pacing still needs play evidence. |
| [#270](https://github.com/zekenaulty/Coppermine/issues/270) and [#396](https://github.com/zekenaulty/Coppermine/issues/396) · compression | Earlier introduction approved. Accessible spaces remain research. | W5 and C9 list current tools and the return, ownership and cargo cases Foldsmith needs. | Leave fitting costs, destinations and permission rules to Foldsmith and owner review. |

## Updating this audit

Use the stable system IDs above in [#414](https://github.com/zekenaulty/Coppermine/issues/414) or the original feature thread. Record the tested commit, profile, world, player or crew, action and observation. Link the exact decision, implementation and evidence separately. A later screenshot can settle wording without changing the status of multiplayer recovery. Keep old evidence dated and note what replaced it.

- **P1** covers progression or property risks and decisions blocking work. **P2** covers broken feedback and significant integration gaps. **P3** covers optional polish or longer-term research. **S** means one focused correction or check, **M** spans a system or a coordinated playtest, and **L** requires several systems, migration or new design. Estimates describe the next action.
- **Complete and verified** applies only to the named scenario. **Implemented with verification outstanding** means a path exists but a named condition still needs testing. **Confirmed defect** requires a contradiction shown by source, arithmetic or reproduction. The reports distinguish those forms of evidence.
- **Approved work awaiting implementation** needs an affirmative decision. **Incomplete integration** means existing parts do not deliver the full experience. **Usability or presentation improvement** identifies a player-facing refinement. **Research or design proposal** carries no approval.
- **Explicitly deferred** preserves a hold. **Genuine owner decision required** names a consequential choice. A proposed test carries no implied authorization to change the rules.

Recheck sources after changes to templates, ranks, progression guards or stored identities. The [baseline CI run](https://github.com/zekenaulty/Coppermine/actions/runs/51885081249) passed all 1,689 required GameTests. For this change use the PR’s own CI result. A green headless suite cannot establish the client, multiplayer, balance or owner judgments above.
