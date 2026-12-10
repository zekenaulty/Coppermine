# Refinery orders and fitted meshes in a running workshop

This private native client used the exported Copperline 0.24.0 jar, SHA-256 `9dd734305d7d485dd7792e98a4a3c27c8f8623bc342568a49556e983490bf368`. The player’s save stayed closed. The test used a copy of the existing 0.23 workshop annex with the standard compact water mill, shaft, upper feed hopper and lower collection hopper already installed. The shaft ran at 32 RPM and the refinery used 768 of the available 1,024 SU.

The operator opened the controls with both hands empty on the upper front. A real client click set each order and the server confirmed it. Each trial took four ordinary cobblestone from the original drill line and put them into the feed hopper. The following are changes in the collection barrel from that trial. No ingredients or products were placed inside the refinery.

| Selected order | Fitted mesh | Added to the barrel |
| --- | --- | --- |
| Sand | Copper | 4 sand |
| Gravel | Copper | 4 gravel |
| Full line | Fiber | 4 Quartz Chips and 1 flint |
| Full line | Copper | 4 Luminous Grit and 1 Gold Fines |
| Full line | Brass | 4 Lapis Concentrate and 1 amethyst shard |

The rear port opened for both short orders and closed again for Full line. All three full-line tests used a survival-mode interaction on the front to exchange tooling. Each exchange returned the previous physical mesh directly to the player's hand. The test provided mesh parts for these installation trials. This workshop check does not measure the time to craft them on a new island. The chance byproducts above are one observed run.

[Sand order](output-order.png) · [Gravel order](gravel-order.png) · [Installed refinery](installed.png)

[The fiber weave](fiber.png) · [The copper weave](copper.png) · [The brass weave](brass.png)

The JEI runtime registered three synchronized refinery sifting recipes. Its [category view](jei.png) and [brass recipe](jei-brass.png) show the cobblestone feed, the internal gravel, the fitted tool and the output chances. Minecraft saved the private world and all dimensions on exit.
