package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import invtweaks.util.Sorting;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class IntegratedKilnGameTests {
    static IntegratedKilnEntity kiln(GameTestHelper h,BlockPos rel){
        h.setBlock(rel,IntegrationContent.KILN.get());return (IntegratedKilnEntity)h.getLevel().getBlockEntity(h.absolutePos(rel));
    }
    static int at(int bank,int pos){return IntegratedKilnEntity.baySlot(bank,pos);}
    static int count(IntegratedKilnEntity k,int bank,Item item){int n=0;for(int i=0;i<k.capacity();i++){var s=k.getItem(at(bank,i));if(s.is(item))n+=s.getCount();}return n;}
    static ServerPlayer actor(GameTestHelper h,BlockPos at){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"KilnTester"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);return p;
    }
    static void fit(ServerPlayer p,BlockPos pos){
        p.setShiftKeyDown(true);var h=InteractionHand.MAIN_HAND;
        p.gameMode.useItemOn(p,p.serverLevel(),p.getItemInHand(h),h,new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false));
    }
    @GameTest(template="test_room",timeoutTicks=100)
    public static void partialPagesCannotAliasAdjacentBays(GameTestHelper h){
        var k=kiln(h,new BlockPos(3,3,3));var p=actor(h,k.getBlockPos());var m=new IntegratedKilnMenu(2,p.getInventory(),k);p.containerMenu=m;
        Item[] stock={Items.RAW_IRON,Items.COAL,Items.IRON_INGOT};
        for(int capacity:new int[]{32,59}){
            if(capacity==59)k.installLiner();
            for(int bank=0;bank<3;bank++){k.setItem(at(bank,0),new ItemStack(stock[bank],4+bank));k.setItem(at(bank,capacity-1),new ItemStack(stock[bank],10+bank));}
            for(int bank=0;bank<3;bank++){
                m.clickMenuButton(p,bank);
                for(int page=1;page<(capacity+26)/27;page++)m.clickMenuButton(p,3);
                h.assertTrue(m.capacity()==capacity&&m.getSlot(7).getItem().is(stock[bank])&&m.getSlot(7).getItem().getCount()==10+bank,
                        "last real slot of bay "+bank+" missing at "+capacity);
                h.assertTrue(m.getSlot(7).isActive()&&!m.getSlot(8).isActive()&&m.getSlot(8).getItem().isEmpty(),"partial page exposed sixth cell");
                m.setCarried(new ItemStack(Items.STICK));m.clicked(8,0,ClickType.PICKUP,p);
                h.assertTrue(m.getCarried().is(Items.STICK)&&m.quickMoveStack(p,8).isEmpty(),"disabled cell accepted a cursor operation");
                m.getSlot(8).set(new ItemStack(Items.DIAMOND)); // A direct slot write must also be harmless.
                h.assertTrue(k.countItem(Items.DIAMOND)==0,"disabled cell aliased an adjacent bank or uninstalled cell");
                m.setCarried(ItemStack.EMPTY);m.clickMenuButton(p,3);h.assertTrue(m.page()==0,"page cycle did not wrap");
                for(int b=0;b<3;b++)h.assertTrue(k.getItem(at(b,0)).getCount()==4+b,"next bank was overwritten");
            }
        }
        var copied=(IntegratedKilnEntity)BlockEntity.loadStatic(k.getBlockPos(),k.getBlockState(),k.saveWithFullMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertTrue(copied!=null&&copied.capacity()==59&&copied.getItem(at(2,58)).getCount()==12,"highest signed-byte inventory index did not persist");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=100)
    public static void comparatorMeasuresOnlyInstalledBins(GameTestHelper h){
        var k=kiln(h,new BlockPos(3,3,3));var level=h.getLevel();var pos=k.getBlockPos();
        java.util.function.IntSupplier signal=()->level.getBlockState(pos).getAnalogOutputSignal(level,pos);
        k.setItem(2,new ItemStack(Items.STONE,64));
        h.assertTrue(signal.getAsInt()==0,"transient furnace result counted as stored reserves");
        Item[] stock={Items.COBBLESTONE,Items.COAL,Items.STONE};
        for(int b=0;b<3;b++)for(int i=0;i<32;i++)k.setItem(at(b,i),new ItemStack(stock[b],64));
        h.assertTrue(signal.getAsInt()==15,"full unlined reserves did not give comparator 15");
        k.installLiner();h.assertTrue(signal.getAsInt()==8,"unchanged stock did not give the expanded reserve fraction");
        for(int b=0;b<3;b++)for(int i=32;i<59;i++)k.setItem(at(b,i),new ItemStack(stock[b],64));
        h.assertTrue(signal.getAsInt()==15,"full expanded reserves did not give comparator 15");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=480)
    public static void singleLaneMatchesVanillaWithShortFuels(GameTestHelper h){
        var plain=kiln(h,new BlockPos(2,3,2));var lined=kiln(h,new BlockPos(4,3,2));
        var vpos=new BlockPos(6,3,2);h.setBlock(vpos,Blocks.FURNACE);
        var vanilla=(FurnaceBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(vpos));
        lined.installLiner(); for(var k:new IntegratedKilnEntity[]{plain,lined}){
            k.setItem(at(0,0),new ItemStack(Items.COBBLESTONE,2));k.setItem(at(1,0),new ItemStack(Items.STICK,4));
        }
        vanilla.setItem(0,new ItemStack(Items.COBBLESTONE,2));vanilla.setItem(1,new ItemStack(Items.STICK,4));
        h.runAtTickTime(140,()->{
            var state=vanilla.saveWithoutMetadata(h.getLevel().registryAccess());
            h.assertTrue(state.getInt("CookTime")>100&&state.getInt("CookTime")<200,"vanilla short-fuel control failed");
            h.assertTrue(plain.furnaceData(2)==state.getInt("CookTime")&&lined.furnaceData(2)==plain.furnaceData(2),
                    "liner added speed or short refuelling reset progress");
            var copied=(IntegratedKilnEntity)BlockEntity.loadStatic(lined.getBlockPos(),lined.getBlockState(),
                    lined.saveWithFullMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
            h.assertTrue(copied!=null&&copied.lined()&&copied.furnaceData(0)==lined.furnaceData(0)
                    &&copied.furnaceData(1)==lined.furnaceData(1)&&copied.furnaceData(2)==lined.furnaceData(2),"hot furnace state did not round-trip");
        });
        h.runAtTickTime(220,()->{
            h.assertTrue(vanilla.getItem(2).getCount()==1&&count(plain,2,Items.STONE)==1&&count(lined,2,Items.STONE)==1,
                    "different output from vanilla after the first 200-tick job");
        });
        h.runAtTickTime(430,()->{
            h.assertTrue(vanilla.getItem(2).getCount()==2&&count(plain,2,Items.STONE)==2&&count(lined,2,Items.STONE)==2,
                    "kiln duplicated, accelerated, or lost a smelt");
            h.assertTrue(plain.countItem(Items.STICK)==0&&lined.countItem(Items.STICK)==0&&vanilla.getItem(1).isEmpty(),"base fuel accounting changed");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=350)
    public static void backpressureLinerBucketsAndDrops(GameTestHelper h){
        var k=kiln(h,new BlockPos(3,3,3));var level=h.getLevel();var pos=k.getBlockPos();var p=actor(h,pos);
        for(int i=0;i<32;i++)k.setItem(at(2,i),new ItemStack(Items.COBBLESTONE,64));
        var top=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,Direction.UP);
        var side=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,Direction.EAST);
        var below=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,Direction.DOWN);
        h.assertTrue(top!=null&&side!=null&&below!=null&&top.getSlots()==32&&side.getSlots()==32,"missing or wrong base sided storage");
        h.assertTrue(top.insertItem(0,new ItemStack(Items.STICK),false).is(Items.STICK)
                &&side.insertItem(0,new ItemStack(Items.WET_SPONGE),false).is(Items.WET_SPONGE)
                &&below.insertItem(0,new ItemStack(Items.STONE),false).is(Items.STONE),"wrong face allowed insertion");
        h.assertTrue(top.insertItem(0,new ItemStack(Items.WET_SPONGE),false).isEmpty()
                &&side.insertItem(0,new ItemStack(Items.LAVA_BUCKET),false).isEmpty()
                &&top.extractItem(0,1,false).isEmpty()&&side.extractItem(0,1,false).isEmpty(),"sided feed or extraction broken");
        h.runAtTickTime(24,()->{
            h.assertTrue(k.furnaceData(0)==0&&count(k,0,Items.WET_SPONGE)==1&&count(k,1,Items.LAVA_BUCKET)==1
                    &&k.getItem(0).isEmpty(),"full output spent a charge or fuel");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(IntegrationContent.LINER.get(),2));
            p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            fit(p,pos);
            h.assertTrue(!p.mayBuild()&&!k.lined()&&p.getMainHandItem().getCount()==2,"read-only player installed or spent a liner");
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            fit(p,pos);fit(p,pos);
            h.assertTrue(k.capacity()==59&&p.getMainHandItem().getCount()==1&&top.getSlots()==59&&side.getSlots()==59,
                    "liner did not expand once or a previously acquired handler missed expansion");
            h.assertTrue(count(k,2,Items.COBBLESTONE)==32*64,"fitting a liner lost old stock");
            var menu=new IntegratedKilnMenu(3,p.getInventory(),k);p.containerMenu=menu;
            h.assertTrue(menu.clickMenuButton(p,2)&&menu.clickMenuButton(p,3)&&menu.clickMenuButton(p,3)&&menu.page()==2&&menu.bank()==2
                    &&menu.getSlot(3).getItem().isEmpty(),"expanded second page not accessible");
            h.assertTrue(Sorting.externalSlots(p,"unrelated.override").isEmpty(),"generic sorter can rearrange a furnace lane");
            k.setItem(at(0,58),new ItemStack(Items.RAW_GOLD,2));
            var copy=(IntegratedKilnEntity)BlockEntity.loadStatic(pos,k.getBlockState(),k.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
            h.assertTrue(copy!=null&&copy.lined()&&copy.getItem(at(0,58)).getCount()==2&&count(copy,2,Items.COBBLESTONE)==32*64,
                    "expanded reserve did not persist");
            k.setItem(at(0,58),ItemStack.EMPTY);
        });
        h.runAtTickTime(255,()->{
            h.assertTrue(count(k,2,Items.SPONGE)==1&&count(k,1,Items.WATER_BUCKET)==1&&k.countItem(Items.BUCKET)==0,
                    "wet sponge plus lava lost its vanilla water bucket");
            boolean reclaimed=false;
            for(int i=0;i<below.getSlots();i++)if(below.getStackInSlot(i).is(Items.WATER_BUCKET)){
                reclaimed=below.extractItem(i,1,false).is(Items.WATER_BUCKET);break;
            }
            h.assertTrue(reclaimed&&k.countItem(Items.WATER_BUCKET)==0,"bottom could not reclaim the spent container");
            // Leave a small, known stock to audit the packed survival drop.
            for(int i=0;i<32;i++)k.setItem(at(2,i),ItemStack.EMPTY);
            k.setItem(at(1,58),new ItemStack(Items.COAL,3));
            p.setShiftKeyDown(false);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(pos),"ordinary player could not break their lined kiln");
            int blocks=0,loose=0;
            for(var e:level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(1.5))){
                var s=e.getItem();
                if(s.is(IntegrationContent.KILN_ITEM.get())&&PackedWorkshop.isPacked(s))blocks+=s.getCount();
                else loose+=s.getCount();
            }
            h.assertTrue(blocks==1&&loose==0,"expected a single packed kiln without loose contents or fitting");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=580)
    public static void automationBanksXpUntilManualTake(GameTestHelper h){
        var k=kiln(h,new BlockPos(3,4,3));var pos=k.getBlockPos();var level=h.getLevel();var player=actor(h,pos);
        level.setBlockAndUpdate(pos.below(),Blocks.HOPPER.defaultBlockState());
        k.setItem(at(0,0),new ItemStack(Items.ANCIENT_DEBRIS,2));k.setItem(at(1,0),new ItemStack(Items.COAL));
        h.runAtTickTime(235,()->{
            var hopper=(net.minecraft.world.level.block.entity.HopperBlockEntity)level.getBlockEntity(pos.below());
            h.assertTrue(hopper.countItem(Items.NETHERITE_SCRAP)==1&&k.countItem(Items.NETHERITE_SCRAP)==0,"ordinary bottom hopper did not take first product");
            h.assertTrue(!k.saveWithoutMetadata(level.registryAccess()).getCompound("RecipesUsed").isEmpty(),"automatic extraction spent XP");
            level.setBlockAndUpdate(pos.below(),Blocks.AIR.defaultBlockState());
        });
        h.runAtTickTime(440,()->{
            var menu=new IntegratedKilnMenu(4,player.getInventory(),k);player.containerMenu=menu;
            menu.clickMenuButton(player,2);
            h.assertTrue(menu.getSlot(3).getItem().is(Items.NETHERITE_SCRAP),"second smelt missing from the output page");
            menu.clicked(3,0,ClickType.PICKUP,player);
            h.assertTrue(menu.getCarried().is(Items.NETHERITE_SCRAP)&&k.countItem(Items.NETHERITE_SCRAP)==0,"manual take failed");
            h.assertTrue(k.saveWithoutMetadata(level.registryAccess()).getCompound("RecipesUsed").isEmpty(),"manual take did not clear banked recipe awards");
            int xp=level.getEntitiesOfClass(ExperienceOrb.class,new AABB(player.blockPosition()).inflate(2)).stream().mapToInt(ExperienceOrb::getValue).sum();
            h.assertTrue(xp>=2,"manual result take did not emit the vanilla smelting XP");
            h.succeed();
        });
    }
}
