package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MiningTradeGameTests {
    private static ServerPlayer miner(GameTestHelper h,BlockPos a){
        var p=RollCrusherGameTests.actor(h.getLevel());
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setPos(a.getX()+.5,a.getY(),a.getZ()+2.5);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));return p;
    }
    @GameTest(template="test_room")
    public static void onlyHarvestedRockCountsAndPlacedOreCannotBeRecycled(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=miner(h,a);
        l.setBlockAndUpdate(a,Blocks.IRON_ORE.defaultBlockState());p.gameMode.destroyBlock(a);
        h.assertTrue(MiningSkill.marks(p)==3,"harvested iron ore did not award three marks");
        l.setBlockAndUpdate(a.below(),Blocks.STONE.defaultBlockState());
        for(Item block:new Item[]{Items.IRON_ORE,Items.COBBLESTONE}){
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(block));
            var hit=new BlockHitResult(Vec3.atCenterOf(a.below()).add(0,.5,0),Direction.UP,a.below(),false);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
            h.assertTrue(l.getBlockState(a).getBlock().asItem()==block,"fixture did not place block");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));p.gameMode.destroyBlock(a);
            h.assertTrue(MiningSkill.marks(p)==3,"redeemed placed material as a new deposit");
        }
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WOODEN_PICKAXE));
        l.setBlockAndUpdate(a,Blocks.DIAMOND_ORE.defaultBlockState());p.gameMode.destroyBlock(a);
        l.setBlockAndUpdate(a,Blocks.CRAFTING_TABLE.defaultBlockState());p.gameMode.destroyBlock(a);
        h.assertTrue(MiningSkill.marks(p)==3,"wrong tool or bench earned a mining mark");
        l.setBlockAndUpdate(a,Blocks.COBBLESTONE.defaultBlockState());p.gameMode.destroyBlock(a);
        h.assertTrue(MiningSkill.marks(p)==4,"fresh generator rock in previously used cell blocked");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void orePocketMatchesRealProductOnceDespiteFortuneAndRejectsSilk(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();
        var fortune=miner(h,a);var silk=miner(h,a);
        var ench=l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        fortune.getMainHandItem().enchant(ench.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE),3);
        silk.getMainHandItem().enchant(ench.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH),1);
        for(var p:java.util.List.of(fortune,silk)){
            Copperline.child(Copperline.data(p),"Mining").putInt("Dry",11);
            l.setBlockAndUpdate(a,Blocks.IRON_ORE.defaultBlockState());p.gameMode.destroyBlock(a);
            h.assertTrue(MiningSkill.marks(p)==3 && p.totalExperience>=6,"forced first pocket did not pay");
        }
        // Vanilla drops are on the ground. Only the pocket sample goes straight to the player's inventory.
        h.assertTrue(fortune.getInventory().countItem(Items.RAW_IRON)==1,"bonus iron was missing or multiplied by Fortune");
        h.assertTrue(silk.getInventory().countItem(Items.RAW_IRON)==0,"Silk Touch generated bonus raw ore");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void pistonMovesPlacedRockMarkerAndFreesGeneratorCell(GameTestHelper h){
        var base=h.absolutePos(new BlockPos(2,15,2));var a=base.east();var l=h.getLevel();var p=miner(h,a);
        l.setBlockAndUpdate(base,Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.DirectionalBlock.FACING,Direction.EAST));
        l.setBlockAndUpdate(a.below(),Blocks.STONE.defaultBlockState());
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COBBLESTONE));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(a.below()).add(0,.5,0),Direction.UP,a.below(),false));
        h.assertTrue(l.getBlockState(a).is(Blocks.COBBLESTONE),"piston's test stone was not placed");
        l.setBlockAndUpdate(base.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.startSequence().thenWaitUntil(()->h.assertTrue(l.getBlockState(a.east()).is(Blocks.COBBLESTONE),"piston hasn't moved the stone"))
          .thenExecute(()->{
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));p.gameMode.destroyBlock(a.east());
            h.assertTrue(MiningSkill.marks(p)==0,"piston laundered placed cobble");
            l.setBlockAndUpdate(base.west(),Blocks.AIR.defaultBlockState());
          }).thenWaitUntil(()->h.assertTrue(l.isEmptyBlock(a),"piston hasn't retracted"))
          .thenExecute(()->{
            l.setBlockAndUpdate(a,Blocks.COBBLESTONE.defaultBlockState());p.gameMode.destroyBlock(a);
            h.assertTrue(MiningSkill.marks(p)==1,"piston left a marker over the emptied generator site");
          }).thenSucceed();
    }
    @GameTest(template="test_room")
    public static void firstTwelveStrokesYieldPocketAndSpendableXp(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=miner(h,a);var seq=h.startSequence();
        for(int i=0;i<12;i++)seq.thenExecuteAfter(1,()->{
            l.setBlockAndUpdate(a,Blocks.COBBLESTONE.defaultBlockState());p.gameMode.destroyBlock(a);
        });
        seq.thenExecute(()->{
            var inv=p.getInventory();
            h.assertTrue(MiningSkill.marks(p)==12&&p.totalExperience>=6,"first pocket or spendable XP missing");
            int supplies=inv.countItem(Items.COAL)+inv.countItem(Items.ANDESITE)+inv.countItem(Items.FLINT)
                +inv.countItem(Items.IRON_NUGGET)+inv.countItem(com.simibubi.create.AllItems.COPPER_NUGGET.get())
                +inv.countItem(com.simibubi.create.AllItems.ZINC_NUGGET.get());
            h.assertTrue(supplies>=3,"boosted early pocket supplies missing");
        }).thenSucceed();
    }
    @GameTest(template="test_room")
    public static void miningPreservesTenRanksAndAddsCommissionMastery(GameTestHelper h) throws Exception {
        var a=h.absolutePos(new BlockPos(2,15,2));var l=h.getLevel();var p=miner(h,a);
        h.assertTrue(MiningSkill.maxRank()==40&&MiningSkill.rank(0)==1&&MiningSkill.rank(1024)==5&&MiningSkill.rank(24576)==10
            &&MiningSkill.rank(124500)==20&&MiningSkill.rank(624500)==40,"trade rank thresholds mismatch");
        var d=Copperline.child(Copperline.data(p),"Mining");
        d.putLong("Marks",24576);d.putBoolean("Found",true);d.putInt("Dry",11);
        l.setBlockAndUpdate(a,Blocks.DIAMOND_ORE.defaultBlockState());p.gameMode.destroyBlock(a);
        h.assertTrue(MiningSkill.rank(p)==10&&p.totalExperience>=25,"rank-10 pocket XP did not scale");
        h.assertTrue(p.getInventory().countItem(Items.DIAMOND)==2,"rank-10 diamond pocket did not yield two bonus diamonds");
        var cmd=l.getServer().getCommands().getDispatcher();
        h.assertTrue(cmd.execute("coppermine mining",p.createCommandSourceStack().withPermission(0))==1,"mining ledger command failed");
        h.succeed();
    }
}
