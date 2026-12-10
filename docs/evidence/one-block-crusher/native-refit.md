# Replacing a saved two-head crusher in Survival

The private client opened a fresh extraction of the released **0.21.0 Quarry Works** with the **0.22.0** mod jar. Its SHA-256 was `9838a2bddaaf325d352ab90260be8346135ad0b4e5a344cb9fd48f4af7369d53`. No installed world was opened.

The saved linked heads at (28, 74, 22) and (29, 74, 22) turned before the refit. A survival player mined the western head with an iron pickaxe. Both blocks disappeared and exactly one kit dropped. Placing that kit at (29, 74, 22) left the western space free. The same water mill then drove the single housing at 64 RPM, with a combined demand of 1,024 SU. The spare-parts barrel beside the visitor aisle holds one reclaimed gearshift, one redstone block, three cogwheels and three shafts.

| Visible change | Observation |
| --- | --- |
| Existing cargo | The metal barrel contained 17 iron, 16 copper and 16 zinc nuggets immediately before and after placement. The meter and dry stock also matched. The crusher itself was between batches in this particular save. Separate GameTests covered packing unfinished work and previously rolled output. |
| Moving rolls | With the real feed hopper temporarily lifted, eight gravel were moved from the workshop meter into the real crusher. The client reported an active housing and captured eight distinct GPU texture frames for each roll. Both roll surfaces visibly changed within the fixed-camera images. No ingredients or products were spawned for the photograph. |
| Continuing production | The same hopper was restored facing down. On reloading the converted world, the new block still had one axle and no partner. With generated cobblestone feeding the line, its metal barrel reached **91 iron, 90 copper and 54 zinc nuggets**. Dry storage held 46 Clay Dust, 20 Coal Dust and one clay ball. There were 34 coal remaining in the kiln and more washed grains waiting. Some waiting time was accelerated with Minecraft's tick sprint. |
| Visitor handoff | The saved player held the original field book in slot zero, with no spare crusher, hopper, or builder tool. Player and world spawn were set on the overlook at (43, 73, 6), in Survival. The private client stopped normally after all three dimensions saved. |

[Native close-up](../quarry-works/one-block-rolls.png) · [Eight in-game frames](../quarry-works/one-block-rolls-running.gif) · [With its intake restored](../quarry-works/one-block-rolls-installed.png)
