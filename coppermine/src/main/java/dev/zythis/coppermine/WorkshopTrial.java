package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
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
import net.minecraft.world.level.block.entity.BlockEntity;

/** Live installation checks plus production receipts for legacy tickets and automated recipe probes. */
final class WorkshopTrial {
    private WorkshopTrial() {}
    static final String KEY = "WorkshopTrial";
    private static final String SIGNATURE = "WorkshopTestId";

    // Older tickets omit this field and retain the original sheet / dirt samples.
    private static final String ALTERNATE = "ProcessBatch";

    private static Item product(VillageBlueprint f, boolean alternate) {
        return switch (f) {
            case MILL_HOUSE -> AllItems.WHEAT_FLOUR.get();
            case PRESS_HOUSE -> alternate ? Items.COBBLED_DEEPSLATE : AllItems.COPPER_SHEET.get();
            case MIX_HOUSE -> alternate ? AllItems.BRASS_INGOT.get() : Items.DIRT;
            case SAWMILL -> SawmillCut.forOrder(alternate).output();
            case WASH_HOUSE -> BuiltInRegistries.ITEM.get(Copperline.id("washed_iron_grain"));
            case BLAST_HOUSE -> Items.GLASS;
            default -> throw new IllegalArgumentException("No sample");
        };
    }

    /** The exit selects a single job. A mixed filter cannot earn credit for either recipe. */
    private static Item exitFilter(ServerLevel level, WorkshopLot lot, VillageBlueprint family) {
        if (!(level.getBlockEntity(WorkshopBays.output(family, lot.floorMill()).at(lot)) instanceof PrecisionExtractorEntity out))
            return Items.AIR;
        Item selected = Items.AIR;
        for (var ghost : out.policy.ghosts) if (!ghost.isEmpty()) {
            if (selected != Items.AIR && !ghost.is(selected)) return Items.AIR;
            selected = ghost.getItem();
        }
        return selected;
    }

    private static boolean compacting(ServerLevel level, WorkshopLot lot) {
        return AllBlocks.BASIN.has(level.getBlockState(lot.local(1, 1, 2)));
    }

