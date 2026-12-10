# The first two fares

Copperline 0.18.0 adds an optional card to Resonance. Once an FTB team has tuned its line, each player on that team may claim two ordinary redstone dust. Freight dispatch and passenger travel still require that player’s own signed and tuned line.

![The native FTB card with a claimable stack of two redstone dust](first-two-fares.png)

## Claiming the fare in survival

A disposable, commands-off survival client opened the released FTB card and clicked its reward button. The server counted two vanilla redstone with exactly their default item components. A second click produced no more dust. For this UI check the harness started with no redstone, then awarded the existing prerequisites through tuning. It did not supply any fare. The native screenshot shows the single reward, the quantity and the instructions for the return shipment.

The private Win32 desktop had no physical input or foreground access. It used separate player, world and FTB data. The released mod SHA-256 was `6db42f5ba12b4746d261d021c78607bcf0d4631214e5b3d42bb8629d0fae2456`. The authored Resonance chapter SHA-256 was `f4df2bfb87f9659d3c205558de023b17e59cf3c0c74c74827b5c57bf9102acce`.

## Paying for a working route

The [dedicated GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/FirstFaresGameTests.java) supply the stronger end-to-end evidence. A survival player could not claim before tuning. On a staged, owned and tuned line, the player claimed twice and received two dust total. Trying to send an empty station cost nothing. The first earned dust delivered four torches, and the second brought the same four home. Both dust were gone, XP was unchanged and ordinary dust earned no Quarry Postage stamp. A fresh attempt to claim left the player at zero dust. One separately supplied sheet of paper then paid for the first passenger ride and was consumed.

A second case imported saved tuning and a previously claimed survey compass into an actual two-person FTB party. Both players could claim exactly two dust independently. The second player gained no personal tuning or return-freight advancement from the team’s reward. Saving and reading the FTB data preserved both personal dust receipts and the previous compass receipt.

Both cases passed in the clean combined run of 111 dedicated tests. This verifies the claim limit within a persistent FTB team. Administrative resets and leaving or replacing a team were outside the test.
