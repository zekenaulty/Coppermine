# Picking and reloading shaders · #521

Open [Iris with O](menu.png), choose **Complementary Reimagined**, then press Done. Use **F8** to return to ordinary rendering. The [pack instructions](../../installed-mods.md#shaders-and-connected-glass) already match these keys. MakeUp is selectable too, with a [Colorwheel compatibility warning](restarted.png).

## What the export delivered

- Tested the [same manual import as #520](https://github.com/zekenaulty/Coppermine/tree/e45c4220e111ab6b3d319ea45f6a49bc915cb2b9/docs/evidence/window-import-520), 0.41.0 at `81c166bc`. At the #521 claim revision `601b95e2` only the wand and its test had changed. The [lock](../../../coppermine/mods.lock.json) and client setup match. All 24 required manifest references were resolved by project, file and hash. The two original shader ZIPs went into shaderpacks during manual staging. The CurseForge app still needs an independent import check.
- Minecraft 1.21.1 on NeoForge 21.1.268, Iris 1.8.14-beta.1, Sodium 0.8.13, Create 6.0.10, Flywheel 1.0.6, Colorwheel 1.3.3 and Fusion 1.3.18.1. Added only the disposable QA bridge. A new instance had no shader selected. Both names appeared in Iris. Selected Complementary r5.10.1, switched to MakeUp Ultra Fast 9.6b, saved and exited, restarted the JVM and [rejoined with MakeUp active](restarted.png).
- F8 turned MakeUp [off](makeup-off.png) and [back on](makeup-return.png). Switched [back to Complementary](comp-again.png) through Iris. Repeated [off](comp-off.png), [on](comp-return.png), [off](all-off.png). Logs and Iris settings agreed with the screen. Switching off returned the renderer from `colorwheel:indirect` to `flywheel:indirect`. F3+T [reloaded resources](comp-reload.png) with Complementary and rebuilt the Colorwheel pipeline.

## Matched comparisons

| Rendering | Day | A few ticks later | Night |
|---|---|---|---|
| Complementary | ![Day](comp-day.png) | ![Second frame](comp-later.png) | ![Night](comp-night.png) |
| Shaders off | ![Day](fallback-day.png) | ![Second frame](fallback-later.png) | ![Night](fallback-night.png) |
| MakeUp | ![Day](mup-day.png) | ![Second frame](mup-later.png) | ![Night](mup-night.png) |

[Frame hashes, client names and tick spans](frames.json) · [Scene commands](../../../tools/mcbotty/scenarios/connected_shaders.py)

Use Creative Superflat seed 520521, clear weather, frozen daylight and a spectator camera at (13.5, −57, 0.5), yaw 0°, pitch 20°. Set day to 3500 ticks and night to 18000. Repeat the #520 extension with Connected-Glass enabled. The motor drives the small and large cogs in front of the 7×2 opening. The casing on the right is brass. For copper and industrial iron close-ups see [the matching window check](https://github.com/zekenaulty/Coppermine/tree/e45c4220e111ab6b3d319ea45f6a49bc915cb2b9/docs/evidence/window-import-520).

## Measurement conditions

- Linux Xvfb, Mesa llvmpipe OpenGL 4.5, 960×540, GUI 2, Fancy, render distance 6, simulation distance 5. Four CPUs and 16 GiB available. Java 21.0.13.1, three active processors, 5 GiB maximum heap and `TieredStopAtLevel=1`.
- Discarded the first timing series. During the second launch of `iw520` the 48 MiB JIT code cache filled. A chunk worker logged `java.lang.VirtualMachineError: Out of space in CodeCache for adapters` during villager generation. The client still rendered and reloaded, but stalled on Save and Quit. Stopped that QA process and started `iw521` with the same staged files, settings and seed, a new world and `-XX:ReservedCodeCacheSize=256m`. No launcher or shipping changes.
- Recorded [three F3 readings](samples.csv) per mode in the order below, with the same daytime view and a one-second pause between captures. Read the Java process resident set from Linux after each frame. These brief software-rendered snapshots include a running integrated server, previously loaded shaders and resources. They cannot establish incremental memory cost, hardware frame rates or frame-time stability.

| Mode | Displayed FPS | Process RSS (MiB, rounded) |
|---|---|---|
| Complementary | 4, 3, 3 | 6061, 6078, 6096 |
| Off | 26, 28, 27 | 6301, 6303, 6308 |
| MakeUp | 5, 5, 5 | 6414, 6414, 6414 |

In the fresh repeat, the cogs turned in all three modes. The edges around the window and the brass casing stayed visible by day. Iris selections and F8 messages were legible at GUI scale 2. Colorwheel [repeated its warning](switch-mup.png). F3+T [reloaded MakeUp](mup-reload.png) and rebuilt the pipeline. The resource reload took about 65 seconds on this host and outlasted the first 30-second wait for ticks. After [F8 disabled shaders](final-off.png), the compiler was still enabled with zero stops. Save and Quit recorded `All dimensions are saved` and the client exited cleanly.

## Limits and next check

- MakeUp drew both cogs but Colorwheel explicitly warned about unsupported shaders on selection and on restart. The night scene was very dark. Iris reported unresolved uniforms including `inPaleGarden` with Complementary. Mesa rejected GLSL 4.60 during startup and continued on OpenGL 4.5. Fusion warned that the particle material for `minecraft:item/glass_pane` could not be resolved. Full blocks are shown here. Audio and online services were unavailable in this offline QA environment.
- **Redistribution.** The [Complementary file](https://www.curseforge.com/minecraft/shaders/complementary-reimagined/files/10018745) includes License.txt §1.2. It requires an unchanged file via CurseForge or Modrinth, pack author responsibility, and visible credit if enabled by default. It forbids direct uploads. The [MakeUp file](https://www.curseforge.com/minecraft/shaders/makeup-ultra-fast-shader/files/9878238) includes the GNU LGPL v3 in LICENSE. The export uses manifest references. Neither ZIP was embedded. No repackaging, new distribution path or default activation was tested.
- **Next.** Import in a fresh CurseForge app instance without manually adding files. Check both ZIP hashes against the lock, O, F8 and restart. On a hardware GPU repeat the same camera comparisons on the approved #504 workshop, including translucent windows and moving machinery. Check MakeUp for artifacts before recommending it for Create. The factory fixture here uses existing assets only. Material maps remain deferred.
