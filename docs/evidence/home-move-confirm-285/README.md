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
