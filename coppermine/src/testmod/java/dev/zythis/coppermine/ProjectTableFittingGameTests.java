package dev.zythis.coppermine;

import com.simibubi.create.AllDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectTableFittingGameTests {
    private static void click(ServerPlayer p,BlockPos pos){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false));
    }
    @GameTest(template="test_room",timeoutTicks=130)
    public static void expandAnOriginalFullTableAndCarryItsPhysicalFittings(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var l=h.getLevel();var at=b.at;var p=b.p;var t=b.table;
        // This is the original 36-slot Items + PinnedPlan shape. It has no extension/version tag.
        var oldItems=NonNullList.withSize(36,ItemStack.EMPTY);var oldPlan=NonNullList.withSize(9,ItemStack.EMPTY);
        var sample=new ItemStack(Items.OAK_LOG,2);
        sample.set(DataComponents.CUSTOM_NAME,Component.literal("Workshop sample"));
        oldItems.set(4,sample.copy());oldPlan.set(4,sample.copyWithCount(1));
        for(int i=9;i<35;i++)oldItems.set(i,new ItemStack(Items.DIRT,64));
        var tank=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create","copper_backtank")));
        tank.set(DataComponents.CUSTOM_NAME,Component.literal("Surveyor's tank"));tank.set(AllDataComponents.BACKTANK_AIR,317);
        oldItems.set(35,tank.copy());
        var oldTag=new CompoundTag();var plan=new CompoundTag();
        ContainerHelper.saveAllItems(oldTag,oldItems,l.registryAccess());ContainerHelper.saveAllItems(plan,oldPlan,l.registryAccess());
        oldTag.put("PinnedPlan",plan);t.loadWithComponents(oldTag,l.registryAccess());
        var cache=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.NORTH);
        h.assertTrue(cache!=null&&cache.getSlots()==27&&t.getContainerSize()==36&&t.barrelDrawers()==0&&t.packedBarrelDrawers()==0
                &&t.isPinned()&&ItemStack.matches(sample.copyWithCount(1),t.pattern(4))&&ItemStack.matches(tank,cache.getStackInSlot(26)),"original table or custom components failed to load");
        var standard=new ItemStack(ProjectTableContent.BARREL_DRAWER.get(),4);
        standard.set(DataComponents.CUSTOM_NAME,Component.literal("North shed drawer"));
        CustomData.update(DataComponents.CUSTOM_DATA,standard,data->data.putString("shelf","specimens"));
        p.setItemInHand(InteractionHand.MAIN_HAND,standard.copy());p.setShiftKeyDown(true);
        p.setGameMode(GameType.ADVENTURE);click(p,at);
        h.assertTrue(t.drawerSlots()==27&&p.getMainHandItem().getCount()==4,"adventure player consumed or installed a fitting");
        p.setGameMode(GameType.SURVIVAL);p.setPos(at.getX()+24,at.getY(),at.getZ());click(p,at);
        h.assertTrue(t.drawerSlots()==27&&p.getMainHandItem().getCount()==4,"out-of-reach fitting was consumed or installed");
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);click(p,at);
        h.assertTrue(cache.getSlots()==54&&p.getMainHandItem().getCount()==3&&t.barrelDrawers()==1,"cached handler or single fitting cost wrong");
        var rest=p.getMainHandItem().copy();
        var packed=new ItemStack(ProjectTableContent.PACKED_BARREL_DRAWER.get(),2);
        packed.set(DataComponents.CUSTOM_NAME,Component.literal("Packed four"));
        p.setItemInHand(InteractionHand.MAIN_HAND,packed.copy());click(p,at);
        h.assertTrue(t.drawerSlots()==162&&t.packedBarrelDrawers()==1&&p.getMainHandItem().getCount()==1,"packed drawer did not add four pages");
        p.setItemInHand(InteractionHand.MAIN_HAND,rest);click(p,at);click(p,at);click(p,at);
        int slots=ProjectTableEntity.maxPages()*ProjectTableEntity.PAGE;
        for(int page=9;page<ProjectTableEntity.maxPages();page++){
            if(page==ProjectTableEntity.maxPages()-3)h.assertTrue(!t.installDrawer(true),"partially installed packed fitting");
            h.assertTrue(t.installDrawer(false),"failed to fit page "+(page+1));
        }
        h.assertTrue(cache.getSlots()==slots&&p.getMainHandItem().isEmpty(),"maximum storage or consumption wrong");
        var overflow=new ItemStack(ProjectTableContent.BARREL_DRAWER.get());p.setItemInHand(InteractionHand.MAIN_HAND,overflow);click(p,at);
        h.assertTrue(p.getMainHandItem().getCount()==1&&t.drawerSlots()==slots,"table consumed fitting above capacity");
        var last=new ItemStack(Items.AMETHYST_SHARD,3);CustomData.update(DataComponents.CUSTOM_DATA,last,data->data.putInt("sample",7239));
        h.assertTrue(cache.insertItem(slots-1,last.copy(),false).isEmpty()&&ItemStack.matches(t.getItem(slots+8),last),"cached handler cannot insert in final slot");
        h.assertTrue(ItemStack.matches(cache.extractItem(slots-1,1,false),last.copyWithCount(1))
                &&cache.insertItem(slots-1,last.copyWithCount(1),false).isEmpty(),"cached handler cannot extract and restore final physical slot");
        h.assertTrue(t.drawerCount(9)==26*64 && t.getItem(10).isEmpty(),"pre-drawer save did not collapse duplicate dirt intact");
        for(int i=10;i<35;i++)t.setItem(i,ProjectTableGameTests.marked(Items.DIRT,"Field sample "+i,1));
        // All 27 original drawer slots now contain distinct supplies. A real hopper must discover the freshly added storage.
        l.setBlockAndUpdate(at.above(),Blocks.HOPPER.defaultBlockState());
        ((HopperBlockEntity)l.getBlockEntity(at.above())).setItem(0,new ItemStack(Items.BRICK));
        h.runAtTickTime(16,()->{
            h.assertTrue(t.getItem(36).is(Items.BRICK),"top hopper could not reach the first expanded drawer slot");
            var snapshot=t.saveWithFullMetadata(l.registryAccess());
            t.loadWithComponents(snapshot,l.registryAccess()); // replace the resident list under the original cached handler
            h.assertTrue(t.getContainerSize()==slots+9&&t.barrelDrawers()==ProjectTableEntity.maxPages()-5&&t.packedBarrelDrawers()==1&&t.isPinned()
                    &&ItemStack.matches(tank,t.getItem(35))&&ItemStack.matches(sample,t.getItem(4))&&ItemStack.matches(sample.copyWithCount(1),t.pattern(4))
                    &&ItemStack.matches(cache.getStackInSlot(slots-1),last),"saved components, grid, ghost, final slot or sizes lost");
            // A real same-block state update must release neither fittings nor inventory.
            l.setBlockAndUpdate(at,t.getBlockState().cycle(BlockStateProperties.HORIZONTAL_FACING));
            h.assertTrue(l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5)).isEmpty(),"rotating the table dropped items");
            var stamps=t.saveCustomOnly(l.registryAccess());
            var tableLabel=Component.literal("Field samples");
            stamps.putString("CustomName",Component.Serializer.toJson(tableLabel,l.registryAccess()));
            var lock=new LockCode("Workshop key");lock.addToTag(stamps);
            t.loadCustomOnly(stamps,l.registryAccess());
            var contents=new java.util.ArrayList<ItemStack>();
            for(int i=0;i<t.getContainerSize();i++)contents.add(t.getItem(i).copy());
            var axe=new ItemStack(Items.IRON_AXE);axe.set(DataComponents.CUSTOM_NAME,Component.literal("Workshop key"));
            p.setShiftKeyDown(false);p.setItemInHand(InteractionHand.MAIN_HAND,axe);
            h.assertTrue(p.gameMode.destroyBlock(at),"ordinary survival player could not break the table");
            var dest=at.east(2);
            var moved=ProjectTableGameTests.pickUpAndPlace(h,p,at,dest,true);
            h.assertTrue(moved.getContainerSize()==slots+9 && moved.isPinned() && ItemStack.matches(moved.pattern(4),sample.copyWithCount(1))
                    && moved.barrelDrawers()==ProjectTableEntity.maxPages()-5 && moved.packedBarrelDrawers()==1 && tableLabel.equals(moved.getCustomName())
                    && lock.equals(LockCode.fromTag(moved.saveCustomOnly(l.registryAccess()))),"lost installed pages, pin, name, or lock");
            for(int i=0;i<contents.size();i++)h.assertTrue(ItemStack.matches(contents.get(i),moved.getItem(i)),"moved stock changed at slot "+i);
            var fittings=moved.saveCustomOnly(l.registryAccess()).getList("BarrelDrawerFittings",10).stream()
                    .map(entry->ItemStack.parseOptional(l.registryAccess(),(CompoundTag)entry)).toList();
            h.assertTrue(fittings.stream().filter(s->ItemStack.matches(s,standard.copyWithCount(1))).count()==4
                    && fittings.stream().filter(s->ItemStack.matches(s,packed.copyWithCount(1))).count()==1,
                    "relocated fittings lost their exact names/components or original form");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void resetRefusesRealStockAndReturnsEveryFittingOnce(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var p=b.p;
        var single=new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
        single.set(DataComponents.CUSTOM_NAME,Component.literal("Labels A-E"));
        var four=new ItemStack(ProjectTableContent.PACKED_BARREL_DRAWER.get());
        CustomData.update(DataComponents.CUSTOM_DATA,four,tag->tag.putString("owner","West shed"));
        h.assertTrue(t.installDrawer(single) && t.installDrawer(four),"could not prepare fittings");
        p.setShiftKeyDown(true);
        var last=t.getContainerSize()-1;
        t.setItem(4,new ItemStack(Items.OAK_LOG));t.setPinned(true);
        h.assertTrue(!t.canResetMachine(),"reset allowed with a grid sample");
        click(p,b.at);h.assertTrue(t.packedBarrelDrawers()==1 && t.getItem(4).is(Items.OAK_LOG) && t.isPinned(),"refused grid reset made changes");
        t.setItem(4,ItemStack.EMPTY);t.setItem(last,new ItemStack(Items.PAPER));
        h.assertTrue(!t.canResetMachine(),"reset ignored the last slot on a distant page");
        click(p,b.at);h.assertTrue(t.getItem(last).is(Items.PAPER)&&t.barrelDrawers()==1,"refused deep-slot reset made changes");
        t.setItem(last,ItemStack.EMPTY);
        h.assertTrue(t.canResetMachine() && !t.isFactoryDefault(),"empty fitted/pinned table misclassified");
        var access=t.saveCustomOnly(h.getLevel().registryAccess());
        new LockCode("Drawer key").addToTag(access);
        access.putString("CustomName",Component.Serializer.toJson(Component.literal("Claims desk"),h.getLevel().registryAccess()));
        t.loadCustomOnly(access,h.getLevel().registryAccess());
        click(p,b.at);h.assertTrue(t.barrelDrawers()==1 && t.isPinned(),"unauthorized reset cleared a locked table");
        // Only one backpack slot is free. Return the first component-bearing fitting to inventory and the other to ground.
        for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND,ProjectTableGameTests.marked(Items.TRIPWIRE_HOOK,"Drawer key",1));
        var oldHandler=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,b.at,Direction.NORTH);
        click(p,b.at);t.resetMachine(p);
        h.assertTrue(t.isFactoryDefault() && t.drawerSlots()==27 && oldHandler.getSlots()==27 && !t.isPinned()
                && t.pattern(4).isEmpty() && t.getCustomName()==null
                && LockCode.NO_LOCK.equals(LockCode.fromTag(t.saveCustomOnly(h.getLevel().registryAccess())))
                && ItemStack.matches(single,p.getMainHandItem())
                && p.getInventory().countItem(single.getItem())==1,"reset left stale storage or pin, duplicated or stripped the returned fitting");
        var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(b.at).inflate(3));
        h.assertTrue(drops.size()==1 && ItemStack.matches(drops.getFirst().getItem(),four),"overflow did not return exactly one intact packed fitting");
        h.succeed();
    }
}
