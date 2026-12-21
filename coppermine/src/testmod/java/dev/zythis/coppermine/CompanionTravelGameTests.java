package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class CompanionTravelGameTests {
    @GameTest(template="test_room")
    public static void rotorWaitsAboveDivesAndLandsOnShore(GameTestHelper h){
        var l=h.getLevel();var pos=h.absolutePos(new BlockPos(4,3,4));
        var p=IntegratedKilnGameTests.actor(h,pos);
        p.setPos(Vec3.atBottomCenterOf(pos));
        var g=CompanionContent.TYPE.get().create(l);
        g.moveTo(pos.west(3),0,0);g.deploy(p,new ItemStack(CompanionContent.COMPANION.get()));
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CompanionContent.ROTOR.get()));
        g.mobInteract(p,InteractionHand.MAIN_HAND);
        l.setBlockAndUpdate(pos,Blocks.WATER.defaultBlockState());
        l.setBlockAndUpdate(pos.east(),Blocks.LAVA.defaultBlockState());
        for(int i=0;i<15;i++){g.flyWith(p);g.travel(Vec3.ZERO);
            h.assertTrue(g.rotorFlying()&&!l.containsAnyLiquid(g.getBoundingBox()),"entered liquid");}
        h.assertTrue(g.getY()>pos.getY()+1,"failed to climb above water");
        for(var roof:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.STONE}){
            l.setBlockAndUpdate(pos.above(),roof.defaultBlockState());g.flyWith(p);
            h.assertTrue(g.getDeltaMovement().equals(Vec3.ZERO),"followed a dive or obstruction");
        }
        l.setBlockAndUpdate(pos.above(),Blocks.AIR.defaultBlockState());
        var shore=pos.west(3);
        l.setBlockAndUpdate(shore.below(),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(shore.east().below(),Blocks.STONE.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(shore));
        p.setOnGround(true);
        for(int i=0;i<30&&g.rotorFlying();i++){g.flyWith(p);g.travel(Vec3.ZERO);}
        h.assertTrue(!g.rotorFlying()&&!g.isNoGravity(),"did not land "+g.position()+" target "+g.landing(p)+" at "+pos+" velocity "+g.getDeltaMovement());h.succeed();
    }

    @GameTest(template="test_room")
    public static void companionRoundTripRetainsBondAndSupplies(GameTestHelper h){
        var home=h.getLevel();var away=home.getServer().getLevel(Level.NETHER);
        var at=h.absolutePos(new BlockPos(4,3,4));
        var p=IntegratedKilnGameTests.actor(h,at);
        p.setPos(Vec3.atBottomCenterOf(at));
        home.setBlockAndUpdate(at.west().below(),Blocks.STONE.defaultBlockState());
        var g=CompanionContent.TYPE.get().create(home);
        g.moveTo(at.west(),0,0);g.deploy(p,new ItemStack(CompanionContent.COMPANION.get()));
        g.setCustomName(net.minecraft.network.chat.Component.literal("Voyager"));
        g.setHealth(7);
        g.workshop().fit(new ItemStack(ProjectTableContent.ITEM.get()),false);
        g.workshop().table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,17),false);
        g.workshop().cargo.setStackInSlot(0,new ItemStack(Items.BREAD,3));
        var fixture=new CompoundTag();g.saveWithoutId(fixture);
        var state=fixture.getCompound("Companion");
        state.putInt("Paint",DyeColor.BLUE.getId());
        state.put("Radio",new ItemStack(CompanionContent.RADIO.get()).save(home.registryAccess()));
        var pending=new WorkshopSurvey();
        pending.put(WorkshopSurvey.landmark(home,at,WorkshopSurvey.Kind.WAYPOINT,"Departure"),
                WorkshopSurvey.GOLEM_LIMIT,WorkshopSurvey.now(home));
        state.put("Pending",pending.save());
        g.load(fixture);
        home.addFreshEntity(g);CompanionRecovery.deployed(home,g);
        var id=g.getUUID();var bond=g.bond();
        var dest=new BlockPos(at.getX(),110,at.getZ());
        for(var cell:BlockPos.betweenClosed(dest.offset(-3,-2,-3),dest.offset(3,4,3)))
            away.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
        p.setServerLevel(away);p.setPos(Vec3.atBottomCenterOf(dest.east(2048)));
        h.assertTrue(g.joinOwner(p)==null&&!away.hasChunkAt(p.blockPosition())
                &&CompanionRecovery.reclaim(p,bond.toString())==0,"loaded a remote chunk or granted recovery");
        p.setServerLevel(home);p.setPos(Vec3.atBottomCenterOf(at));
        for(int pass=0;pass<2;pass++){
            if(pass==1){
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CompanionContent.ROTOR.get()));
                g.mobInteract(p,InteractionHand.MAIN_HAND);
            }
            var saved=new CompoundTag();g.saveWithoutId(saved);
            p.setServerLevel(away);p.setPos(Vec3.atBottomCenterOf(dest));
            if(pass==0){
                h.assertTrue(g.joinOwner(p)==null&&!g.isRemoved(),"unsafe arrival");
                away.setBlockAndUpdate(dest.west().below(),Blocks.STONE.defaultBlockState());
            }else{
                away.setBlockAndUpdate(dest.west().below(),Blocks.AIR.defaultBlockState());
                p.getAbilities().flying=true;
            }
            var moved=g.joinOwner(p);
            h.assertTrue(moved!=null&&g.isRemoved()&&CompanionRecovery.active(away,moved)
                    &&moved.rotorFlying()==(pass==1),"outward trip failed");
            p.getAbilities().flying=false;p.setServerLevel(home);p.setPos(Vec3.atBottomCenterOf(at));
            g=moved.joinOwner(p);
            h.assertTrue(g!=null&&moved.isRemoved()&&id.equals(g.getUUID())&&bond.equals(g.bond())
                    &&CompanionRecovery.active(home,g)&&g.getHealth()==7&&g.getName().getString().equals("Voyager"),"identity lost");
            var after=new CompoundTag();g.saveWithoutId(after);
            h.assertTrue(saved.getCompound("Companion").equals(after.getCompound("Companion")),"workshop changed in transit");
            var copy=CompanionContent.TYPE.get().create(home);copy.load(after);
            h.assertTrue(copy.workshop().table().countItem(Items.IRON_INGOT)==17&&copy.workshop().cargo.getStackInSlot(0).getCount()==3,"reload lost stock");
        }
        h.succeed();
    }
}
