# Armor quote follow-up on the real bench

[Dispatch scope](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8146142796) · [original measurements at 4d0ad26c](https://github.com/zekenaulty/Coppermine/tree/efb4a5c9c23a960c61dcfb76fceb0c0954e49c20/docs/evidence/armor-quote-740) · [new client and server](https://github.com/zekenaulty/Coppermine/commit/48e42c41c5622da70f1cc8215b7af67525ca646b) · [#764](https://github.com/zekenaulty/Coppermine/pull/764)

**The payment and rank lines now fit at both 240-high layouts.** On each Shift-Apply hover the player sees 1/4 → 4/4 paid, the rank 2 Bronze core, three core-only steps, zero stat gain, one block consumed, seven ingots net and two returned. The missing text previously fell above the top edge of the window.

| Scale 2 | Original Apply | Corrected Apply | Comparison |
| --- | --- | --- | --- |
| 640×480 | [Clipped](../frames/core-settled-apply.png) | [Full](frames/core-settled-apply.png) | [Result](frames/core-settled-result.png) |
| 854×480 | [Clipped](../frames/core-mid-apply.png) | [Full](frames/core-mid-apply.png) | [Result](frames/core-mid-result.png) |
| 1100×684 | [Control](../frames/core-wide-apply.png) | [Full](frames/core-wide-apply.png) | [First iron quote](frames/threshold.png) |

- [Ordinary iron Apply](frames/small-apply.png) clears the upper-left icons. [The result](frames/small-threshold.png) displays the piece gain +0.000247588, 16 → 17 equipped and the same 17 net. [Ctrl on the preview](frames/threshold-ctrl.png) identifies the next price.
- [Final iron Shift](frames/cap-shift.png) quotes +0.0000340241, 6 → 7 and 17 net. [The empty result](frames/cap-refused.png) and [disabled Apply](frames/cap-disabled.png) direct the player to check other materials. The hint makes no promise of another purchase. [Ctrl on this piece](frames/cap-item.png) shows iron exhausted alongside other metal prices. [Switching to gold](frames/gold.png) cost one, with eight returned and the equipped value still 7.
- [Ordinary Bronze](frames/core-apply.png) showed the pending rank gate before payment. [Ctrl after both payments](frames/bronze-ctrl.png) shows four paid with the copper core still active. The [status hover](frames/core-settled-status.png) also carries the full Shift quote.
- [Placed gear](frames/placed-line.png) shows the refusal hint without advertising a batch. [The empty result](frames/placed-refusal.png) explains why. [Ctrl](frames/placed-history.png) lists all four materials, iron exhausted, enchantability 21. Both ordinary and Shift attempts left the inputs unchanged. The driver put them back in their original slots.

## Accounting

The fresh client and loopback world followed the [original conditions and setup](../README.md). Same injected gear, equipment and virtual Survival controls. Both 17-iron debits, one gold and eight bronze units matched. Four attempts on disabled Apply and two attempts on the placed result cost nothing. Twenty-three original checkpoints and 97 primary inputs match the scripted control. The [37 additional inputs](receipts/extra.jsonl) include tooltip pointer moves, modifiers and the placed run. They have a separate step label. The [placed check](receipts/placed.json) ran after the original menu closed, before shutdown. Both observed inventories and the final stopped player record match, including the six distinct pieces. The fresh bronze item acquired a different server-generated identity from the previous trial, stable across its two payments.

The independent build used tree `246ad63456f52335ffe134cb512455efeed3b4aa`, JAR SHA-256 `7880457b612f08b66399da177ca3aad0fbaaa78a8c47d818d2c6a5230b47eff1`. Elapsed time about 4m58s from launch through Quit, including loading, screenshots and waits. The later [#743 base refresh](https://github.com/zekenaulty/Coppermine/commit/a607e38341687f962033e92a75f461be3734326a) compiled separately. The live frames stay pinned to `48e42c41c5622da70f1cc8215b7af67525ca646b`. No resource pack switch, actual acquisition trial, long modded descriptions, other languages or keyboard-only navigation were tested. A history longer than the screen by itself remains a separate limit.

## Recheck

Run `python3 -B check_layout.py` and `sha256sum --check SHA256SUMS` here. The checker also loads the parent verifier. It checks frame timing, screen and geometry. The legibility judgment comes from the recorded screenshots.

For authorized live reproduction, use [the parent procedure](../README.md#repeat-the-measurement) on the **new client and server commit** above in a fresh export. Keep `PROOF` pointing at the parent evidence directory. Replace the measurement command with the first line below. Run the other two only after the dedicated client and server processes exit.

```sh
PYTHONPATH="$PROOF" python3 -B "$PROOF/repair/layout740.py" --fresh-quote2
python3 -B "$PROOF/stopped740.py"
python3 -B "$PROOF/repair/check_layout.py" observations
```

The driver reuses the measured sequence and adds only the labeled input and capture checks. Close and verify the owned disposable fixtures as described in the parent procedure. Keep the raw log local.
