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
