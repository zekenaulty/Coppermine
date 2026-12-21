package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectTableGameTests {
    static final class Bench {
        final GameTestHelper h; final BlockPos at; final ServerPlayer p; final ProjectTableEntity table;
        Bench(GameTestHelper h) {
            this.h=h; at=h.absolutePos(new BlockPos(3,3,3));var l=h.getLevel();
            l.setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());
            table=(ProjectTableEntity)l.getBlockEntity(at);
            p=viewer("Maker");
        }
        ServerPlayer viewer(String name){var v=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));v.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);v.setShiftKeyDown(false);return v;}
        ProjectTableMenu open(ServerPlayer who){var m=new ProjectTableMenu(1,who.getInventory(),table);who.containerMenu=m;m.broadcastChanges();return m;}
        void sync(ProjectTableMenu m){m.broadcastChanges();}
        void pin(ProjectTableMenu m){sync(m);h.assertTrue(m.clickMenuButton(p,0)&&table.isPinned(),"valid real grid did not pin");sync(m);}
        void normal(ProjectTableMenu m,ServerPlayer who){m.clicked(0,0,ClickType.PICKUP,who);}
        void shift(ProjectTableMenu m,ServerPlayer who){m.clicked(0,0,ClickType.QUICK_MOVE,who);}
        void item(int i,Item item,int n){table.setItem(i,new ItemStack(item,n));}
        void slot(int i,ItemStack expected){h.assertTrue(ItemStack.matches(table.getItem(i),expected),"wrong physical table slot "+i+": "+table.getItem(i));}
        void cursor(ProjectTableMenu m,Item item,int count){h.assertTrue(m.getCarried().is(item)&&m.getCarried().getCount()==count,"wrong cursor: "+m.getCarried());}
    }
    static ItemStack marked(Item item,String tag,int n){
        var s=new ItemStack(item,n);s.set(DataComponents.CUSTOM_NAME,Component.literal(tag));return s;
    }
    static ProjectTableEntity pickUpAndPlace(GameTestHelper h,ServerPlayer player,BlockPos brokenAt,BlockPos destination,boolean packed) {
        var level=h.getLevel();
        var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(brokenAt).inflate(1.5));
        h.assertTrue(drops.size()==1,"expected one table drop with no loose stock or fittings: "+drops);
        var entity=drops.getFirst();
        var stack=entity.getItem();
        h.assertTrue(stack.is(ProjectTableContent.ITEM.get()) && stack.getCount()==1 && PackedWorkshop.isPacked(stack)==packed,
                "wrong item or packing state "+stack);
        var expected=stack.copy();
        h.assertTrue(stack.getMaxStackSize()==(packed?1:64),"wrong stack limit for this table");
        var slots=new SimpleContainer(2);
        slots.addItem(stack.copy());slots.addItem(stack.copy());
        h.assertTrue(slots.getItem(0).getCount()==(packed?1:2) && slots.getItem(1).isEmpty()==!packed,
                "identical tables merged contrary to their packing state");
        // Use Minecraft's item pickup, move that actual inventory stack to the hand, then use the real BlockItem.
        entity.setNoPickUpDelay();entity.playerTouch(player);
        var inventory=player.getInventory();int found=-1;
        for(int i=0;i<36;i++) if(ItemStack.matches(expected,inventory.getItem(i))) {h.assertTrue(found<0,"duplicate pickup");found=i;}
        h.assertTrue(entity.isRemoved()&&found>=0,"pickup did not transfer the one block item to the player");
        if(found!=inventory.selected){
            var previous=player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND,inventory.removeItemNoUpdate(found));
            inventory.setItem(found,previous);
        }
        var floor=destination.below();
        level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
        player.setPos(destination.getX()+.5,destination.getY(),destination.getZ()+1.5);
        player.setShiftKeyDown(false);
        var used=player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false));
        h.assertTrue(used.consumesAction() && player.getMainHandItem().isEmpty() && level.getBlockEntity(destination) instanceof ProjectTableEntity,
                "ordinary placement did not spend the recovered block item exactly once");
        return (ProjectTableEntity)level.getBlockEntity(destination);
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void unpinnedAndPinnedRecipesRespectRealSupplies(GameTestHelper h){
        var b=new Bench(h);var t=b.table;var m=b.open(b.p);
        // One named log still matches vanilla oak planks. In the drawer it is not a crafting input without a pin.
        var example=marked(Items.OAK_LOG,"Copperline sample",1);
        var other=marked(Items.OAK_LOG,"Other sample",5);
        t.setItem(9,other.copy());t.setItem(10,example.copyWithCount(2));b.sync(m);
        b.normal(m,b.p);h.assertTrue(m.getCarried().isEmpty()&&t.getItem(10).getCount()==2,"unpinned table spent drawer stock");
        t.setItem(4,example.copyWithCount(2));b.sync(m);
        b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,4);b.slot(4,example);b.slot(10,example.copyWithCount(2));
        h.assertTrue(!Copperline.has(b.p,"field/project_table"),"a normal craft earned the pinned-workshop achievement");
        m.setCarried(ItemStack.EMPTY);b.pin(m);
        h.assertTrue(!Copperline.has(b.p,"field/project_table"),"pinning a picture earned crafting credit");
        h.assertTrue(ItemStack.matches(t.pattern(4),example),"pattern lost exact sample components");
        b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,4);b.slot(4,ItemStack.EMPTY);b.slot(10,example.copyWithCount(2));
        h.assertTrue(Copperline.has(b.p,"field/project_table"),"a real pinned craft did not earn its workshop achievement");
        b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,8);b.slot(9,other);b.slot(10,example);
        b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,12);b.slot(9,other);b.slot(10,ItemStack.EMPTY);
        b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,12);b.slot(9,other);
        h.assertTrue(ItemStack.matches(t.pattern(4),example),"consuming real stock also consumed the pattern");
        // A pattern slot cannot be collected or shift-moved.
        m.setCarried(ItemStack.EMPTY);m.clicked(77,0,ClickType.PICKUP,b.p);m.clicked(77,0,ClickType.QUICK_MOVE,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&b.p.getInventory().countItem(Items.OAK_LOG)==0,"ghost entered a player inventory");
        h.assertTrue(m.clickMenuButton(b.p,0)&&!t.isPinned()&&t.pattern(4).isEmpty(),"unpin retained the pattern");
        b.slot(9,other);h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void ordinaryAndShiftCraftsRequireRoomForWholeResult(GameTestHelper h){
        var b=new Bench(h);var t=b.table;var m=b.open(b.p);
        b.item(0,Items.OAK_LOG,1);b.pin(m);b.item(9,Items.OAK_LOG,4);b.sync(m);
        m.setCarried(new ItemStack(Items.OAK_PLANKS,61));b.normal(m,b.p);b.cursor(m,Items.OAK_PLANKS,61);
        m.setCarried(new ItemStack(Items.DIRT,1));b.normal(m,b.p);b.cursor(m,Items.DIRT,1);
        b.slot(0,new ItemStack(Items.OAK_LOG,1));b.slot(9,new ItemStack(Items.OAK_LOG,4));
        m.setCarried(ItemStack.EMPTY);
        for(int i=0;i<36;i++)b.p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        b.p.getInventory().setItem(17,new ItemStack(Items.OAK_PLANKS,61));
        b.shift(m,b.p);b.slot(0,new ItemStack(Items.OAK_LOG,1));b.slot(9,new ItemStack(Items.OAK_LOG,4));
        h.assertTrue(b.p.getInventory().getItem(17).getCount()==61,"partial result overflowed full inventory");
        b.p.getInventory().setItem(17,new ItemStack(Items.OAK_PLANKS,55));b.shift(m,b.p);
        h.assertTrue(b.p.getInventory().getItem(17).getCount()==63&&m.getCarried().isEmpty(),"shift-click should fit exactly two batches");
        b.slot(0,ItemStack.EMPTY);b.slot(9,new ItemStack(Items.OAK_LOG,3));h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void pinnedCakeReturnsBucketsAndNeverSpendsPartialRecipe(GameTestHelper h){
        var b=new Bench(h);var t=b.table;var m=b.open(b.p);
        var ingredients=List.of(Items.MILK_BUCKET,Items.MILK_BUCKET,Items.MILK_BUCKET,Items.SUGAR,Items.EGG,Items.SUGAR,Items.WHEAT,Items.WHEAT,Items.WHEAT);
        for(int i=0;i<ingredients.size();i++)b.item(i,ingredients.get(i),1);
        b.pin(m);for(int i=0;i<ingredients.size();i++)t.setItem(i,ItemStack.EMPTY);
        b.item(9,Items.MILK_BUCKET,1);b.item(10,Items.MILK_BUCKET,1);b.item(11,Items.MILK_BUCKET,1);
        b.item(12,Items.SUGAR,2);b.item(13,Items.EGG,1);b.item(14,Items.WHEAT,2);b.sync(m);
        b.normal(m,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&t.countItem(Items.MILK_BUCKET)==3&&t.countItem(Items.SUGAR)==2&&t.countItem(Items.EGG)==1&&t.countItem(Items.WHEAT)==2,"an incomplete recipe consumed inputs");
        b.item(14,Items.WHEAT,3);b.sync(m);b.normal(m,b.p);b.cursor(m,Items.CAKE,1);
        b.slot(9,new ItemStack(Items.BUCKET,3));b.slot(10,ItemStack.EMPTY);b.slot(11,ItemStack.EMPTY);
        h.assertTrue(t.countItem(Items.BUCKET)==3&&t.countItem(Items.MILK_BUCKET)==0&&t.countItem(Items.WHEAT)==0&&t.countItem(Items.SUGAR)==0&&t.countItem(Items.EGG)==0,"cake or remainder duplication");
        b.normal(m,b.p);b.cursor(m,Items.CAKE,1);h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void stackedRecipeContainersReturnOneBottlePerCraft(GameTestHelper h){
        var b=new Bench(h);var table=b.table;var m=b.open(b.p);
        // One of four stacked honey bottles becomes three sugar. The three unopened bottles cannot
        // share their cell with the returned empty bottle, so exercise each permitted fallback.
        b.item(4,Items.HONEY_BOTTLE,4);b.pin(m);b.normal(m,b.p);b.cursor(m,Items.SUGAR,3);
        h.assertTrue(table.countItem(Items.GLASS_BOTTLE)==1&&table.getItem(4).getCount()==3,"first bottle did not reach the empty drawer");
        for(int i=9;i<36;i++)b.table.setItem(i,ProjectTableGameTests.marked(Items.COBBLESTONE,"Sample "+i,64));
        b.sync(m);b.normal(m,b.p);b.cursor(m,Items.SUGAR,6);
        h.assertTrue(b.p.getInventory().countItem(Items.GLASS_BOTTLE)==1&&table.getItem(4).getCount()==2,"full drawer lost the player's bottle");
        for(int i=0;i<36;i++)b.p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        b.normal(m,b.p);b.cursor(m,Items.SUGAR,9);
        var entities=h.getLevel().getEntitiesOfClass(ItemEntity.class,b.p.getBoundingBox().inflate(2),
                e->e.getItem().is(Items.GLASS_BOTTLE));
        h.assertTrue(entities.stream().mapToInt(e->e.getItem().getCount()).sum()==1&&table.getItem(4).getCount()==1,
                "both inventories full must leave exactly one returned glass bottle in the world");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void twoViewersCannotTakeTheLastBatchTwice(GameTestHelper h){
        var b=new Bench(h);var t=b.table;b.item(4,Items.OAK_LOG,1);
        var outsider=b.viewer("SecondMaker");var first=b.open(b.p);var second=b.open(outsider);
        h.assertTrue(first.getSlot(0).hasItem()&&second.getSlot(0).hasItem(),"two viewers did not observe initial craft");
        b.normal(first,b.p);b.cursor(first,Items.OAK_PLANKS,4);
        // Guest has not deliberately refreshed the old preview before requesting their pickup.
        b.normal(second,outsider);
        h.assertTrue(second.getCarried().isEmpty()&&t.countItem(Items.OAK_LOG)==0,"two viewers collected the same source");
        b.item(0,Items.IRON_NUGGET,1);b.item(1,Items.ANDESITE,1);b.item(3,Items.ANDESITE,1);b.item(4,Items.IRON_NUGGET,1);
        b.sync(second);b.normal(second,outsider);
        var alloy=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create","andesite_alloy"));
        h.assertTrue(alloy!=Items.AIR&&second.getCarried().is(alloy)&&t.countItem(Items.ANDESITE)==0&&t.countItem(Items.IRON_NUGGET)==0,"Create recipe did not consume the real ingredients");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void drawerAutomationPersistenceAndPackedTransport(GameTestHelper h){
        var b=new Bench(h);var t=b.table;var l=h.getLevel();var m=b.open(b.p);
        var named=marked(Items.OAK_LOG,"Keep this label",1);t.setItem(4,named.copy());b.pin(m);
        b.item(9,Items.IRON_INGOT,3);b.item(23,Items.WHEAT,9);
        m.removed(b.p);b.slot(4,named);b.slot(9,new ItemStack(Items.IRON_INGOT,3));
        var encoded=t.saveWithFullMetadata(l.registryAccess());var replacement=BlockEntity.loadStatic(b.at,l.getBlockState(b.at),encoded,l.registryAccess());
        h.assertTrue(replacement instanceof ProjectTableEntity,"wrong table block entity after deserializing");
        var copy=(ProjectTableEntity)replacement;
        h.assertTrue(copy.isPinned()&&ItemStack.matches(copy.getItem(4),named)&&ItemStack.matches(copy.pattern(4),named)&&copy.getItem(23).getCount()==9,"saved real stock, label or pattern did not round-trip");
        for(Direction face:Direction.values()){
            var cap=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,face);
            h.assertTrue(cap!=null&&cap.getSlots()==27,"wrong handler size on "+face);
            for(int i=0;i<cap.getSlots();i++)h.assertTrue(!cap.getStackInSlot(i).is(Items.OAK_LOG),"automation exposed grid sample");
        }
        var down=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,Direction.DOWN);
        h.assertTrue(down.extractItem(0,1,false).is(Items.IRON_INGOT)&&t.getItem(9).getCount()==2,"drawer extraction failed");
        h.assertTrue(down.insertItem(0,new ItemStack(Items.IRON_INGOT),false).isEmpty()&&t.getItem(9).getCount()==3,"drawer insertion failed");
        // A real ticking hopper can remove drawer stock but can never see the only real grid item or copied plan.
        l.setBlockAndUpdate(b.at.below(),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        var hopper=(HopperBlockEntity)l.getBlockEntity(b.at.below());
        h.runAtTickTime(40,()->{
            h.assertTrue(hopper.countItem(Items.IRON_INGOT)>0&&hopper.countItem(Items.OAK_LOG)==0&&ItemStack.matches(t.getItem(4),named),"hopper ignored drawer isolation");
            int iron=t.countItem(Items.IRON_INGOT),wheat=t.countItem(Items.WHEAT);
            b.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
            h.assertTrue(b.p.gameMode.destroyBlock(b.at),"ordinary player could not break the project table");
            var moved=pickUpAndPlace(h,b.p,b.at,b.at.east(2),true);
            h.assertTrue(moved.isPinned() && ItemStack.matches(moved.pattern(4),named) && ItemStack.matches(moved.getItem(4),named)
                    && moved.countItem(Items.OAK_LOG)==1 && moved.countItem(Items.IRON_INGOT)==iron && moved.countItem(Items.WHEAT)==wheat,
                    "transport changed the named grid sample, pinned pattern, or stock remaining after hopper extraction");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void factoryTableStillDropsAndPlacesAsOrdinaryStackableItem(GameTestHelper h) {
        var b=new Bench(h);
        h.assertTrue(b.table.isFactoryDefault(),"new table has nondefault machine settings");
        b.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
        h.assertTrue(b.p.gameMode.destroyBlock(b.at),"could not break new table");
        var table=pickUpAndPlace(h,b.p,b.at,b.at.east(2),false);
        h.assertTrue(table.isFactoryDefault() && !table.isPinned() && table.drawerSlots()==27,"relocated factory table changed");
        h.succeed();
    }
}
