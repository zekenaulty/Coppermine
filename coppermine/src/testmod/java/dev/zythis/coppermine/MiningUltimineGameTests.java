package dev.zythis.coppermine;

import dev.ftb.mods.ftbultimine.FTBUltimine;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MiningUltimineGameTests {
    @GameTest(template="test_room")
    public static void quarryWitnessesPayVanillaExperienceOncePerPlayer(GameTestHelper h){
        var p=RollCrusherGameTests.actor(h.getLevel());
        var ids=new String[]{"quarry/first_hand_sift","quarry/mill_trial","quarry/roll_trial"};
        int[] totals={4,16,36};
        for(int i=0;i<ids.length;i++){
            Copperline.record(p,ids[i]);
            Copperline.record(p,ids[i]);
            h.assertTrue(MiningShop.points(p)==totals[i],"repeat quarry witness paid the wrong XP for "+ids[i]);
        }
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void oneUltimineSwingCreditsTheWholeVeinExactlyOnce(GameTestHelper h){
        var l=h.getLevel();
        var p=RollCrusherGameTests.actor(l);
        // The vein is mined on the server. Its shape/HUD packets have no client in this test.
        var wire=p.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
            net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound){}
        };
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        var first=h.absolutePos(new BlockPos(2,15,3));
        for(int i=0;i<4;i++)l.setBlockAndUpdate(first.east(i),Blocks.IRON_ORE.defaultBlockState());
        p.setPos(first.getX()+.5,first.getY()+1.05,first.getZ()+.5);
        p.setXRot(90);p.setYRot(0);
        long before=MiningSkill.marks(p);
        var ultimine=FTBUltimine.getInstance();
        ultimine.setKeyPressed(p,true);
        try{
            // One ordinary player break; FTB's registered handler must do the other three.
            p.gameMode.destroyBlock(first);
        }finally{ultimine.setKeyPressed(p,false);}
        for(int i=0;i<4;i++)h.assertTrue(l.isEmptyBlock(first.east(i)),"Ultimine left vein block "+i);
        h.assertTrue(MiningSkill.marks(p)-before==12,"expected 3 mining marks per ore, got "+(MiningSkill.marks(p)-before));
        h.succeed();
    }
}
