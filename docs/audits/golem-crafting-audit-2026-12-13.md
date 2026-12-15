# Golem crafting audit and plan (2026-12-13)

The audit was written against `main` at `4993c75` and changed no code. The findings and plan below are that audit. The status section records what has been fixed since.

## Status (updated 2026-12-13, after the PR #27 review)

Findings **2** (nested preparation lost on reload) and **5** (kiln drops raw-stock protection above 16 positions) are fixed in PR #28, based on `main` `5baf229`. Regression tests are in `GolemCraftingRegressionGameTests`:

| Test | Before fix | After fix |
|---|---|---|
| `aReloadedGolemFinishesItsNestedPreparation` | planks=0, logs=1 (control made 4) | 4 planks, sub-crafts equal the control |
| `aPackedGolemFinishesItsNestedPreparation` | planks=0, logs=1 | 4 planks |
| `sixteenPositionKilnOrderKeepsRawClay` (control) | passed | passed |
| `seventeenPositionKilnOrderKeepsRawClay` | raw clay 0, kiln took 2 | raw clay 1, kiln took 1 |
| `eightyOnePositionKilnOrderKeepsRawClay` | (fixture error, fixed) | raw clay 1, kiln took 1 |
| `aPreparationForATransientSupplyRequestIsDroppedOnLoad` | (added in review) | a board order keeps its preparation; a supply-request one is dropped |
| `aBrokenStationEndsAnUnpaidJobAndItsPreparation` | (added in review) | job and preparation cleared |

Suite results:
- `main` `5baf229` + this PR: 539/539 required passed.
- PR #25 head `123cbc8` + `main` + the first fix commit: 558/558 required passed. The only conflict was in `writePreparation`; keep #25's count fields and add the `durable` flag, the codec and the station-job condition.

What changed:
- The worker now saves the nested demand with an unpaid preparation, to disk and in packed items but not in client packets. A failed encode or decode is logged.
- It also saves the owning station job with the preparation. On load, a preparation whose job cannot be restored (a transient supply request, negative id) is dropped.
- A restored job is revalidated once its station can answer. The worker keeps it while the station's chunk is unloaded, and ends it when the station is gone or refuses the lease.
- The planner sends the kiln the whole demand.
- The kiln accepts up to `MAX_DEMAND` positions. Its max-flow merges equal requirements into weighted nodes and skips stock no requirement accepts.

Next, as the review recommends: finding 1 (quiet-station job switch) and finding 3 (two workers contending for one scarce input).

Baseline: the full suite on this branch passed all 528 required GameTests (`BUILD SUCCESSFUL in 2m 3s`, 2026-12-13). The findings below are therefore gaps in what the tests cover, not failing tests.

## How crafting works today

| Piece | File | What it does |
|---|---|---|
| Planner | `WorkshopPlanner.java` | Bounded depth-first search for **one** payable sub-step toward an order. Depth 6, 160 producers, 6 options per tag, 6 producers per item. A `path` set rejects any producer that eats an item on the current chain. A step must strictly raise the number of satisfied positions in the current level's demand. |
| Station queue | `WorkshopCoordinator.java` | Up to 16 player orders per table. Idle workers poll `claim()` every 10 ticks. Two plan attempts per poll. Unpaid personal orders post 80-tick "supply requests" that helpers can serve. |
| Worker loop | `AbstractMechanicalGolemEntity.prepare()` | Re-plans when the drawer revision changes or every 40 ticks. Runs one sub-step at a time. A sub-step is **paid only when it finishes**. |
| Kiln | `RequestedIngredientSmelting.java` | Requests expire after 3 ticks, so golems re-send them every tick. Round-robins workers across bay slots. Max-flow sizing protects raw stock that the order needs unfired. |
| Stock | `ProjectTableEntity` | Bipartite matching (`augmentSupply`) for ingredient payment. Every simulation copies the whole counted drawer (up to 243 slots). |

The planner has four callers: the Artisan, Process and Assembly golems through `prepare()`, and the coordinator's `choose()`. Open PR #25 adds a fifth: `CompanionProduction`, which gives the Companion its own internal Artisan, Assembly, Mixer and Press sockets.

## Findings

