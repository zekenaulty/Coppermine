package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A fresh, server-side test of the installed machines. Only real processing and deliveries report here. */
final class WorkshopTrial {
    private WorkshopTrial() {}
    static final String KEY = "WorkshopTrial";
    private static final String SIGNATURE = "WorkshopTestId";

    private static Item product(VillageBlueprint f) {
        return switch (f) {
            case MILL_HOUSE -> AllItems.WHEAT_FLOUR.get();
            case PRESS_HOUSE -> AllItems.COPPER_SHEET.get();
            case MIX_HOUSE -> Items.DIRT;
            case SAWMILL -> Items.STRIPPED_OAK_LOG;
            case WASH_HOUSE -> BuiltInRegistries.ITEM.get(Copperline.id("washed_iron_grain"));
            case BLAST_HOUSE -> Items.GLASS;
            default -> throw new IllegalArgumentException("No sample");
        };
    }

    private static BlockPos wheel(WorkshopLot lot, VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE -> lot.local(1, 2, 5);
            case PRESS_HOUSE, SAWMILL -> lot.local(5, 2, 2);
            case MIX_HOUSE -> lot.local(4, 2, 7);
            case WASH_HOUSE, BLAST_HOUSE -> lot.local(5, 2, 5);
            default -> throw new IllegalArgumentException("No wheel");
        };
    }

    private static boolean powered(ServerLevel level, WorkshopLot lot, VillageBlueprint f) {
        var pos = WorkshopPlan.anchor(lot, f);
        var wheelPos = wheel(lot, f);
        if (!level.hasChunkAt(pos) || !level.hasChunkAt(wheelPos)
                || !(level.getBlockEntity(pos) instanceof KineticBlockEntity machine)
                || !(level.getBlockEntity(wheelPos) instanceof WaterWheelBlockEntity source)
                || !HydraulicCommission.running(machine) || !machine.isSpeedRequirementFulfilled()
                || !HydraulicCommission.sourcesVisible(machine) || source.hasSource()
                || !HydraulicCommission.running(source) || !HydraulicCommission.waterDriven(source)) return false;
        var net = machine.getOrCreateNetwork();
        if (net.sources.size() != 1 || !net.sources.containsKey(source) || !net.members.containsKey(machine)
                || net.getActualCapacityOf(source) <= 0) return false;
        if (machine instanceof SawBlockEntity saw && saw.getItemMovementVec().dot(
                Vec3.atLowerCornerOf(lot.forward().getNormal())) <= 0) return false;
        return f != VillageBlueprint.WASH_HOUSE && f != VillageBlueprint.BLAST_HOUSE || WorkshopFanDrive.safe(level, lot, f);
    }

    private static boolean empty(BlockEntity machine) {
        if (machine instanceof MillstoneBlockEntity mill) {
            for (int i = 0; i < mill.outputInv.getSlots(); i++)
                if (!mill.outputInv.getStackInSlot(i).isEmpty()) return false;
            return mill.inputInv.getStackInSlot(0).isEmpty() && mill.timer <= 0;
        }
        if (machine instanceof DepotBlockEntity depot) return depot.getHeldItem().isEmpty();
        if (machine instanceof BasinBlockEntity basin)
            return basin.getInputInventory().isEmpty() && basin.getOutputInventory().isEmpty();
        if (machine instanceof SawBlockEntity saw) return saw.inventory.isEmpty();
        if (machine instanceof PrecisionExtractorEntity funnel) return funnel.buffered() == 0;
        return true;
    }

    /** All calls follow the full loaded-site check. Never consume a resource to inspect. */
    static String check(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, boolean starting) {
        if (!plan.ready(level, lot)) return "Build the marked parts and check obstructions first.";
        var f = plan.family();
        if (!powered(level, lot, f)) return "Check water flow, wheel-only power, speed and direction.";
        if (plan.stage() == 3) {
            var pos = WorkshopBays.output(f).at(lot);
            if (!(level.getBlockEntity(pos) instanceof PrecisionExtractorEntity out)) return "Fit the output funnel.";
            boolean found = false;
            for (var ghost : out.policy.ghosts) if (!ghost.isEmpty()) {
                if (!ghost.is(product(f))) return "Filter only the sample product on the exit funnel.";
                found = true;
            }
            if (!found) return "Filter the exit funnel to the product in How to.";
        }
        if (plan.stage() >= 4 && f == VillageBlueprint.MILL_HOUSE) {
            String issue = WorkshopMillTower.check(level, lot, plan.branch().equals("crusher"), plan.stage() == 5);
            if (!issue.isEmpty()) return issue;
        }
        for (var proof : plan.proofs()) {
            var be = level.getBlockEntity(proof.at(lot));
            if (be == null) return "A machine is missing. Check the marked site.";
            if (be instanceof KineticBlockEntity k && !HydraulicCommission.running(k)) return "Power the " + proof.activity() + " station.";
            if (be instanceof AbstractMechanicalGolemEntity golem && (!golem.hasLinkedWorkstation()
                    || !lot.local(0, 1, 6).equals(golem.locateCandidateWorkstationPos())))
                return "Check the crew faces and links to this Project Table.";
            if (be instanceof HydraulicWashingChamberEntity washer && !washer.mediumReady()) return "Fill the washing chamber with water.";
            if (f != VillageBlueprint.MILL_HOUSE && be instanceof IntegratedKilnEntity kiln
                    && (kiln.sideMode(Direction.UP) != MachineItemSides.Mode.INTAKE
                        || kiln.sideMode(Direction.DOWN) != MachineItemSides.Mode.OUTPUT
                        || kiln.sideMode(lot.forward().getClockWise()) != MachineItemSides.Mode.FUEL))
                return "Set kiln intake above, fuel at right, output below.";
            if (starting && plan.stage() <= 3 && !empty(be)) return "Clear the processing station and both funnel buffers.";
        }
        if (starting && plan.stage() <= 3 && (f == VillageBlueprint.PRESS_HOUSE || f == VillageBlueprint.SAWMILL)
                && !empty(level.getBlockEntity(lot.local(1, 1, f == VillageBlueprint.SAWMILL ? 3 : 2))))
            return "Collect the stock on the Depot before testing.";
        return "";
    }

    private static void mark(BlockEntity machine, UUID id) {
        machine.getPersistentData().putUUID(SIGNATURE, id);
        machine.getLevel().blockEntityChanged(machine.getBlockPos());
    }

    static void arm(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, CompoundTag ticket) {
        var id = UUID.randomUUID();
        ticket.putUUID(KEY, id);
        mark(level.getBlockEntity(wheel(lot, plan.family())), id);
        mark(level.getBlockEntity(WorkshopPlan.anchor(lot, plan.family())), id);
        for (var proof : plan.proofs()) {
            var be = level.getBlockEntity(proof.at(lot));
            var tag = new CompoundTag();
            tag.putUUID(KEY, id);
            tag.putString("Activity", proof.activity());
            tag.putString("Dimension", level.dimension().location().toString());
            tag.putLong("Ground", lot.ground().asLong());
            tag.putString("Facing", lot.forward().getName());
            tag.putString("Design", plan.family().name());
            tag.putInt("Target", plan.stage());
            tag.putString("Branch", plan.branch());
            be.getPersistentData().put(KEY, tag);
            level.blockEntityChanged(be.getBlockPos());
        }
    }

    private static boolean marked(BlockEntity be, UUID id) {
        return be != null && be.getPersistentData().hasUUID(SIGNATURE) && id.equals(be.getPersistentData().getUUID(SIGNATURE));
    }

    private static boolean sameDrive(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, UUID id) {
        return marked(level.getBlockEntity(wheel(lot, plan.family())), id)
            && marked(level.getBlockEntity(WorkshopPlan.anchor(lot, plan.family())), id);
    }

    private static boolean done(BlockEntity be, UUID id) {
        if (be == null) return false;
        var tag = be.getPersistentData().getCompound(KEY);
        return tag.hasUUID(KEY) && id.equals(tag.getUUID(KEY)) && tag.getBoolean("Done");
    }

    /** Event path only. A replaced wheel or a packed and moved machine cannot borrow a receipt. */
    static void produced(BlockEntity machine, String activity, Item output) {
        var tag = machine.getPersistentData().getCompound(KEY);
        if (!tag.hasUUID(KEY) || tag.getBoolean("Done") || !activity.equals(tag.getString("Activity"))
                || !(machine.getLevel() instanceof ServerLevel level)
                || !level.dimension().location().toString().equals(tag.getString("Dimension"))) return;
        var plan = WorkshopPlan.read(tag);
        var facing = Direction.byName(tag.getString("Facing"));
        if (plan == null || facing == null || !facing.getAxis().isHorizontal()) return;
        // Workshop starters require the named sample. Annexes commission the activity itself.
        if (plan.stage() <= 3 && !activity.equals("intake") && output != product(plan.family())) return;
        var lot = WorkshopLot.of(plan.family(), BlockPos.of(tag.getLong("Ground")), facing);
        var id = tag.getUUID(KEY);
        if (plan.proofs().stream().noneMatch(p -> p.activity().equals(activity) && p.at(lot).equals(machine.getBlockPos()))
                || !plan.ready(level, lot) || !sameDrive(level, lot, plan, id) || !powered(level, lot, plan.family())) return;
        if (plan.stage() == 3) {
            // The starter proof is always first in the plan. Require a paid feed, then work, then shipment.
            if (!activity.equals("intake") && !done(level.getBlockEntity(WorkshopBays.input(plan.family()).at(lot)), id)) return;
            if (activity.equals("delivery") && !done(level.getBlockEntity(plan.proofs().getFirst().at(lot)), id)) return;
        }
        tag.putBoolean("Done", true);
        level.blockEntityChanged(machine.getBlockPos());
    }

    static boolean acceptedInput(PrecisionExtractorEntity funnel, Item item) {
        var tag = funnel.getPersistentData().getCompound(KEY);
        if (!tag.hasUUID(KEY) || tag.getBoolean("Done") || !"intake".equals(tag.getString("Activity"))) return false;
        var f = WorkshopLot.family(tag);
        if (f == null) return false;
        if (f == VillageBlueprint.MIX_HOUSE) {
            int bit = item == Items.SAND ? 1 : item == Items.GRAVEL ? 2 : item == Items.CLAY_BALL ? 4 : 0;
            if (bit == 0) return false;
            tag.putInt("Ingredients", tag.getInt("Ingredients") | bit);
            return tag.getInt("Ingredients") == 7;
        }
        return switch (f) {
            case MILL_HOUSE -> item == Items.WHEAT;
            case PRESS_HOUSE -> item == Items.COPPER_INGOT;
            case SAWMILL -> item == Items.OAK_LOG;
            case WASH_HOUSE -> BuiltInRegistries.ITEM.getKey(item).equals(Copperline.id("iron_fines"));
            case BLAST_HOUSE -> item == Items.SAND;
            default -> false;
        };
    }

    static boolean acceptedOutput(PrecisionExtractorEntity funnel, Item item) {
        var tag = funnel.getPersistentData().getCompound(KEY);
        if (!tag.hasUUID(KEY) || tag.getBoolean("Done") || !"delivery".equals(tag.getString("Activity"))) return false;
        var f = WorkshopLot.family(tag);
        return f != null && f.workshop() && product(f) == item;
    }

    static String remaining(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, CompoundTag ticket) {
        if (!ticket.hasUUID(KEY)) return "Choose Test before feeding the machines.";
        var id = ticket.getUUID(KEY);
        if (!sameDrive(level, lot, plan, id)) return "Drive changed. Start a new test.";
        if (plan.stage() == 3 && !done(level.getBlockEntity(WorkshopBays.input(plan.family()).at(lot)), id))
            return "Feed the supply barrel for a fresh test.";
        for (var proof : plan.proofs()) {
            var machine = level.getBlockEntity(proof.at(lot));
            if (done(machine, id)) continue;
            if (machine == null || !machine.getPersistentData().getCompound(KEY).hasUUID(KEY)
                    || !id.equals(machine.getPersistentData().getCompound(KEY).getUUID(KEY))) return "Machine changed. Start a new test.";
            return "Waiting for " + proof.activity() + " at " + proof.at(lot).toShortString() + ".";
        }
        return "";
    }

    static void clear(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, CompoundTag ticket) {
        if (!ticket.hasUUID(KEY)) return;
        var id = ticket.getUUID(KEY);
        for (var proof : plan.proofs()) {
            var pos = proof.at(lot);
            if (!level.hasChunkAt(pos)) continue;
            var be = level.getBlockEntity(pos);
            if (be == null) continue;
            var tag = be.getPersistentData().getCompound(KEY);
            if (tag.hasUUID(KEY) && id.equals(tag.getUUID(KEY))) {
                be.getPersistentData().remove(KEY);
                level.blockEntityChanged(pos);
            }
        }
        for (var pos : java.util.List.of(WorkshopPlan.anchor(lot, plan.family()), wheel(lot, plan.family()))) {
            if (!level.hasChunkAt(pos)) continue;
            var be = level.getBlockEntity(pos);
            if (marked(be, id)) {
                be.getPersistentData().remove(SIGNATURE);
                level.blockEntityChanged(pos);
            }
        }
    }
}
