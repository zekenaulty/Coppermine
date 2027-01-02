# Sawmill drives · engineering checks for #971

Directed tests in a disposable world. Keep this evidence away from the independent Survival trial.

## Reproduce

Use the repository's prepared JDK 21 and pack cache in a disposable checkout.

```sh
bash gradlew --offline -Pcoppermine -PcopperTests -PgameTests=workshop_drive_choices runGameTestServer
```

Look for the three `DRIVE971` receipts. The signed saw speed depends on the lot bearing. The times below use absolute RPM and server ticks.

## Equal inputs, independent lines

The controls stage the physical V shop, commission real ports, select Logs → Building boards and run the native cut, return, second cut and extraction. Each starts with ten oak logs in the street barrel and ten in the crew drawer. The Artisan has a separate planks order. Both rear mills stay at 64 RPM. Only the last control changes the collection rule to one item per second.

| Saw drive | Collection | Ticks to settled receipt in the focused suite | Repeat in the wider suite |
| --- | ---: | ---: | ---: |
| Water Wheel, 8 RPM | 64/s | 1,431 | 1,438 |
| Advanced Compact, 64 RPM | 64/s | 609 | 614 |
| Advanced Compact, 64 RPM | 1/s | 1,423 | 1,428 |

All three delivered 59 planks into building supply, held one in the rear barrel and crafted 40 in the crew drawer. Both lots of logs were consumed. The test requires an empty saw, Depot and return buffer and no loose items. The faster blade roughly doubled delivery here. At a slow outlet it gave no useful advantage. Transfer phase affects the ticks. These measurements are neither client frame times nor a general rate guarantee.

The orientation check stages four separate sealed shops and reads actual machine speeds and stress before and after a block-entity save and load. A Spring Cell adds 4 SU/RPM. The Artisan at 256 RPM therefore needs 7,168 SU against 8,192 supplied by Advanced Heavy. The standard Advanced Compact supplies 4,096. The tests check the three hubs separately, including orientation of the saw, exact material rows and credit, stronger replacements, stale previews, and invalid order codes. These staged controls do not prove Builder installation, automatic manufacture, a process restart or unaided discovery.

## Missing hubs and the returned part

The `netBillAndStaleHub` case saves the choices and reads them back before removing two drives. The first version put a Water Wheel and an Advanced Compact back on the bill and allowed a free gear change to become another paid installation. On the corrected bill, an original Keep, a recovered Keep and a free adjustment each point to a blocked socket with no new item owed. The separately ordered Artisan motor remains on the bill. An empty socket quoted for a new part still needs that part.

The same case reads the return stack from an installed Advanced Compact named Grove, set to 128 RPM and reversed. Reconstructing only the gear and direction lost the name. The test compares all carried components and requires exactly one item. This checks the proposed return before the exchange. The worker must still check the credit before requesting parts and prove a canceled or vetoed placement leaves the entire exchange intact.

## Power at the far end of an empty socket

In `previewsRecheckTheDoorAndEachLine`, remove the original wheel, wait for the saw to stop, then drive the upper cog from the side with a staged motor at 32 RPM. The previous socket check allowed a second drive while the saw was running. The new check inspects each section of the line. With the backup running, the preview gives a reason and withholds the purchase estimate. A preselected sealed drive also fails its installation check. Disconnecting the backup and stopping the saw restores both choices on a fresh preview. This exercises the quote and installation guard. The worker must recheck before committing materials.

## Start, resume and drop one swap

A separate Survival client and dedicated server used an isolated, staged tier IV hall facing south. Its saw ran from a Water Wheel and its Gardener from an Advanced Compact at 64 RPM. The client used the Omni-Tool on the saw, then Upgrades → Plan and bill → Drives. The first wide preview client hit the host memory ceiling. Reconnecting with a 3 GiB client heap showed no order. These captures use 1280×720 with GUI scales 2 and 3.

1. Choose 64 RPM for the saw, keep the Gardener and choose [Heavy 256 for the Artisan](artisan-wide.png). The [site bill](on-site.png) had 184 existing parts, 11 additions and one swap. One Compact and one Heavy were due. Start selected and close the guide.
2. Stop both processes cleanly and reopen that world. Before opening a screen, the server read tier IV, target V, the same wheel facing west, a sealed Gardener at 64 RPM, no Artisan yet and the same three choices. The active guide identified the missed saw drive and offered Keep Saw.
3. Keep Saw removed only its replacement. The server retained two Keep entries and the Heavy order. Cancel removed the order. Reopening showed the [unchanged Gardener](gardener-compact.png) and wheel. Discard left zero orders.

This directed restart checks an unpaid guide. The test fixture staged the hall, materials and access. The operators did not start construction in this check. In the separate refit regression, Finish rejects a missed change and then accepts the working adjustment without repeating the tier or clearing the existing job or barrel.

## Check the learned sheet against the on-site order

* The Schematic Table's [compact learned bill](print-compact.png) shows two Advanced Compact mills and one Advanced Heavy. The test used a separate disposable copy with tier V learning staged. In Survival choose Blueprints → Sawmill V → Drives, set the saw to 64 RPM, Gardener to 256 and Artisan to Heavy 256. Review bill left three paper, three ink sacs and no issued copies. Print copy left two paper, two ink sacs and one issued copy. The server read the three selected presets at their own hubs.
* The [compact on-site order](upgrade-compact.png) shows the Gardener retained and one Compact due. The Island finish shown uses local materials. The test compares the illustrated finish in the full plan and the Style bill on the standing site.
* A comparison against the actual drawing initially found material categories in place of the named items on a learned sheet. The selected drawing now uses the existing placed-item counter. The standard wheel version has 177 parts with its water bucket. The sealed version has 176, including 20 cobblestone, 18 stone bricks and 16 spruce slabs. Each line is checked against the independent site survey. Markers such as the 184 Keep squares include clearance. They are not a count of paid blocks.
* The first damaged-ticket control dropped the saved front entry and got a stock wheel instead of a refusal. New orders explicitly record a new wheel separately from Keep. A missing line or duplicate socket now invalidates the selected order. Earlier unmodified drawings still read normally.
