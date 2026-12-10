# Washing and thermal machines in the client

The left machine is the **Hydraulic Washing Chamber**. Its top grate takes stock, the copper ring on the front marks the water port, and the window behind it shows the paddles. The **Thermal Exchanger** sits directly under the Integrated Kiln. Its matching front port takes lava. The horizontal shaft connects the machines at their side bearings.

![The washer paddles turn behind glass, the shaft rotates, and amber light moves behind the exchanger louvers.](processing-fanwork-loop.gif)

The three steady amber bars on the exchanger mean the kiln is receiving fan heat. They go dark when the job stops. The bars do not measure degrees.

Compare the [idle workshop](processing-machines-idle.png) with the [same view while working](processing-machines-working.png), or [inspect the working housings](processing-machines-detail.png). The [kiln screen](processing-kiln-heat.png) shows **Auto heat**, **Fan heat** and a sand charge at 31% with an empty fuel slot.

## What the test observed

A private Minecraft 1.21.1 client rendered the packaged Copperline 0.19.0 candidate on NeoForge 21.1.268. Its isolated integrated server supplied workshop blocks and a test motor. The stills are native, unedited framebuffer captures. The short loop crops and scales six consecutive captures taken four game ticks apart from the same viewpoint. The playerâ€™s own save was never opened.

* With no drive or fluid, both front panels were idle. The fixture then filled the north-facing washer port with 1,000 mB of water and the exchanger port with 1,000 mB of lava. It loaded 32 iron fines through the washer's top and 32 sand through the kiln's top. No furnace fuel was supplied.
* A shaft driven at 128 RPM brought both machines into their real active states. The server confirmed both states during the capture. The bottom output handlers subsequently contained 64 washed iron grains and the first finished glass. The remaining sand was still processing.
* The Minecraft texture loader stitched 12 frames for the washer and eight for the exchanger. Across six samples from the live GPU block atlas, both active plates changed every sample. The idle plates remained identical. The client also invoked the blocks’ normal ambient particle method twelve times per state with the same random seed. Each working machine emitted three particles (falling water at the washer, white smoke at the exchanger). Both idle machines emitted zero.
* An ordinary block interaction opened the native Integrated Kiln screen. The photographed blocks and the materials were supplied for this render check. It does not measure survival acquisition time.

The JAR photographed here has SHA-256 `bf320f6d143687e2b4f820018ca8da4d8694bed5e779ebe46692776e98950ccf`. The [asset source](../../scripts/art/processing_machines.py) regenerates the original 16-pixel plates and the four horizontal placements for each idle and active model.
