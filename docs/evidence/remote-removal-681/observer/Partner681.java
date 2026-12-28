package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class Partner681 {
    static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static final class Witness extends ServerPlayer {
        String last;
        Witness(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile, ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), this,
                    CommonListenerCookie.createInitial(profile, false));
            setGameMode(GameType.SURVIVAL);
        }
        @Override public void displayClientMessage(Component message, boolean overlay) {
            last = message.getString();
            super.displayClientMessage(message, overlay);
        }
        void stand(BlockPos p) {
            setPos(p.getX() + .5, p.getY(), p.getZ() + 1.6);
        }
        void select(BlockPos p, ItemStack tool) {
            last = null;
            stand(p);
            setShiftKeyDown(true);
            setItemInHand(MAIN, tool);
            var hit = new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false);
            tool.onItemUseFirst(new UseOnContext(this, MAIN, hit));
            setShiftKeyDown(false);
            LogUtils.getLogger().info("PARTNER681 select={} message={}",p.toShortString(),last);
        }
    }

    static void route(GameTestHelper h, BlockPos a, BlockPos b, String step, int expected) {
        ServerLevel level = h.getLevel();
        var node = level.getBlockEntity(a);
        int accepts = FeNetwork.deliver(level, a, 200, false, null, true);
        boolean live = b.equals(RemotePair.peer(node));
        LogUtils.getLogger().info("PARTNER681 {} target={} live={} simulatedFE={}", step,
                b.equals(RemotePair.target(node)), live, accepts);
        h.assertTrue(live == (expected > 0) && accepts == expected, "unexpected route " + step);
    }

    @GameTest(template="test_room",batch="partner681",timeoutTicks=80)
    public static void replaceRemote(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        var p = new Witness(l,new GameProfile(UUID.randomUUID(),"Witness"));
        h.assertTrue(p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && !p.getAbilities().instabuild, "game mode");
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var probe = a.south(3);
        for (var block : new net.minecraft.world.level.block.Block[] {SolarThermalContent.CONDUIT.get(),
                SolarThermalContent.REMOTE.get(),SolarThermalContent.THERMAL_CELL.get(),SolarThermalContent.REINFORCED_CELL.get()}) {
            l.setBlockAndUpdate(probe, block.defaultBlockState());
            var s = l.getBlockState(probe);
            LogUtils.getLogger().info("PARTNER681 {} create={} piston={}",block,BlockMovementChecks.isMovementAllowed(s,l,probe),
                    PistonBaseBlock.isPushable(s,l,probe,Direction.EAST,true,Direction.EAST));
        }
        l.setBlockAndUpdate(b.below(), Blocks.STONE.defaultBlockState());
        var remote = SolarThermalContent.REMOTE.get();
        l.setBlockAndUpdate(a,remote.defaultBlockState());
        l.setBlockAndUpdate(b,remote.defaultBlockState());
        l.setBlockAndUpdate(b.east(),PowerContent.BATTERIES.get(0).get().defaultBlockState());
        var tool = OmniToolGameTests.fresh();
        var old = l.getBlockEntity(b);
        route(h,a,b,"fresh",0);
        p.select(a, tool);
        p.select(b, tool);
        route(h,a,b,"linked",200);
        p.stand(b);
        p.setItemInHand(MAIN, new ItemStack(Items.DIAMOND_PICKAXE));
        h.assertTrue(p.gameMode.destroyBlock(b) && l.isEmptyBlock(b) && old.isRemoved(), "failed survival break");
        route(h,a,b,"removed",0);
        var drops = l.getEntitiesOfClass(ItemEntity.class,new AABB(b).inflate(1.5));
        h.assertTrue(drops.size()==1 && drops.getFirst().getItem().is(remote.asItem())
                && drops.getFirst().getItem().getCount()==1,"drop");
        var block = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        p.select(a,tool);
        h.assertTrue(p.last!=null && p.last.contains("Paired with"), "unexpected first selection");
        p.select(a,tool);
        p.stand(b);
        p.setItemInHand(MAIN,block);
        p.gameMode.useItemOn(p,l,block,MAIN,new BlockHitResult(Vec3.atCenterOf(b.below()).add(0,.5,0),
                Direction.UP,b.below(),false));
        h.assertTrue(l.getBlockState(b).is(remote) && old!=l.getBlockEntity(b) && block.isEmpty(), "fresh same-site placement");
        route(h,a,b,"replaced",0);
        p.select(a,tool);
        p.select(b,tool);
        route(h,a,b,"relinked",200);
        p.select(b,tool);
        p.select(a,tool);
        route(h,a,b,"unlinked",0);
        h.succeed();
    }
}
