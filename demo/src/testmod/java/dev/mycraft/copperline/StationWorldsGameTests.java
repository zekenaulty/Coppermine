package dev.mycraft.copperline;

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
 * the Wilds, the Nether or the Overworld. Both ends of one line share a world. The Nether stands in for a hub home
 * here, since the home and Wilds dimensions only exist in worlds created with them.
 */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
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
    public static void bothEndsOfALineShareAWorld(GameTestHelper h){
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
}
