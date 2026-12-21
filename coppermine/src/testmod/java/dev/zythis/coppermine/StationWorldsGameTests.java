package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

/**
 * Copperline stations work in whatever world the player lives in: a hub home (Sky Islands, Stone Block, Ocean World),
 * the Wilds, the Nether or the Overworld. The Nether stands in for a hub home here, since the home and Wilds
 * dimensions only exist in worlds created with them.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationWorldsGameTests {
    @GameTest(template="test_room",timeoutTicks=20)
    public static void stationsSignAndPairOutsideTheOverworld(GameTestHelper h){
        var other=h.getLevel().getServer().getLevel(Level.NETHER);
        var base=h.absolutePos(new BlockPos(3,0,3));
        var home=new BlockPos(base.getX(),other.getMaxBuildHeight()-20,base.getZ());var field=home.north(128);
        var p=CopperlineGameTests.actor(other,new GameProfile(UUID.randomUUID(),"OceanKeeper"));
        try{
            for(var at:List.of(home,field)){other.getChunkAt(at);CopperlineGameTests.station(other,at);CopperlineGameTests.use(p,at,Items.COPPER_INGOT,1);}
            var d=Copperline.data(p);
            h.assertTrue(Copperline.has(p,Copperline.ORIGIN)&&Copperline.has(p,Copperline.SURVEY),"both ends should sign in the Nether");
            h.assertTrue(Copperline.siteDimension(d,Copperline.HOME)==Level.NETHER&&Copperline.siteDimension(d,Copperline.FIELD)==Level.NETHER,"sites should record their world");
            h.assertTrue(Copperline.isSite(p,d,Copperline.HOME,home)&&Copperline.signed(p,Copperline.FIELD)!=null,"the line should answer in its own world");
            h.assertTrue(Journal.content(p).pages().stream().anyMatch(pg->pg.raw().getString().contains("Nether")),"the folio should name the station's world");
            // In another world the same coordinates are not the station.
            var visitor=CopperlineGameTests.actor(h.getLevel(),p.getGameProfile());
            h.assertTrue(!Copperline.isSite(visitor,d,Copperline.HOME,home),"a station matched in the wrong world");
        }finally{
            for(var at:List.of(home,field)){var b=other.getBlockEntity(at);if(b instanceof net.minecraft.world.Container c)c.clearContent();
                other.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());other.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());}
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void anUnfittedLineCannotSpanWorlds(GameTestHelper h){
        var l=h.getLevel();var other=l.getServer().getLevel(Level.NETHER);
        var profile=new GameProfile(UUID.randomUUID(),"SplitKeeper");
        var p=CopperlineGameTests.actor(l,profile);
        var home=h.absolutePos(new BlockPos(3,2,3));
        CopperlineGameTests.station(l,home);CopperlineGameTests.use(p,home,Items.COPPER_INGOT,1);
        var d=Copperline.data(p);
        h.assertTrue(d.contains(Copperline.HOME)&&Copperline.siteDimension(d,Copperline.HOME)==Level.OVERWORLD,"home should sign in the Overworld");
        var far=new BlockPos(home.getX(),other.getMaxBuildHeight()-20,home.getZ()-200);
        var traveller=CopperlineGameTests.actor(other,profile);
        // The traveller is the same player in another world: share the folio.
        traveller.getPersistentData().merge(p.getPersistentData());
        try{
            other.getChunkAt(far);CopperlineGameTests.station(other,far);CopperlineGameTests.use(traveller,far,Items.COPPER_INGOT,1);
            h.assertTrue(!Copperline.data(traveller).contains(Copperline.FIELD),"a field station signed in another world than home");
        }finally{
            other.setBlockAndUpdate(far,Blocks.AIR.defaultBlockState());other.setBlockAndUpdate(far.above(),Blocks.AIR.defaultBlockState());
        }
        // A folio from before worlds were recorded reads as the Overworld.
        d.remove(Copperline.HOME+"Dim");
        h.assertTrue(Copperline.isSite(p,d,Copperline.HOME,home),"old folios should still find their Overworld station");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void transitFittingsKeepWorkshopStockAndShipAcrossWorlds(GameTestHelper h){
        var level=h.getLevel();var nether=level.getServer().getLevel(Level.NETHER);
        var pos=h.absolutePos(new BlockPos(3,3,3)).above(78);
        var remote=new BlockPos(pos.getX(),nether.getMaxBuildHeight()-20,pos.getZ());
        var before=nether.getBlockState(remote);
        var profile=new GameProfile(UUID.randomUUID(),"TransitFitter");
        var owner=CopperlineGameTests.actor(level,profile);
        var courier=CopperlineGameTests.actor(nether,profile);
        try{
            level.setBlockAndUpdate(pos,ProjectTableContent.BLOCK.get().defaultBlockState());
            nether.setBlockAndUpdate(remote,AdvancedWorksContent.REFINERY.get().defaultBlockState());
            var table=ProjectTableEntity.at(level,pos);var plant=ProjectTableEntity.at(nether,remote);
            var stock=FreightStationGameTests.named(Items.TORCH,70,"Survey lights");
            table.depositDrawer(-1,stock.copyWithCount(64),false);table.depositDrawer(-1,stock.copyWithCount(6),false);
            h.assertTrue(table.setReserveStacks(stock,1),"fixture could not reserve the first stack");
            table.setItem(1,new net.minecraft.world.item.ItemStack(Items.COAL));
            h.assertTrue(CopperlineGameTests.use(owner,pos,Items.COPPER_INGOT,1)==1&&Copperline.has(owner,Copperline.ORIGIN),"the Project Table did not sign as home");
            var data=Copperline.data(owner);
            h.assertTrue(Copperline.label(data,Copperline.HOME).equals(Copperline.coords(pos)),"the unsigned label did not default to coordinates");
            h.assertTrue(Copperline.nameStation(owner,Copperline.HOME,"East Workshop")==1,"could not name the signed table");
            var fitting=IntegrationContent.TRANSIT_NODE.get();
            h.assertTrue(CopperlineGameTests.use(owner,pos,fitting,1)==0&&CopperlineGameTests.use(courier,remote,fitting,1)==0,"in-place fittings were not consumed");
            h.assertTrue(CopperlineGameTests.use(owner,pos,fitting,1)==1&&ProjectTableEntity.at(level,pos)==table
                &&ProjectTableEntity.at(nether,remote)==plant&&table.physicalSupply(stock)==70,"fitting replaced or emptied a workstation");
            courier.getPersistentData().merge(owner.getPersistentData());
            CopperlineGameTests.use(courier,remote,Items.COPPER_INGOT,1);
            owner.getPersistentData().merge(courier.getPersistentData());
            data=Copperline.data(owner);
            h.assertTrue(Copperline.siteDimension(data,Copperline.FIELD).equals(Level.NETHER)&&Copperline.has(owner,Copperline.SURVEY),"refinery did not sign in the Nether");
            Copperline.record(owner,Copperline.AGE);Copperline.record(owner,Copperline.PRESS);
            h.assertTrue(CopperlineGameTests.use(owner,pos,CopperlineGameTests.sheet(),1)==0,"could not commission the cross-world line");
            var unloaded=new BlockPos(19_887_744,remote.getY(),-18_112_512);
            data.putLong(Copperline.FIELD,unloaded.asLong());
            h.assertTrue(!Postmark.loaded(nether,unloaded)&&CopperlineGameTests.use(owner,pos,Items.REDSTONE,2)==2
                &&!Postmark.loaded(nether,unloaded)&&table.physicalSupply(stock)==70,"freight loaded a dormant receiver or spent cargo");
            data.putLong(Copperline.FIELD,remote.asLong());
            for(int i=0;i<plant.drawerSlots();i++)plant.depositDrawer(-1,FreightStationGameTests.named(Items.STONE,1,"Contingency "+i),false);
            h.assertTrue(CopperlineGameTests.use(owner,pos,Items.REDSTONE,2)==2&&table.physicalSupply(stock)==70&&plant.physicalSupply(stock)==0,"full receiver consumed cargo or postage");
            plant.clearContent();
            h.assertTrue(CopperlineGameTests.use(owner,pos,Items.REDSTONE,2)==1&&table.physicalSupply(stock)==64
                &&plant.physicalSupply(stock)==6&&table.getItem(1).is(Items.COAL)&&Copperline.has(owner,Copperline.INTERWORLD_FREIGHT),"freight touched the grid, reserve, components or fare");
            courier.getPersistentData().merge(owner.getPersistentData());
            h.assertTrue(CopperlineGameTests.use(courier,remote,Items.REDSTONE,1)==0&&table.physicalSupply(stock)==70
                &&plant.physicalSupply(stock)==0&&Copperline.has(courier,Copperline.RETURN_FREIGHT),"refinery could not send a return load");
            var main=net.minecraft.world.InteractionHand.MAIN_HAND;
            owner.setItemInHand(main,new net.minecraft.world.item.ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
            owner.gameMode.useItemOn(owner,level,owner.getMainHandItem(),main,new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.SOUTH,pos,false));
            var upgraded=ProjectTableEntity.at(level,pos);
            h.assertTrue(level.getBlockEntity(pos) instanceof AdvancedRefineryEntity&&upgraded!=null
                &&Copperline.signed(owner,Copperline.HOME)==upgraded&&StationEndpoint.fitted(level,pos)
                &&upgraded.physicalSupply(stock)==70,"the signed table lost its node or stock when upgraded into a refinery");
        }finally{
            nether.setBlockAndUpdate(remote,before);
        }
        h.succeed();
    }
}
