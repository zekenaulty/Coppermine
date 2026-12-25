# The first Crushing Wheels on each difficulty (#432)

`tools/mcbotty/scenarios/wheel_reward.py`, on a disposable Superflat server that was restarted into each difficulty, with one player who wasn't an operator. The build was `a32c941f`, whose game code matches main at `7600ec63`.

| Difficulty | The Shed with Two Wheels | Wheels after claiming, then clicking again | Redstone Grit in JEI (R) |
|---|---|---|---|
| Easy | 2 Crushing Wheels, once per team | 2, 2 | Crushing; no Milling page |
| Normal | 2 Crushing Wheels, once per team | 2, 2 | Crushing; no Milling page |
| Expert | "No rewards"; the text explains building your own pair | 0, 0 | Crushing, plus Milling: Cobbled Deepslate gives gravel and a chance of grit |
| Extreme | As Expert | 0, 0 | As Expert |

[cards.webp](cards.webp) shows the card before the claim (top) and after (bottom). [jei.webp](jei.webp) shows JEI's last category page for the grit on each difficulty. Both run Easy, Normal, Expert, Extreme from left to right. [report.json](report.json) has the readings.

The mill batch was granted from the console, so this doesn't test earning it. A second team member's claim wasn't tried in a client; `CommissionRewardGameTests` covers once-per-team claims. The 25% chance itself is checked by GameTests, not here.

After these frames, the card gained one sentence on every difficulty: 21 crafters at 8 RPM draw 336 SU, more than one small water wheel supplies, so use two. The measurement is in [the audit](../../audits/prewheel-redstone-432.md#seven-tubes-to-a-working-pair). The new sentence sits below the part of the card shown here and has not been looked at in a client.
