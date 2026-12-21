package dev.zythis.coppermine;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import dev.zythis.coppermine.qa.BrassCourtyard;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class BrassFoundryYardGameTests {
    @GameTest(template="test_room",timeoutTicks=600)
    public static void twoOrdinaryIngotsBecomeBrassAndTwoFilteredFunnels(GameTestHelper h){
        var l=h.getLevel();var o=h.absolutePos(new BlockPos(0,41,0));var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"BrassFoundry"));
        p.setShiftKeyDown(false);p.setPos(o.getX()+8.5,o.getY()+1,o.getZ()+5.5);
        BrassCourtyard.build(l,o);var shelf=(Container)l.getBlockEntity(o.offset(8,1,4));
        h.assertTrue(shelf.isEmpty()&&!BrassCourtyard.finish(l,o,p),"unfinished charge supplied brass or funnels");
        h.startSequence().thenWaitUntil(()->h.assertTrue(BrassCourtyard.finish(l,o,p),BrassCourtyard.inspect(l,o)))
        .thenExecute(()->{
            var text=BrassCourtyard.inspect(l,o);
            h.assertTrue(text.contains("outBrass=0")&&text.contains("inCopper=0,inZinc=0")&&text.contains("sample(brass=1,funnels=2)")&&BrassCourtyard.finish(l,o,p),"wrong final payment or non-idempotent finish: "+text);
            com.mojang.logging.LogUtils.getLogger().info("BRASS_FOUNDRY first batch: {}",text);
        }).thenSucceed();
    }
}
