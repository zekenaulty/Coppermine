# Metallurgy and modular tools

Tin comes from a new refinery mesh. Tin and copper make bronze, and bronze builds the **Toolmaking Module**. With the module fitted, a Project Table or Advanced Refinery assembles, repairs and rebuilds tools from parts. Create makes the parts, and golems can make the tools and use them.

## Tin

Fit an **Iron Mesh** to a Quarry Refinery or Advanced Refinery. Craft it from a Fiber Mesh and two iron plates. Each cobblestone through the full line gives **1 Tin Fines** and a 25% chance of Coal Dust.

Tin fines work like the other metals: nine make a pile, washing doubles them, and the kiln fires the washed piles into ingots. A single fine smelts into a tin nugget. Tin ingots, nuggets and blocks craft into each other as usual.

## Bronze

Mix **3 copper ingots and 1 tin ingot** in a heated Basin for **4 bronze ingots**. Press bronze ingots into **bronze sheets**. Bronze has nuggets and a storage block like any metal.

## Parts

A modular tool has a **head**, a **handle** and a **binding**.

| Part | How it is made |
| --- | --- |
| Iron or bronze pickaxe head | Sequenced assembly on an iron or bronze sheet: deploy an ingot, deploy an ingot, press |
| Iron or bronze axe head | Press, deploy an ingot, deploy an ingot |
| Iron or bronze hoe head | Cut, deploy an ingot, press |
| Wooden tool handle | Saw a stick |
| Copper or bronze binding | Saw a copper or bronze sheet (two bindings each) |

Each head starts with a different step, so you can tell on a belt which head a sheet is becoming.

| Head | Durability | Speed | Enchantability | Trait |
| --- | --- | --- | --- | --- |
| Iron | 250 | 6 | 14 | **Keen**: an Artisan using it works faster |
| Bronze | 400 | 5.5 | 16 | **Enduring**: each use has an even chance of costing no durability |

The binding multiplies durability: copper ×1.1, bronze ×1.25. A bronze pickaxe with a bronze binding has 500 uses. Both metals mine what iron tools mine. Damage matches the vanilla tool of the same kind.

## The Toolmaking Module

Craft it from two bronze sheets, a grindstone, two iron ingots, a smithing table and an andesite casing. Crouch-use it on a Project Table or Advanced Refinery to fit it. It stays through packing and through the upgrade from table to refinery, and **Reset** returns it.

With the module fitted, the table screen has a **Tools** button. The bench has a tool slot, three part slots, a material slot and a result:

* **Assemble.** Put a head, handle and binding in their slots. The result is the tool.
* **Change a part.** Put a tool in the tool slot and a new part in its slot. The result has the new part. An unworn part that comes off is returned. A worn head is used up, because the new head also resets the wear.
* **Repair.** Put a worn tool in the tool slot and its head's metal (iron or bronze ingots) in the material slot. Each ingot mends a quarter of the tool's durability.

Taking the result pays for everything at once. Enchantments, names and other data on the tool are kept.

## Golems and tools

* **Artisan Golem.** At a station with the module, its **Tooling** mode makes the tool you choose, including heads it doesn't have yet, by sequenced assembly. In Tooling mode it first mends worn modular tools left in the drawer. It keeps its own fitted modular tool mended from the drawer's metal. A modular tool in its slot speeds it up: more for a faster head, and more again for a Keen one. When a step needs an axe or saw it doesn't have fitted, it swaps one in from stock, or crafts one (see [Artisan Golem](advanced-refinery.md#artisan-golem)).
* **Gardener Golem.** Takes a hoe and shears. Both are optional; a modular hoe also speeds it up. It fits spares from the drawer and crafts a missing one when it can (see [Gardener Golem](garden.md#gardener-golem)).

## Adding parts or a metal

Part stats live in the data map `data/mycraft/data_maps/item/tool_part.json`, which a datapack can extend or override. Any item can become a part:

```json
{
  "values": {
    "mycraft:bronze_pickaxe_head": {
      "slot": "head", "tool": "pickaxe", "material": "bronze", "color": "#c8873e",
      "durability": 400, "speed": 5.5, "attack": 2.5, "incorrect_for": "minecraft:incorrect_for_iron_tool",
      "enchantability": 16, "repair": "mycraft:bronze_ingot", "trait": "enduring"
    },
    "mycraft:bronze_binding": { "slot": "binding", "material": "bronze", "color": "#c8873e", "durability_multiplier": 1.25 }
  }
}
```

`slot` is `head`, `handle` or `binding`. Only heads have `tool` (`pickaxe`, `axe` or `hoe`) and the stats after it. `incorrect_for` is the block tag the tool cannot harvest. `trait` is `keen`, `enduring` or absent. The tool's look comes from `color`, and its name from `material` (the lang key `material.mycraft.<material>`). JEI, the bench and the Artisan pick up new entries automatically.

To add a metal with its own head items, add it to `HEADS` in `scripts/metallurgy_tooling.py`. Then register the head items in `ToolmakingContent.METALS` and run the script. It writes the sequenced assembly recipes, the data map, tags and models.

## Next

Silver and nickel from new meshes, then steel, electrum and invar. After that come reinforcements as a fourth part, and an enchanting module.
