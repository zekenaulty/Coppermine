# Compact Reactor controls on a dedicated server

[Issue #148](https://github.com/zekenaulty/Coppermine/issues/148) · [QA checklist #414](https://github.com/zekenaulty/Coppermine/issues/414) · [Build 035e63b](https://github.com/zekenaulty/Coppermine/commit/035e63be3f9ec0ec205403d0d6a25f38c028ffb6) · December 25, 2026

The button interrupted delivery. Local power held the stop even after the red switch went low. Cutting the adjacent pause conduit held the fuel balance. Replacing the mined reactor, reconnecting its cable and cycling the switch all left it disabled. Both players saw the same balance and outputs.

McBotty ran two 960 × 720 clients on a disposable Minecraft 1.21.1 server, fresh superflat seed `672941`. Build digest `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa`. Astra used GUI scale 2 and Bravo used 3. Setup was Creative. Astra mined and placed the packed item in Survival.

## Reproduce

1. Face the reactor south at (99, 100, 115). Put a Solar Heat Receiver immediately north and a comparator west, pointing away from the reactor. Feed two Verdant Cartridges through a hopper and remove the hopper. There is no solar source. The receiver stays connected when the cable is removed.
2. Run three conduits east. On top of the second put a Channel Button, and on the third a Channel Switch. Use red dye on both. Set the upward Signal ports to **From block**. RCON built the fixture and copied the first panel port setting to the second. McBotty drove the Omni-Tool, dye, bindings, panels, mining and placement.
3. In **Channels**, select **Right**. Bind [red to Pause](red.png), [green to Running](running-signal.png), [blue to Paused](blue.png) and [lime to Output held](wiring.png). The selected role appears in full below the grid. Enable locally.
4. Apply a redstone block above the reactor for a local stop. Remove it to resume. Break only the adjacent conduit for the cable check. Replace it while the reactor is still enabled. Repeat the local stop while switching off a sustained red input.

## Server observations

Each pair gives the start ticks of two consecutive sets of RCON reads. The receiver and comparator columns show their values in both sets. Credit is converted from J to kJ. The screen captures are separate observations, so a running balance can differ between a frame and a read.

| Action | Ticks | Receiver (kW) | Comparator | Credit (kJ) |
| --- | --- | ---: | ---: | ---: |
| [Enable](running.png) | 17689, 17731 | 24 | 15 | 11952 → 11904 |
| [Local power](local.png) | 18011, 18044 | 0 | 0 | 11604 → 11604 |
| Remove power | 18135, 18175 | 24 | 15 | 11568 → 11520 |
| [Cut cable](cut.png) | 18216, 18252 | 0 | 0 | 11508 → 11508 |
| Reconnect while enabled | 18347, 18380 | 24 | 15 | 11472 → 11424 |
| Bravo disables | 21689, 21726 | 0 | 0 | 7512 → 7512 |
| Bravo enables | 21905, 21937 | 24 | 15 | 7464 → 7428 |
| Red switch on | 22598, 22635 | 0 | 0 | 6696 → 6696 |
| Local power on, red switch off | 22916, 22955 | 0 | 0 | 6696 → 6696 |
| Remove local power | 22994, 23028 | 24 | 15 | 6660 → 6624 |

Bravo also used the red **Channel Button** with the switch off. At tick 22276 the button read 0, the receiver drew 24 kW and credit was 7020 kJ. During ticks 22283–22288 the button read 1, the comparator and receiver read 0 and credit held at 7020 kJ. By tick 22300 the button was low and the receiver drew 24 kW at 7008 kJ. The comparator read 15 in the next sample. These asynchronous reads establish a momentary stop and release. They do not measure the precise width of the pulse.

## What the two players saw

[Scale 2](running-signal.png) and [scale 3](bravo-run-green.png) both showed green Running at 15. Bravo pressed Disable. Astra's open Channels screen [changed to 0](green-off.png) without reopening. With the switch on, the red input showed 15 from others and blue Paused showed 15 from this station. At scale 3 the right-hand equipment panel is mostly outside the window, and several dye or role names are abbreviated. The binding controls and selected signal remained readable.

## Packing and reconnection

With the reactor still enabled, Bravo held the red switch high. At tick 23411 the reactor held 6576 kJ. Astra used a [diamond pickaxe](mine.png). The position became air. A count-only inventory query found one reactor on Astra and zero on Bravo. Its [selected stack](packed.png) contained one spare cartridge, one spent shell, cycle 1, 6576000 J and all four bindings. The stack data came from the server inventory query.

Bravo released the switch. We removed the adjacent conduit. Astra used the same stack on the support below the original position and verified the reactor faced south again. Astra had zero reactors left after placement. The following checks all read disabled, 0 kW, comparator 0 and 6576 kJ.

| Check | Ticks |
| --- | --- |
| Placed with cable missing | 23995, 24036 |
| Cable restored | 24070, 24107 |
| Switch on | 24263, 24296 |
| Switch off | 24363, 24396 |

[Astra](placed.png) and [Bravo](bravo-placed.png) saw the same disabled state. [The bindings survived](after-wire.png). Local Enable restored [24 kW on Bravo’s open screen](bravo-rearmed.png) and credit fell from 6528 to 6492 kJ at ticks 24793 and 24827. Bravo disabled it again. Credit held at 6456 kJ at ticks 24891 and 24925.

This checks the compact stage and the local cable. A distant break, world reload, packed rotation and an active Output held condition were outside this run.
