package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import static dev.zythis.coppermine.CopperlineGameTests.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class FreightStationGameTests {
    static ItemStack named(Item item,int n,String label){var stack=new ItemStack(item,n);stack.set(DataComponents.CUSTOM_NAME,Component.literal(label));return stack;}
    @GameTest(template="test_room",timeoutTicks=200)
    public static void mixedLinePaysForActualFreightAndKeepsItsReturnTicket(GameTestHelper h){
        var l=h.getLevel();var p=actor(l,new GameProfile(UUID.randomUUID(),"LineInspector"));
        var home=h.absolutePos(new BlockPos(3,3,3)).above(62);var field=home.north(128);
        var originals=new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        var tickets=new HashSet<ChunkPos>();
        for(var at:List.of(home,field)){
            for(var pos:List.of(at,at.above(),at.south(),at.south().above(),at.south().below(),at.north().west(),at.north(),at.north().east())){
                var c=new ChunkPos(pos);if(tickets.add(c))TestChunkHolds.hold(l,c.x,c.z);
                originals.putIfAbsent(pos,l.getBlockState(pos));
            }
        }
        h.startSequence().thenWaitUntil(()->{
            for(var at:List.of(home,field))h.assertTrue(l.areEntitiesLoaded(new ChunkPos(at.south()).toLong()),"waiting for entities");
        }).thenExecute(()->{try{
            station(l,home);l.setBlockAndUpdate(field,IntegrationContent.STATION.get().defaultBlockState());
            l.setBlockAndUpdate(field.above(),Blocks.STONE_BRICKS.defaultBlockState());
            for(var at:List.of(home,field)){
                l.setBlockAndUpdate(at.south(),Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(at.south().above(),Blocks.AIR.defaultBlockState());
                l.setBlockAndUpdate(at.south().below(),Blocks.STONE_BRICKS.defaultBlockState());use(p,at,Items.COPPER_INGOT,1);
            }
            h.assertTrue(has(p,Copperline.SURVEY)&&Copperline.signed(p,Copperline.FIELD) instanceof FreightStationEntity,"one-block station not signed with a solid ceiling");
            var stranger=actor(l,new GameProfile(UUID.randomUUID(),"OtherClerk"));use(stranger,field,Items.COPPER_INGOT,1);
            h.assertTrue(!has(stranger,Copperline.ORIGIN),"other surveyor signed the occupied address");
            h.assertTrue(use(p,home,sheet(),2)==2&&use(p,field,Items.REDSTONE,2)==2&&use(p,field,Items.PAPER,2)==2,"compact receiver bypassed unopened line gates");
            Copperline.record(p,Copperline.AGE);Copperline.record(p,Copperline.PRESS);
            h.assertTrue(use(p,home,sheet(),2)==1&&has(p,Copperline.TUNED),"commission failed without a note-block fixture");
            var a=Copperline.signed(p,Copperline.HOME);var b=Copperline.signed(p,Copperline.FIELD);
            var cargo=named(Items.TORCH,10,"Shift lamps");a.setItem(5,cargo.copy());
            var label=b.saveCustomOnly(l.registryAccess());new LockCode("Shift key").addToTag(label);b.loadCustomOnly(label,l.registryAccess());
            p.setItemInHand(InteractionHand.OFF_HAND,named(Items.STICK,1,"Wrong key"));
            h.assertTrue(use(p,home,Items.REDSTONE,3)==3&&a.getItem(5).getCount()==10&&b.isEmpty(),"wrong offhand key opened remote freight");
            p.setItemInHand(InteractionHand.OFF_HAND,named(Items.STICK,1,"Shift key"));
            h.assertTrue(use(p,home,Items.REDSTONE,3)==2&&a.getItem(5).getCount()==2&&ItemStack.matches(b.getItem(0),cargo.copyWithCount(8)),"outbound cargo or cost");
            h.assertTrue(!has(p,Copperline.RETURN_FREIGHT)&&use(p,field,Items.PAPER,2)==2,"outbound alone sold passage");
            h.assertTrue(Postmark.diagnostic(p,Copperline.HOME).contains("26 of 27"),"diagnostic missing integrated station");
            h.assertTrue(use(p,field,Items.REDSTONE,2)==1&&b.isEmpty()&&a.countItem(Items.TORCH)==10&&has(p,Copperline.RETURN_FREIGHT),"return freight or cargo components");
            p.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(home.south()));
            var hearthstone = new ItemStack(DungeonContent.HEARTHSTONE.get());
            p.setItemInHand(InteractionHand.MAIN_HAND,hearthstone);
            p.setShiftKeyDown(true);
            h.assertTrue(PassengerGameTests.click(p,home,InteractionHand.MAIN_HAND,false)
                &&p.blockPosition().equals(home.south()),"no-fare click boarded or fell through to hold return");
            p.getInventory().setItem(12,named(Items.PAPER,2,"Travel vouchers"));
            p.setShiftKeyDown(false);
            h.assertTrue(!PassengerGameTests.click(p,home,InteractionHand.MAIN_HAND,false)
                &&p.blockPosition().equals(home.south()),"ordinary right-click was intercepted");
            p.setShiftKeyDown(true);
            h.assertTrue(!PassengerGameTests.click(p,home,InteractionHand.MAIN_HAND,true)
                &&p.blockPosition().equals(home.south())&&p.getInventory().getItem(12).getCount()==2,"denied click used a fare");
            h.assertTrue(PassengerGameTests.click(p,home,InteractionHand.MAIN_HAND,false)
                &&p.blockPosition().equals(field.south())&&p.getInventory().getItem(12).getCount()==1,"hearthstone ride from the signed barrel failed");
            h.assertTrue(PassengerGameTests.click(p,field,InteractionHand.MAIN_HAND,false)
                &&p.blockPosition().equals(home.south())&&p.getInventory().getItem(12).isEmpty()
                &&p.getMainHandItem()==hearthstone,"hearthstone return from the compact station failed");
            var data=Copperline.data(p);var before=data.copy();use(p,home,IntegrationContent.STATION_ITEM.get(),1);
            h.assertTrue(Copperline.signed(p,Copperline.HOME) instanceof FreightStationEntity&&data.equals(before),"retrofit lost original route history");
            p.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(home.south()));
            Copperline.data(p).putString("fieldLabel","East Assay");
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(DungeonContent.HEARTHSTONE.get()));
            p.getInventory().setItem(12,new ItemStack(Items.PAPER,2));
            h.assertTrue(PassengerService.waypoint(p,"East Assay")==1&&p.blockPosition().equals(field.south())
                &&p.getInventory().getItem(12).getCount()==1&&has(p,PassengerService.PASSAGE),"named waypoint lost fare or landing");
            var cold=new BlockPos(9281776,home.getY(),-10072144);data.putLong(Copperline.FIELD,cold.asLong());
            h.assertTrue(!Postmark.loaded(l,cold)&&use(p,home,Items.REDSTONE,3)==3&&use(p,home,Items.PAPER,2)==2&&!Postmark.loaded(l,cold),"unavailable receiver cost a ticket or loaded terrain");
            h.assertTrue(Copperline.signed(p,Copperline.HOME).countItem(Items.TORCH)==10,"unavailable receiver consumed stock");
            h.succeed();
        }finally{
            for(var at:List.of(home,field)){var b=StationEndpoint.storage(l,at);if(b!=null)b.clearContent();}
            originals.forEach(l::setBlockAndUpdate);for(var c:tickets)TestChunkHolds.release(l,c.x,c.z);
        }});
    }
    @GameTest(template="test_room")
    public static void refittingLockedStockIsAtomicAndDoesNotDuplicate(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(4,3,4));
        var owner=actor(l,new GameProfile(UUID.randomUUID(),"StationFitter"));var stranger=actor(l,new GameProfile(UUID.randomUUID(),"Visitor"));
        station(l,at);use(owner,at,Items.COPPER_INGOT,1);
        var original=(BarrelBlockEntity)l.getBlockEntity(at);
        original.setItem(0,named(Items.PAPER,13,"Invoices"));original.setItem(26,named(Items.IRON_AXE,1,"Notched axe"));
        var tag=original.saveCustomOnly(l.registryAccess());tag.putString("CustomName",Component.Serializer.toJson(Component.literal("Ash Landing"),l.registryAccess()));new LockCode("Copper key").addToTag(tag);original.loadCustomOnly(tag,l.registryAccess());
        var expected=original.saveWithoutMetadata(l.registryAccess());var before=Copperline.data(owner).copy();
        var key=named(Items.STICK,1,"Copper key");stranger.setItemInHand(InteractionHand.OFF_HAND,key.copy());
        h.assertTrue(use(stranger,at,IntegrationContent.STATION_ITEM.get(),2)==2&&l.getBlockEntity(at)==original,"other player refitted signed storage with its key");
        h.assertTrue(use(owner,at,IntegrationContent.STATION_ITEM.get(),2)==2&&l.getBlockEntity(at)==original,"owner bypassed missing lock key");
        owner.setItemInHand(InteractionHand.OFF_HAND,key.copy());
        h.assertTrue(use(owner,at,IntegrationContent.STATION_ITEM.get(),2)==1,"station item not consumed exactly once");
        var station=(FreightStationEntity)l.getBlockEntity(at);
        h.assertTrue(expected.equals(station.saveWithoutMetadata(l.registryAccess()))&&Copperline.data(owner).equals(before),"stored components, lock, inventory, owner or route changed");
        h.assertTrue(!station.canOpen(owner)&&l.getBlockState(at.above()).isAir(),"refit opened lock or left physical rod");
        h.assertTrue(owner.getInventory().countItem(Items.BARREL)==1&&owner.getInventory().countItem(Items.LIGHTNING_ROD)==1,"old fittings not refunded once");
        use(owner,at,IntegrationContent.STATION_ITEM.get(),2);
        h.assertTrue(owner.getInventory().countItem(Items.BARREL)==1&&owner.getInventory().countItem(Items.LIGHTNING_ROD)==1,"repeated refit minted parts");
        for(var side:Direction.values()){
            var cap=l.getCapability(Capabilities.ItemHandler.BLOCK,at,side);h.assertTrue(cap!=null&&cap.getSlots()==27&&ItemStack.matches(cap.getStackInSlot(26),station.getItem(26)),"wrong cargo capability "+side);
        }
        h.assertTrue(l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(.1)).isEmpty(),"cargo leaked during refit");
        var reload=new FreightStationEntity(at,l.getBlockState(at));reload.loadWithComponents(station.saveWithoutMetadata(l.registryAccess()),l.registryAccess());
        h.assertTrue(reload.saveWithoutMetadata(l.registryAccess()).equals(expected),"integrated station save/load lost data");
        owner.setItemInHand(InteractionHand.MAIN_HAND,key.copy());h.assertTrue(station.canOpen(owner),"original key did not open refitted station");
        l.destroyBlock(at,true,owner);var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(.5));
        h.assertTrue(drops.stream().filter(e->e.getItem().is(Items.PAPER)).mapToInt(e->e.getItem().getCount()).sum()==13
                &&drops.stream().filter(e->e.getItem().is(Items.IRON_AXE)).count()==1
                &&drops.stream().filter(e->e.getItem().is(IntegrationContent.STATION_ITEM.get())).mapToInt(e->e.getItem().getCount()).sum()==1,"ordinary removal lost or duplicated cargo or station");
        h.succeed();
    }
}
