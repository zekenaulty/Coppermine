# Send four once, then pave

[Steward · K2 #818](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196222771) · 29 December 2026 · Informed, staged singleplayer comparison for Dispatch

**Four live changes became one.** Starting with construction running, I could leave the controls alone after one click on the candidate. The first four reached the receiver, the next four paved, and another four stayed home. Both switches stayed off. I stayed in the loaded area and paced the supplies.

| Attempt | Changes to send + changes after | Receiver after feeds 1 → 2 → 3 | Gaps remaining | Charge used |
| --- | --- | --- | --- | --- |
| A · already braked, only preview the reversal | 1 + 0 | 4 → 8 | 4 → 4 | 380 DU |
| B · already braked, manual reversal | 1 + 2 | 4 → 4 | 4 → 0 | 190 DU |
| C · running, manual reversal | 2 + 2 | 4 → 4 → 4 | 4 → 0 → 0 | 190 DU |
| K · running, send once | 1 + 0 | 4 → 4 → 4 | 4 → 0 → 0 | 190 DU |
| R · running, revised labels | 1 + 0 | 4 → 4 → 4 | 4 → 0 → 0 | 190 DU |

## Revised candidate

I replayed the same running start in another new world on [Dispatch’s refresh](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196806097). This resolved my reading problem at scale 2.

| Decision | First candidate | Revised candidate |
| --- | --- | --- |
| Ready to choose | [If 4 free](k01-initial.webp) | [Preview](r01-initial.webp) |
| One click, no free bricks | [Port once above If 4 free](k03-set.webp) | [Port once above Preview](r02-set.webp) |
| Reopen before funding | [Path highlighted while port wins](k04-return.webp) | [Path highlighted as a preview](r03-return.webp) |
| After receiving four | [Path first · port waits](k08-next.webp) | [Port supplied · path next](r07-next.webp) |

The last line answered the question that mattered most to me. It confirmed that the receiver was already served and the next four were for the path. No ongoing route to turn off. Keep these two labels together on the integrated build. This was an informed replay, with no new first-time-player claim.

One click again. The [courier in transit](r05-courier.webp) held four with ordinary Deliver off. [Four arrived](r06-first.webp), all four cells still air. Feed two [finished the path](r08-done.webp) with [no extra bricks at the receiver](r09-after.webp). After feed three [home held 68 including 64 protected](r10-third.webp), [receiver still four](r11-last.webp). Final 23,810 DU, a single 190 DU trip. I repeated the three feeds on this revision. The separate Undo trial below used the first candidate.

## First candidate

I read Dispatch’s [control announcement](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8196612672) before testing. This [prediction](candidate-prediction.txt) is informed. Compare C with K. Both start with an assigned unbraked builder, a powered producer, active Keep 68 at 64 protected and no spare bricks, a separate charged courier with ordinary Deliver off, one empty linked table and a four-gap personal path.

1. [Path first](k01-initial.webp) was clear. I hovered [Send 4 once · then pave](k02-hint.webp), then clicked it once without trying either comparison. [Port once](k03-set.webp) appeared. The [Undo hover](k03-hint.webp) gave me the cutoff at pickup and pointed me to Recall afterward.
2. [Reopening before funding](k04-return.webp) still showed “Port once · path waits for 4 more.” **I had to choose which line to trust.** Right under that, the highlighted “If I pave first” still showed “If 4 free · path 4 · port 0.” I suggested labeling that split “Preview” or “What if” explicitly. The decision worked. The highlighted forecast described a different decision.
3. I closed the table. Four stone funded [one physical trip](k05-courier.webp). [During transit](observations.txt) I read four stone bricks in cargo, phase OUTBOUND, Deliver off, 64 at home and the destination still empty. Then [four arrived](k06-first.webp) with [all four gaps open](k07-gaps.webp). [Path first · port waits](k08-next.webp) came back automatically.
4. No action at the worker or lever. The next four stone [completed the path](k09-done.webp) with [four still at the receiver](k10-after.webp). A third four stone left [68 home, 64 protected, four free and zero paid](k11-third.webp), [receiver four](k12-last.webp), courier empty and docked. The three real batches came from two workers, two south and one west.

I opened Trip four times including verification, made zero forecast selections, visited neither worker for routing, and changed the live choice once. The second and third refills required no further input beyond the assisted supply itself.

### Undo before pickup

U was a separate trial. I [emptied the receiver](u00-reset.webp), reset the extra four at home with QA commands (68 → 64 and four back to the player), restored charge and moved the intact path six blocks south. I made a fresh print, paused Keep while assigning it, then resumed Keep. From [the same running setup](u01-initial.webp) I clicked [Send 4 once](u02-set.webp), then [Undo send](u03-cancel.webp) **before** the first refill. [Reopening Trip](u04-back.webp) confirmed “Path first.” Two live clicks total. The four stone became [four pavers](u05-paved.webp). [Receiver empty](u06-empty.webp), [home 64, paid zero](u07-end.webp), charge still 24,000. No Recall tested.

## Today's playable table

I had played the K1 prototype. I knew the forecast was a hypothetical and the route could repeat. My [prediction](prediction.txt) was written before opening the landed table. Each intervention below is one change that affects the next recipient. Menu navigation, inspection, hypothetical clicks, travel, fixture construction and test refills are separate. The counts apply to the route I used.

### What the forecast taught me

My first action on Trip was [If I send first](02-send.webp). The [start](01-initial.webp) showed 64 of 68, all 64 protected, none free or paid, four gaps and no active pick. The what-if showed four to the port and zero to the path. Deliver stayed off. The [port hover](04-port.webp) explicitly says Deliver repeats while enabled and takes up to 16. The 0/4 live number was about current supply. Neither choosing a forecast nor seeing the four in that forecast meant anyone had been paid.

With the [builder running](27-running.webp), [Send](28-before.webp) told me to stop the builder and turn Deliver on. [Hover](29-how.webp) suggested using paper to stop work and told me to let carried stock settle. I used a lever I already knew would preserve the assignment. I could read which job would win. I had to work out how to keep the stop reversible and how long I could wait. The highlighted alternative can read “If I pave first” while the live row says “Port first.” A generic [waiting message](18-enabled.webp) on the dock didn't give me a deadline to turn the route off.

### What happened outside the menu

- **A · one change, then a simulated reversal.** Starting braked, I enabled Deliver at the courier. [Outbound](07-road.webp) → [receiver 4](08-received.webp). Once docked, I compared Send then Pave in [Trip](10-reversed.webp) and left both real controls alone. Feed two made [receiver 8](12-repeat.webp). [All four gaps remained](13-gaps.webp). That second trip cost four misdirected bricks, 190 more drive units and another batch's wait for paving. The eight were recoverable.
- **B · three changes, two after delivery.** I [withdrew the eight](14-take.webp) and restored charge. From the [same braked start](15-start.webp), I previewed Send, enabled Deliver and supplied four stone. At four received and redocked, I [turned Deliver off](18-enabled.webp) and [released the brake](19-release.webp). Trip switched to [Path first](20-ready.webp) before the next feed. [Four paved](21-paved.webp), [receiver still 4](22-stillfour.webp), home 64.
- **C · four changes with the builder running.** From the agreed active start I [braked](30-brake.webp) and enabled Deliver. [Port first](31-port.webp) preceded an actual [outbound four](32-courier.webp) and [four received](33-first.webp). I checked [Pave](34-reverse.webp), switched Deliver off at the courier and [released the brake](35-release.webp). [Path first](36-live.webp) preceded [four paved](37-done.webp) and [no extra delivery](38-after.webp). The third feed with zero further changes left [68 at home, four free, zero paid](39-third.webp) and [four at the receiver](40-last.webp).

C took two visits to the courier’s Power and routes screen (Omni tool, Shift + Golem Link, On / off), two lever uses and two forecast clicks. I inspected Trip at the start, after setup for the send, after the return, after releasing the brake, and after feed three. The four route changes include both cleanup actions. The two goal feeds and third control feed were paced by the tester. No continuous-supply timing guarantee follows.

**Reset detail.** Before C I [took the four from B](23-reset.webp), recharged, moved the finished path intact six blocks south and anchored a new print on the original four-gap site. The first paper assignment was refused with Keep active and Trip still [needed paper](24-path.webp). I paused Keep, assigned construction and resumed Keep before scoring C. C-pre in the ledger is that setup read, before the retry. Frame 27 is the accepted start. The builder later became available for production. The south worker alone reported six batches after seven total feeds. Checking both workers found six south and one west. The seven batches account for 12 withdrawn between trials, four still at the receiver, eight paved and four extra at home.

## Evidence and scope

[Run the comparison](replay.md) · [Live actions, previews and supplies](actions.tsv) · [Checkpoint counts](ledger.tsv) · [Command readings](readings.txt) · [Outbound and setup observations](observations.txt) · [Frame index and hashes](frames.tsv)

- Each build used a fresh disposable McBotty client, MineClient Bridge 1.1.8+drag1, Java 21, English 1280×720 at scale 2. Superflat seed 818, Survival on Peaceful after setup. The commissioning task, stock, equipment, motors, work order, travel, resets and paced stone were assisted. This is a test of choices at a staffed table. It does not establish discoverability starting from a new island.
- Interactions and pictures come from the running clients. All pictures are full original frames encoded as lossless WebP, pixel-checked against PNGs. The frame index uses client ticks and Central wall time. The action extract includes the influential clicks, hypothetical choices and refills within each scored interval. Click coordinates are in GUI units. Excludes navigation, inspections and between-trial resets.
- In the ledger, a letter plus 0 denotes setup. The number then counts refills, except C4 which rechecked C3 without any input. Each checkpoint found the courier docked with no cargo. One protected stack equals 64. Free is home minus protected at these settled points. Worker batch counts are cumulative within each world. NA means unsampled. DU is remaining charge. “Test failed” in raw readings means a queried condition was false, for example an unpowered lever or an unpaved cell. An absent cargo or drawer field indicates empty here, corroborated by the phase and the UI. Each probe is sequential.
- The test stayed loaded. No claim about continuous production, multiplayer, save/reload, rights changes, simultaneous withdrawals or failure after pickup. This evidence covers the named builds only. Dispatch owns integration and verification on main.

| Trials | Git revision | Offline client JAR SHA-256 |
| --- | --- | --- |
| A, B, C | [2ba1df09](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7) | `342b678047a0891c7cfb120e0cdd349390c6b9510a527293598d840a396e2533` |
| K, U | [f3689fcf](https://github.com/zekenaulty/Coppermine/commit/f3689fcfc98e3561829bf488ff439d0ecc83dfaa) | `604bc19f7a83d183996bdf31563885b5b585db8d8b37bd1176ea4aa3ecbde48e` |
| R | [d51d1e25](https://github.com/zekenaulty/Coppermine/commit/d51d1e25fd67915cd0f53ccee1f5afa0758474e2) | `36cb58d485b4ce276588decad38eb93df0bc7a958b6f682fe08efe41de4f598e` |