Status: **Confirmed** means confirmed by reading the code. **Plausible** means a game test must reproduce it before a fix. Every item gets a red regression test in Phase 1.

### Correctness

1. **Stale plan after a station job switch (Confirmed).** In `checkStationDispatch`, a worker drops an unpaid job that has no preparation every 10 ticks and claims again. It never clears `plannedStep`. If the drawer revision has not changed and fewer than 40 ticks have passed, `prepare()` runs a step planned for the *previous* order, with that order's demand. This shows up at a quiet Project Table; at a refinery the constant revision churn hides it. `AbstractMechanicalGolemEntity.java:81-92`, `:522-538`.
2. **Sub-step demand is lost on save, load or chunk reload (Confirmed).** `writePreparation` saves `prepRecipe`, progress and product, but not `prepDemand`. After loading, the step is checked against the top-level order. A step two levels deep (logs to planks for sticks) does not raise the top-level count, so `improves()` fails and the finished work is thrown away. `:509`, `:764-776`.
3. **Unpaid sub-steps race each other (Confirmed).** Sub-steps reserve nothing. Two golems at one table can plan the same step from the same stock, each spend the full work time, and only one can pay; the other's work is discarded (`clearPrep`). Block-entity tick order is fixed, so the same golem wins every time and the other starves. The coordinator counts *paid* outputs (`lease.pending()`) but not preparations in progress.
4. **Delegated sub-jobs lose the parent order's context (Plausible).** The coordinator turns a planned step into a `Job` whose target is the intermediate part. The helper then plans with goal = intermediate, `path` = {intermediate} and demand = that recipe's inputs only. The root target and the root's other parts are unprotected. This is exactly the "go the other way across a boundary" loop the path set is meant to prevent. `WorkshopCoordinator.java:397-401`; the guard `consumesGoal(producer, stockTarget())` checks only the intermediate.
5. **Kiln protection is turned off for long demands (Confirmed).** `prepare()` sends the kiln the full demand only when it has 16 positions or fewer; otherwise it sends just `step.need()`. The kiln's max-flow check then cannot see the raw stock the order needs unfired, so it can fire it. Child demands grow quickly past 16. `AbstractMechanicalGolemEntity.java:549`.
6. **Artisan plans against merged stock but pays into its buffer (mismatch Confirmed, livelock Plausible).** The Artisan's planning view (`CountedTableDrawer.concat`) puts new items in the first free slot across buffer and table. It also applies the buffer's slot capacity to the table's slots. `GolemSupplies.transform` puts every output into store 0, the buffer. If the buffer is full and the table is not, a step simulates as payable, runs its full work time, fails to pay, then gets planned again: a livelock. `ArtisanGolemEntity.java:496-504`, `GolemSupplies.java:66-70`, `CountedTableDrawer.java:52-57`.
7. **Station orders cannot plan kiln steps for intermediates (Confirmed design gap).** `CrewAbilities.fires()` returns false. The order goes through only when the root recipe is directly assignable to a worker that fires for itself. Otherwise it stalls with "Supply …". `WorkshopCoordinator.java:385`.
8. **The coordinator's `reasons` map leaks (Confirmed, minor).** Supply-help orders have negative ids from a counter that only decreases. `choose()` writes `reasons` for them, and nothing removes those entries except `read()`.
9. **The "strictly more positions" rule can still trade away a root part (Plausible).** The rule counts positions, not which positions. A producer making 4 B from 1 A takes root demand [A, B, B, B] from 1 to 3 and is accepted, even though A may only come from outside supply. This rule is the only cycle guard *between* plans, and each plan scores against a different child demand, so the root score need not rise monotonically. No ping-pong has been shown yet; the fuzz test in Phase 1 will look for one.

### Throughput and fairness

10. **Re-planning on any drawer change.** The refinery's cobble, deepslate, wash and pack lanes deposit into the shared drawer many times a second. Each deposit bumps `revision`, so every idle golem at a running refinery re-plans almost every tick. Each plan copies the 243-slot drawer hundreds of times. The existing performance assertion allows 50 plans in 2 s, which is 40 ms per plan, or 80% of a tick. Phase 1 measures the real cost.
11. **The coordinator plans inside world scans.** `CrewAbilities.mayDispatch` and `fluidNeeds` call `eligible()` for every crew member on every producer. That reaches `dispatchProcessBlocker`, which scans storage in reach.
12. **Workers are not round-robined.** `best()` breaks ties by `BlockPos.asLong()`, so the same golem always takes contested work. Orders do rotate through `cursor`.
13. **A golem holds one intention at a time.** `resolveWorkstation()` cancels the golem's kiln request every tick, and a working golem never renews it. A golem cannot keep a kiln firing for its next job while it works on the current one.

