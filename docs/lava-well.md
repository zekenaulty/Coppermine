# Lava Well

The Lava Well replaces the Stone Crucible as the lava source. It is a Cobble Crucible built over a heat source: one kinetic block that drills stone and melts it into lava. The shaft drives both halves, and each half keeps its own pace.

## Making one

It is a Project Table plan, and it needs the kiln lesson.

```text
B T B      B  Bricks              T  Create Fluid Tank
P C P      P  Create Fluid Pipe   C  Cobble Crucible (barrel empty)
B H B      H  Heat source
```

The heat source can be:

* a Blaze Burner,
* a Solar Hearth,
* a Concentrated, Radiant or Master Solar Hearth.

The plan refuses a crucible with stone still in its barrel. A crucible core fitted to the crucible moves into the well, and the well remembers which heat source went in. A hearth's stored heat goes into the melt and is not kept.

## How fast

Connect a shaft to the left, right or underside bearing. With the drive underneath, draw lava through a side pipe. With a side drive, you can place a tank directly underneath for automatic filling. The well draws 8 SU per RPM, the load of two Mechanical Drills.

* **Drill.** One stone per `workRequired` RPM-ticks of the fitted core, exactly as the Cobble Crucible: 2,048 for cobble, 3,072 for deepslate, 1,024 for netherrack and 8,192 for obsidian.
* **Melt.** One stone takes `meltWork` RPM-ticks divided by the heat factor.

| Core | Stone | Lava per stone | Melt work (heat 1) |
| --- | --- | ---: | ---: |
| None | Cobblestone | 125 mB | 4,096 |
| Deepslate | Cobbled deepslate | 125 mB | 6,144 |
| Nether | Netherrack | 125 mB | 2,048 |
| Obsidian | Obsidian | 250 mB | 8,192 |

| Heat source | Factor |
| --- | ---: |
| Blaze Burner, Solar Hearth | 1 |
| Concentrated Solar Hearth | 2 |
| Radiant Solar Hearth | 4 |
| Master Solar Hearth | 8 |

The well buffers up to 16 stone, so the slower half sets the output.

| Setup | One bucket every |
| --- | ---: |
| Stone Crucible (wood fire, for comparison) | 60 s |
| Lava Well, no core, Solar Hearth, 64 RPM | 25.6 s |
| Lava Well, no core, Master Hearth, 256 RPM | 3.2 s |
| Lava Well, Nether core, Master Hearth, 256 RPM | 1.6 s |

## Using it

* **Draining lava.** Buckets, Create pipes and other fluid items draw lava from any side. Every half second the well also pushes up to a bucket into a fluid handler directly below it, such as a tank or a Basin. Nothing can be piped in.
* **Tank and controls.** The tank holds 4,000 mB. Redstone pauses it, and a comparator reads how full it is.
* **Cores.** Use a crucible core on the well to fit it. Crouch-use the front with an empty hand to take it back. Changing the core clears the stone buffer.
* **Status.** An empty hand shows the status. Goggles, or Jade without goggles, show the stone, lava and current rate.
* **Mining it.** A mined well keeps its core, heat source and lava in the item.

## Where it shows

* **JEI.** The plan is on the Project Table integration page, and the rates are on the Field Works page.
* **Quest book.** The Quarry Works quest is "A well that never runs dry".
* **Supply shelf.** Once you have built a well, the shelf sells another for 224 XP. A shop-bought well has no core and a Solar Hearth's heat.

Code: [LavaWellBlock](../coppermine/src/main/java/dev/zythis/coppermine/LavaWellBlock.java), [LavaWellEntity](../coppermine/src/main/java/dev/zythis/coppermine/LavaWellEntity.java). The plan carries the core and heat source through [IntegrationPlan](../coppermine/src/main/java/dev/zythis/coppermine/IntegrationPlan.java).
