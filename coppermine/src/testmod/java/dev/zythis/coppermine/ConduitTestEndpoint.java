package dev.zythis.coppermine;

import com.simibubi.create.foundation.fluid.CombinedTankWrapper;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Test-only handlers. Direct stock changes send no notifications. Each fixture owns its counters. */
@EventBusSubscriber(modid = "coppermine", bus = EventBusSubscriber.Bus.MOD)
public final class ConduitTestEndpoint {
    private static final AttachmentType<ConduitTestEndpoint> DATA =
            AttachmentType.builder(() -> new ConduitTestEndpoint(1, 1)).build();

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Copperline.id("qa_conduit_endpoint"), () -> DATA);
    }

    @SubscribeEvent
    public static void capabilities(RegisterCapabilitiesEvent event) {
        // A block entity with no native storage. Untagged blocks still return null.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BlockEntityType.ENCHANTING_TABLE, (be, face) -> {
            var endpoint = be.getExistingDataOrNull(DATA);
            if (endpoint == null) return null;
            endpoint.itemLookups++;
            return endpoint.items;
        });
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, BlockEntityType.ENCHANTING_TABLE, (be, face) -> {
            var endpoint = be.getExistingDataOrNull(DATA);
            if (endpoint == null) return null;
            endpoint.fluidLookups++;
            return endpoint.receiver == null ? endpoint.fluids : endpoint.receiver;
        });
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BlockEntityType.ENCHANTING_TABLE, (be, face) -> {
            var endpoint = be.getExistingDataOrNull(DATA);
            return endpoint == null ? null : endpoint.energy;
        });
    }

    static ConduitTestEndpoint place(ServerLevel level, BlockPos pos, int slots, int tanks) {
        level.setBlockAndUpdate(pos, Blocks.ENCHANTING_TABLE.defaultBlockState());
        var endpoint = new ConduitTestEndpoint(slots, tanks);
        level.getBlockEntity(pos).setData(DATA, endpoint);
        level.invalidateCapabilities(pos);
        return endpoint;
    }

    /** Earlier GameTest plots keep ticking. Stop their pulls before another viewer shares the level budget. */
    static void stopAfterTest(GameTestHelper h, CopperlineConduitEntity node, Direction arm) {
        h.testInfo.addListener(new GameTestListener() {
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { stop(); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { stop(); }
            @Override public void testAddedForRerun(GameTestInfo before, GameTestInfo after, GameTestRunner runner) { stop(); }

            private void stop() {
                var level = h.getLevel();
                var pos = node.getBlockPos();
                if (node.isRemoved() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != node) return;
                boolean changed = false;
                for (var port : node.routes(ConduitDomain.ITEM, arm)) {
                    if (!port.extract) continue;
                    port.extract = false;
                    changed = true;
                }
                if (changed) node.portsChanged();
            }
        });
    }

    int itemLookups, fluidLookups, itemProbes, tankReads, drainProbes, energyProbes;
    boolean locked, rejectCommit;
    Runnable beforeInsert;
    Runnable onInsertProbe;
    final ItemStackHandler items;
    final FluidTank[] tanks;
    FluidTank receiver;
    final CombinedTankWrapper fluids;
    final EnergyStorage energy = new EnergyStorage(500_000) {
        @Override public int extractEnergy(int amount, boolean simulate) {
            if (simulate) energyProbes++;
            return super.extractEnergy(amount, simulate);
        }
    };

    private ConduitTestEndpoint(int slots, int tankCount) {
        items = new ItemStackHandler(slots) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate && onInsertProbe != null) {
                    var callback = onInsertProbe;
                    onInsertProbe = null;
                    callback.run();
                }
                if (!simulate && beforeInsert != null) {
                    var callback = beforeInsert;
                    beforeInsert = null;
                    callback.run();
                }
                return rejectCommit && !simulate ? stack : super.insertItem(slot, stack, simulate);
            }

            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (simulate) itemProbes++;
                return locked ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
            }
        };
        tanks = new FluidTank[tankCount];
        Arrays.setAll(tanks, i -> new FluidTank(320_000));
        fluids = new CombinedTankWrapper(tanks) {
            @Override public FluidStack getFluidInTank(int tank) {
                tankReads++;
                return super.getFluidInTank(tank);
            }

            @Override public FluidStack drain(FluidStack resource, FluidAction action) {
                if (action.simulate()) drainProbes++;
                return locked ? FluidStack.EMPTY : super.drain(resource, action);
            }
        };
    }
}
