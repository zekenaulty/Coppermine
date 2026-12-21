# Workshop recipe preferences

An automatic diamond order starts with coal dust, flint and quartz. The golem compacts carbon pellets, asks the refinery to fire them, then compacts the heated pellets into diamonds. Alloy orders prefer mixing. Explicitly selecting a recipe pins that choice. Cycling a golem's recipe or mode also pins it. Selecting the target afresh from JEI restores automatic selection.

Earlier saved Artisan orders are treated as automatic when first opened with this update. This lets a diamond order that selected block unpacking adopt the carbon route. Already paid products finish their delivery first.

## Editing the preferences

The shipped rules live in `coppermine/src/main/resources/data/coppermine/data_maps/item/workshop_recipe_policy.json`. A data pack can override them using the same `data/coppermine/data_maps/item/workshop_recipe_policy.json` path. Item IDs and `#item_tags` accept materials from other mods.

```json
{
  "values": {
    "#c:ingots": {
      "types": ["create:mixing", "minecraft:blasting", "minecraft:smelting"],
      "wait_for_preferred": true
    },
    "minecraft:diamond": {
      "recipes": ["coppermine:compacting/diamond_from_carbon"],
      "wait_for_preferred": true
    }
  }
}
```

`recipes` ranks exact recipe IDs first. `types` ranks recipe types after them. Other recipes follow those lists. Unlisted materials keep the usual recipe search. Use `/reload` after a data-pack edit. Automatic Artisan targets reconsider their recipe on the next recipe lookup. A pinned order keeps its selected recipe.

During recursive ingredient planning, `wait_for_preferred` keeps the best route the workshop can perform ahead of shortcuts that happen to have stock available. A route requiring a missing specialist, unsupported fluid setup or unavailable heat can yield to the next supported route. Missing ingredients on a supported preferred route cause a supply wait. Setting the flag to `false` allows the planner to search the other routes while looking for a payable step.

Each recursive plan carries its final target and its intermediate path. A candidate that consumes an item already on that path is rejected. An ingot order therefore cannot turn its own existing ingots into nuggets to obtain the ingredients for the same ingot. Independently supplied nuggets can still be consolidated. An explicitly selected block-unpacking recipe can still unpack the block.

The planner searches at most six levels, evaluates at most 160 producers and considers at most six producers per candidate item. A recipe chain beyond those bounds needs a staged order or a supplied intermediate.

## Shared materials

An ordinary Project Table can host four workers. When a personal order is blocked on materials its owner advertises the ingredients at that table. An idle, powered specialist can take a useful step and deliver its result to the common drawer. The owner's personal target and the helper's personal settings stay attached to their respective workers.

For example, give a Mixer Golem a whisk order and leave a Press Golem idle at the same table. With two Andesite Alloy and five Iron Ingots available, the press makes five sheets and the mixer crafts one whisk. Both can use the same recipe preferences. Each worker pays against the real drawer when it commits. Paid outputs count toward pending stock so another helper can wait for their delivery.

![Two powered workers share the ordinary Project Table in the client test](evidence/workshop-qol/arm-gears.png)

The shoulder and elbow cogs rotate on their local bearing axes, including while the worker gestures. The six-tooth elbow wheel turns at four-thirds the rate of the eight-tooth shoulder wheel. Each side's axle orientation follows the mirrored arm.

For coal dust arriving from a refinery, belt or hopper, the order waits for that material. The request itself grants no items. Unpaid requests expire or are withdrawn when the owner's order changes. Workers recreate their requests after loading. The Workshop Coordinator module still supplies the persistent board for player-authored orders.

## Workstation activity

`WorkshopActivityEvent` is posted on NeoForge's game event bus on the server thread. A refinery, movement controller or future RF adapter can subscribe with an ordinary `@SubscribeEvent` method.

The event supplies the level, workstation position, worker position, persistent worker UUID, target snapshot, optional recipe ID and a short detail string. The target accessor returns a copy. The event kinds are `READY`, `SUPPLY_REQUESTED`, `ASSIGNED`, `PREPARING`, `MATERIAL_READY`, `STARTED`, `COMPLETED` and `WAITING`.

`STARTED` follows ingredient payment. `COMPLETED` follows delivery of the paid outputs. `MATERIAL_READY` follows a preparatory transformation into workshop or Artisan stock. Repeated waits and unchanged assignments are suppressed. A readiness event means the worker can accept shared work at that point in time. Subscribers should recheck the station before acting.

The event carries an observation of the current server session. Work receipts, paid products and the persistent coordinator board provide recovery after a restart. Future consumers can use the workstation position and worker UUID to associate activity with a channel or moving worker.
