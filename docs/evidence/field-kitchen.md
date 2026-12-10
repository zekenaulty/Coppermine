# Field Kitchen playtest

## Server checks

On December 6, 2026, all 23 required NeoForge GameTests passed together. The three [Field Kitchen tests](../../demo/src/testmod/java/dev/mycraft/copperline/FieldKitchenGameTests.java) use Minecraft's Survival crafting menu, actual cooking block entities, hungry server players and normal item-use completion.

| Check | Observed result |
| --- | --- |
| Pocket crafting | Two wheat seeds in separate squares made one seed patty. A single seed, a different seed or a third ingredient did not. One copper ingot and a bowl made one mess tin. |
| Supper fillings | A tin, toasted seedcake and one baked potato, cooked cod, cooked salmon, cooked chicken or cooked rabbit each made one supper. The raw versions, an unlisted cooked meat, a carrot, an uncooked patty and an ordinary bowl could not substitute. |
| Cooking | Using a patty on a lit campfire occupied one cooking slot and ultimately produced one pickup. A fueled furnace and smoker each consumed one patty and produced one toasted seedcake. Cooking and obtaining food gave no meal credit. |
| Hunger and credit | A raw patty restored one hunger point without earning the quest. A toasted seedcake restored three and a supper restored nine. Both finished cooked meals earned the advancement on separate fresh players. A full player could not eat. Interrupting the use action spent nothing and earned nothing. All numbers are points out of 20. |
| Reusable tin | The first supper from a stack of two returned one tin to the bag. The last supper became the second tin in hand. Trying to eat an empty tin did nothing. With all bag slots full and one supper still in hand, exactly one empty tin dropped in the world. |

The [freight integration test](../../demo/src/testmod/java/dev/mycraft/copperline/MealFreightGameTest.java) also cooked for a freight run. The Project Table supplied two meals, the line delivered them to the mine, two meals were eaten there, and two empty tins returned home.

Run the combined server suite with `gradlew.bat --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests runGameTestServer`.

## Connected Survival client

The final 0.6.0 JAR had SHA-256 `ddfc234379c2c32754f40139be7ce9f28a46196a18a5f93fbdd3aaf2ce41c4f4`. A separate test client used the normal crafting grid, campfire interaction, pickup and eating controls. Its fixture supplied eight wheat seeds, a copper ingot, a bowl and a baked potato, with the cook initially at 5/20 hunger. It did not grant any finished food or quest progress. The owner's game and saves were untouched.

1. The player made four patties in their 2×2 grid and put [three on a lit campfire](field-kitchen-campfire.png), keeping one raw. The ordinary cooking timer produced exactly three toasted seedcakes. The meal advancement and FTB quest were still incomplete.
2. The fixture extinguished the fire after cooking and placed the cook beside the drops for normal pickup. This corrected an earlier disposable test in which the pickup position brought the cook into the flames. Starting the first bite left the quest incomplete. Finishing the cake took hunger from 5 to 8 and marked both the FTB task and quest complete. The saved native advancement recorded the meal at 6:24:02 p.m. Central.
3. The player crafted the tin from copper and the bowl, then combined it with a seedcake and the potato. [The in-game screenshot](field-kitchen-supper.png) shows the actual quest completion, the ready supper and the JEI item list. Eating the meal took hunger from 8 to 17 and left exactly one empty tin, one extra seedcake and no full suppers.

The client saved the disposable world and exited. This verifies the cooking and eating sequence with supplied ingredients. It does not measure how long a player takes to find those ingredients.
