# Ore processing on running Create machines

Seven repeatable NeoForge GameTests exercise the assay recipes in a Minecraft 1.21.1 server with Create 6.0.10. The fixtures use creative motors to supply torque. The mill, wheel controller, fans, depots, hoppers and furnaces run their normal block tickers. The tests never invoke a recipe to manufacture an expected output.

Run `.\gradlew.bat runGameTestServer -Pdemo -PcopperTests --project-cache-dir .gradle/copper-tests` from the workspace to include them in the full suite.

| Test | Observed result |
|---|---|
| Three successive Millstone passes | A hopper loaded one cobblestone into an unpowered mill. It waited for rotation. The operating mill produced one sand, then one gravel when the sand was fed back, then one iron fine and one flint from that gravel. There were no additional products. |
| Counter-rotating Crushing Wheels | Two powered wheels formed a downward-facing controller. A hopper supplied gravel. A hopper below collected one iron fine, one copper fine and one zinc fine into a barrel. The wheel returned no sand. A second run with sand produced one clay ball. |
| Four dry and wet comparisons | For each of iron, copper, zinc and gold, one fine smelted directly into one matching nugget. A dry, turning fan left a second fine unchanged. Passing the same fan current through source water washed the fine on a depot into two matching grains. A hopper supplied both real grains to another furnace, which produced two nuggets. |
| Loaded recipe and probability checks | Each tested input had exactly one active recipe of the intended type. Crushed sand had a 12.5% chance for one gold fine. Gravel's three fines were guaranteed alongside independent chances of 10% for flint and 5% for clay. The test read those probabilities from the loaded recipes, so a lucky sample cannot make the check pass. Washed grains and finished nuggets had no further washing payout. |

The mill's output was moved back to its input through Create's normal item handler. The fan fixtures used waterlogged iron bars to hold source water in the airflow. Each dry and wet furnace recipe took the vanilla 200 ticks per item. Raw iron, gold and copper had no Copperline recipe competing with their existing Create routes.

The loaded recipes also preserved Create's existing bulk washing for ordinary aggregates. Gravel retained a 25% chance of one flint and a 12.5% chance of one iron nugget. Sand retained a 25% chance of one clay ball.

## Connected survival and JEI

A separate, commands-off survival client loaded Copperline 0.11.0, SHA-256 `b1a75d8130145bc2a1ac90af871365542e2f9a912cd999b8efa986b25fb32189`. The assay chapter override had SHA-256 `a43eeaa3a7a77867bae56b79d382733dc1abedfaaf66a2cebd114218dc39ac4f`. The fixture supplied a Millstone and nine cobblestone alongside the automatically issued folio. The connected player placed the mill. A test motor and a hopper supplied power and an accessible input. The player's placement alone left Create's Millstone advancement incomplete. It was earned after the first milling pass.

The player fed each successive stack through the hopper menu and emptied the mill with an ordinary empty-hand interaction. Nine cobblestone became nine sand, then nine gravel, then nine iron fines and nine flint. Holding those nine fines earned Copperline's mill batch advancement. A native JEI uses search for the fines included smelting, Create bulk blasting and Create bulk washing. The washing diagram showed one fine yielding two grains.

The player's original folio stayed in its original inventory slot for the entire session. Its new line “I have weighed nine iron fines together” appeared on both the server and the connected client without a relog or a replacement book. The FTB commission's reward button delivered exactly two Crushing Wheels. The dry receipt, wash receipt, wheel trial and chapter remained incomplete before and after the claim.

![Native JEI Bulk Washing recipe for iron fines and two washed grains](iron-fines-washing.png)

[Wheel commission in the actual quest book](assay-wheel-commission.png) · [Seven server GameTests](ore-assay-server-receipt.txt) · [Connected client observations](ore-assay-client-receipt.txt) · [Repeatable GameTest source](../../demo/src/testmod/java/dev/mycraft/copperline/OreAssayMachineGameTests.java)
