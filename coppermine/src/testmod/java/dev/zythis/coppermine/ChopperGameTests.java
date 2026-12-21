package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ChopperGameTests {
    @GameTest(template="test_room",timeoutTicks=60)
    public static void pilotOwnsThrottleAndHullReturnsOnce(GameTestHelper h){
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,3,4));
        var craft=ChopperContent.TYPE.get().create(level);
        craft.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        level.addFreshEntity(craft);
        var pilot=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"FlightTest"));
        var other=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"Bystander"));
        // Workshop fixtures crouch to inspect a station. The pilot stands before boarding.
        pilot.setShiftKeyDown(false);
        var stick=ClockworkChopper.RISE|ClockworkChopper.SHIFT_GEAR;
        h.assertTrue(pilot.startRiding(craft),"pilot could not board");
        craft.acceptControls(other,stick);
        h.assertTrue(craft.gear()==0,"bystander changed the governor");
        craft.acceptControls(pilot,stick);
        craft.acceptControls(pilot,stick);
        h.assertTrue(craft.gear()==1,"held governor switch should shift once");
        h.runAfterDelay(8,()->{
            h.assertTrue(craft.getY()>at.getY()+.65,"powered lift did not climb");
            pilot.stopRiding();
            craft.acceptControls(pilot,stick);
            h.assertTrue(craft.gear()==1,"dismounted pilot changed gear");
            var restored=ChopperContent.TYPE.get().create(level);
            restored.load(craft.saveWithoutId(new CompoundTag()));
            h.assertTrue(restored.gear()==1&&!restored.isVehicle(),"restored craft lost gear or kept phantom input");
            var bounds=craft.getBoundingBox().inflate(2);
            craft.hurt(level.damageSources().playerAttack(pilot),10);
            long hulls=level.getEntitiesOfClass(ItemEntity.class,bounds).stream()
                .filter(e->e.getItem().is(ChopperContent.ITEM.get())).count();
            h.assertTrue(craft.isRemoved()&&hulls==1,"dismantling should return exactly one hull");
            h.succeed();
        });
    }
    private ChopperGameTests(){}
}
