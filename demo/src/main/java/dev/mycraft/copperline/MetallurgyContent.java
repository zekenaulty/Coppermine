package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Metals beyond Create's own. Tin comes from the refinery's Iron Mesh as fines, and goes through the same pile,
 * wash and kiln line as iron (so washing still doubles it). The alloys are made in a Create mixer over a blaze burner:
 * bronze is three copper and one tin, heated; rose gold three gold and one copper, heated; steel an iron ingot and two
 * carbon flux (coal dust or cinder flour), superheated.
 *
 * <p>Each metal has an ingot, nugget, block and (where a part needs one) a sheet, all in the common {@code c:} tags so
 * another mod's tin or bronze can stand in.
 */
public final class MetallurgyContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"mycraft");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    private static final List<DeferredHolder<Item,? extends Item>> TAB=new ArrayList<>();
    private MetallurgyContent(){}

    public static final DeferredHolder<Item,Item> TIN_INGOT=item("tin_ingot"),TIN_NUGGET=item("tin_nugget");
    public static final DeferredHolder<Item,Item> BRONZE_INGOT=item("bronze_ingot"),BRONZE_NUGGET=item("bronze_nugget"),BRONZE_SHEET=item("bronze_sheet");
    public static final DeferredHolder<Block,Block> TIN_BLOCK=block("tin_block",Blocks.IRON_BLOCK),BRONZE_BLOCK=block("bronze_block",Blocks.COPPER_BLOCK);
    public static final DeferredHolder<Item,Item> STEEL_INGOT=item("steel_ingot"),STEEL_NUGGET=item("steel_nugget");
    public static final DeferredHolder<Item,Item> ROSE_GOLD_INGOT=item("rose_gold_ingot"),ROSE_GOLD_NUGGET=item("rose_gold_nugget");
    public static final DeferredHolder<Block,Block> STEEL_BLOCK=block("steel_block",Blocks.IRON_BLOCK),ROSE_GOLD_BLOCK=block("rose_gold_block",Blocks.GOLD_BLOCK);

    private static DeferredHolder<Item,Item> item(String id){var h=ITEMS.register(id,()->new Item(new Item.Properties()));TAB.add(h);return h;}
    private static DeferredHolder<Block,Block> block(String id,Block like){
        var b=BLOCKS.register(id,()->new Block(BlockBehaviour.Properties.ofFullCopy(like)));
        TAB.add(ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties())));
        return b;
    }
    static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);
        bus.addListener(MetallurgyContent::creative);
    }
    private static void creative(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==CreativeModeTabs.INGREDIENTS)for(var h:TAB)if(!(h.get() instanceof BlockItem))e.accept(h.get());
        if(e.getTabKey()==CreativeModeTabs.BUILDING_BLOCKS)for(var h:TAB)if(h.get() instanceof BlockItem)e.accept(h.get());
    }
}
