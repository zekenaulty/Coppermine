# Precision extraction acceptance

December 10, 2026. Built against Copperline 0.33.0, Minecraft 1.21.1, NeoForge 21.1.268 and the pinned Create 6.0.10.

## Native server tests

The precision tests live in [PrecisionExtractionGameTests](../../demo/src/testmod/java/dev/mycraft/copperline/PrecisionExtractionGameTests.java). They exercise fair selection from twelve flint stacks and one coal stack, persistent cursors, complete 8:1 reservations, a missing coal supply, a native Create Basin, a full depot, resumed delivery, two conduit receivers, a closed conduit face, a sustained redstone pulse, serialized paid goods, and packed configuration.

Two tests also use native Create machinery. A powered Mechanical Press makes eight Carbon Pellets from 64 Coal Dust and eight Flint supplied by the precision inlet. A real Belt Connector builds and powers a belt, the precision inlet supplies it from above, and a Create receiving funnel delivers sixteen flint into its barrel. A third press check begins with fifteen coal dust already in the Basin and a cap of sixteen. Flint from the same reserved order must still arrive and let the recipe consume coal.

Raw receipts remain in `.local/precision-033/`. The [portable receipt](precision-extraction-receipt.txt) records the final test and exported-pack results.

## Native client

The client opened a newly extracted copy of The Last Siding in `.local/precision-033/client/run/`. A test helper supplied the machines on a separate platform. It used native screen clicks, the registered JEI ghost handler's typed ingredient targets, and the actual server payload to set Coal Dust to eight and Flint to one. A server read confirmed both ghost values and the recipe-ratio mode. This checks the handler and transport through the menu. It does not establish a physical mouse drag gesture by a human.

![The precision order in the native client](precision-order-033.png)

The count buttons, ghost samples, recipe mode, redstone setting, waiting state, JEI list and inventory palette are visible. The screenshot's tooltip explains the Route button.

![Assembly Golem after correcting the model scale](golem-scale-033.png)

The original model and texture now render at their intended size above the pedestal. This image shows an idle golem. The existing assembly processing tests still run in the full suite.

## Limits

The current conduit implementation uses a precision extracting endpoint and enabled insertion faces on passive segments. It preserves the heat domain. It has no separate per-destination ghost panel or autonomous hauling golem. Direct target caps cannot inspect a Basin further along a belt-and-arm line. A belt still needs an appropriate receiving funnel, stop or collection arrangement at its end.
