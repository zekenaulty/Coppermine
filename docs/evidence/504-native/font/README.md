# The black labels and the bitmap upload crash

[Options](options.png) from top to bottom and [inventory](inventory.png) from left to right show a fresh control, the same control after one timed reload, and the guarded build after the equivalent reload. All three use the published 64× Test 0031 ZIP. The labels turn into black rectangles on the unguarded client. [Measured results](../captures.json) include the matching 1280×720 GUI scale 2 label counts. The five measured areas show 790, 678, 652, 395 and 243 bright pixels before the fault, then five zeros. All five counts return on the guarded build.

## What went wrong

With a player connected, a language reload starts background recipe and creative search indexing. Both request item tooltips. The Ponder 1.0.82 handler updates the hovered stack and measures a progress bar, even for those background requests. The game clears its last-font cache **before** closing the old sets and clearing the font map. A worker can put an outgoing set back into the cache during that interval. The next lookup only checks its name.

Selected trace lines from the failing run follow in log order. Phase 1 means the cache reset has happened but the map has not yet been cleared. The worker logged its write even before the diagnostic pause message. Phase 2 in the other runs begins after the map clears. The observer never sets a cache value or selects a font.

```text
write cycle=2 phase=1 thread=Worker-Main-2 key=minecraft:default set=70d18760 prior=true
    FontManager.getFontSetCached
    Font.width (Font.java:287)
    PonderTooltipHandler.makeProgressBar (PonderTooltipHandler.java:173)
    PonderTooltipHandler.addToTooltip (PonderTooltipHandler.java:100)
    NeoForgePonderClient$ClientEvents.onItemTooltip (NeoForgePonderClient.java:110)
    SessionSearchTrees.lambda$getTooltipLines$0 (SessionSearchTrees.java:51)
stress cycle=2 pause=150ms before Map.clear
apply cycle=2 thread=Render thread state=CLOSED set=70d18760 key=minecraft:default sets=7
CLOSED getGlyph font=minecraft:default set=70d18760 codepoint=91 thread=Render thread
CLOSED bake font=minecraft:default set=70d18760 codepoint=64 thread=Render thread
java.lang.IllegalStateException: Image is not allocated.
    NativeImage.checkAllocated (NativeImage.java:166)
    BitmapProvider$Glyph$1.upload (BitmapProvider.java:221)
    FontTexture.add (FontTexture.java:49)
    FontSet.stitch (FontSet.java:180)
    BitmapProvider$Glyph.bake (BitmapProvider.java:198)
    FontSet.computeBakedGlyph (FontSet.java:155)
```

Drawing existing glyphs used a closed set. Asking for U+0040, the @ in the chat command, then tried to upload a new bitmap from a closed image. This joins both symptoms in one run. Earlier crashes had the same upload path but no lifetime probes.

## Repeat in disposable QA only

1. Use the pinned 1.21.1 / NeoForge 21.1.268 client, Create 6.0.10, bundled Ponder 1.0.82, McBotty and the named play profile. Build both revisions with the normal offline play helper. Use separate fresh worlds with seed 50433, Creative, Superflat, commands on, GUI scale 2 at 1280×720, English, 5 GiB Java heap. The renderer here is the pack's Iris/Sodium client on Xvfb software rendering. These observations do not cover every GPU or renderer.
2. Compare main `d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab` (jar SHA-256 `705c038f2b91213c0642462dc4a91e46ffafcd4dc8a96137692348f0fce64348`) with [the client guard](https://github.com/zekenaulty/Coppermine/commit/cb5e766e9165357af07013afb1f457fab597caef) (jar SHA-256 `5395553bf7577c27c165f5f890e4fac3447b0122849fd9126cc19b5652de48b9`). Use vanilla, mod resources and Copper-and-Canvas-64x-0031.zip with SHA-256 `6f37722025e6ce4191f56b7549c0bac95d2b87b3950895bb78361067821682a8`. No trial overlay.
3. After joining the world, open inventory and Options, return to play and press F3+T without changing the stack. Wait for the renderer to restart its chunk workers, then inspect the same two screens. Test a new glyph by entering `/tellraw @s {"text":"Copper & Canvas 0033 • ¡Ångström! Œuvre ç Þ ß ¿ Æ Ø Ω"}` in chat. An affected client can exit at this step. Never test on a played save.
4. The original client had six readable normal reloads with sampled worker writes on every replacement, including a fallback still cached on the last one. The stress control failed on its first reload. The guarded build had no logged worker accesses to the font cache, no closed sets and no missing labels in three timed reloads. The [same message](chat.png) rendered. Then search for `mixer` in [Creative](hover.png), hover the Mechanical Mixer and [hold W](ponder.jpg). In Survival unlock the recipe, open the crafting table and search the [recipe book](recipe.png) for `mixer`. Both searches returned the item and showed the prompt.
5. The patch is client-only. It skips the transient Ponder decoration on background threads, so those searches cannot depend on the prompt text. Other tooltip listeners and actual rendering still run. No retries, exception suppression, font swaps, cache rewrites or diagnostic delays ship in the fix.

## Timing and measurements

The diagnostic source here belongs to the evidence branch only. Use JDK 21 in a scratch directory with copies of the source and manifest. Apply the resulting `-javaagent:/absolute/path/font-probe.jar` only to the disposable run. The stress version parks the render thread for 150 ms immediately before FontManager clears its map, after closing the previous sets. The observation-only version omits the call to fpStress. There is no artificial worker, forced cache write or injected exception. Instrumentation and logging can affect timing. Startup counts as apply 1. Output reports sampled stacks, not a census of all calls.

```sh
javac --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
      --add-exports java.base/jdk.internal.org.objectweb.asm.commons=ALL-UNNAMED FontProbe.java ProbeVerify.java
jar cfm font-probe.jar manifest.txt FontProbe*.class CacheTrace.class GlyphTrace.class
# MODDEV is the named QA client's generated moddev directory.
java -Xverify:all -javaagent:"$PWD/font-probe.jar" \
     -classpath ".:$MODDEV/artifacts/neoforge-21.1.268.jar:$(paste -sd: "$MODDEV"/clientLegacyClasspath.txt)" ProbeVerify
```

[extract.py](../extract.py) consumes CASE.log and qa/CASE0-options.png, qa/CASE1-options.png and so on under the selected directory. It counts pixels with all RGB channels above 213 in five fixed label boxes. The first two attempts that exceeded memory are excluded from font results. A 4 GiB launch ran out of Java heap building models. A 5 GiB attempt with the entire art tree resident was terminated by the host memory limit. Both were repeated with sufficient headroom.
