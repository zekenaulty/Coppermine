# Crushing House hopper · directed engineering check

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

For [#784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8252881434). Keep separate from independent players. These are views of existing controls in a disposable McBotty Survival client, 1280 × 720 at GUI scale 2. [Checks](checks.json) contains both JAR hashes, image hashes, ticks and server block predicates.

I staged a flat world, bell, board, resident, plot, floor, barrel, straight Chute, temporary steps, inventory and viewpoints. I established contact with the resident and used the board commands to take and anchor the south-facing public sheet at (6, 79, 4). I used the same save for both builds. The wheels in the comparison were staged without power. No inspection or payment was part of the client check.

| State | Observation |
| --- | --- |
| [Original guide](baseline.png) | Looking at the Chute selected the automatic gap at Y 82. It said to leave it empty. |
| [Candidate, same aim](chute.png) | The anchored HUD now gives the order and tells the builder to take the dirt back out. |
| [Standing one step higher](hopper-step.png) | After crouch-placing dirt on the Chute, the tip says to crouch-place the hopper on the dirt and remove the dirt. |
| [Hopper placed](remove.png) | The guide calls for removing the dirt under the hopper before fitting the wheels. |
| [Dirt mined](after.png) | The ordinary leave-empty instruction is back. The server found air at Y 82, the downward hopper at Y 83, a straight Chute at Y 81 and the barrel at Y 80. |
| [One wheel](one.png) and [two wheels](two.png) with the hopper absent | No dirt instruction. Create supplied the controller for the pair. |
| [Aiming at the top while crouching](fitted-top.png) and [after using the hopper](fitted-after.png) | The server found a downward hopper over the controller with both wheels and the Chute intact. |

I used ordinary sneak, use and attack inputs for the dirt and hopper. I reset fixture blocks and supplied another hopper for the fitted comparison. On the original build, crouching after aiming changed the targeted face and put the hopper in front of the gap. After resetting that attempt I checked the top face while crouching. The controller accepted the hopper without support on both builds. This observation is limited to the staged idle pair. The change gives no instruction to dismantle or modify installed machinery.

The two focused server checks use the east-facing reprint after Artisan work and the completed public commission. The latter checks the actual plaque feed line. The count of registered tests is unchanged.
