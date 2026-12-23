# Random travel in each home world, and its rules, in a running client (#263)

`tools/mcbotty/scenarios/rtp_travel.py`, run on `37a37a5f` (main's rtp code). The world is a fresh "Coppermine Hub (multiplayer)" world, seed 263, singleplayer. Every search ran in survival: singleplayer cheats make the player an operator, which rtp neither needs nor checks. [report.json](report.json) has every chat line and reading, and [landings.webp](landings.webp) shows the four landings.

## Where it works
| From | Result | Search time | Distance | Landing |
|---|---|---|---|---|
| The Hub | "Random teleport is unavailable here or in your current state." | | | Pass: excluded |
| Stone home | Landed at 3704, 52, -264 | about 1 s | 473 | In a cavern: solid floor, air at the feet and head. Pass |
| Sky home | Landed at 3752, 78, 456 | about 1 s | 571 | Pass |
| Ocean home | Landed at 2945, 67, -723 | about 1 s | 1,359 | On dry land. Pass |
| Wilds home | Landed at 17376, 75, 1752 | about 1 s | 1,262 | Pass |

Each home came from its Hub gate, used with an empty hand. Distances are horizontal, and the [travel rules](../../random-teleport.md) allow 256–2,048. "Safe" means the floor is not air, water or lava, and the feet and head blocks are air (`#minecraft:air`, which includes Stone's cave air). Two earlier runs of the same scenario landed 426–1,992 blocks away, all safe.

## The rules, in the Wilds
| Case | Result |
|---|---|
| A second rtp straight after a trip | "Random teleport is cooling down: 4 seconds remaining." Pass |
| Two rtp in the same tick | "Already searching for a random destination." Pass |
| Start and cancel in the same tick | "Random teleport cancelled." The player didn't move (0.0 blocks). Another cancel: "No random teleport pending." An rtp straight after: "cooling down: 3 seconds remaining", so the original cooldown still applied. Pass |
| Start, then go to the Hub in the same tick | "Random teleport cancelled after changing worlds." The player stayed at the Hub spawn. Pass |
| Start, then Save and Quit and rejoin | No move after the rejoin (0.0 blocks, still in the Wilds). Pass |

A search here finishes in about a second, faster than separate chat commands. So the same-tick cases run from a two-line function, in a small datapack the scenario writes into the test save. Save and Quit takes about a second to begin, so the disconnect case checks that the search was still pending when the save started. On its first try the trip finished first; the second try was pending, and that try is the one reported.

## Not covered: other players and claims
- A second player's search running alongside, and one player disconnecting while the other keeps going.
- A claimed region where the traveller has no access.
- A dedicated server, and repeats after a restart (#300 tracks the Wilds timing).
