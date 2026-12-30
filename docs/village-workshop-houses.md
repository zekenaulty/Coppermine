# Village workshop houses

The early village now has five inhabited trades with working Create machinery. Each house starts from an actual vanilla plains building. Its dwelling, entrance and roof shape remain recognizable; the workshop grows around the job it performs.

| Resident | Vanilla starting house | Workshop | Job site |
| --- | --- | --- | --- |
| Miller | Mason's house | A cobble generator, drill and millstone fill a barrel with sand | Miller's Quern |
| Crusher | Armorer's house | Two opposing crushing wheels process supplied gravel into metal fines and clay dust | Crusher's Anvil |
| Washer | Tannery | A fan blows through water onto an accessible depot | Wash Tub |
| Smelter | Weaponsmith | A fan blows through a [Sealed Blast Grate](village-jobs.md#making-an-older-blast-house-safe) onto a guarded depot | Casting Bench |
| Presswright | Toolsmith's house | A mechanical press turns ingots on a depot into metal sheets | Presswright's Bench |

These are ordinary water-powered machines. The Miller supplies its own cobblestone. The other workshops let the player choose and supply the material to process. Products remain in a barrel or on the working depot. The resident is a native merchant with a work site, a bed and five levels of stock; the villager does not secretly supply inputs or operate an invisible production system.

## The mill

The Miller keeps the original mason's house, with a kitchen corner, bed and quern. A new doorway leads into a stone-lined mill annex. Oak framing, white plaster panels and a slate gable give the machinery a proper building. The wheel remains visible below a raised service porch, and a ladder provides access to the upper gearing. The generator retains its masonry firebreak, water drain, drill, millstone, chute and collection barrel.

The separate industrial ore and wash mills also have proper workshop shells. Timber frames, windows, pitched roofs and internal service galleries replace the open, flat-roof shelters. Basic plants use spruce roofing; the washing tier uses copper. Their original machine positions, production checks and output points are retained.

## Crushing and pressing

The **Crusher's house** extends the armorer's stone home with a narrow, glazed crushing hall. The original double entrance and chimney remain. The hall contains two full-sized Create crushing wheels, a visible gearbox drive and a contained water race. Put gravel into the upper hopper and collect the resulting iron, copper and zinc fines and clay dust from the barrel facing the guarded aisle. The normal recipe's chance byproducts are retained too. Crushing wheels are not sold by the new profession.

The **Presswright's house** uses the toolsmith's L-shaped home and crossed oak gables. A narrow water race drives the press through gearing recessed into the back wall. Put an ingot on the depot below the press and collect its sheet when the stroke finishes. The output depends on the normal pressing recipe. Copper trim, a shop window and an entrance sign identify the trade.

The Crusher wears a stone-grey apron and dust cap. The Presswright wears a copper-brown apron and green cap. Their corresponding zombie villager overlays are included, as are craftable job sites, block drops, mining tags and native points of interest. New residents can acquire the professions from the appropriate work site.

### From Presswright to Order Ledger

An Artisan making an Order Ledger waits for Brass Sheets from a press connected to its Project Table. Set up the line before placing the first ingot. The gap below keeps the Depot beyond direct reach even during setup.

Work from the aisle. Leave the press on its water drive. Use the two floor spaces between the Depot and the bed.

| Height | Beside the Depot | Beside the bed |
| --- | --- | --- |
| Three blocks up | Vertical Gearbox | Leave clear |
| Two up | Artisan Golem | Existing torch |
| One up | **Leave this gap empty** | Project Table |
| Depot level | Coppermine Conduit | Coppermine Conduit |

1. Face the wall and crouch-place the gearbox under the roof, shafts toward the aisle and down. Mount an [Advanced Compact Water Mill](waterwheel-gearing.md#seal-the-water-in-advanced-and-industrial-mills) over the aisle with its shaft into the gearbox. Stand upright and right-click the mill empty-handed to select **64 RPM**.
2. Place the bed-side conduit and the table above it facing the aisle. Place the [Artisan](advanced-refinery.md#artisan-golem) against the wall under the gearbox so it links to the table. Add the depot-side conduit.
3. Use the Omni-Tool on the depot-side conduit. Select **Items** and the face touching the Depot. Switch **Insert filter** to [**Extract filter**](conduits.md#filters). Keep **From block** off while you choose a filter. An empty filter passes everything.
   - **Brass only.** Click one of your two Brass Ingots in **Samples** to copy it. Choose **Deny**. Other items can pass, so dedicate the Depot to brass.
   - **Shared press.** Right-click any old samples to remove them. Select **Allow**, leave **Stock** off and drag **Brass Sheet** from JEI into the first filter slot. You don’t need to own a sheet.
4. Enable **From block**. On the second conduit enable **To block** facing up toward the table. Keep both item channels white and leave the table settings alone.
5. Put one Precision Mechanism, one Book and one Electron Tube in the empty drawer. Drag **Order Ledger** from JEI to the Artisan’s target. Check **Crafting**. In its personal **Order** choose **Craft**, enter **1** and click **Apply**.

**First Brass Ingot.** Put it on the Depot. The press makes a Brass Sheet that waits in the drawer with all three ingredients. The Artisan asks for one more sheet.

**Sharing the press?** While the first Brass Sheet waits in the drawer, put an Iron Ingot on the same Depot. The Iron Sheet stays there. Right-click the Depot with an empty hand to collect it. Leave the filter alone.

**Second Brass Ingot.** Put it on the Depot. Once its sheet arrives, the Artisan spends both sheets and all three ingredients, leaves **one Order Ledger** in the drawer and stops.

**Press stopped?** Open the Artisan to see how many sheets it needs. Restore power or feed the Depot. Waiting longer won’t make the Artisan take over. If it flags a filter, channel or shared route, check that the Depot sends sheets, keeps ingots and feeds just this table.

**Want the Artisan to press them instead?** For this personal **Craft 1**, put one spare Brass Ingot per missing sheet in the Artisan’s **Buffer → Supplies**. Reopen the Artisan and click **Make here**. This uses only unreserved buffer ingots and leaves the workshop press running independently. A sheet that arrives before the Artisan spends an ingot saves that ingot. Later sheets stay in stock. Changing the order or reloading clears the choice.

<details>
<summary>Where did the ingot go?</summary>

**Gone before the press moved?** Open the Artisan with an empty hand and hover its work status right away. **Last direct pickup · Brass Ingot from Depot** means the Artisan reached a Depot itself. Check the height diagram and the empty gap under the Artisan. The line lasts up to 200 game ticks (about ten seconds). If you miss it, an empty report can’t rule out a pickup.

**Ingot still there?** Check power to the press. **Brass Sheet still there?** Check that the Depot face extracts, the table face inserts and their item channels match. On a shared press, check that the only allowed sample is a Brass Sheet and **Stock** is off.

</details>

## Other building repairs

The Wash House gains a patinated copper awning edge, a viewing window, a lantern and a useful sign. The Blast House gains masonry forge piers, a brick flue, stone roof trim and entrance instructions. Their established fan and fluid arrangements stay in place.

Every one of the 17 legacy building plans is upgraded, including its native structure, Ponder copy and commission dictionary. The street connector and working machine positions remain stable.

| Legacy buildings | Updated architecture |
| --- | --- |
| Ore mill, wash mill, ore crusher, wash crusher | Tall timber and plaster workshops, pitched roofs, windows, internal service galleries and ladders; copper roofs distinguish the washing plants |
| Quarry station, refinery crew, press shed, mixer shed | Enclosed, lit workshops with framed gables and separate service access |
| Gardener yard | A timber garden house with glazed roof sections |
| Dispatch post, freight yard | Roofed timber warehouses with open loading arches at the registered receiving positions |
| Watch store, assay archive | Pale masonry and oak civic houses with darker roofs |
| Contraption bench, power gallery | Finished workshops with pitched roofs and visible working space |
| Underground supply room, dungeon salvage room | Finished masonry rooms with corbel vaults, dressed arched entries and lantern piers; a packing counter in the supply room and a capped, accessible salvage cage |

Four golem workshops also had their beds moved out of the rear drive: the bed had occupied the shaft cell and disconnected the worker from its mill. The loading arches leave the dispatch golems a clear approach because they cannot open doors. The two underground rooms retain their compact 9×6×9 envelope.

Ponder first assembles the finished building, lifts away its walls and roof to explain the machinery, and restores the shell at the end. The instructional view keeps the hoppers, barrels and production blocks visible. All 17 scenes now include their English titles and instruction entries, fixing raw translation keys in the normal client. Material lists count each complete door and bed as one item.

## Existing worlds and commissions

These templates govern newly generated Coppermine expedition and placed settlements; they are not injected into every vanilla Wilds village pool. Existing chunks are not demolished, moved or rebuilt when the mod updates. Existing residents and player changes stay in place. To see the new exteriors, explore a new Coppermine settlement or use the templates in a disposable creative world.

Industrial commission inspection retains the complete older layout alongside the current layout. A previously built workshop can still qualify when it matches the older plan and meets the existing production or delivery requirements. An unfinished commission already accepted before this update keeps its original plan and material requirements. The compatibility path accepts a complete layout, rather than combining convenient fragments from both designs. New unbuilt commissions present the current design by default.

## Authoring and validation

The house entry point is [`scripts/village_jobs.py`](../scripts/village_jobs.py); the mill, crusher and press builders live in separate modules beside it. Authoring requires `nbtlib` 2 and Pillow, plus the pinned Minecraft resources from a completed NeoForge development setup. The script discovers normal, test and release build resource jars.

```sh
python scripts/village_jobs.py
python scripts/village_jobs.py --check
python scripts/village_schematics.py --check
```

`--check` regenerates house assets into a temporary directory and checks the committed structures, pools, job-site assets and profession textures. NBT is compared without gzip-header differences; textures are compared by pixels.

The runtime tests exercise real sand production, crushing-wheel output, copper and iron pressing, washing and blasting, profession ownership, merchant stock, settlement placement and the four restored worker drives. Native review commands and screenshot capture live only in the test source set and require an explicitly selected disposable review world. See the [validation receipt](evidence/village-workshops/README.md) for the completed checks and observed limits.
