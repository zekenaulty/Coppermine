package dev.zythis.coppermine;

import dev.ftb.mods.ftbultimine.FTBUltimine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class HarvestSkillGameTests {
    private static ServerPlayer harvester(GameTestHelper h,BlockPos a){
        var p=RollCrusherGameTests.actor(h.getLevel());
        var wire=p.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
            net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound){}
        };
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setPos(a.getX()+.5,a.getY(),a.getZ()+2.5);
        return p;
    }

    @GameTest(template="test_room")
    public static void felledTreesYieldLogsSticksApplesAndRejectPlacedTimber(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=harvester(h,a);
        l.setBlockAndUpdate(a,Blocks.OAK_LOG.defaultBlockState());p.gameMode.destroyBlock(a);
        h.assertTrue(HarvestSkill.marks(p)==2,"grown log did not award two harvest marks");
        l.setBlockAndUpdate(a,Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,false));
        p.gameMode.destroyBlock(a);
        h.assertTrue(HarvestSkill.marks(p)==3,"natural leaves did not award one harvest mark");
        l.setBlockAndUpdate(a,Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true));
        p.gameMode.destroyBlock(a);
        h.assertTrue(HarvestSkill.marks(p)==3,"player-persistent leaves awarded a harvest mark");

        l.setBlockAndUpdate(a.below(),Blocks.DIRT.defaultBlockState());
        for(Item block:new Item[]{Items.OAK_LOG,Items.MELON,Items.SHORT_GRASS,Items.TALL_GRASS}){
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(block));
            var hit=new BlockHitResult(Vec3.atCenterOf(a.below()).add(0,.5,0),Direction.UP,a.below(),false);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
            BlockPos target=block==Items.TALL_GRASS?a.above():a;
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            p.gameMode.destroyBlock(target);
            if(!l.isEmptyBlock(a))l.setBlockAndUpdate(a,Blocks.AIR.defaultBlockState());
            h.assertTrue(HarvestSkill.marks(p)==3,"recycled placed "+block+" for harvest marks");
        }

        // Planting a sapling on a previously used spot and growing a tree must award marks cleanly.
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.OAK_SAPLING));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(a.below()).add(0,.5,0),Direction.UP,a.below(),false));
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
        Copperline.child(Copperline.data(p),"Harvest").putInt("Dry",20);
        Copperline.child(Copperline.data(p),"Harvest").remove("LastStroke");
        l.setBlockAndUpdate(a,Blocks.BIRCH_LOG.defaultBlockState());
        p.gameMode.destroyBlock(a);
        var inv=p.getInventory();
        int bonusTimber=inv.countItem(Items.BIRCH_LOG)+inv.countItem(Items.STICK)+inv.countItem(Items.APPLE);
        h.assertTrue(HarvestSkill.marks(p)==5&&p.totalExperience>=6&&bonusTimber>=2,"tree harvest find or XP missing");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void ripeCropsAndWildGrassYieldExtraProduceAndSeeds(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=harvester(h,a);
        l.setBlockAndUpdate(a.below(),Blocks.FARMLAND.defaultBlockState());
        l.setBlockAndUpdate(a,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,0));
        p.gameMode.destroyBlock(a);
        l.setBlockAndUpdate(a,Blocks.CARROTS.defaultBlockState().setValue(CarrotBlock.AGE,4));
        p.gameMode.destroyBlock(a);
        h.assertTrue(HarvestSkill.marks(p)==0,"unripe crops awarded harvest marks");

        var d=Copperline.child(Copperline.data(p),"Harvest");
        d.putInt("Dry",9);
        l.setBlockAndUpdate(a,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
        p.gameMode.destroyBlock(a);
        var inv=p.getInventory();
        h.assertTrue(HarvestSkill.marks(p)==2&&inv.countItem(Items.WHEAT)>=1&&inv.countItem(Items.WHEAT_SEEDS)>=2&&p.totalExperience>=6,
            "ripe wheat find did not award extra wheat, seeds and XP");

        d.putInt("Dry",20);d.remove("LastStroke");
        l.setBlockAndUpdate(a,Blocks.CARROTS.defaultBlockState().setValue(CarrotBlock.AGE,7));
        p.gameMode.destroyBlock(a);
        h.assertTrue(HarvestSkill.marks(p)==4&&inv.countItem(Items.CARROT)>=2,"ripe carrot find missing");

        d.putInt("Dry",20);d.remove("LastStroke");
        l.setBlockAndUpdate(a.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(a,Blocks.SHORT_GRASS.defaultBlockState());
        p.gameMode.destroyBlock(a);
        h.assertTrue(HarvestSkill.marks(p)==5&&inv.countItem(Items.WHEAT_SEEDS)>=4,"wild grass find missing");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void rightClickAndUltimineCropHarvestingCreditSkillAndCommands(GameTestHelper h) throws Exception {
        var l=h.getLevel();var first=h.absolutePos(new BlockPos(2,15,3));var p=harvester(h,first);
        l.setBlockAndUpdate(first.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(first,Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,2));
        var berryHit=new BlockHitResult(Vec3.atCenterOf(first),Direction.UP,first,false);
        p.gameMode.useItemOn(p,l,ItemStack.EMPTY,InteractionHand.MAIN_HAND,berryHit);
        h.assertTrue(l.getBlockState(first).getValue(SweetBerryBushBlock.AGE)==1&&HarvestSkill.marks(p)==1,
            "vanilla right-click berry harvest did not credit harvest skill");

        for(int i=0;i<4;i++){
            l.setBlockAndUpdate(first.east(i).below(),Blocks.FARMLAND.defaultBlockState());
            l.setBlockAndUpdate(first.east(i),Blocks.CARROTS.defaultBlockState().setValue(CarrotBlock.AGE,7));
        }
        p.setPos(first.getX()+.5,first.getY()+1.05,first.getZ()+.5);
        p.setXRot(90);p.setYRot(0);
        var d=Copperline.child(Copperline.data(p),"Harvest");
        d.putInt("Dry",20);d.remove("LastStroke");
        var ultimine=FTBUltimine.getInstance();
        ultimine.setKeyPressed(p,true);
        try{
            p.gameMode.useItemOn(p,l,ItemStack.EMPTY,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(first),Direction.UP,first,false));
        }finally{ultimine.setKeyPressed(p,false);}
        for(int i=0;i<4;i++)h.assertTrue(l.getBlockState(first.east(i)).getValue(CarrotBlock.AGE)==0,"Ultimine right-click left ripe carrot "+i);
        h.assertTrue(HarvestSkill.marks(p)==9&&p.getInventory().countItem(Items.CARROT)>=2,"Ultimine right-click crop batch did not credit marks and bonus carrots");

        var cmd=l.getServer().getCommands().getDispatcher();
        var src=p.createCommandSourceStack().withPermission(0);
        h.assertTrue(cmd.execute("coppermine harvest",src)==1&&cmd.execute("coppermine skills summary",src)==1,"harvest or skills command failed");
        h.succeed();
    }
}
