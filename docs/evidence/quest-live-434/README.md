# Live quest cards · #434

These are implementation checks with McBotty and the pinned FTB Quests 2101.1.39, with JEI installed. For the original approved wording and profile format, see [the rollout](../quest-glance-rollout-434/README.md). The new line reads FTB progress, the viewer’s lesson and claim receipts. It does not issue rewards.

## Solo

[Game revision 5fa2b51a](https://github.com/zekenaulty/Coppermine/commit/5fa2b51a29febfd853de7c9d814350ceff70ea3d), release SHA-256 `c8b375e964cb42ea64a83313a63abb0a73e560f71fa71a00b8e838cc9463cadc`. Creative flat world, seed 434, 1280×720, GUI scale 2. The later personal-knowledge change affects lessons earned when team state stays unchanged. The two-player check below uses that revision.

Run [quest_live.py](../../../tools/mcbotty/scenarios/quest_live.py) with `--game-dir runs/qa-client-NAME --world --difficulties expert extreme easy --evidence DIR` from a new disposable client at the title. During this check several slow transitions outlasted the bridge reply. I inspected the resulting screens and resumed at the observed state. The scenario now checks the destination before continuing on a timed-out transition. No claim is retried as recovery.

| Setup and observation | Evidence |
| --- | --- |
| FTB ignores an open-book request for a hidden dependent card. Complete the gravel prerequisite, open Finer still and reset its prerequisite. The open panel now names Break it down. This is a deliberately induced locked state. | [Locked](s2-sand-locked.webp) |
| Give three gravel and five more with the same panel open. Progress changes from 3/8 to Team complete. A Crop Pot alone gives 1/2 tasks and names the Tree Pot. | [Three](s2-gravel-3.webp) · [Eight](s2-gravel-8-live.webp) · [Pots](s2-pots-one-of-two.webp) |
| Clear the playtest equipment, seed the water-trial advancement and click the real pipe reward. Two pipes arrived. Reopen and try again. Count remained two. The shared reward label stayed unchanged. | [Before claim](s2-pipes-available-live.webp) · [After](s2-pipes-claimed-live.webp) |
| Seed first turn and gear train in order. One grouped message names the plans and Project Table. Claim All gave one speedometer and one stressometer. Across Claim All and three rejoins the log contained only one matching notice. | [Notice](s2-gear-notice.webp) · [Book](s2-gears-done.webp) · [Claim All](s2-gauges-after.webp) |
| Change difficulty, rejoin, verify the active mode, then read the preview. Easy identifies leftover parts. Normal uses copper. Expert uses a Pressure Frame and Thermal Regulator. Extreme uses banks. Only Easy and Normal pay the two wheels. | [Kiln](s2-second-kiln.webp) · [Wheels](s2-two-wheel-shed.webp). Each comparison uses unscaled crops of four actual panels with added mode labels. |
| Skyfire's unlock list and benefit remain legible. Tab, Down and Page Down left the text at the same offset. Escape closed the panel. FTB does not provide keyboard navigation through this text. | [Long list](s2-long-list.webp) |

The [#414 reading](https://github.com/zekenaulty/Coppermine/issues/414) used the card summaries. The scenario uses commands to open cards and supply witnesses. It tests what the card reports and what real collection pays. It cannot establish an unassisted player's discovery path or whether each physical machine commissioned correctly.

## One party, two clients

[Game revision 701e0f28](https://github.com/zekenaulty/Coppermine/commit/701e0f2860ed333c4e32375e96a01c8e46f46eb0), release SHA-256 `aaf712fb8475e161bd8c9558baa6389622a99137cc8675b3a3ba6129244c7e61`. Disposable flat dedicated server bound to loopback. Both windows were 1280×720 with JEI. Alpha used GUI scale 2 and Bravo used scale 3. Both belonged to the same FTB party. I cleared the starter inventories and Curios first, so the FTB payout could be counted with `clear PLAYER ITEM 0`. Each pair of numbers below is Alpha, then Bravo.

Run the same scenario with two named clients and a fresh server using `--game-dir runs/qa-client-ALPHA --bravo runs/qa-client-BRAVO --server runs/qa-server-PAIR --evidence DIR`. On this CPU-limited host, cold simultaneous joins timed out. I staggered the joins, checked both players were present, then ran the party steps. The disconnect button also outlasted the bridge response. The server logged Bravo leaving and McBotty showed the multiplayer list. I resumed there and checked the counts again before trying the repeat claim. The script now handles this transition.

| Action | What the players saw | Item counts |
| --- | --- | --- |
| Give only Alpha the water trial. Keep Bravo’s card open while Alpha clicks the pipes. | [Bravo before](s3-team-available.webp) · [Alpha claimed](s2-team-claimed.webp) · [Bravo saw the claim live](s3-teammate-claimed-live.webp). Both cards kept “Rewards (once per team)”. | 2, 0 pipes |
| Give Bravo the same lesson with the card still open. Disconnect Bravo, rejoin, click the checked reward. | [Bravo learned it](s3-teammate-lesson-live.webp). The name of the claimant stayed “a teammate” [after rejoining](s3-teammate-claimed-rejoined.webp). | 2, 0 pipes |
| Seed The first two fares through its quest chain. Claim the once-per-player redstone as Alpha and then as Bravo. | [Alpha claimed](s2-personal-claimed.webp) · [Bravo still eligible](s3-personal-still-available.webp) · [Bravo claimed](s3-personal-claimed.webp). | 2, 0 then 2, 2 redstone |

On Bravo’s 427×240 GUI, resetting gravel while Finer still was open gave [“First complete Break it down”](s3-sand-locked.webp). The colored headers stayed clear of the task and reward icons. [Skyfire](s3-long-list.webp) shows the plan list but needs [a short scroll to read Why](s3-long-list-why.webp). The wheel worked after moving the pointer over the text and allowing the hover target to update. Sending the same wheel coordinates while the pointer was still outside the panel did nothing.

This checks two ordinary players, one existing party and a client rejoin. The tests in CI exercise the saved claim records and the neutral fallback for older saves. Live checks on upgraded teams, a server restart and independent gameplay remain with [#414](https://github.com/zekenaulty/Coppermine/issues/414).