    static BlockPos wheel(WorkshopLot lot, VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE -> lot.local(1, 2, 5);
            case PRESS_HOUSE, SAWMILL -> lot.local(5, 2, 2);
            case MIX_HOUSE -> lot.local(4, 2, 7);
            case WASH_HOUSE, BLAST_HOUSE -> lot.local(5, 2, 5);
            default -> throw new IllegalArgumentException("No wheel");
        };
    }

    private static boolean powered(ServerLevel level, WorkshopLot lot, VillageBlueprint f) {
        return WorkshopDrive.issue(level, lot, f).isEmpty();
    }

    /** A golem can also be powered vertically. The designated rear dock must carry this load. */
    private static boolean annexDrive(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, BlockEntity station) {
        if (plan.stage() < 4 || plan.family() == VillageBlueprint.MILL_HOUSE) return true;
        BlockPos socket;
        if (station instanceof AbstractMechanicalGolemEntity golem)
            socket = golem.getBlockPos().relative(golem.facing().getOpposite());
        else if (station instanceof HydraulicWashingChamberEntity) socket = lot.local(0, 5, 6);
        else return true;
        var machine = (KineticBlockEntity) station;
        return socket.equals(machine.source) && level.hasChunkAt(socket)
            && level.getBlockEntity(socket) instanceof KineticBlockEntity input
            && HydraulicCommission.running(input) && HydraulicCommission.compactPower(machine)
            && input.getOrCreateNetwork() == machine.getOrCreateNetwork();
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
    static String fittingIssue(ServerLevel level, WorkshopLot lot, VillageBlueprint family) {
        var plan = WorkshopPlan.of(family, 3, "automatic", lot.floorMill());
        if (!plan.ready(level, lot) || !powered(level, lot, family)) return "Restore the original automatic line and water power.";
        if (!(level.getBlockEntity(WorkshopBays.input(family, lot.floorMill()).at(lot)) instanceof PrecisionExtractorEntity feed)
                || !(level.getBlockEntity(WorkshopBays.output(family, lot.floorMill()).at(lot)) instanceof PrecisionExtractorEntity output))
            return "Both installed Precision Funnels must be present.";
        // Keep custom orders and filters intact.
        return (fittingStop("Feed", feed) + " " + fittingStop("Output", output)).trim();
    }

    private static String fittingStop(String role, PrecisionExtractorEntity funnel) {
        if (funnel.enabledForFitting()) return "";
        return role + " funnel " + switch (funnel.policy.redstone) {
            case WITH_SIGNAL -> "is waiting for a redstone signal.";
            case WITHOUT_SIGNAL -> "is paused by a redstone signal.";
            case ONE_BATCH_PER_PULSE -> "is waiting for a pulse.";
            case ALWAYS -> "is stopped.";
        };
    }

    static String check(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, boolean starting) {
        var f = plan.family();
        var issue = plan.issue(level, lot);
        if (!issue.isEmpty()) return issue;
        issue = WorkshopDrive.issue(level, lot, f);
        if (!issue.isEmpty()) return issue;
        // Only a recipe probe needs the sample filter. An installed line may already be working on another order.
        if (starting && plan.routes() != null && plan.stage() <= 3) {
            var job = WorkshopShipment.selection(level, lot, plan);
            if (job.isEmpty()) return "Set a complete delivery route for the test.";
            if (f == VillageBlueprint.WASH_HOUSE) {
                if (WashOrderGuide.plateBusy(level, lot.local(1, 1, 2), lot.forward().getOpposite()))
                    return "Empty the wet Depot and collect all side products first.";
            } else if (f == VillageBlueprint.SAWMILL) {
                var wait = SawmillOrderGuide.returnWait(level, lot.local(1, 3, 3));
                if (!wait.isEmpty()) return wait;
                for (var jobSpec : plan.routes().jobs().installed(level, lot, plan.stage())) {
                    if (!jobSpec.key().equals(job)) continue;
                    for (var target : jobSpec.targets())
                        if (level.getBlockEntity(target.pos()) instanceof CopperlineConduitEntity pipe
                                && pipe.hasPrecisionWork()) return "Finish the partial conduit delivery before testing.";
                }
            } else {
                int basin = f == VillageBlueprint.MIX_HOUSE ? 1 : -1;
                var bowl = level.getBlockEntity(lot.local(basin, 1, 2));
                if (!empty(bowl)) return "Empty the Basin before testing.";
                if (WorkshopShipment.mixing(job)) {
                    // Create's isEmpty() omits the spout overflow. Inspect it only when arming
                    // this diagnostic. Never read inventory in the conduit observation callback.
                    if (!(bowl instanceof BasinBlockEntity mixerBasin) || !mixerBasin.isEmpty()
                            || !bowl.saveCustomOnly(level.registryAccess()).getList("Overflow", 10).isEmpty())
                        return "Let the Basin and its overflow empty before testing.";
                    for (int depth : new int[]{1, 3}) {
                        if (level.getBlockEntity(lot.local(1, 1, depth)) instanceof CopperlineConduitEntity pipe
                                && pipe.hasPrecisionWork()) return "Finish the partial conduit delivery before testing.";
                    }
                }
            }
        } else if (starting && plan.stage() == 3) {
            Item selected = exitFilter(level, lot, f);
            if (f == VillageBlueprint.PRESS_HOUSE) {
                boolean basin = compacting(level, lot);
                if (selected != product(f, basin)) return basin
                    ? "Filter only Cobbled Deepslate for the Basin."
                    : "Filter only Copper Sheet for the Depot.";
            } else if (f == VillageBlueprint.SAWMILL) {
                if (SawmillCut.forFilter(selected) == null) return "Filter only Stripped Oak Log or only Oak Planks.";
            } else if (f == VillageBlueprint.MIX_HOUSE && selected == AllItems.BRASS_INGOT.get()) {
                if (!VillageBlueprint.basinHeater(level.getBlockState(lot.local(1, 0, 2))))
                    return "Fit a heater under the Basin or filter only Dirt.";
            } else if (selected != product(f, false)) return "Filter the exit to just one product from How to.";
        }
        if (plan.stage() >= 4 && f == VillageBlueprint.BLAST_HOUSE && BlastHouse.hold(level, lot))
            return "Check the hood and front drive. Remove the kiln's redstone cutoff to resume.";
        if (plan.stage() >= 4 && f == VillageBlueprint.MILL_HOUSE) {
            issue = WorkshopMillTower.check(level, lot, plan.branch().equals("crusher"), plan.stage() == 5);
            if (!issue.isEmpty()) return issue;
        }
        for (var proof : plan.proofs()) {
            var be = level.getBlockEntity(proof.at(lot));
            if (be == null) return "A machine is missing. Check the marked site.";
            if (be instanceof KineticBlockEntity k && !HydraulicCommission.running(k)) return "Power the " + proof.activity() + " station.";
            if (!annexDrive(level, lot, plan, be))
                return "Power the " + proof.activity() + " socket from a loaded water mill.";
            // A traveling worker leaves a linked dock behind. Both crew members must be here.
            if (be instanceof AbstractMechanicalGolemEntity worker && worker.mobility.away())
                return "Wait for the crew to return to their docks.";
            if (be instanceof AbstractMechanicalGolemEntity golem && (!golem.hasLinkedWorkstation()
                    || !lot.local(0, 1, 6).equals(golem.locateCandidateWorkstationPos())))
                return "Check the crew faces and links to this Project Table.";
            if (be instanceof HydraulicWashingChamberEntity washer && !washer.mediumReady()) return "Fill the washing chamber with water.";
            if (f != VillageBlueprint.MILL_HOUSE && be instanceof IntegratedKilnEntity kiln
                    && (kiln.sideMode(Direction.UP) != MachineItemSides.Mode.INTAKE
                        || kiln.sideMode(Direction.DOWN) != MachineItemSides.Mode.OUTPUT
                        || kiln.sideMode(lot.forward().getClockWise()) != MachineItemSides.Mode.FUEL))
                return "Set kiln intake above, fuel at right, output below.";
            if (starting && plan.stage() <= 3 && !empty(be)) return f == VillageBlueprint.SAWMILL
                ? "Let the blade and its output clear." : "Clear the processing station and both funnel buffers.";
        }
        if (starting && plan.stage() <= 3 && (f == VillageBlueprint.PRESS_HOUSE || f == VillageBlueprint.SAWMILL)) {
            var surface = level.getBlockEntity(lot.local(1, 1, f == VillageBlueprint.SAWMILL ? 3 : 2));
            if (!(surface instanceof DepotBlockEntity || surface instanceof BasinBlockEntity))
                return "Check the work surface before testing.";
            if (!empty(surface)) return "Empty the Depot or Basin before testing.";
        }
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
        boolean alternate = false;
        if (plan.stage() <= 3 && plan.family() == VillageBlueprint.PRESS_HOUSE) {
            if (plan.routes() != null) {
                var job = WorkshopShipment.selection(level, lot, plan);
                ticket.putString(WorkshopShipment.JOB, job);
                alternate = !plan.routes().basinProduct().apply(job).isEmpty();
                if (plan.stage() == 3) WorkshopShipment.start(level, lot, plan, ticket);
            } else alternate = compacting(level, lot);
            mark(level.getBlockEntity(lot.local(alternate && plan.routes() != null ? -1 : 1, 1, 2)), id);
        } else if (plan.stage() <= 3 && plan.family() == VillageBlueprint.WASH_HOUSE && plan.routes() != null) {
            var job = WorkshopShipment.selection(level, lot, plan);
            ticket.putString(WorkshopShipment.JOB, job);
            if (!job.equals("hand_wash")) WorkshopShipment.start(level, lot, plan, ticket);
        } else if (plan.stage() <= 3 && plan.family() == VillageBlueprint.MIX_HOUSE) {
            var job = WorkshopShipment.selection(level, lot, plan);
            ticket.putString(WorkshopShipment.JOB, job);
            if (WorkshopShipment.mixing(job)) WorkshopShipment.start(level, lot, plan, ticket);
        } else if (plan.stage() <= 3 && plan.family() == VillageBlueprint.SAWMILL && plan.routes() != null) {
            ticket.putString(WorkshopShipment.JOB, WorkshopShipment.selection(level, lot, plan));
            mark(level.getBlockEntity(lot.local(1, 1, 3)), id);
            WorkshopShipment.start(level, lot, plan, ticket);
        }
        for (var proof : plan.proofs()) {
            var be = level.getBlockEntity(proof.at(lot));
            var tag = new CompoundTag();
            if (ticket.contains(WorkshopShipment.JOB)) {
                if (plan.family() == VillageBlueprint.PRESS_HOUSE && proof.activity().equals("compacting") != alternate) continue;
                tag.putString(WorkshopShipment.JOB, ticket.getString(WorkshopShipment.JOB));
            }
            tag.putUUID(KEY, id);
            tag.putString("Activity", proof.activity());
            tag.putString("Dimension", level.dimension().location().toString());
            tag.putLong("Ground", lot.ground().asLong());
            tag.putString("Facing", lot.forward().getName());
            tag.putString("Design", plan.family().name());
            if (lot.floorMill()) tag.putInt("LayoutVersion", lot.version());
            tag.putInt("Target", plan.stage());
            tag.putString("Branch", plan.branch());
            tag.putBoolean(ALTERNATE, alternate);
            be.getPersistentData().put(KEY, tag);
            level.blockEntityChanged(be.getBlockPos());
        }
    }

    private static boolean marked(BlockEntity be, UUID id) {
        return be != null && be.getPersistentData().hasUUID(SIGNATURE) && id.equals(be.getPersistentData().getUUID(SIGNATURE));
    }

    private static boolean sameDrive(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, UUID id) {
        var machine = level.getBlockEntity(WorkshopPlan.anchor(lot, plan.family()));
        if (!marked(machine, id) || !marked(level.getBlockEntity(wheel(lot, plan.family())), id)) return false;
        if (plan.family() == VillageBlueprint.SAWMILL && plan.stage() <= 3 && plan.routes() != null)
            return marked(level.getBlockEntity(lot.local(1, 1, 3)), id);
        if (plan.family() == VillageBlueprint.PRESS_HOUSE && plan.stage() <= 3) {
            if (plan.routes() != null) {
                for (var proof : plan.proofs()) {
                    var head = level.getBlockEntity(proof.at(lot));
                    if (head == null) continue;
                    var tag = head.getPersistentData().getCompound(KEY);
                    if (tag.hasUUID(KEY) && id.equals(tag.getUUID(KEY)) && tag.contains(ALTERNATE)
                            && tag.getBoolean(ALTERNATE) == proof.activity().equals("compacting"))
                        return marked(level.getBlockEntity(proof.at(lot).below(2)), id);
                }
                return false;
            }
            var surface = level.getBlockEntity(lot.local(1, 1, 2));
            // Older sheet trials predate both ProcessBatch and Basin support.
            if (!machine.getPersistentData().getCompound(KEY).contains(ALTERNATE))
                return surface instanceof DepotBlockEntity;
            return marked(surface, id);
        }
        return true;
    }

    private static boolean done(BlockEntity be, UUID id) {
        if (be == null) return false;
        var tag = be.getPersistentData().getCompound(KEY);
        return tag.hasUUID(KEY) && id.equals(tag.getUUID(KEY)) && tag.getBoolean("Done");
    }

    /** Event path only. A replaced wheel or a packed and moved machine cannot borrow a receipt. */
    static void produced(BlockEntity machine, String activity, Item output) {
        produced(machine, activity, output, 1);
    }

    static void produced(BlockEntity machine, String activity, Item output, long units) {
        var tag = machine.getPersistentData().getCompound(KEY);
        if (!tag.hasUUID(KEY) || tag.getBoolean("Done") || !activity.equals(tag.getString("Activity"))
                || !(machine.getLevel() instanceof ServerLevel level)
                || !level.dimension().location().toString().equals(tag.getString("Dimension"))) return;
        var plan = WorkshopPlan.read(tag);
        var facing = Direction.byName(tag.getString("Facing"));
        if (plan == null || facing == null || !facing.getAxis().isHorizontal()) return;
        // Workshop starters require the named sample. Annexes commission the activity itself.
        boolean handMix = plan.stage() == 2 && plan.family() == VillageBlueprint.MIX_HOUSE
            && (!tag.contains(WorkshopShipment.JOB) || tag.getString(WorkshopShipment.JOB).equals("hand_mix"))
            && (output == AllItems.BRASS_INGOT.get() || output == Items.DIRT);
        var job = tag.getString(WorkshopShipment.JOB);
        boolean sawing = plan.stage() <= 3 && plan.family() == VillageBlueprint.SAWMILL && tag.contains(WorkshopShipment.JOB);
        boolean washing = plan.stage() <= 3 && plan.family() == VillageBlueprint.WASH_HOUSE
            && tag.contains(WorkshopShipment.JOB) && !job.equals("hand_wash");
        if (!washing && !sawing && plan.stage() <= 3 && !activity.equals("intake") && !handMix && !WorkshopShipment.mixing(job)
                && output != (tag.contains(WorkshopShipment.JOB) ? WorkshopShipment.sample(tag.getString(WorkshopShipment.JOB))
                    : product(plan.family(), tag.getBoolean(ALTERNATE)))) return;
        var lot = WorkshopLot.of(plan.family(), BlockPos.of(tag.getLong("Ground")), facing, plan.floorMill());
        var id = tag.getUUID(KEY);
        if (machine.isRemoved() || level.getBlockEntity(machine.getBlockPos()) != machine
                || plan.proofs().stream().noneMatch(p -> p.activity().equals(activity) && p.at(lot).equals(machine.getBlockPos()))
                || !plan.ready(level, lot) || !sameDrive(level, lot, plan, id) || !powered(level, lot, plan.family())
                || !annexDrive(level, lot, plan, machine)) {
            if (washing || WorkshopShipment.mixing(job)) WorkshopShipment.stop(level, id);
            return;
        }
        if (plan.stage() == 3 && plan.routes() == null) {
            if (exitFilter(level, lot, plan.family()) != product(plan.family(), tag.getBoolean(ALTERNATE))) return;
            // The starter proof is always first in the plan. Require a paid feed, then work, then shipment.
            if (!activity.equals("intake") && !done(level.getBlockEntity(WorkshopBays.input(plan.family(), lot.floorMill()).at(lot)), id)) return;
            if (activity.equals("delivery")) {
                if (!done(level.getBlockEntity(plan.proofs().getFirst().at(lot)), id)) return;
                int need = switch (plan.family()) {
                    case MIX_HOUSE, WASH_HOUSE -> 2;
                    case SAWMILL -> tag.getBoolean(ALTERNATE) ? 6 : 1;
                    default -> 1;
                };
                int shipped = (int) Math.min(need, tag.getInt("Shipped") + Math.min(need, units));
                tag.putInt("Shipped", shipped);
                if (shipped < need) {
                    level.blockEntityChanged(machine.getBlockPos());
                    return;
                }
            }
        }
        if (washing && (!job.equals(WorkshopShipment.selection(level, lot, plan))
                || !WorkshopShipment.washed(level, id, output, units))) return;
        if (sawing && (!(machine instanceof SawBlockEntity saw) || !job.equals(WorkshopShipment.selection(level, lot, plan))
                || !WorkshopShipment.sawn(level, id, output, units, saw.inventory.getStackInSlot(1).getCount()))) return;
        if (WorkshopShipment.mixing(job) && !WorkshopShipment.mixed(level, id,
                job.equals(WorkshopShipment.selection(level, lot, plan)) ? output : null)) return;
        tag.putBoolean("Done", true);
        level.blockEntityChanged(machine.getBlockPos());
    }

    static boolean acceptedInput(PrecisionExtractorEntity funnel, Item item, int moved) {
        var tag = funnel.getPersistentData().getCompound(KEY);
        if (!tag.hasUUID(KEY) || tag.getBoolean("Done") || !"intake".equals(tag.getString("Activity"))) return false;
        var f = WorkshopLot.family(tag);
        if (f == null || moved <= 0 || !(funnel.getLevel() instanceof ServerLevel level)
                || funnel.isRemoved() || level.getBlockEntity(funnel.getBlockPos()) != funnel
                || !level.dimension().location().toString().equals(tag.getString("Dimension"))) return false;
        var plan = WorkshopPlan.read(tag);
        var facing = Direction.byName(tag.getString("Facing"));
        if (plan == null || plan.stage() != 3 || facing == null || !facing.getAxis().isHorizontal()) return false;
        var lot = WorkshopLot.of(f, BlockPos.of(tag.getLong("Ground")), facing, plan.floorMill());
        // A partial batch must meet the same live requirements as its last ingredient.
        if (!WorkshopBays.input(f, lot.floorMill()).at(lot).equals(funnel.getBlockPos()) || !plan.ready(level, lot)
                || !sameDrive(level, lot, plan, tag.getUUID(KEY)) || !powered(level, lot, f)
                || exitFilter(level, lot, f) != product(f, tag.getBoolean(ALTERNATE))) return false;
        boolean alternate = tag.getBoolean(ALTERNATE);
        if (alternate && f == VillageBlueprint.PRESS_HOUSE) {
            // Two stone can arrive in one transfer or in two successive turns.
            if (item == Items.STONE) tag.putInt("Stone", Math.min(2, tag.getInt("Stone") + moved));
            else if (item == Items.GRAVEL) tag.putBoolean("Gravel", true);
            else return false;
            return tag.getInt("Stone") == 2 && tag.getBoolean("Gravel");
        }
        if (f == VillageBlueprint.MIX_HOUSE) {
            int bit;
            if (alternate) bit = item == Items.COPPER_INGOT ? 1 : item == AllItems.ZINC_INGOT.get() ? 2 : 0;
            else bit = item == Items.SAND ? 1 : item == Items.GRAVEL ? 2 : item == Items.CLAY_BALL ? 4 : 0;
            if (bit == 0) return false;
            tag.putInt("Ingredients", tag.getInt("Ingredients") | bit);
            return tag.getInt("Ingredients") == (alternate ? 3 : 7);
        }
        return switch (f) {
            case MILL_HOUSE -> item == Items.WHEAT;
            case PRESS_HOUSE -> item == Items.COPPER_INGOT;
            case SAWMILL -> item == SawmillCut.forOrder(alternate).input();
            case WASH_HOUSE -> BuiltInRegistries.ITEM.getKey(item).equals(Copperline.id("iron_fines"));
            case BLAST_HOUSE -> item == Items.SAND;
            default -> false;
        };
    }

    static boolean acceptedOutput(PrecisionExtractorEntity funnel, Item item) {
        var tag = funnel.getPersistentData().getCompound(KEY);
        if (!tag.hasUUID(KEY) || tag.getBoolean("Done") || !"delivery".equals(tag.getString("Activity"))) return false;
        var f = WorkshopLot.family(tag);
        return f != null && f.workshop() && product(f, tag.getBoolean(ALTERNATE)) == item;
    }

    static String remaining(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, CompoundTag ticket) {
        if (!ticket.hasUUID(KEY)) return "No production probe is armed.";
        var id = ticket.getUUID(KEY);
        if (!sameDrive(level, lot, plan, id)) return "Drive changed. Start a new test.";
        if (plan.routes() != null && plan.stage() <= 3) {
            var job = ticket.getString(WorkshopShipment.JOB);
            if (!job.equals(WorkshopShipment.selection(level, lot, plan))) {
                if (plan.family() == VillageBlueprint.WASH_HOUSE || WorkshopShipment.mixing(job)) WorkshopShipment.stop(level, id);
                return "Job changed. Start a new test.";
            }
            if (plan.family() == VillageBlueprint.WASH_HOUSE) {
                if (!job.equals("hand_wash")) {
                    var wait = WorkshopShipment.remaining(level, id, job);
                    if (!wait.isEmpty()) return wait;
                }
                return done(level.getBlockEntity(lot.local(1, 1, 2)), id) ? "" : "Waiting for the wet Depot.";
            }
            if (WorkshopShipment.mixing(job) || plan.family() == VillageBlueprint.SAWMILL) {
                var outstanding = WorkshopShipment.remaining(level, id, job);
                if (!outstanding.isEmpty()) return outstanding;
                if (done(level.getBlockEntity(lot.local(1, 1, 2)), id)) return "";
                return plan.family() == VillageBlueprint.SAWMILL ? "Saw changed. Start a new test." : "Basin changed. Start a new test.";
            }
            boolean basin = !plan.routes().basinProduct().apply(job).isEmpty();
            var proof = plan.family() == VillageBlueprint.MIX_HOUSE ? lot.local(1, 1, 2) : lot.local(basin ? -1 : 1, 3, 2);
            if (!done(level.getBlockEntity(proof), id)) return "Waiting for " + job + ".";
            return plan.stage() == 3 ? WorkshopShipment.remaining(level, id, job) : "";
        }
        if (plan.stage() == 3) {
            var feed = level.getBlockEntity(WorkshopBays.input(plan.family(), lot.floorMill()).at(lot));
            if (feed == null || !feed.getPersistentData().getCompound(KEY).hasUUID(KEY))
                return "Feed funnel changed. Start a new test.";
            boolean alternate = feed.getPersistentData().getCompound(KEY).getBoolean(ALTERNATE);
            if (exitFilter(level, lot, plan.family()) != product(plan.family(), alternate))
                return "Filter changed. Start a new test.";
            if (!done(feed, id)) return "Feed the supply barrel for a fresh test.";
        }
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
        if (ticket.contains(WorkshopShipment.JOB)) {
            WorkshopShipment.stop(level, id);
            ticket.remove(WorkshopShipment.JOB);
            if (plan.family() == VillageBlueprint.SAWMILL) clearMark(level, lot.local(1, 1, 3), id);
            if (plan.family() == VillageBlueprint.PRESS_HOUSE) clearMark(level, lot.local(-1, 1, 2), id);
        }
        clearMark(level, WorkshopPlan.anchor(lot, plan.family()), id);
        clearMark(level, wheel(lot, plan.family()), id);
        if (plan.family() == VillageBlueprint.PRESS_HOUSE && plan.stage() <= 3)
            clearMark(level, lot.local(1, 1, 2), id);
    }

    private static void clearMark(ServerLevel level, BlockPos pos, UUID id) {
        if (!level.hasChunkAt(pos)) return;
        var be = level.getBlockEntity(pos);
        if (marked(be, id)) {
            be.getPersistentData().remove(SIGNATURE);
            level.blockEntityChanged(pos);
        }
    }
}
