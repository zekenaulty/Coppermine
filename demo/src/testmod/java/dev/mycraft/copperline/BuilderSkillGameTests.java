package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class BuilderSkillGameTests {
    private static ServerPlayer builder(GameTestHelper h,BlockPos a){
        var p=RollCrusherGameTests.actor(h.getLevel());
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setPos(a.getX()+.5,a.getY(),a.getZ()+1.5);
        return p;
    }

    private static void turnCrank(ServerPlayer p,BlockPos pos,InteractionHand hand){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getItemInHand(hand),hand,
            new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void handCrankingAwardsBuilderPracticeWhileHeldAndInReverse(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=builder(h,a);
        for(var pos:new BlockPos[]{a,a.east()}){
            l.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(pos,AllBlocks.HAND_CRANK.getDefaultState());
        }
        Copperline.child(Copperline.data(p),"Building").putInt("Dry",9);
        turnCrank(p,a,InteractionHand.MAIN_HAND);
        h.assertTrue(BuilderSkill.marks(p)==1&&p.totalExperience>=6,
            "successful hand crank did not award builder practice and an earned workshop dividend");
        // Simulate the held-use repeat cadence, including an offhand/different-crank attempt.
        for(int delay=4;delay<=16;delay+=4)h.runAfterDelay(delay,()->{
            turnCrank(p,a,InteractionHand.MAIN_HAND);
            turnCrank(p,a.east(),InteractionHand.OFF_HAND);
            h.assertTrue(BuilderSkill.marks(p)==1,"held use or switching hands/cranks bypassed the shared interval");
        });
        h.runAfterDelay(20,()->{
            p.setShiftKeyDown(true);
            turnCrank(p,a,InteractionHand.MAIN_HAND);
            var crank=(HandCrankBlockEntity)l.getBlockEntity(a);
            h.assertTrue(crank.inUse>0&&crank.backwards&&BuilderSkill.marks(p)==2,
                "continued cranking in reverse did not earn the next second of builder practice");
            p.setShiftKeyDown(false);
        });
        h.runAfterDelay(42,()->{
            h.assertTrue(BuilderSkill.marks(p)==2,"an idle crank continued to award builder practice");
            h.succeed();
        });
    }

    @GameTest(template="test_room")
    public static void canceledOrIneligibleCrankUseDoesNotAwardBuilderPractice(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=builder(h,a);
        l.setBlockAndUpdate(a.below(),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(a,AllBlocks.HAND_CRANK.getDefaultState());
        boolean[] canceled={false};
        Consumer<PlayerInteractEvent.RightClickBlock> cancel=e->{
            if(e.getEntity()!=p)return;
            canceled[0]=true;
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,cancel);
        try{turnCrank(p,a,InteractionHand.MAIN_HAND);}
        finally{NeoForge.EVENT_BUS.unregister(cancel);}
        var crank=(HandCrankBlockEntity)l.getBlockEntity(a);
        h.assertTrue(canceled[0],"crank interaction did not reach the cancellation listener");
        h.assertTrue(BuilderSkill.marks(p)==0&&crank.inUse==0,
            "canceled crank interaction earned practice or turned the crank: marks="+BuilderSkill.marks(p)+", inUse="+crank.inUse);
        p.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        turnCrank(p,a,InteractionHand.MAIN_HAND);
        h.assertTrue(BuilderSkill.marks(p)==0,"creative cranking earned builder practice");
        p.gameMode.changeGameModeForPlayer(GameType.SPECTATOR);
        turnCrank(p,a,InteractionHand.MAIN_HAND);
        h.assertTrue(BuilderSkill.marks(p)==0,"spectator interaction earned builder practice");
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        turnCrank(p,a,InteractionHand.MAIN_HAND);
        h.assertTrue(BuilderSkill.marks(p)==1,"ineligible attempts consumed the survival player's first credit");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void craftingAndProjectTableWorkAwardMarksDividendsAndRejectReversibleLoops(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var p=b.p;
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        var l=h.getLevel();var benchPos=b.at.east(2);
        l.setBlockAndUpdate(benchPos,Blocks.CRAFTING_TABLE.defaultBlockState());

        // 1. Reversible unpacking (1 Iron Block -> 9 Ingots) and 9-identical compression (9 Nuggets -> 1 Ingot) must earn 0 marks.
        var vanilla=new CraftingMenu(10,p.getInventory(),ContainerLevelAccess.create(l,benchPos));
        p.containerMenu=vanilla;
        vanilla.getSlot(1).set(new ItemStack(Items.IRON_BLOCK));vanilla.broadcastChanges();
        vanilla.clicked(0,0,ClickType.PICKUP,p);vanilla.setCarried(ItemStack.EMPTY);
        for(int i=1;i<=9;i++)vanilla.getSlot(i).set(new ItemStack(Items.IRON_NUGGET));
        vanilla.broadcastChanges();vanilla.clicked(0,0,ClickType.PICKUP,p);vanilla.setCarried(ItemStack.EMPTY);
        h.assertTrue(BuilderSkill.marks(p)==0,"reversible storage crafting awarded builder marks");

        // 2. Ordinary crafting of a Furnace (8 cobble -> 1 furnace) earns 3 mechanism marks.
        int[] ring={1,2,3,4,6,7,8,9};
        for(int s:ring)vanilla.getSlot(s).set(new ItemStack(Items.COBBLESTONE));
        vanilla.broadcastChanges();vanilla.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(vanilla.getCarried().is(Items.FURNACE)&&BuilderSkill.marks(p)==3,"vanilla mechanism craft marks mismatch");
        vanilla.setCarried(ItemStack.EMPTY);

        // 3. Project Table crafting earns +1 unpinned bonus and +2 pinned bonus, and forces a Bench Dividend at Dry=9.
        var m=b.open(p);
        b.item(1,Items.COAL,1);b.item(4,Items.STICK,1);b.sync(m);
        b.normal(m,p);m.setCarried(ItemStack.EMPTY);
        // Torch craft on unpinned Project Table = 1 base + 1 bench bonus = 2 marks (total 5).
        h.assertTrue(BuilderSkill.marks(p)==5,"unpinned Project Table craft did not add bench bonus");

        b.item(1,Items.COAL,1);b.item(4,Items.STICK,1);b.pin(m);
        t.depositDrawer(9,new ItemStack(Items.COAL,4),false);
        t.depositDrawer(10,new ItemStack(Items.STICK,4),false);
        b.sync(m);
        var d=Copperline.child(Copperline.data(p),"Building");
        d.putInt("Dry",20);d.remove("LastStroke");
        int xpBefore=p.totalExperience;
        b.normal(m,p);m.setCarried(ItemStack.EMPTY);
        // Pinned torch craft = 1 base + 2 pinned bonus = 3 marks + 12 milestone marks from first field/project_table = +15 (total 20)!
        h.assertTrue(BuilderSkill.marks(p)==20&&p.totalExperience>=xpBefore+9,"pinned Project Table craft dividend or milestone missing");

        // 4. Fitting a Barrel Drawer onto the Project Table awards +6 workshop upgrade marks.
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        p.setShiftKeyDown(true);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(b.at),Direction.UP,b.at,false));
        p.setShiftKeyDown(false);
        h.assertTrue(t.drawerSlots()==54&&BuilderSkill.marks(p)==26,"fitting a Barrel Drawer did not award builder marks");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void buildingPlacementCreditsNetStructuresAndBlocksPlaceBreakRecycling(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=builder(h,a);
        l.setBlockAndUpdate(a.below(),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(a.east().below(),Blocks.STONE.defaultBlockState());

        // Placing a Create machine awards 3 marks and must never hijack the emptied main hand when a dividend fires.
        Copperline.child(Copperline.data(p),"Building").putInt("Dry",9);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(AllBlocks.MECHANICAL_PRESS.asItem(),1));
        var hitA=new BlockHitResult(Vec3.atCenterOf(a.below()).add(0,.5,0),Direction.UP,a.below(),false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hitA);
        h.assertTrue(BuilderSkill.marks(p)==3&&p.getMainHandItem().isEmpty()&&p.totalExperience>=6,
            "machine placement failed to award marks/dividend or hijacked empty main hand");

        // Dismantling that machine records reclaim debt so re-placing it elsewhere yields 0 recycled marks.
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        p.gameMode.destroyBlock(a);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(AllBlocks.MECHANICAL_PRESS.asItem(),1));
        var hitEast=new BlockHitResult(Vec3.atCenterOf(a.east().below()).add(0,.5,0),Direction.UP,a.east().below(),false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hitEast);
        h.assertTrue(BuilderSkill.marks(p)==3,"re-placing a dismantled machine recycled builder marks");

        // Net new architectural placement resumes earning marks cleanly.
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STONE_BRICKS,2));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hitA);
        h.assertTrue(BuilderSkill.marks(p)==4,"new architectural block after clearing debt did not earn a mark");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void machineMilestonesCommandsAndSkillShopGatesWork(GameTestHelper h) throws Exception {
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=builder(h,a);
        Copperline.record(p,Copperline.KILN);
        Copperline.record(p,Copperline.KILN);
        h.assertTrue(BuilderSkill.marks(p)==16&&p.totalExperience==10,"kiln milestone did not pay 16 marks and 10 XP once");

        var cmd=l.getServer().getCommands().getDispatcher();
        var src=p.createCommandSourceStack().withPermission(0);
        h.assertTrue(cmd.execute("copperline build",src)==1&&cmd.execute("copperline craft",src)==1
            &&cmd.execute("copperline skills summary",src)==1,"builder/skills commands failed");

        p.giveExperiencePoints(200);
        h.assertTrue(cmd.execute("copperline shop buy alloy",src)==0
            &&cmd.execute("copperline shop buy drawer",src)==0
            &&cmd.execute("copperline shop buy saw",src)==0,"locked skill shop parcels bypassed rank gates");

        Copperline.child(Copperline.data(p),"Building").putLong("Marks",384); // Rank 4 Tinker
        long before=MiningShop.points(p);
        h.assertTrue(cmd.execute("copperline shop buy alloy",src)==1
            &&cmd.execute("copperline shop buy drawer",src)==1
            &&cmd.execute("copperline shop buy saw",src)==1,"Rank 4 Tinker could not buy alloy, drawer and saw");
        h.assertTrue(MiningShop.points(p)==before-20-24-48
            &&p.getInventory().countItem(AllItems.ANDESITE_ALLOY.get())>=4
            &&p.getInventory().countItem(ProjectTableContent.BARREL_DRAWER.get())>=1
            &&p.getInventory().countItem(AllBlocks.MECHANICAL_SAW.asItem())==1,"purchased shop items or XP balance wrong");
        h.succeed();
    }
}
