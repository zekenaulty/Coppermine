# Choosing an industrial difficulty

Run `/coppermine difficulty` to see the active mode and any pending change. Everyone in a save shares the same recipes, commissioning requirements and shop policy. Fresh worlds default to **Normal**. Minecraft's combat difficulty, basic wood conversion, ore yields and machine speeds are independent of this setting.

| Mode | What to build | What Ada can sell after unlocks | Solar Heat Receiver in the Project Table |
|---|---|---|---|
| Easy | A short discovery route with direct assemblies | 102 offers, including replacement parts after discovery | [Copper ingot and stone](evidence/industrial-profiles/easy.png) |
| Normal | Working rolls and a full Quarry line before Works | 102 offers with equipment and skill milestones | [Pressed copper and smooth stone](evidence/industrial-profiles/normal.png) |
| Expert | A saw, a press over a basin and a shared parts line | 48 offers, with personal production checks on selected spares | [Pressure Frame and Thermal Regulator](evidence/industrial-profiles/expert.png) |
| Extreme | Parallel lines feeding banks of components | 34 offers, with sustained production required for selected spares | [Frame Bank and Thermal Regulator](evidence/industrial-profiles/extreme.png) |

The screenshots show the same recipe and six stock parts in a seeded client test. The Project Table and JEI show the live recipe. Quest examples describe Normal. The quest tasks and rewards stay the same.

## Trying the routes

[Mining and starter gear](mining-profiles.md) also follow these profiles. Check the companion’s effective Mining rank before leaving it at a forge.

* Run the original mill and wheel lessons. From Normal upward, also feed cobbled deepslate to working rolls for redstone grit. Run one cobblestone through a **Full line** Quarry without a mesh and receive all three metal fines. On a shared or automated line crouch-use paper before each run and stay within eight blocks. The [Works guide](quarry-compaction.md#commission-the-twin-source-works) covers credit, older builders and packing.
* For Expert or Extreme, start with the standard Create press and saw. Use a depot for sheets and a basin for seals. The [parts guide](industrial-recipes.md) shows where to send the output. Plan for the pump, crafter, speed controller and steam engine to take additional parts.
* Run `/coppermine shop parts` and `/coppermine shop machines` for your own progress and prices. On Easy and Normal, obtain a brass casing to discover the replacement parcel. On Expert, make eight. On Extreme, make 256. Each pair costs 20, 24, 36 or 48 XP respectively. Public factories can help through [commissioned orders](production-mastery.md). Gifts, purchases and standalone deployers give no personal production credit.
* Check the [full shelf and XP comparison](shop-difficulty.md) before saving for a large purchase. Basic recovery and building supplies keep their prices. Some machines must always be made on harder modes.

## Changing a world

1. Back up the save. With operator permission level 2, run `/coppermine difficulty set expert`. The accepted values are `easy`, `normal`, `expert` and `extreme`. Use `/coppermine difficulty cancel` to withdraw a pending change.
2. In singleplayer, save and reopen the world. For multiplayer, restart the dedicated server. Until then the old rules remain active, including through `/reload`.
3. Check `/coppermine difficulty` again. Operators can see the last ten events with `/coppermine difficulty history`. The save stores its selection and history in `coppermine-industrial.json`.

Installed equipment, existing stock and earned lessons stay. Unpaid work replans. Already paid deliveries retain their materials, destination and production attribution. Production counters are separate for each player and mode. Changing modes cannot turn a stockpile into proof of Expert or Extreme production. See the [transition and reward review](audits/industrial-transitions-219.md) for details on outstanding orders.

### Fresh dedicated server or reset

Start 0.41.0 in a [fresh installation](coppermine-migration.md) with a new world. Each world has its own industrial mode. After a reset, configure the **new save**. A selection on the previous world stays with that save.

1. With the server stopped, back up any world you want to keep. Check `level-name` in `server.properties`. Start the dedicated server on the intended world and wait for `Done`. Keep players out until the second start so their first visit uses the right starter gear.
2. In the **server console**, enter these commands without a leading slash. The console needs no logged-in player or operator account.

   ```text
   coppermine difficulty set expert
   coppermine difficulty
   stop
   ```

   On a fresh world, look for `Industry • normal` and `After restart • expert`. Substitute `easy`, `normal` or `extreme` for a different target. To withdraw a queued change, enter `coppermine difficulty cancel` before `stop`.
3. Wait for shutdown to finish. Restart the same server on the same save. Recipes load when the world opens. An empty server and `reload` both leave the change pending.
4. After `Done`, verify the result before inviting players.

   ```text
   coppermine difficulty
   coppermine difficulty history
   ```

   Look for `Industry • expert` with no `After restart` line. The history should show `queued normal → expert` followed by `activated normal → expert`. If the selection is missing, check the server working directory, `level-name` and that world’s `coppermine-industrial.json` before changing anything else.

In chat, use the slash-prefixed commands above. Existing scripts can still use `copperline` as an alias for `coppermine`. The vanilla `difficulty` command only changes Minecraft’s combat difficulty.

## Comparing and tuning recipes

The [cost report](audits/industrial-costs.md#full-orders) expands 16 orders across all four modes. It pays for whole batches and reuses leftovers within an order. Compare input lists, processing operations, furnace fuel, shaft stress and bottlenecks separately. The model starts with stocked ingredients including smelted ingots. Rates assume buffered work at 64 RPM and 20 TPS. Gathering, learning and the first factory build take additional time.

For example, one Advanced Refinery costs 213 input units and 258 operations on Normal, or 543 and 656 on Extreme. The Extreme line needs 93 furnace operations. A second furnace reduces that bottleneck until the mixer limits output. The [Master Solar Hearth calculation](audits/industrial-costs.md#where-the-extra-work-goes) includes 64 receivers, which is why each receiver uses only one regulator even on Extreme.

To change an installed mod's recipe, add its full replacement to the matching [profile folder](../coppermine/src/main/resources/data/coppermine/industrial_profiles). For example, [the Extreme steam engine](../coppermine/src/main/resources/data/coppermine/industrial_profiles/extreme/create/crafting/kinetics/steam_engine.json) targets `create:crafting/kinetics/steam_engine`. Normal uses the underlying recipe. The loader supports vanilla shaped and shapeless recipes and Coppermine integration recipes. Keep the original identifier, serializer, product, count and receipt. Review equivalent shortcuts and update the cost fixtures and tests when adding new dependencies. Rebuild the pack for server and clients.

A missing or conflicting selected recipe can stop a world from opening. Check the log for its ID, resolve the conflicting data and retry with matching builds. Restore the complete backup if necessary. Keep the journal with the rest of its save.

## Design record

The [machine audit](audits/machine-paths-217.md), [profile proposal](audits/industrial-profiles-219.md) and [factory comparison](audits/factory-capabilities-221.md) describe the original alternatives. This pass uses existing Create processes, commissioned production and useful intermediate machine runs. Other ideas from the comparison, including expanded belt building tools and new electrical consumers, remain separate proposals.
