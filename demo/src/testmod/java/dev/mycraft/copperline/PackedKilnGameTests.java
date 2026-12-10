package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.MachineItemSides.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import java.util.List;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class PackedKilnGameTests {
    private static List<ItemEntity> drops(ServerLevel l,BlockPos at){
        return l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.65));
    }
    private static void stand(ServerPlayer p,BlockPos pos){p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.55);}
    private static void use(ServerPlayer p,BlockPos target,Direction side){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target).relative(side,.5),side,target,false));
    }
    private static int experience(ServerLevel l,BlockPos at){
        int n=0;for(var orb:l.getEntitiesOfClass(ExperienceOrb.class,new AABB(at).inflate(2.5))){
            var t=new CompoundTag();orb.saveWithoutId(t);n+=orb.getValue()*Math.max(1,t.getInt("Count"));
        }return n;
    }
    private static int at(int bank,int slot){return IntegratedKilnEntity.baySlot(bank,slot);}
    private static void equipFound(ServerPlayer p,ItemStack match){
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(ItemStack.isSameItemSameComponents(inv.getItem(i),match)){
            var stack=inv.removeItemNoUpdate(i);var old=p.getMainHandItem();
            p.setItemInHand(InteractionHand.MAIN_HAND,stack);if(!old.isEmpty())inv.placeItemBackInInventory(old);
            return;
        }
        throw new IllegalStateException("Missing dropped kiln after pickup");
    }
    @GameTest(template="test_room",timeoutTicks=560)
    public static void sameHotKilnTravelsAndResumesItsExactBatchAndXp(GameTestHelper h){
        var l=h.getLevel();var k=IntegratedKilnGameTests.kiln(h,new BlockPos(2,3,2));var from=k.getBlockPos();var to=from.east(4);
        var p=IntegratedKilnGameTests.actor(h,from);l.setBlockAndUpdate(from,k.getBlockState().setValue(AbstractFurnaceBlock.FACING,Direction.NORTH));
        l.setBlockAndUpdate(to.below(),Blocks.STONE.defaultBlockState());p.setShiftKeyDown(true);
        var liner=new ItemStack(IntegrationContent.LINER.get());liner.set(DataComponents.CUSTOM_NAME,Component.literal("Kiln no. 2"));
        p.setItemInHand(InteractionHand.MAIN_HAND,liner.copy());use(p,from,Direction.SOUTH);
        h.assertTrue(k.lined()&&p.getMainHandItem().isEmpty(),"fixture did not fit the real named liner");
        var menu=KilnSideGameTests.open(p,k,7);menu.clickMenuButton(p,IntegratedKilnMenu.SIDES);
        h.assertTrue(KilnSideGameTests.set(menu,p,Face.FRONT,Mode.OUTPUT),"fixture could not configure the kiln's front");
        menu.clickMenuButton(p,2);
        var oldPort=l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,from,Direction.NORTH);
        p.containerMenu=p.inventoryMenu;
        var mark=new ItemStack(Items.IRON_INGOT,7);mark.set(DataComponents.CUSTOM_NAME,Component.literal("Counted billets"));
        k.setItem(at(2,58),mark.copy());k.setItem(at(0,0),new ItemStack(Items.ANCIENT_DEBRIS,2));k.setItem(at(1,58),new ItemStack(Items.STICK,4));
        final int[] before=new int[4];final ItemStack[] packed={ItemStack.EMPTY};
        h.runAtTickTime(235,()->{
            h.assertTrue(k.countItem(Items.NETHERITE_SCRAP)==1&&k.countItem(Items.ANCIENT_DEBRIS)==1&&k.countItem(Items.STICK)==1
                    &&k.furnaceData(0)>0&&k.furnaceData(2)>0&&!k.saveCustomOnly(l.registryAccess()).getCompound("RecipesUsed").isEmpty(),"expected one smelt banked, one in flight");
            use(p,from,Direction.SOUTH);h.assertTrue(k.lined()&&k.countItem(Items.ANCIENT_DEBRIS)==1,"reset discarded a live job");
            for(int i=0;i<4;i++)before[i]=k.furnaceData(i);
            p.setShiftKeyDown(false);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(from),"survival pickaxe did not mine kiln");
            var found=drops(l,from);
            h.assertTrue(found.size()==1&&found.getFirst().getItem().is(IntegrationContent.KILN_ITEM.get())
                    &&found.getFirst().getItem().getCount()==1&&found.getFirst().getItem().getMaxStackSize()==1
                    &&PackedWorkshop.isPacked(found.getFirst().getItem())&&experience(l,from)==0,"hot mining spilled or duplicated stock, upgrade or banked XP");
            packed[0]=found.getFirst().getItem().copy();found.getFirst().setNoPickUpDelay();found.getFirst().playerTouch(p);
            h.assertTrue(p.getInventory().countItem(IntegrationContent.KILN_ITEM.get())==1,"survival pickup failed");
            // Even a new machine at the same position must not revive old hopper or menu handles.
            l.setBlockAndUpdate(from,IntegrationContent.KILN.get().defaultBlockState());
            h.assertTrue(oldPort!=null&&oldPort.getSlots()==0&&oldPort.extractItem(0,1,false).isEmpty()
                    &&k.getSlotsForFace(Direction.NORTH).length==0&&!k.canTakeItemThroughFace(at(2,0),k.getItem(at(2,0)),Direction.NORTH)
                    &&!menu.stillValid(p)&&menu.quickMoveStack(p,3).isEmpty()&&menu.getSlot(3).remove(1).isEmpty()
                    &&menu.getSlot(0).remove(1).isEmpty()&&((IntegratedKilnEntity)l.getBlockEntity(from)).isFactoryDefault(),
                    "a retained capability, sided container or menu extracted from a packed machine");
        });
        h.runAtTickTime(295,()->{
            equipFound(p,packed[0]);stand(p,to);p.setYRot(90);p.setShiftKeyDown(false);
            use(p,to.below(),Direction.UP);
            h.assertTrue(p.getMainHandItem().isEmpty()&&l.getBlockEntity(to) instanceof IntegratedKilnEntity,"same picked-up item failed normal placement");
            var moved=(IntegratedKilnEntity)l.getBlockEntity(to);
            for(int i=0;i<4;i++)h.assertTrue(moved.furnaceData(i)==before[i],"consumed, reset or regenerated furnace timer "+i+" while carried");
            h.assertTrue(moved.front()==Direction.EAST&&moved.sideMode(Direction.EAST)==Mode.OUTPUT&&moved.sideMode(Direction.NORTH)==Mode.FUEL
                    &&moved.getBlockState().getValue(AbstractFurnaceBlock.LIT)&&moved.lined()&&ItemStack.matches(mark,moved.getItem(at(2,58)))
                    &&moved.countItem(Items.ANCIENT_DEBRIS)==1&&moved.countItem(Items.STICK)==1&&moved.countItem(Items.NETHERITE_SCRAP)==1
                    &&!moved.saveCustomOnly(l.registryAccess()).getCompound("RecipesUsed").isEmpty(),"restored kiln lost facing-relative route, lit state, components, stock or XP");
        });
        h.runAtTickTime(505,()->{
            var moved=(IntegratedKilnEntity)l.getBlockEntity(to);
            h.assertTrue(moved.countItem(Items.NETHERITE_SCRAP)==2&&moved.countItem(Items.ANCIENT_DEBRIS)==0&&moved.countItem(Items.STICK)==0
                    &&moved.furnaceData(0)==0&&!moved.getBlockState().getValue(AbstractFurnaceBlock.LIT),"resumed job changed fuel cost or output count");
            var m=KilnSideGameTests.open(p,moved,8);m.clickMenuButton(p,2);m.clicked(3,0,ClickType.PICKUP,p);
            h.assertTrue(m.getCarried().is(Items.NETHERITE_SCRAP)&&m.getCarried().getCount()==2&&experience(l,to)==4
                    &&moved.saveCustomOnly(l.registryAccess()).getCompound("RecipesUsed").isEmpty(),"expected exactly four XP from two debris across move");
            m.setCarried(ItemStack.EMPTY);m.clickMenuButton(p,3);m.clickMenuButton(p,3);m.clicked(7,0,ClickType.PICKUP,p);
            h.assertTrue(ItemStack.matches(m.getCarried(),mark)&&experience(l,to)==4,"stored billets paid the XP bank a second time");h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=355)
    public static void coldResetReturnsLinerAndBankOnceThenHandMiningStacks(GameTestHelper h){
        var l=h.getLevel();var k=IntegratedKilnGameTests.kiln(h,new BlockPos(3,4,3));var at=k.getBlockPos();var p=IntegratedKilnGameTests.actor(h,at);
        var named=new ItemStack(IntegrationContent.LINER.get());named.set(DataComponents.CUSTOM_NAME,Component.literal("Copper rivets"));
        p.setItemInHand(InteractionHand.MAIN_HAND,named.copy());p.setShiftKeyDown(true);use(p,at,Direction.SOUTH);
        var menu=KilnSideGameTests.open(p,k,9);menu.clickMenuButton(p,IntegratedKilnMenu.SIDES);
        KilnSideGameTests.set(menu,p,Face.RIGHT,Mode.DISABLED);p.containerMenu=p.inventoryMenu;
        l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());
        k.setItem(at(0,0),new ItemStack(Items.ANCIENT_DEBRIS));k.setItem(at(1,0),new ItemStack(Items.STICK,2));
        h.runAtTickTime(250,()->{
            // Native hopper emptied the reserve. XP still belongs to the kiln.
            h.assertTrue(k.isEmpty()&&k.canResetMachine()&&k.lined()&&!k.isFactoryDefault()
                    &&!k.saveCustomOnly(l.registryAccess()).getCompound("RecipesUsed").isEmpty()&&experience(l,at)==0,"expected cold, empty machine with banked XP");
            // Hand-mining must preserve a nondefault cold machine, including the otherwise invisible XP.
            p.setShiftKeyDown(false);h.assertTrue(p.getMainHandItem().isEmpty()&&p.gameMode.destroyBlock(at),"hand harvest denied");
            var found=drops(l,at);h.assertTrue(found.size()==1&&PackedWorkshop.isPacked(found.getFirst().getItem())&&experience(l,at)==0,"hand mining lost or paid legacy bank");
            var stack=found.getFirst().getItem().copy();found.getFirst().setNoPickUpDelay();found.getFirst().playerTouch(p);
            equipFound(p,stack);p.setShiftKeyDown(true);use(p,at.below(),Direction.UP);
            var placed=(IntegratedKilnEntity)l.getBlockEntity(at);h.assertTrue(placed!=null&&placed.capacity()==59&&placed.isEmpty(),"packed hand drop did not place");
            use(p,at,Direction.SOUTH);
            var inv=p.getInventory();
            h.assertTrue(placed.isFactoryDefault()&&placed.canResetMachine()&&placed.capacity()==32&&placed.sideMode(placed.front().getClockWise())==Mode.FUEL
                    &&experience(l,at)==2&&inv.countItem(IntegrationContent.LINER.get())==1
                    &&inv.items.stream().anyMatch(s->ItemStack.matches(s,named)),"empty reset lost liner components or paid the wrong XP");
            if(!p.getMainHandItem().isEmpty()){var returned=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);inv.setItem(17,returned);}
            use(p,at,Direction.SOUTH);p.setShiftKeyDown(false);p.gameMode.destroyBlock(at);
            var plain=drops(l,at);
            h.assertTrue(plain.size()==1&&ItemStack.matches(plain.getFirst().getItem(),new ItemStack(IntegrationContent.KILN_ITEM.get()))
                    &&!PackedWorkshop.isPacked(plain.getFirst().getItem())&&plain.getFirst().getItem().getMaxStackSize()>1
                    &&experience(l,at)==2&&inv.countItem(IntegrationContent.LINER.get())==1,"second reset or hand break duplicated resources or failed to canonicalize the blank item");
            h.succeed();
        });
    }
}
