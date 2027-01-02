package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.GameType;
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
    private static ServerPlayer aboard(GameTestHelper h,String name,ItemStack gun){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(4,3,4));
        var craft=ChopperContent.TYPE.get().create(level);
        craft.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);level.addFreshEntity(craft);
        var pilot=(ServerPlayer)CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),name));
        pilot.setGameMode(GameType.SURVIVAL);pilot.setShiftKeyDown(false);pilot.setItemInHand(InteractionHand.MAIN_HAND,gun);
        h.assertTrue(pilot.startRiding(craft),"pilot could not board");
        return pilot;
    }
    /** One server tick of riding with crouch up or down, as the rider's input packet leaves it. */
    private static boolean rides(ServerPlayer pilot,boolean crouch){
        pilot.setShiftKeyDown(crouch);pilot.rideTick();
        return pilot.getVehicle() instanceof ClockworkChopper;
    }
    private static ItemStack doubleBarrel(GameTestHelper h,int rounds){
        var gun=ClockworkShotgunGameTests.fitted(h,ClockworkShotgunGameTests.shotgun(200),new ItemStack(FlintlockContent.DOUBLE_BARREL.get()));
        gun.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(java.util.Collections.nCopies(rounds,
                new ItemStack(FlintlockContent.CARTRIDGE.get()))));
        return gun;
    }
    @GameTest(template="test_room",batch="chopper_crouch")
    public static void crouchFiresBothBarrelsAboardAndStillClimbsOut(GameTestHelper h){
        var pilot=aboard(h,"CrouchPilot",doubleBarrel(h,2));
        var craft=pilot.getVehicle();var gun=pilot.getMainHandItem();
        // Hold, fire both and let go: still aboard.
        h.assertTrue(rides(pilot,true)&&rides(pilot,true),"crouching with a Double Barrel dismounted the pilot");
        h.assertTrue(pilot.isShiftKeyDown(),"the seat cleared the pilot's crouch");
        gun.use(h.getLevel(),pilot,InteractionHand.MAIN_HAND);
        h.assertTrue(!FlintlockPistol.loaded(pilot.getMainHandItem()),"a crouching pull aboard did not fire both barrels");
        h.assertTrue(rides(pilot,true)&&rides(pilot,false)&&rides(pilot,false),"firing both barrels ended in a dismount");
        // A press while the last shot still cools down is a mistimed pull, not a wish to leave.
        h.assertTrue(rides(pilot,true)&&rides(pilot,false),"a pull during the cooldown dropped the pilot");
        pilot.getCooldowns().removeCooldown(gun.getItem());
        // An empty gun with nothing to load is still a pull.
        h.assertTrue(rides(pilot,true),"crouch dismounted at once");
        pilot.getInventory().clearOrCountMatchingItems(s->s!=gun,-1,pilot.inventoryMenu.getCraftSlots());
        gun.use(h.getLevel(),pilot,InteractionHand.MAIN_HAND);
        h.assertTrue(rides(pilot,false),"an empty pull dropped the pilot");
        // Crouch alone climbs out on release.
        h.assertTrue(rides(pilot,true),"crouch dismounted before release");
        h.assertTrue(!rides(pilot,false),"letting go of crouch did not climb out");
        // Boarding again starts clean, in either hand.
        pilot.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);pilot.setItemInHand(InteractionHand.OFF_HAND,gun);
        h.assertTrue(pilot.startRiding(craft)&&rides(pilot,false)&&rides(pilot,true),"an offhand Double Barrel did not keep the pilot aboard");
        // Putting the unused gun away leaves crouch meaning dismount.
        pilot.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        h.assertTrue(!rides(pilot,true),"crouch with empty hands did not dismount");
        craft.discard();h.succeed();
    }
    @GameTest(template="test_room",batch="chopper_crouch")
    public static void onlyGunsThatUseCrouchDelayTheDismount(GameTestHelper h){
        var single=aboard(h,"SinglePilot",ClockworkShotgunGameTests.shotgun(200));
        var craft=single.getVehicle();
        h.assertTrue(!rides(single,true),"a single barrel delayed the dismount");
        var pistol=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(pistol);
        for(int i=0;i<2000;i++)PistolProgression.onConfirmedHit(pistol,1);
        single.setShiftKeyDown(false);single.setItemInHand(InteractionHand.MAIN_HAND,pistol);
        h.assertTrue(single.startRiding(craft)&&!rides(single,true),"a plain pistol delayed the dismount");
        single.setShiftKeyDown(false);
        single.setItemInHand(InteractionHand.MAIN_HAND,ClockworkShotgunGameTests.fitted(h,pistol,new ItemStack(FlintlockContent.MAGAZINE.get())));
        h.assertTrue(single.startRiding(craft)&&rides(single,true),"a magazine pistol could not be topped up aboard");
        h.assertTrue(!rides(single,false),"letting go did not climb out");
        craft.discard();
        // Any other vehicle keeps the vanilla dismount.
        var pig=net.minecraft.world.entity.EntityType.PIG.create(h.getLevel());
        pig.setNoAi(true);pig.moveTo(single.position());h.getLevel().addFreshEntity(pig);
        single.setItemInHand(InteractionHand.MAIN_HAND,doubleBarrel(h,2));single.setShiftKeyDown(false);
        h.assertTrue(single.startRiding(pig,true),"fixture player could not ride a pig");
        single.setShiftKeyDown(true);single.rideTick();
        h.assertTrue(!single.isPassenger(),"another vehicle kept a crouching rider");
        pig.discard();h.succeed();
    }
    private ChopperGameTests(){}
}
