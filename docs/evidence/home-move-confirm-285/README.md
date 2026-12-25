# Moving a base asks first (#285)

One real client on a dedicated server, build of `d26bed16`, captured with
[`home_move_confirm.py`](../../../tools/mcbotty/scenarios/home_move_confirm.py). The player had already moved this base
once, so the question also warns about losing that undo.

![The question in chat, with a Move base link](asked.jpg)

| Step | Result |
| --- | --- |
| `move confirm` with nothing asked | Refused |
| `move`, then 20 seconds of waiting | No search, nobody moved |
| Click **[Move base]** | The search starts, and the base arrives beside a new village |
| `move` again, then `move confirm` after 63 seconds | Refused, and home stays where it was |

[`report.json`](report.json) has the chat for each step.

## Undoing a move asks too

Build of `e2590f86`, same server and script.

![The undo question in chat, with an Undo move link](undo-asked.jpg)

| Step | Result |
| --- | --- |
| `revert confirm` with nothing asked | Refused |
| `revert`, then 20 seconds of waiting | Nothing loads and nobody moves |
| Click **[Undo move]** | The base and the player go back |
| `revert` again | There is no move left to undo |

[`report-undo.json`](report-undo.json) has the chat for a full move and undo. In an earlier try, a husk killed the
player while the question waited. Typing `revert confirm` 47 seconds after asking still worked, after a respawn. The
script now makes the server peaceful first.
