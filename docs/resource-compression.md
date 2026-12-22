# Compressed resources

Fill a crafting table or Project Table with nine matching materials. Take the compressed block and repeat up to tier 9. Craft a compressed block by itself to get nine of the previous grade, even in the small inventory grid. Set blocks down for storage and pick them back up with a pickaxe. Sand stays put and packed redstone doesn't power machinery.

Each face shows the original material, a coloured rim and a numbered corner plate. The tooltip shows the total in base units and what the next unpacking step gives you. The **Compressed Resources** Creative tab has a search field. Acquiring a material unlocks the whole family in the recipe book. JEI shows both directions.

| Tier | Dirt in one block |
| --- | ---: |
| 1 | 9 |
| 2 | 81 |
| 3 | 729 |
| 4 | 6,561 |
| 5 | 59,049 |
| 6 | 531,441 |
| 7 | 4,782,969 |
| 8 | 43,046,721 |
| 9 | 387,420,489 |

![Nine tiers of compressed copper, dirt and cobblestone](evidence/resource-compression/wall.png)

[See the same tiers for Ender Pearls, flint and amethyst shards](evidence/resource-compression/items.png). These are unedited screenshots from the Minecraft 1.21.1 client in a disposable display world. Each row uses the same source sprite across all nine tiers.

## What packs together

- Cobbleforge, quarry and terrain materials include dirt, both sands, gravel, stone, cobblestone, andesite, diorite, granite, deepslate, netherrack, soul sand, flint, obsidian and End stone.
- Metal storage includes raw ore blocks, all ten ingot metals, andesite alloy, industrial and weathered iron, and each copper patina with its own waxed version.
- Gems, coal, redstone and lapis use existing nine-to-one storage blocks as their base wherever those are reversible. Nine coal still make one coal block. Nine coal blocks make one tier 1 compressed coal block.
- Amethyst shards and glowstone dust have their own paths. Four still make the ordinary block. Nine pack into a tier 1 block that gives all nine back. Ordinary amethyst and glowstone blocks also compress separately.
- You can store Ender Pearls and Eyes of Ender separately, as well as crop harvests, seeds, Create experience, gunpowder, refinery dusts, fines piles and washed grain piles.

Use a crafting grid or enable companion compression. Create presses leave these materials available for their production recipes, including carbon pellets. The new recipes accept plain stacks only. Renamed goods and component-bearing stacks stay separate. Original Minecraft and mod recipes keep their own matching rules.

## Burning compressed fuel

Compressed coal blocks, charcoal and coal dust burn in a furnace, smoker or blast furnace. Put them in the fuel slot by hand, with shift-click or with a hopper. One block burns once for every base item it holds, so a tier 1 coal block runs a furnace as long as nine coal blocks, and a tier 9 block as long as 387,420,489 of them.

The furnace burns them one base item at a time, at that base item's normal length for that kind of furnace. Smokers and blast furnaces burn each base item for half as long and cook twice as fast, as with ordinary fuel. Taking a block from the fuel slot lights the first base item. The furnace keeps the rest and burns them before the next fuel from the slot, so a lava bucket or other fuel waiting there stays put until the block is used up. A furnace with nothing to cook goes out and keeps its unburned fuel. Breaking it drops what's left as compressed blocks, the largest first, adding up to exactly what it held. Only the item already burning is lost.

Other burners don't take compressed fuel, including Create's blaze burners and Coppermine's generators. Families whose base doesn't burn, such as compressed cobblestone, are never fuel. Renamed blocks aren't fuel either.

## Paying for gear

At the Project Table's **Equipment** bench, compressed metal and gem blocks pay for Omni-Tools, Clockwork armor, the flintlock pistol and the shotgun. A block pays exactly what unpacking it would give: a tier 2 iron block is 729 ingots. Families that don't pay as ordinary blocks, such as raw ore, waxed copper and coal, don't pay when compressed either.

The bench spends one block, takes only what the work costs, and returns the rest as the fewest items of that family. Spending five ingots from a tier 2 iron block gives back eight tier 1 compressed iron blocks, eight iron blocks and four ingots. The total is 724, and you keep every ingot you didn't spend. Upgrades, ranks and practice are exactly what loose ingots would have bought. If the change doesn't fit in your inventory, the bench shows **Make room for N stacks of change** and spends nothing until it fits.

Nuggets are repair material only (#379). They mend an Omni-Tool and never pay for an upgrade, even on a tool at full durability or with **Invest** chosen. A repair takes only the nuggets the damage needs. An ingot or storage block that mends an Omni-Tool is priced to the nugget the same way, and its unspent worth comes back as ingots and nuggets. Compression has no nugget tiers: a family's compressed blocks start from its storage block, so every compressed metal block pays as blocks do.

## Adding a material

Edit [the registry](../coppermine/content/compression.json) and rebuild the mod. A block such as basalt with a nonstandard face can supply its sprite explicitly.

```json
{
  "minecraft:calcite": {},
  "minecraft:basalt": {"texture": "minecraft:block/basalt_side"},
  "minecraft:feather": {"item": true}
}
```

The default texture for `namespace:id` is `namespace:block/id`. Item mode draws `namespace:item/id` on polished deepslate. Both resolve through the current resource pack. Use `texture` for another atlas sprite and `name` to disambiguate equal paths from two namespaces. Keep the assigned names stable once a world uses them.

Use `from` only for **existing**, exactly reversible nine-to-one steps. For instance, the iron block lists iron nuggets and ingots, smallest first. This tells companion storage about the native paths and leaves the original recipes in charge. Check the material has a normal stack size of at least nine and no container remainder. Avoid tools, machines and other items that store state.

[The resource generator](../scripts/resource_compression.py) creates the registration data, recipes, recipe-book unlocks, loot tables, mining tag and models during Gradle resource processing. Run `bash gradlew -Pcoppermine processResources` to inspect the files in `build/generated/compression`. Only the nine shared frames are generated textures. No vanilla or pack pixels are copied. Change the manifest and rebuild both client and server to add registry entries. A resource-pack reload is enough to change an existing face.

[GameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/ResourceCompressionGameTests.java) check both directions of every registered step against the live recipes, block loot, tool tags and component safety. For a visual check place tiers 1, 5 and 9 of dirt and Ender Pearls in a wall, compare them in the Creative tab and reload the active resource pack. Check the numerals, material faces, held models and particle sprites. [Fuel GameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/CompressedFuelGameTests.java) burn tiers 1 to 3 all the way through in a furnace and tier 1 in a smoker and blast furnace. They also cover the reserve with lava and rollover, hoppers, shift-click, saving, and the exact drops from a broken furnace holding a tier 9 block.
