package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RemotePairGameTests {
    private static void pair(GameTestHelper h, BlockPos a, BlockPos b) {
        var player = OmniToolGameTests.smith(h);
        var tool = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setShiftKeyDown(true);
        for (var pos : new BlockPos[]{a,b}) {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            tool.onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        }
        player.setShiftKeyDown(false);
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void pairedPortsCarryAllDomainsAndUnlink(GameTestHelper h) {
        var l = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        for (var pos : new BlockPos[]{a,b}) {
            l.setBlockAndUpdate(pos, SolarThermalContent.REMOTE.get().defaultBlockState());
            l.setBlockAndUpdate(pos.south(), AllBlocks.FLUID_TANK.getDefaultState());
            l.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        }
        l.setBlockAndUpdate(a.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(b.east(), PowerContent.BATTERIES.get(0).get().defaultBlockState());
        var source = (CopperlineConduitEntity) l.getBlockEntity(a);
        var dest = (CopperlineConduitEntity) l.getBlockEntity(b);
        var tank = l.getCapability(Capabilities.FluidHandler.BLOCK,a.south(),Direction.NORTH);
        var receiver = l.getCapability(Capabilities.FluidHandler.BLOCK,b.south(),Direction.NORTH);
        tank.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        var input = (BarrelBlockEntity)l.getBlockEntity(a.above());
        var output = (BarrelBlockEntity)l.getBlockEntity(b.above());
        input.setItem(0, new ItemStack(Items.APPLE, 4));
        source.port(ConduitDomain.REDSTONE,Direction.WEST).extract = true;
        dest.port(ConduitDomain.REDSTONE,Direction.NORTH).insert = true;
        for (var domain : new ConduitDomain[]{ConduitDomain.FLUID, ConduitDomain.ITEM}) {
            var face = domain == ConduitDomain.ITEM ? Direction.UP : Direction.SOUTH;
            var port = source.port(domain,face);
            port.extract = true;
            port.control = ConduitPort.Control.ALWAYS;
            dest.port(domain,face).insert = true;
        }
        source.portsChanged();
        dest.portsChanged();
        h.assertTrue(FeNetwork.push(l,a,200,false)==0, "unpaired ends delivered FE");
        pair(h,a,b);
        h.assertTrue(b.equals(RemotePair.peer(source)), "Omni Tool did not pair the ends");
        h.assertTrue(SolarThermalNetwork.inspect(l,a).conduits()==2, "heat graph missed pair");
        h.assertTrue(FeNetwork.push(l,a,200,false)==200 && dest.energyLight()>0, "no FE over pair");
        h.startSequence().thenIdle(30).thenExecute(()->{
            h.assertTrue(output.getItem(0).getCount()==4 && input.isEmpty(),"lost or duplicated items");
            h.assertTrue(receiver.getFluidInTank(0).getAmount()==1000 && tank.getFluidInTank(0).isEmpty(),"lost fluid");
            h.assertTrue(dest.emit(Direction.NORTH)==15,"no wireless signal");
            pair(h,b,a);
            h.assertTrue(RemotePair.peer(source)==null && FeNetwork.push(l,a,200,false)==0, "stale pair");
        }).thenIdle(4).thenExecute(()->h.assertTrue(dest.emit(Direction.NORTH)==0,"stale signal")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void pairedCogsTransmitAndReleaseShaft(GameTestHelper h) {
        var l = h.getLevel();
        var a = h.absolutePos(new BlockPos(2,2,2));
        var b = a.south(3);
        var cog = SolarThermalContent.COG.get().defaultBlockState().setValue(RemoteCogBlock.FACING,Direction.EAST);
        l.setBlockAndUpdate(a,SolarThermalContent.DRIVE.get().withPropertiesOf(cog));
        l.setBlockAndUpdate(b,cog);
        l.setBlockAndUpdate(b.east(),AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        RollCrusherGameTests.motor(l,a.west(),Direction.EAST,32);
        var out = (KineticBlockEntity)l.getBlockEntity(b.east());
        h.startSequence().thenIdle(6).thenExecute(()->pair(h,a,b)).thenIdle(8).thenExecute(()->{
            h.assertTrue(out.getSpeed()==32,"remote shaft speed "+out.getSpeed());
            pair(h,a,b);
        }).thenIdle(8).thenExecute(()->h.assertTrue(out.getSpeed()==0,"shaft kept spinning after unlink"))
        .thenExecute(()->pair(h,b,a)).thenIdle(8).thenExecute(()->{
            h.assertTrue(out.getSpeed()==32,"reconnecting did not restart the shaft");
            l.removeBlock(a, false);
        }).thenIdle(8).thenExecute(()->h.assertTrue(out.getSpeed()==0,"breaking drive left a powered shaft")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void wireCarriesSignalAndExternalEnergyTogether(GameTestHelper h) {
        var l = h.getLevel();
        var a = h.absolutePos(new BlockPos(2,1,3));
        l.setBlockAndUpdate(a.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(a.east(2),PowerContent.BATTERIES.get(0).get().defaultBlockState());
        for (var p : new BlockPos[]{a, a.east()}) l.setBlockAndUpdate(p,LightingContent.WIRE.get().defaultBlockState());
        var cell = (PowerBatteryEntity)l.getBlockEntity(a.east(2));
        var wire = l.getCapability(Capabilities.EnergyStorage.BLOCK,a,Direction.WEST);
        h.startSequence().thenIdle(5).thenExecute(()->{
            h.assertTrue(l.getSignal(a.east(),Direction.WEST)==14,"missing wire signal");
            h.assertTrue(wire.receiveEnergy(200,true)==200 && cell.energy()==0,"simulation changed stored FE");
            h.assertTrue(wire.receiveEnergy(200,false)==200 && cell.energy()==200,"wire failed FE delivery");
            l.removeBlock(a.west(),false);
        }).thenIdle(20).thenExecute(()->h.assertTrue(l.getSignal(a.east(),Direction.WEST)==0,"wire latched")).thenSucceed();
    }

    private static final String BATCH = "remote_pair";

    private static final class Operator extends ServerPlayer {
        private String prompt;

        Operator(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile, ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), this,
                    CommonListenerCookie.createInitial(profile, false));
            setGameMode(GameType.SURVIVAL);
            setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        }

        @Override public void displayClientMessage(Component message, boolean overlay) {
            prompt = message.getString();
        }

        InteractionResult select(GameTestHelper h, BlockPos pos, String expected) {
            prompt = null;
            setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
            setShiftKeyDown(true);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            var result = gameMode.useItemOn(this, serverLevel(), getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            setShiftKeyDown(false);
            h.assertTrue(prompt != null && prompt.contains(expected), "expected '" + expected + "', got " + prompt);
            return result;
        }
    }

    private static Operator operator(GameTestHelper h) {
        var id = UUID.randomUUID();
        return new Operator(h.getLevel(), new GameProfile(id, "Link" + id.toString().substring(0, 8)));
    }

    private static CopperlineConduitEntity remote(ServerLevel level, BlockPos at) {
        level.setBlockAndUpdate(at, SolarThermalContent.REMOTE.get().defaultBlockState());
        return (CopperlineConduitEntity) level.getBlockEntity(at);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void missingAndReplacedPartnerOfferLinkThenNormalDisconnect(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var first = remote(level, a);
        remote(level, b);
        pair(h, a, b);
        level.removeBlock(b, false);
        var p = operator(h);
        p.select(h, a, "to link");
        h.assertTrue(b.equals(RemotePair.target(first)) && RemotePair.peer(first) == null, "selection repaired the route");
        p.select(h, a, "cleared");
        var replacement = remote(level, b);
        p.select(h, a, "to link");
        p.select(h, b, "Linked");
        h.assertTrue(a.equals(RemotePair.peer(replacement)), "replacement could not link");
        var c = a.south(3);
        var third = remote(level, c);
        p.select(h, a, "to unlink");
        p.select(h, c, "Select again");
        p.select(h, c, "to link");
        p.select(h, b, "Select again");
        h.assertTrue(a.equals(RemotePair.peer(replacement)) && RemotePair.target(third) == null, "changed a different pair");
        p.select(h, b, "to unlink");
        p.select(h, a, "disconnected");
        h.assertTrue(RemotePair.target(first) == null && RemotePair.target(replacement) == null, "pair persisted");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void replacementDuringSelectionCannotInheritEitherRole(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var p = operator(h);
        var first = remote(level, a);
        remote(level, b);
        pair(h, a, b);
        p.select(h, a, "to unlink");
        level.removeBlock(b, false);
        var second = remote(level, b);
        p.select(h, b, "Select again");
        h.assertTrue(RemotePair.peer(first) == null && RemotePair.target(second) == null, "unlink became a link");

        // A replacement can even carry matching coordinates. It is still a different end.
        pair(h, a, b);
        p.select(h, a, "to unlink");
        var saved = second.saveWithoutMetadata(level.registryAccess());
        level.removeBlock(b, false);
        second = remote(level, b);
        second.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(b.equals(RemotePair.peer(first)), "expected reciprocal replacement");
        p.select(h, b, "Select again");
        h.assertTrue(a.equals(RemotePair.peer(second)), "disconnected a replacement");

        pair(h, a, b);
        p.select(h, a, "to link");
        level.removeBlock(a, false);
        var replacement = remote(level, a);
        p.select(h, b, "Select again");
        h.assertTrue(RemotePair.target(replacement) == null && RemotePair.target(second) == null, "linked a different first end");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 80)
    public static void competingLinkKeepsPowerAndSignalAfterStaleClicks(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var first = remote(level, a);
        var second = remote(level, b);
        level.setBlockAndUpdate(a.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(b.east(), PowerContent.BATTERIES.get(0).get().defaultBlockState());
        var battery = (PowerBatteryEntity) level.getBlockEntity(b.east());
        first.port(ConduitDomain.REDSTONE, Direction.WEST).extract = true;
        second.port(ConduitDomain.REDSTONE, Direction.NORTH).insert = true;
        first.portsChanged();
        second.portsChanged();
        var p = operator(h);
        p.select(h, a, "to link");
        pair(h, a, b);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(second.emit(Direction.NORTH) == 15, "waiting for signal"))
          .thenExecute(() -> {
              h.assertTrue(FeNetwork.push(level, a, 200, false) == 200, "missing initial payment");
              p.select(h, b, "Select again");
              h.assertTrue(b.equals(RemotePair.peer(first)) && battery.energy() == 200, "stale link disconnected or changed power");
          }).thenIdle(8).thenExecute(() -> {
              h.assertTrue(second.emit(Direction.NORTH) == 15, "stale link lost signal");
              p.select(h, a, "to unlink");
              pair(h, b, a);
              p.select(h, b, "Select again");
              h.assertTrue(RemotePair.target(first) == null && FeNetwork.push(level, a, 200, false) == 0, "stale disconnect linked");
              pair(h, a, b);
              p.select(h, a, "to unlink");
              pair(h, b, a);
              pair(h, a, b);
              p.select(h, b, "Select again");
          }).thenIdle(8).thenExecute(() -> {
              h.assertTrue(second.emit(Direction.NORTH) == 15 && FeNetwork.push(level, a, 200, false) == 200
                      && battery.energy() == 400, "replacement route lost its signal or payment");
          }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void savedCoordinatesCannotConfirmAnOldSelection(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var first = remote(level, a);
        remote(level, b);
        var p = operator(h);
        p.select(h, a, "to link");
        var saved = p.saveWithoutId(new CompoundTag());
        var restored = new Operator(level, p.getGameProfile());
        restored.load(saved);
        restored.select(h, b, "Select again");
        h.assertTrue(RemotePair.target(first) == null, "saved click linked");
        restored.select(h, a, "to link");
        restored.select(h, b, "Linked");
        h.assertTrue(b.equals(RemotePair.peer(first)), "fresh clicks rejected");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void revocationAtEitherEndConsumesSelection(GameTestHelper h) {
        var level = h.getLevel();
        var seed = h.absolutePos(new BlockPos(3, 2, 4));
        var b = seed.east((-seed.getX()) & 15);
        var a = b.west(3);
        var first = remote(level, a);
        remote(level, b);
        var owner = operator(h);
        var visitor = operator(h);
        CommissionRewardGameTests.login(owner);
        CommissionRewardGameTests.login(visitor);
        var manager = FTBChunksAPI.api().getManager();
        var data = manager.getOrCreateData(owner);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var chunk = new ChunkDimPos(level, a);
        var mode = FTBChunksProperties.BLOCK_INTERACT_MODE;
        data.getTeam().setProperty(FTBChunksProperties.BLOCK_EDIT_MODE, PrivacyMode.PRIVATE);
        data.getTeam().setProperty(FTBChunksProperties.BLOCK_EDIT_AND_INTERACT_MODE, PrivacyMode.PRIVATE);
        data.getTeam().setProperty(mode, PrivacyMode.PUBLIC);
        h.assertTrue(manager.getChunk(chunk) == null && data.claim(source, chunk, false).isSuccess(), "claim setup");
        try {
            visitor.select(h, a, "to link");
            data.getTeam().setProperty(mode, PrivacyMode.PRIVATE);
            h.assertTrue(!Copperline.canUse(visitor, a, InteractionHand.MAIN_HAND)
                    && Copperline.canUse(visitor, b, InteractionHand.MAIN_HAND), "revocation control");
            visitor.select(h, b, "inaccessible");
            h.assertTrue(RemotePair.target(first) == null, "linked despite first-end revocation");
            data.getTeam().setProperty(mode, PrivacyMode.PUBLIC);
            visitor.select(h, a, "to link");
            visitor.select(h, b, "Linked");
            visitor.select(h, b, "to unlink");
            data.getTeam().setProperty(mode, PrivacyMode.PRIVATE);
            // FTB cancels this click before ItemStack.onItemUseFirst. It must consume the selection too.
            h.assertTrue(visitor.select(h, a, "inaccessible") == InteractionResult.FAIL, "claim cancellation changed");
            data.getTeam().setProperty(mode, PrivacyMode.PUBLIC);
            visitor.select(h, a, "to unlink");
            h.assertTrue(b.equals(RemotePair.peer(first)), "revoked second click survived");
            visitor.select(h, b, "disconnected");
        } finally {
            manager.getChunk(chunk).unclaim(source, true);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 300)
    public static void unloadedPeerCannotBeInspectedOrReplacedBySelection(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var first = remote(level, a);
        var other = remote(level, b);
        var chunk = new ChunkPos(845_012, -748_332);
        var far = chunk.getMiddleBlockPosition(216);
        // Only setup and teardown fetch the isolated column. No forced ticket.
        level.getChunk(chunk.x, chunk.z);
        var last = remote(level, far);
        RemotePair.connect(level, first, last, true);
        var p = operator(h);
        p.select(h, far, "to unlink");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!level.hasChunkAt(far) && last.isRemoved()
                && level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null, "waiting for unload"))
          .thenExecute(() -> {
              p.select(h, a, "unloaded");
              p.select(h, a, "unloaded");
              p.select(h, b, "to link");
              p.select(h, a, "unloaded");
              h.assertTrue(!level.hasChunkAt(far) && far.equals(RemotePair.target(first))
                      && RemotePair.target(other) == null, "cold peer loaded or changed");
          }).thenIdle(24).thenExecute(() -> {
              h.assertTrue(!level.hasChunkAt(far) && !level.getForcedChunks().contains(chunk.toLong())
                      && level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null, "probe promoted the peer");
              level.getChunk(chunk.x, chunk.z);
              h.assertTrue(far.equals(RemotePair.peer(first)), "cold pair lost");
              p.select(h, a, "to unlink");
              p.select(h, far, "disconnected");
              level.removeBlock(far, false);
          }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void mixedCogAndDriveRequireOneWorldAndFreshConsent(GameTestHelper h) {
        var level = h.getLevel();
        var nether = level.getServer().getLevel(Level.NETHER);
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var far = new BlockPos(b.getX(), nether.getMaxBuildHeight() - 20, b.getZ());
        var cog = SolarThermalContent.COG.get().defaultBlockState();
        level.setBlockAndUpdate(a, SolarThermalContent.DRIVE.get().defaultBlockState());
        level.setBlockAndUpdate(b, cog);
        var p = operator(h);
        p.select(h, a, "to link");
        nether.getChunkAt(far);
        h.assertTrue(nether.isEmptyBlock(far), "expected empty Nether control");
        try {
            nether.setBlockAndUpdate(far, cog);
            p.setServerLevel(nether);
            p.select(h, far, "Selection expired");
            h.assertTrue(RemotePair.target(nether.getBlockEntity(far)) == null, "cross-world pair");
        } finally {
            p.setServerLevel(level);
            nether.removeBlock(far, false);
        }
        p.select(h, a, "to link");
        p.select(h, b, "Linked");
        p.select(h, b, "to unlink");
        pair(h, a, b);
        p.select(h, a, "Select again");
        h.assertTrue(RemotePair.target(level.getBlockEntity(a)) == null, "stale drive link");
        h.succeed();
    }
}
