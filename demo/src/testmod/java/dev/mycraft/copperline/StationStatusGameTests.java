package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class StationStatusGameTests {
    @GameTest(template="test_room", timeoutTicks=100)
    public static void stationExplainsItsCurrentService(GameTestHelper h) {
        var l=h.getLevel();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"TimetableReader"));
        var d=Copperline.data(p);
        var far=new BlockPos(450003,80,450003);
        // Set up saved milestones here. The route and passenger tests earn the milestones separately.
        d.putLong("home",h.absolutePos(new BlockPos(1,2,1)).asLong());
        h.assertTrue(Journal.service(p).contains("96 horizontal blocks"),"single address did not suggest surveying");
        d.putLong("field",far.asLong());
        h.assertTrue(Journal.service(p).contains("kiln"),"two addresses skipped the kiln");
        Copperline.record(p,Copperline.AGE);
        h.assertTrue(Journal.service(p).contains("Freight is closed") && Journal.service(p).contains("press"),"untuned stations imply active freight");
        Copperline.record(p,Copperline.PRESS);
        h.assertTrue(Journal.service(p).contains("both signed stations"),"no route from press to tuning");
        d.putBoolean("attuned",true); Copperline.record(p,Copperline.TUNED);
        h.assertTrue(Journal.service(p).contains("first occupied slot"),"new freight service has no dispatch directions");
        h.assertTrue(!Postmark.loaded(l,far) && Journal.stationStatus(p,"home").contains("far chunk is unloaded")
                && !Postmark.loaded(l,far),"station inspection loaded a remote chunk or missed its status");
        d.putString("firstDirection","field");
        Copperline.record(p,Copperline.DELIVERY);
        h.assertTrue(Journal.service(p).contains("from the home barrel to the field"),"return directions ignored the first dispatch");
        Copperline.record(p,Copperline.RETURN_FREIGHT);
        h.assertTrue(Journal.service(p).contains("one sheet of paper"),"earned passenger service has no boarding instructions");
        h.succeed();
    }
}
