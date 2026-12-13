# A workshop on your Work Belt

Hold your Omni-Tool and use **Shift + middle-click** to open its mode selector. **Open Work Belt** and **Link Equipped Belt** are built-in actions. Wear a Work Belt in its Curios belt slot, or hold it offhand. Opening the belt does not require a Belt Terminal fitting. The separate terminal remains usable as a belt controller.

The selector shows the held tool, its selected mode and condition, and its available functions. Choosing a mode retains the existing sneak-use alternate. The selector key remains rebindable in Minecraft's Copperline Equipment controls.

## Quest rewards

Quest item rewards fill your equipped Work Belt first, up to its installed storage capacity. Anything the belt cannot accept goes to your player inventory. A belt carried in an ordinary inventory slot does not receive rewards; without an equipped belt, delivery works as before.

This applies to the quest book's item rewards, village commissions, industrial village work, and advancement milestone item bonuses. You do not need a linked Omni, an installed magnet, or an enabled pickup setting. Collection filters govern nearby drops, not directly claimed rewards. Named items and other item components remain intact, and the belt's existing restrictions on nested storage still apply.

When neither destination can hold a complete native village commission parcel, its claim stays available and neither destination receives a partial payment. The quest book retains its normal full-inventory overflow behavior for anything that fits in neither destination. XP and progression rewards continue to apply to the player.

## Fit a Project Table

Open **Equipment** at a Project Table. Put the Work Belt in the equipment slot and an actual Project Table item in the material slot. Take the result to install the table and pay for it. The ordinary table can perform this fitting before a Toolmaking Module is available.

The belt now has a **Workbench** entry beside **Supplies** and **Filters**. It opens the same native Project Table crafting grid, recipe pinning and supplies interface. Its drawer is the belt's existing stock: gathering, maintenance, manual transfers and crafting use one inventory. The grid and pinned recipe remain with the belt when the screen closes or the world reloads.

The installed table contributes its own base storage page where room remains. At the 243-group limit, its intrinsic base page can overlap existing space; an additional paid Barrel Drawer is never silently discarded. Combining two filled inventories must fit all of their items within the supported capacity, or the fitting is refused without payment.

## Fit a refinery through Toolmaking

Install a **Toolmaking Module on the station performing the work**, then put the belt and an **Advanced Refinery** in Equipment. A plain station shows the missing-module requirement. The server checks the gate again when the result is taken.

Installing a refinery preserves the belt's fitted workbench, grid, pin, supplies and upgrades. When promoting an existing workbench, the donor refinery must have an empty, unconfigured workbench of its own. Two conflicting workshop configurations are refused rather than replacing one of them.

The belt accepts the refinery's compatible meshes, cog cores, engine mills, Solar Hearth, Mechanical Crafting Module and Mechanical Crafters through Equipment. Refinery fitting work requires Toolmaking. Drawers, matrices in their grade order, magnets in their tier order, and the basic table fittings retain their early access. Unsupported, duplicate and full fittings consume nothing.

In the belt screen, choose **Refine** to open the refinery's normal controls. Use **Start** and **Pause** to control production. A refinery only runs while its belt is worn. It uses the installed engine rack's real stress capacity, its water and lava reservoirs, and the usual heat requirements. Its running state and in-progress production are saved on the belt. It pauses in the public Exchange. The belt refinery does not spend player XP.

To fill the reservoirs, pick up one water or lava bucket on the cursor and click **Fill / drain**. The emptied bucket stays on the cursor. An empty bucket can drain a reservoir. Table and refinery screens have a **Work Belt** entry that returns to the belt controls.

## Fit a companion

A packed Companion Golem can also go in Equipment. Put the compatible part in the material slot and take the result. The golem keeps its identity, ownership, recovery ticket, name, cargo, equipment, skills and workshop state. A different owner's companion, or an obsolete packed body, cannot be modified. Refinery installation at Equipment requires the station's Toolmaking Module.

A deployed companion still accepts parts by right-click. Project Tables, refineries, drawers, matrices, supported modules, meshes, cog cores and hearths use their corresponding sockets and limits. Crouch-right-click an eligible mill to fit the refinery's engine rack; ordinary right-click uses the companion's drive socket. Bucket interactions fill its reservoirs. Packed Equipment fitting uses the refinery rack when a refinery is present.

The portable workbenches support Toolmaking, Survey Receiver and refinery-dependent Mechanical Crafting. World-network Coordinator and Transit modules need a placed station.

## Shared interface behavior

The belt, Omni selector and maintenance settings use the Project Table's frame, colors, buttons and selected-state styling. Belt supplies show stored quantities, with exact counts in tooltips. Filter samples have distinct ghost slots and never consume the sampled item. Scroll over belt supplies to change storage pages. JEI leaves room for the capability rail.

Maintenance settings retain the existing protected XP floor, finite allowance and payer authorization. Editing another field or resizing the screen does not renew an untouched budget. See [the Omni equipment evidence](evidence/omni-equipment/README.md) for the original repair implementation and [the portable workshop evidence](evidence/portable-workshop/README.md) for this extension.
