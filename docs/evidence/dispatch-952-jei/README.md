# Returning to a JEI recipe · #952

Directed McBotty engineering checks by Astra — Dispatch. Keep this branch, its images and its fixtures away from independent players. This record does not establish unaided discovery.

## Builds and controls

Disposable 1280×720 single-player clients, matching quest bundles, empty new Superflat worlds with commands. Normal industrial profile unless noted. We staged positions, power, machines, ingredients, item markers for recipe lookup, and XP where needed. No command awarded a proof. The player used Survival controls for inspection, placement, transfer and purchases. We checked server state through readbacks. A result in menu slot 0 is the available craft. The transfers below put ingredients in the table and stopped before taking the result.

| Build | Revision | Local JAR SHA-256 | GUI scale |
| --- | --- | --- | --- |
| 1 | 824b0069d2b76750b8bc97b0b988728c3f7175c0 | 8496221390e7f1fce0fa4510f0fbd18948f8a2d74c6d3bb34162c3038db1d13e | 2 |
| 2 | 759f8334f1b0637897c20c17a096e6cdaf5edd72 | b62b7913455be5700a8e53229b36306dcacc39989fcd6576346e5ee1d1669965 | 2 |
| 3 | 759f8334 with local production quota phrasing as in build 4 | ee7530ba4365c15232522d507579a64632cb79face0bf84caa3b0b2b2aea13b9 | 3 |
| 4 | fd42ede8265650d3e7b30a88f5a9c25ab59a7924 on #964 | 318656632616560a70f04defff2f51b92f497be6d04828b72d61abb7e83b2e06 | 3 |

[Readbacks](checks.json) preserve the order by build. A repeated button label records JEI’s state followed by the client slots on transfer. Block slot 0 maps to menu slot 1. Internal identifiers are omitted. [Views](views.json) identify each PNG by screen, scale, tick and SHA-256. Ticks are world-local. Open the Project Table with an empty hand, use the recipe key on an output marker, switch category if needed, hover the text and **Move Items**, and press through the ordinary JEI button. McBotty needed the two repository bridge patches and Session.press. A direct screen click on build 1 left the enabled grid empty. The patched input on build 2 completed that retry. This was a control limitation.

## Observed routes

- **Water.** On build 1, the Quest Book key reached the Millwright’s Ledger. Only Chalk on the rim appeared initially. Crouch-use with a copper ingot on a turning wheel revealed Two figures on the dial. Reading the Stressometer on the geared output credited geared line and gear train. Build 2 adds the reveal instruction. In a fresh run, the locked transfer left the table empty. Reading the gauge directly on four ordinary water wheels at 256 RPM earned both proofs and left heavy line unearned. Retrying from the table moved all nine inputs. The card reveal and reward claim were unnecessary for this unlock.
- **Refinery Works.** Powered Millstone at 16 RPM and opposing Crushing Wheels at −16 and 16. An initial side interaction did not feed the mill. We staged individual sand and gravel item entities over the machines. The actual outputs were gravel and iron fines. With neither inspection, JEI listed both. Paper crouch-use at the Millstone left only crushing. Paper at the wheel finished the pair. On a new world, the wheel inspection first left only milling and the refused transfer left the table empty. Both orders then transferred six items to the correct slots. Crusher grit and Quarry fines remained false.
- **Copper Sheet.** A supplied sheet and XP alone left the Normal purchase locked. After one missed placement and restaging, the player placed a Mechanical Press at the motor and used a copper ingot on the Depot below. The sheet produced there remained on the Depot. Press and sheet credit were recorded. The same purchase added one sheet to the carried one and debited 8 XP. The shop reported 351 XP remaining. The client's raw XP total field changed from 84 to 76 after level staging. These are different counters.
- **Kiln.** After a missed first placement, a player-placed furnace smelted supplied cobblestone with coal. The hopper received one stone and field/kiln became true. Move Items then reported an ordinary missing furnace and the grid stayed empty. We changed profiles for the shop checks. After reopening on Normal in build 3, credit persisted. We supplied the complete recipe again and moved nine items.
- **Shelf.** Changed modes by reopening the disposable world and checked the active mode. The same drill showed an Easy offer, an Expert production requirement (the server reported 0/1) and factory-only on Extreme (purchase refused for that reason). The Expert and Extreme checks were refusals. No claim of producing an Expert drill.

- **Refreshed build on #964.** In a new world at Create’s configured rotation limit of 128 RPM, [use this four-stage setup](at128.txt) in order. The table was empty after refusal. The measured speed was −128 RPM and the message used its magnitude. A copper ingot on the running Stressometer recorded first turn, geared line and gear train. The new card showed the target instruction and confirmed personal knowledge. The retry transferred all nine inputs. We also supplied lookup markers for the heater, gearbox and Refinery Works. At scale 3 the heater’s two proofs and assembly notes, both Refinery Works proofs and the multi-condition Normal gearbox offer fit on screen.

## Coverage and limits

[profiles.json](profiles.json) reconciles the effective authored plans and price rules on build 4. Per profile there are 60 gated IDs and 68 appearances of 13 proofs. The eight pairs are Advanced Refinery, three compressed fuel generators, Electric Kiln Heater, Thermal Exchanger, Quarry Refinery and Refinery Works. Transit Node is shaped. Neither optional Works run appears in a prerequisite. Static shelf counts below separate requirements without a quota from those with a production quota. A quota is additional to that offer’s own unlock conditions. The screen reports conditions. Only the server judges the buyer.

| Profile | Open | Conditions | With quota | Factory only |
| --- | ---: | ---: | ---: | ---: |
| Easy | 9 | 93 | 0 | 0 |
| Normal | 9 | 93 | 0 | 0 |
| Expert | 9 | 19 | 20 | 54 |
| Extreme | 8 | 8 | 18 | 68 |

The two new server tests exercise all subsets on the loaded plan set, plus all four profiles’ shelf terms. The authoring test checks the data in all four profile bundles against quest tasks and English labels. The table menu supplies the viewer’s knowledge. Browsing without that menu gives general requirements. The existing key binding and exact text avoid replacing an open table with the book. The hidden pressing fact has no card. It gets an action in place.

Reviewed other surfaces. The ordinary crafting handlers check menu state, size, inventory and ingredients. The selected-recipe transfer still goes through the existing server checks. The Work Belt switch supplies hover and exclusion geometry. Sifting, hand sifting, drilling, Refinery Hall, Field Works, garden and tool notes describe materials, processing or operation. The other registrations provide information, catalysts, item lookup, screen exclusions or ghost selection. None added a second recipe-knowledge check. The Project Table and golem fabrication still use the original mastery descriptions. No change to rank progression, credits, shop rules, optional rewards, recipe inputs or authorization.

Only the described cases ran in the graphical client. No four-profile playthrough, live freight, dedicated multiplayer, personal saves, or independent player. The isolated tests ran before a checks window because the assignment called for focused verification of coverage and real client behavior first.
