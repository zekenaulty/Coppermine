# Original companion prototype, December 13

These screenshots record the first version of #25. For the current route editor, see [the companion guide](../../companion.md).

December 13, 2026. Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10, using the ordinary Copperline development client in a disposable Wilds world.

The Gardener and companion default to **Continuous**. Artisan, Assembly, Mixer and Press workers default to **Craft 1**. Their Order controls also support counted crafting, maintaining stock, and working until depletion clears the recipe. Existing saved policies remain intact.

## Native client check

A temporary client fixture installed a Project Table, charged Spring Cell, Omni-Tool, all five profession fittings and a rotor. Its two oak logs became eight planks under the companion's default Continuous policy. The client selected Follow, opened Production, cycled the actual policy button, entered seven and clicked Apply. Reopening the screen showed Maintain stock 7, eight physical planks and no work in flight. The server reported:

```text
mode=3 stock=8 status=Stock satisfied · 8/7 tick=579 world=mycraft:wilds
```

Recipe assignment and starting supplies were supplied by the fixture. Policy changes used native screen clicks and the normal client-to-server menu/payload paths. This check did not perform a manual JEI drag or a survival progression playthrough.

![Companion fittings and independent task controls](controls.png)

![The companion's default Continuous order has produced eight planks](continuous.png)

![Maintain stock seven with eight planks and no pending output](maintain-stock.png)

Both the chopper mast and the companion rotor mast are taller. The companion body is shorter. The fitted companion behind the hull shows its rotor above its head; the other companion has no rotor fitted.

![Companions beside the taller chopper rotor](rotor-clearance.png)

## Server coverage

The fifteen cases in `CompanionWorkGameTests` cover continuous defaults and resupply, counted crafts independent of existing stock, stock replenishment, depletion clearing, profession gates, paid output through packing and recipe changes, full cargo, smelting and heat, sequenced assembly, saved fluid leftovers, honey processing, native mining cancellation and tool wear, defense in every follow mode, ranged skeleton defense, pot collection, field replanting, soil/seed/water/bone-meal care, compost reserves, and the stationary defaults and Gardener order controls.

The pre-existing sustained-production fixtures now request Continuous explicitly. Their original material, throughput, learning and repair assertions remain in place.

The ordinary `-Pdemo -PcopperRelease build` succeeded. Its jar contains `CompanionProduction` and excludes GameTest and temporary client-audit classes. This is a source/build verification, not an installed-player upgrade or a published pack release.

```text
build/copper-release/libs/mycraft-copperline-0.36.1.jar
SHA-256 deae7e2a89ceecaee213732428851a440b05d8368fc80a4fe4de14b39034caad
```


## Final validation

- `bash gradlew -Pdemo -PcopperTests runGameTestServer --offline --console=plain`: **all 540 required GameTests passed**.
- `python3 -m unittest discover -s scripts -p '*test.py'`: **18 passed**.
- `python3 scripts/quests.py check`: **13 chapters, 87 native journal entries, 73 generated files**, clean.
- `bash gradlew -Pdemo -PcopperRelease build --offline --console=plain`: successful ordinary build; jar isolation checked.
- Native client: successful exit; Follow mode, Continuous default, Maintain stock 7 → physical 8 / pending 0, and rendered rotor clearance checked.
- `git diff --check`: clean.