### Already sound, keep as-is

- The `path` set correctly rejects direct self-recipes (X → X, X + Y → 2X) and in-plan cycles: ingot → block → ingot, nugget loops, and tag-member swaps such as dyeing wool. The existing test `ingotBlockNuggetLoopsNeverPingPongOrLoseIron` covers the iron case.
- Payment through bipartite matching, crafting remainders, atomic deposits and `GolemSupplies` revision checks are correct.
- Kiln max-flow sizing and its round robin are correct for the demand they receive.

## Vector 1: Audit by testing, most complex first

### Layer 0: Pure planner core (new, fast)
Extract the search into `CraftGraph`, which knows producers, inputs and outputs by item id, and `StockModel`, a counted multiset with tag matching. Neither knows about Minecraft types. `WorkshopPlanner` becomes an adapter. Add JUnit 5 to the build (no game boot), then:

- **Hand-written graphs:** self-loop, 2-cycle and 3-cycle (ingot/block/nugget shape), tag overlap, multi-output, remainder (bucket), diamond dependency, shared intermediate, budget exhaustion, depth limit.
- **Property fuzz:** random graphs with planted cycles, random stock, run plan → commit until a fixed point. Invariants:
  - I1 terminates within N steps
  - I2 no committed step consumes the goal or an item on its chain
  - I3 conservation: only recipe transformations change stock
  - I4 no repeated stock state (the stock-multiset hash is never seen twice)
  - I5 the root order's satisfied count never drops
  - I6 the same input gives the same plan

### Layer 1: Live recipe census (game test)
A game test walks the live producer index: vanilla, Create and Copperline. It writes `runs/demo-gametest/recipe-census.csv` with each item's minimum and maximum tree depth, fan-in, and strongly connected components (every cycle in the pack's recipe graph). Ranking by depth gives the "most complex first" order.

For the top ~50 items, a **planner-only harness** runs plan → commit on a scratch table until done, inside one test tick:
- With exactly enough base stock: the item is made, with exact conservation.
- With one base unit removed: it ends in a stable blocked state with zero churn after it settles.

Then it walks down the ranking.

### Layer 2: Physical regression tests
One red game test for each finding (1–13), using the existing `test_room`, `AdvancedWorksGameTests.golem(...)` and `put(...)` fixtures. Examples:
- Finding 1: two station orders at a quiet table; switch jobs; assert the first step matches the new order.
- Finding 2: start a depth-2 preparation, save and reload the block entity, assert it pays.
- Finding 3: two golems, scarce input; assert both make progress and wasted preparation work is 0.
- Finding 6: fill the Artisan's buffer, give it an order with a sub-craft, assert no repeated failed payments.

### Layer 3: Soak and fairness
A refinery running all lanes, four golems, 16 orders. Add counters for plan calls, wasted preparation work and wake-ups. Assert:
- every order progresses within K ticks;
- wasted preparation is 0;
- plan calls per golem per second stay under a budget.

These numbers are the before/after evidence for Vector 2.

## Vector 2: Job queues, reservations and an internal event bus

This follows AE2's model: plan the whole tree up front, take its inputs out of shared stock when it starts, and let the network's crafting storage cap how much can be planned.

**1. A whole plan, not one step.** Building a plan expands an order into a DAG of tasks (producer × runs, with concrete bound inputs) over a stock snapshot. Each task carries `rootOrderId`, `rootTarget` and its chain.

Cycle rules:
- No task consumes the root, or any item on its own chain.
- No task uses an edge whose reverse edge is already used anywhere in the same plan. This catches "go the other way" across sibling branches and helper boundaries, not just along one path.

Strongly connected components in `CraftGraph` mark reversible pairs (ingot/block/nugget) ahead of time, so these checks are cheap.

