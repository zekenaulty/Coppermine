# Copperline Conduits

One Copperline Conduit carries heat, items, fluids, FE and redstone on the same segments. Every face has its own settings for each of these, in the manner of an Ender IO conduit. Every setting and filter is free: you need no upgrades, filter items or extra conduit types.

## Opening a face

Use an **Omni Tool** on a conduit, in any mode. The port screen opens on the face under the crosshair. Aim at an arm to pick that side. Aiming at the core picks the face you are looking at.

**Crouch-use** the Omni Tool to close the face, or to open it again. A closed face carries nothing, heat included. Where it meets another conduit, that conduit's face closes too. A Create Wrench still does the same.

An empty hand does nothing to a conduit. Engineer's Goggles show each face's ports and the heat network's reading. Opening the screen also reads the heat network.

The screen has a button for each face and a tab for each domain: **Items**, **Fluids**, **Energy** and **Redstone**. A dot on a face button means that face does something. The block beside the face is named at the top right.

Your inventory is a palette. Clicking an item copies it into the selected filter slot and takes nothing. You can also drag items and fluids in from JEI.

## Items and fluids

Each face has these settings:

| Setting | What it does |
| --- | --- |
| **Insert** | Delivers into the block on this face. |
| **Extract** | Pulls from the block on this face. |
| **Channels** | Each direction has one of 16 colours. An extracting face feeds only inserting faces of its colour. Right-click a channel button to step back. |
| **Redstone** | When the face may extract: **Always**, **With signal**, **Without signal** or **Never**. The default is **Without signal**, so a signal pauses it. |
| **Signal** | **Direct** reads redstone on the conduit block itself. A colour reads that channel of the conduit's redstone network. |
| **Rate** | Items: 1, 4, 8, 16, 32, 64 (the default), 128 or 256 a second. Fluids: 25, 50, 100 (the default), 250, 500, 1,000 or 4,000 mB a tick. |
| **Priority** | From -99 to 99. Higher receivers are served first. |
| **Round robin** | Receivers of the same priority take turns. When it is off, the nearest is always served first. It is on by default. |
| **Self-feed** | Lets the face put things back into the block it pulls from. |

A face's settings are its own. The receiving face's priority, channel and insert filter decide what it accepts. The extracting face's channel, rate, redstone control and extract filter decide what leaves.

Faces begin with items and fluids off, so laying conduit beside a chest or tank moves nothing until you turn a face on. Nothing waits inside a conduit. A move happens only after a receiver has agreed to take it. Anything a receiver hands back returns to the source.

An item face moves once a second, or every 10 or 5 ticks at 128 and 256 a second. A fluid face moves every 5 ticks. A slot or tank that no receiver accepts is skipped, so one unwanted item does not block the rest.

### Filters

Each face has two filters: one on what it inserts and one on what it extracts. **Filter · insert** switches between them. A filter has nine sample slots.

- **An empty filter passes everything.**
- **Allow** passes only the samples. **Deny** passes everything but them.
- **Any data** compares only the item or fluid. **Exact** also compares damage, enchantments and other data.
- **Stock** makes each sample's amount a stock level. An insert filter fills the target up to that level, for example "keep 10 iron here". An extract filter leaves that much behind in the source. Set the amount of the selected sample with **-** and **+**. Hold Shift to change it by 8 items or 1,000 mB.

Right-click a sample to remove it. On the fluid tab, clicking a bucket or tank item takes its fluid as the sample. Samples begin at one bucket.

## Energy

Energy works without any setup, as before. A generator or battery touching a conduit sends FE through it to every machine and light on an open face. Batteries take what is left. Each face has:

| Setting | What it does |
| --- | --- |
| **Insert** | On by default. Turn it off and this face stops delivering FE to the block beside it. FE still crosses the face from a generator that pushes into the conduit. |
| **Extract** | Pulls FE from storage that does not push by itself, such as another mod's battery or machine buffer. FE pulled from a Copperline battery serves only machines and lights, so batteries never trade charge. |
| **Redstone**, **Signal** | Control extraction, as for items. |
| **Rate** | 64, 256, 1,024 (the default), 4,096, 16,384 or 65,536 FE a tick. |

## Redstone

Every conduit network has 16 redstone channels.

- **Input** reads the signal of the block beside the face into the face's channel. A channel's level is the strongest of its inputs.
- **Output** gives the channel's level to the block beside the face.
- **Invert** outputs 15 while the channel is off and nothing while it is on.
- **Strong** powers the block beside the face strongly, so that block powers what touches it, as a repeater does.

A face that outputs does not also read, so it cannot latch on its own signal. Outputs never go into another conduit. Use channels with the **Signal** setting of item, fluid and energy faces to switch extraction from far away. For example, a lever at the base can start the ore line across the island.

## Limits

Routes stay inside loaded chunks and never load them. A search visits at most 256 segments for items and fluids, and 1,024 for redstone. Rotation is not carried yet.

See also [precision extraction](precision-extraction.md) for ordered batches and [FE power](fe-power.md) for generators and batteries.
