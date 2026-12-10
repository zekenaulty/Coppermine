# The Quarry Works

This tour follows the original two-head installation in **Singleplayer → The Quarry Works**. Copperline 0.22 also has a [one-block crusher](evidence/single-block-crusher.md) that can use the same feed, washer and sorting setup. The normal survival adventure is still **Copperline - First Departure**. For the original installation, unpack [the 0.21 workshop world](../dist/Copperline-Quarry-Works-0.21.0-world.zip) in your profile's `saves` folder. Keep the single enclosing folder, with `level.dat` immediately inside it.

## Follow one cobblestone

![The working quarry seen from the inspection side](evidence/quarry-works/quarry.png)

Read this elevation **from the high end down to the kiln**. The ladders let you inspect individual machines. You can follow a second, much shorter drive beside the quarry to see how its brass is made.

You arrive at the timber overlook at **43, 73, 6** in Peaceful Survival. The cobble cell is at **20, 78, 22**, the split is at **34–35, 71, 22**, and the finished-metal barrel is at **40, 66, 22**. The foundry Basin is across the yard at **57, 66, 26**.

| Stop | Something to try |
| --- | --- |
| Water, lava and a Mechanical Drill | Watch the cobble cell refill after the bit breaks it. The first hopper catches the drop. The lever on the drill's clutch is a brake. Switch it **on to stop drilling** when the gravel buffer fills. Switch it **off to resume**. Stock already in the line keeps moving. |
| Milling Column | Inspect its two-pass setting. Cobble becomes sand, then gravel. A third milling pass would consume the gravel the rolls need. |
| Gravel feed | Inspect the dropper and its Create Pulse Timer. The dropper releases **one gravel every 64 seconds** at normal tick speed. The drill can make gravel much faster than a single kiln can fire all its products. |
| Paired Roll Crusher | Look at the two bearings. One water mill drives them at **+64 and −64 RPM**. The output under the rolls accepts everything into a mixed barrel. |
| Double chest and two Smart Chutes | Both chutes extract from the same chest. One allows dry iron, copper and zinc fines into the washer. The other excludes those exact three items. Clay dust, coal dust, flint and clay balls go into the dry barrel. |
| Hydraulic Washing Chamber | The water charge remains in the chamber. One fine produces two washed grains. A batch of one gravel can therefore put **six** grains on the kiln line. |
| Integrated Kiln | The side hopper feeds ordinary coal and the hopper underneath collects nuggets. Check the finished barrel for iron, copper **and** zinc. If only one metal is increasing, also inspect the kiln intake. |

[Look into the cobble generator](evidence/quarry-works/spring-brake.png) · [Follow the column into the paired rolls](evidence/quarry-works/source-column-rolls.png) · [Open the metal barrel](evidence/quarry-works/dispatch-metal-stock.png).

The apron and machines were placed for the demonstration, along with the washer's water, kiln fuel and foundry supplies. The quarry started without processing stock. When the world was saved its dispatch barrel contained **14 iron, 14 copper and 12 zinc nuggets**. The other barrel held **7 Clay Dust and 3 Coal Dust**. Two washed zinc grains were still waiting to fire. The drill was running. The pack's recipes and quest progress in other worlds are unchanged.

## Make something from the line

![The courtyard's mixer, basin, heated burner and geared waterwheel](evidence/quarry-works/foundry.png)

At the foundry, use one copper ingot and one zinc ingot from the repeat-supply barrel. The burner has cooled since the photographed batch. Take one coal from the same barrel and use it on the captured blaze. Drop the two ingots into the Basin, watch the whisk lower, then collect the **two brass ingots**. Nine copper nuggets and nine zinc nuggets from the quarry can fund your next batch.

At the nearby workbench, put an Electron Tube over one brass ingot over one dried kelp. Those three pieces buy **two Brass Funnels**, with one ingot left. The sample barrel holds the first pair. The quarry uses **Smart Chutes** under a chest to keep its two branches vertical. To copy that exact split, press both brass ingots into sheets and use two tubes and two ordinary chutes. [Recipes and survival setup](../demo/PLAY.md#make-the-first-brass-for-a-sorter).

## Where a junction would help

![The place where the crusher's mixed batch splits](evidence/quarry-works/sorter.png)

The useful work happens **after** the rolls. A selective extractor directly under a roll head can wait for iron while the shared output queue is offering clay. Let an ordinary hopper empty the machine first. The double chest gives each filter access to all the waiting products.

We powered just the washer's Smart Chute with redstone in a disposable copy of this map. Three gravel passed the feed meter. The clay barrel rose from **7 to 10** while **three iron, three copper and three zinc fines** waited together in the double chest. After we cut the signal, all nine had left the chest by the check 48 game ticks later. The test measures clearance of the shared sorter. The washer and kiln take more time to finish those items. [Recorded machine states and counts](evidence/quarry-works/run.txt).

That chest and its two Smart Chutes are the assembly I would eventually let the player compact. A Copperline **Sorting Junction** could take a mixed batch from above, show one washable list on its face, and send matches and leftovers through separate outlets. If one outlet fills, its stock stays inside while the other outlet keeps working for as long as buffer space remains. A visible full indicator would tell the player where to look. This is a proposed block. The map uses Create filters and can be copied into a survival world today.

Keep the merge simple. Two hoppers can already feed one barrel. The next upgrade worth testing is **pile packing before firing**. Nine matching grains make a pile, and one furnace operation then produces an ingot. A faster drill alone can't increase what a single loose-grain kiln can finish.
