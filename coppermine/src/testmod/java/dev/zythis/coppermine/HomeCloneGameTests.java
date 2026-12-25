package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeCloneGameTests {
    @GameTest(template="test_room",timeoutTicks=40)
    public static void clonePreservesSourceAndContents(GameTestHelper h){
        var level=h.getLevel();
        var source=h.absolutePos(new BlockPos(2,2,2));
        var target=h.absolutePos(new BlockPos(5,2,2));
        level.setBlockAndUpdate(source,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(source.above(),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(target.above(),Blocks.STONE.defaultBlockState());
        ((BarrelBlockEntity)level.getBlockEntity(source)).setItem(0,new ItemStack(Items.COPPER_INGOT,17));
        HomeClone.cloneBlocks(level,source,source.above(),source,target);
        h.assertTrue(level.getBlockState(source).equals(level.getBlockState(target)),"clone block state differs");
        h.assertTrue(level.getBlockEntity(target) instanceof BarrelBlockEntity,"clone container missing");
        var original=(BarrelBlockEntity)level.getBlockEntity(source);
        var copy=(BarrelBlockEntity)level.getBlockEntity(target);
        h.assertTrue(original.getItem(0).is(Items.COPPER_INGOT)&&original.getItem(0).getCount()==17,"original inventory changed");
        h.assertTrue(copy.getItem(0).is(Items.COPPER_INGOT)&&copy.getItem(0).getCount()==17,"clone inventory differs");
        h.assertTrue(level.getBlockState(target.above()).isAir(),"clone failed to preserve air");
        h.succeed();
    }

    /** #285: asking to move a base only asks. One confirmation answers one question, about the same home, from an operator. */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void movingABaseWaitsForAConfirmation(GameTestHelper h) throws Exception {
        var server=h.getLevel().getServer();
        var wilds=server.getLevel(WildsContent.WILDS);
        h.assertTrue(wilds!=null,"the test server has no Wilds");
        var origin=new BlockPos(48_000,80,48_000);
        var player=CopperlineGameTests.actor(wilds,new GameProfile(UUID.randomUUID(),"mover"));
        player.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);
        var owner=HubContent.owner(player);
        var registry=HubContent.Registry.of(server);
        registry.register(owner,HubContent.Home.WILDS,origin);
        var dispatcher=server.getCommands().getDispatcher();
        var source=player.createCommandSourceStack().withPermission(2);
        String move="coppermine rtp home move",confirm=move+" confirm";

        h.assertTrue(dispatcher.execute(confirm,source)==0,"a move was confirmed that nobody asked for");
        h.assertTrue(dispatcher.execute(move+" 30 60",source)==1&&NearbyWildsHomes.status(player).isEmpty(),
            "asking to move a base already started the search");
        var asked=HomeClone.answer(player);
        h.assertTrue(asked.isPresent()&&asked.get().down()==30&&asked.get().up()==60
            &&asked.get().address().origin().equals(origin),"the confirmation forgot which area it was for");
        h.assertTrue(dispatcher.execute(confirm,source)==0,"one answer confirmed two moves");

        dispatcher.execute(move,source);
        registry.register(owner,HubContent.Home.WILDS,origin.east(8));
        h.assertTrue(dispatcher.execute(confirm,source)==0&&NearbyWildsHomes.status(player).isEmpty(),
            "a confirmation moved a home the player was not asked about");

        dispatcher.execute(move,source);
        boolean refused=false;
        try { dispatcher.execute(confirm,player.createCommandSourceStack().withPermission(0)); }
        catch(CommandSyntaxException expected) { refused=true; }
        h.assertTrue(refused,"a player without permission could confirm a move");
        h.assertTrue(HomeClone.answer(player).isPresent(),"a refused confirmation used up the question");
        // A search needs an FTB team, which this player has none of. home_move_confirm.py covers a real one.
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aMoveConfirmationExpires(GameTestHelper h) {
        var player=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"slow_mover"));
        var home=new HubContent.Homestead(HubContent.Home.WILDS,BlockPos.ZERO,BlockPos.ZERO);
        HomeClone.ask(player,home,24,24,player.server.getTickCount());
        h.assertTrue(HomeClone.answer(player).isPresent(),"a confirmation expired early");
        HomeClone.ask(player,home,24,24,player.server.getTickCount()-HomeClone.CONFIRM_TICKS-1);
        h.assertTrue(HomeClone.answer(player).isEmpty(),"a confirmation from over a minute ago still worked");
        h.succeed();
    }
}
