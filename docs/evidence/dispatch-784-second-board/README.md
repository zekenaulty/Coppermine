# Collecting Footpath lanterns at a second noticeboard

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Assignment on #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8218152485) · Directed engineering evidence only. Keep separate from blind play.

**Yes.** One public job accepted at the square paid at the workplace. The second board showed a different resident before construction. The original Farmer remained the current contact and received all 40 trust.

## Suggested insert for [Inspection](../../village-works.md#inspection)

- For a finished public job, you can use **Inspect** at another noticeboard in the same village. Stand within eight blocks of your current contact. If you took the job at a board and haven’t changed contacts, follow the resident named when you accepted. A second board can list a nearer resident under **Accepted** without changing who inspects.

## What the builder saw

| [Square · Open](images/square-open.png) | [Workplace · Accepted](images/work-accepted.png) | [Workplace · Active](images/inspect-tip.png) |
| --- | --- | --- |
| ![Open offer naming the Farmer](images/square-open.png) | ![Same accepted job naming the nearer Mason](images/work-accepted.png) | ![Inspect with the eight-block reminder](images/inspect-tip.png) |

1. At the square the job named the **Farmer**. One Accept click at tick 937 issued [one blueprint](images/square-accepted.png). The original board stayed in place.
2. I moved the same Farmer to the [workplace](images/workplace.png) beside the composter. The second board showed **Accepted** with “Contact: Mason, 1 blocks away” and the controls **Replace lost** and **Set aside**. I used neither. The saved requester, board and current contact were unchanged.
3. I used the original sheet to [anchor](images/anchored.png) the plot at (11,79,5) facing south and staged [construction](images/built.png). At the workplace the job now showed [Active, 40 of 40 blocks match](images/work-active.png), with **Inspect** and **Cancel job** available. The active entry named no individual. The hover reminder referred to the current contact. No conversation or chat link.
4. I clicked Inspect once at tick 2721. The [second board](images/work-result.png) immediately showed **Done** and **Paid**. The [receipt](images/receipt.png) matched the item and progression records. Reopening the [square board](images/square-final.png) showed the same paid breakdown and 100 reputation, with no Inspect button. I made no second claim.

## Contact and payment checks

Both boards reported the village at (3,0). The bell was at (3,80,0). The square board at (2,80,0) and workplace board at (18,80,0) were 16 blocks apart. Both blocks passed presence checks at all six checkpoints. From the inspection position (18.5,80,−2.5), the player was 3.04 blocks from the workplace board center and 16.29 from the square board center. [Board use range](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L299-L302) is eight blocks.

| Adult | At acceptance | At inspection | Player distance at inspection | Trust gained |
| --- | --- | --- | ---: | ---: |
| Farmer, original requester | (4.5,80,1.5) | (22.5,80,1.5) | 5.66 | 40 |
| Mason, closer to the second board | (19.5,80,0.5) | (19.5,80,0.5) | 3.16 | 0 |

The [listing](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L140-L183) can show the nearest adult at each board before anchoring. [Acceptance](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L342-L352) records a specific contact. [Inspection](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageCommissions.java#L603-L646) resolves the current contact in range and credits that resident. Both adults were in range, so this run establishes who received trust with two eligible adults present. It does not test a missing or distant requester.

- **Before payment.** No items in the equipped Work Belt, zero player XP and no trust entry. The ordinary inventory held only the issued sheet while pending, then was empty after construction.
- **After payment and on return.** One Survey Cord in [Work Belt → Supplies](images/belt.png), slot 0. No loose items. One paid WALK entry, no active project, one learned plan, 384 player XP, 256 Mining marks, 100 village reputation and a single trust entry for the Farmer. No other belt stock. All six checks found zero item entities within 48 blocks at the sampled times.
- **Identity.** I matched the two tagged adults' live UUIDs before and after inspection against the accepted requester, saved contact and trust keys. I also checked the shared settlement ID and the unchanged sheet and belt identifiers before substituting role labels or omitting identifiers from the saved logs.

## Scope and audit

[Base #852](https://github.com/zekenaulty/Coppermine/commit/4b857d1e183746c83ae0703d9f6178670c467830) · Coppermine 0.41.0 · Minecraft 1.21.1 · NeoForge 21.1.268 · Java 21. Local offline `-Pcoppermine -PcopperRelease jar` and `python3 -B scripts/publish_builds.py check build/copper-release/libs/coppermine-0.41.0.jar` passed. Jar SHA-256 `b6b2a65e317e28feeaae3be72b757ef699ca48126a947108d483ae1ef610a157`.

McBotty automated a disposable 1280×720 client at GUI scale 2. Fresh Superflat seed 784852, Normal. The world creation transition timed out once in the bridge and completed without a second click. Setup used Creative for terrain and switched to Survival before the job. Commands cleared starter inventory, supplied both boards, bell, two stationary adult residents, composter and stonecutter, moved the Farmer, positioned the player and placed 15 cobblestone, four oak fences and four lanterns. Board use, acceptance, sheet placement, inspection and reopening used client controls. The client exited cleanly. Natural villager schedules, specialist contracts and independent discovery remain outside this test.

[Inputs](actions.jsonl) · [visible and hidden controls](buttons.json) · [identity and inventory readbacks](checks.json) · [messages](messages.txt) · [image ticks and hashes](images.json). At each inventory check the first “Test passed” is the absence of nearby item entities. The next two are the square and workplace board checks. Run `python3 -B docs/evidence/dispatch-784-second-board/verify.py` to check the saved evidence offline.