**2. Reservations.** When a plan is accepted, a new job-scoped layer beside `DrawerReserves` reserves its leaf inputs. A task pays from its job's reservation **when it starts**; the result lands in the drawer still tagged to that job. Other jobs and personal orders see reserved stock as unavailable. Cancelling a job releases its reservations. This fixes findings 1–4 and 9 by construction. It also replaces "pay at finish", which is the cause of finding 3.

**3. Two queues.**
- **Station board, shared and persistent on the table or refinery.** It holds orders (the current coordinator) plus their ready tasks. Task selection uses deficit round-robin across orders, so one deep order cannot starve the rest. Claiming is atomic and exclusive. Ties among equally able golems rotate, replacing the `BlockPos` tie-break.
- **Golem queue, private and persistent on the golem.** It holds 2–4 claimed tasks, each in one of these states: `CLAIMED`, `RUNNING`, `WAITING(key)`, `DELIVERING`. While one task waits on the kiln, a fluid or a supply, the golem runs another; that is the "do other tasks while asleep" requirement. On load, the station is the authority: golem entries whose station task is gone are refunded.
- **Internal golems** (Companion sockets, PR #25) get the same private queue, with the Companion's onboard table as their station.

**4. Station event bus.** A plain in-process bus per station, on the server thread. It is not NeoForge's global bus; `WorkshopActivityEvent` stays for outside observers.
- **Producers:**
  - drawer deposits and withdrawals, as coalesced item-key sets per tick
  - task posted, released or cancelled
  - kiln charge delivered, tagged by task
  - fluid level crossed
  - power or redstone changed
  - lease changed
- **Consumers:** each `WAITING` task registers a wake key: the item keys or tags it lacks, a task id, or a fluid. The station dispatches once at the end of its tick, waking only matching golems.
- **Sleep:** a golem with no runnable task skips planning entirely. A 200-tick heartbeat is the only fallback. This replaces revision polling (finding 10).
- **Kiln:** fire requests become persistent kiln tasks on the board instead of 3-tick renewals (findings 5, 7, 13).

**5. Gate on crafted "compute".** Plan size (task nodes) and board depth scale with an installed module, the AE2 crafting-storage analogue. Suggested shape: tiers of a "Planning Matrix" station module. Today's limits (16 orders, depth 6, 160 producers) become the base tier. See the open question below.

## Phases

| Phase | Work | Gate |
|---|---|---|
| 0 | Baseline: run the existing suite on this branch; add instrumentation counters (no behaviour change). | Suite green; baseline numbers recorded. |
| 1 | Extract `CraftGraph`/`StockModel` with no behaviour change. Add JUnit, the fuzz test, the census test, and red tests for findings 1–13. | Old suite still green. New red tests fail for the documented reasons. |
| 2 | Quick fixes inside today's model: clear the stale plan, persist the demand, send kiln demand above 16, fix the Artisan deposit target, prune `reasons`, rotate ties. | Red tests for 1, 2, 5, 6, 8 and 12 turn green. |
| 3 | Whole-tree plans plus job reservations; pay at start. | Findings 3, 4 and 9 green; fuzz invariants hold. |
| 4 | Station board and private golem queues, round-robin, persistence and recovery. | Soak: no starvation, zero wasted preparation. |
| 5 | Station event bus; sleep and wake; persistent kiln tasks. | Soak: plan calls per golem drop by an order of magnitude, measured. |
| 6 | Planning Matrix gating, UI for queue and wait reasons, docs. | Client check with screenshots. |

Phase 3 onward should start after PR #25 merges, or rebase onto it. #25 changes `AbstractMechanicalGolemEntity`, the Artisan, the Assembly golem and `RequestedIngredientSmelting`, and adds `CompanionProduction` as a planner caller. Phases 0–2 touch the planner core, which #25 does not.

## Open questions

1. Does "internal golems" mean the Companion's profession sockets from PR #25, the docked golems at a table or refinery, or both? The plan covers both.
2. What crafted item should hold the planning compute: a new Planning Matrix module tier, or more Storage Matrix tiers on the station?
3. Paying sub-steps at start means stock leaves the shared drawer while a golem works on it, the same way final batches already do. Is that acceptable to players?
