# Mods in Create: Coppermine 0.41.0

Minecraft Java 1.21.1 with NeoForge 21.1.268. The [download lock](../coppermine/mods.lock.json) records 22 external mod files, including the required Create dependency, and two shader packs. This project builds Coppermine. Create bundles Flywheel and Ponder. Balm bundles KumaAPI. JourneyMap bundles Common Networking, JourneyMap API and PNGJ.

| Mod | Version | What it provides |
| --- | --- | --- |
| Coppermine | 0.41.0 | The Copperline freight network, Ada’s journal and shop, industrial profiles, workshop machines, skills, companions and starting worlds |
| Controlling | 19.0.7 | Key binding search and conflict display |
| Searchables | 1.0.2 | Search support for Controlling |
| Default Options | 21.1.8 | Initial client settings and controls |
| Balm | 21.0.68 | Shared library for Default Options |
| Lootr | 1.21.1-1.11.38.127 | Per-player loot in treasure containers |
| Curios API | 9.6.1+1.21.1 | Back, Feet and Charm equipment slots alongside Create goggles |
| Create | 6.0.10 | Mechanical power, presses, chutes, funnels and more |
| FTB Quests | 2101.1.39 | The guided quest book and claimable rewards |
| FTB Chunks | 2101.1.24 | Chunk claims, claim protection and chunk force-loading (minimap disabled in favor of JourneyMap) |
| FTB Ultimine | 2101.1.15 | Multi-block mining with a preview |
| [Jade](https://www.curseforge.com/minecraft/mc-mods/jade/files/8591319) | 15.10.6+neoforge | Names the block or mob under your crosshair and shows which mod added it |
| Just Enough Items (JEI) | 19.76.1.484 | Recipe lookup and transfer |
| Inventory Tweaks ReFoxed | 1.21.1-1.4.0 | Inventory sorting |
| FTB Teams | 2101.1.12 | Team membership used by the quest book and claims |
| FTB Library | 2101.1.40 | Shared FTB UI and utilities |
| Architectury API | 13.0.12 | Shared mod API |
| MezzConfig | 0.7.1 | Configuration support for JEI |
| [JourneyMap](https://www.curseforge.com/minecraft/mc-mods/journeymap/files/10140858) | 1.21.1-6.0.11 | Player navigation, waypoints and underground cave mapping alongside FTB Chunks |
| [Sodium](https://www.curseforge.com/minecraft/mc-mods/sodium/files/8756580) | 0.8.13 | Faster rendering, client only. Iris needs this version |
| [Iris](https://www.curseforge.com/minecraft/mc-mods/irisshaders/files/8242804) | 1.8.14-beta.1 | Shader pack support, client only |
| [Colorwheel](https://www.curseforge.com/minecraft/mc-mods/colorwheel/files/10058304) | 1.3.3 | Keeps Create’s fast machine rendering on under supported shaders, client only |
| [Fusion](https://www.curseforge.com/minecraft/mc-mods/fusion-connected-textures/files/10557525) | 1.3.18.1 | Connected textures for resource packs, client only |
| KumaAPI | 21.0.8 | Input bindings bundled with Balm |
| Flywheel | 1.0.6 | Rendering support bundled with Create |
| Ponder | 1.0.82+mc1.21.1 | Create’s interactive in-game demonstrations |
| Common Networking | 1.0.21-1.21.1 | Optional-channel networking bundled with JourneyMap |
| JourneyMap API | 2.0.0-1.21.1 | Public API bundled with JourneyMap |
| PNGJ | 2.1.0 | PNG image handling bundled with JourneyMap |

## Shaders and connected glass

Shaders are installed but off. Press **O** in a world to choose one, and **F8** to turn it off or on again.

| Shader pack | Version | Choose it for |
| --- | --- | --- |
| [Complementary Reimagined](https://www.curseforge.com/minecraft/shaders/complementary-reimagined/files/10018745) | r5.10.1 | The recommended look. It supports Colorwheel |
| [MakeUp – Ultra Fast](https://www.curseforge.com/minecraft/shaders/makeup-ultra-fast-shader/files/9878238) | 9.6b | A lighter option. It has no Colorwheel support, so large Create factories may run slower |

**Connected-Glass** is an optional resource pack under **Options → Resource Packs**. It joins plain glass into one pane. Create already connects its own windows and casings.

A dedicated server needs none of the client-only files.

Ender IO, Powah and the Thermal mods remain outside this release. The kiln’s side configuration is part of Coppermine.

For per-mod integration points, mixins, risks, and verification checks across these dependencies, see [dependency-integrations.md](dependency-integrations.md).
