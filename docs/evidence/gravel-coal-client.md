# Coal dust in the gravel mill

An isolated commands-off survival client ran Copperline 0.14.0 with Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. The packaged Copperline JAR had SHA-256 `a51f1cb8e5331b3136599e6d7a43db18d18d80b8c9c96d8bfb991b078991bcc0`. The private game used a disposable save and closed normally.

| Check | Observed in game |
|---|---|
| Gravel milling in JEI | The client received exactly one iron fines and one flint each at 100%, plus one coal dust at 12.5%. The [milling screenshot](coal-dust-milling.png) shows the exact one-in-eight explanation on the dust. Create's own gold line displays whole percentages and truncates 12.5% to 12%. |
| Crafting coal | The fixture supplied eight dust. The survival player filled eight separate slots at a regular crafting table and took one vanilla coal. Both client and server counted one coal and zero dust. [JEI packing screenshot](coal-dust-packing.png) |
| Using dust directly | With two cobblestone and one supplied dust, an ordinary furnace produced one stone, retained one uncooked cobblestone and exhausted its fuel. The server reported 200 fuel ticks per dust. |

[Client observations](gravel-coal-client-receipt.txt) · [Dedicated powered mill and recipe checks](gravel-coal.md)

## StoneBlock 3 reference

In FTB StoneBlock 3 version 1.11.1, milling gravel could produce a whole coal (35%), raw iron (35%), raw zinc (20%) or sand (40%). The gravel Crushing Wheel recipe used its own output list, including whole coal (40%), iron (25%), zinc (30%), aluminum (30%) and lead, tin and osmium (13% each). These are separate chances for each output. Copperline borrows the distinction between the two machines. Its one-in-eight dust roll and eight-dust coal recipe amount to one coal per 64 milled gravel on average.

The two scripts matched the SHA-1 hashes in the [official FTB release manifest](https://api.modpacks.ch/public/modpack/100/12632). [FTB milling script](https://dist.modpacks.ch/modpacks/0/FTB%20StoneBlock%203-0.0.1/kubejs/server_scripts/_core/create/2b5373d1eabe65254ad7ab8691f6c70c3beed5ac) · [FTB Crushing Wheel script](https://dist.modpacks.ch/modpacks/0/FTB%20StoneBlock%203-0.0.1/kubejs/server_scripts/_core/create/830d390df4be00520b9815985551ab04839632b5).
