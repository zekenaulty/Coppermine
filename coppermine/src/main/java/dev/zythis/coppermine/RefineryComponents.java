package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Shared component catalog, eligibility rules, installation and lossless ejection across placed Project Tables,
 * upgraded Project Tables, placed Advanced Refineries, Work Belt workshops and Companion workshops.
 */
public final class RefineryComponents {
    private RefineryComponents() {}

    public enum Category {
        ALL("All"),
        STORAGE("Storage"),
        MODULES("Modules"),
        DRIVE_POWER("Drive & Power"),
        CONTROLS("Controls");

        public final String label;
        Category(String label) { this.label = label; }
    }

    public enum ComponentId {
        BARREL_DRAWER(Category.STORAGE, false),
        PACKED_BARREL_DRAWER(Category.STORAGE, false),
        STORAGE_MATRIX(Category.STORAGE, false),
        COPPER_FLUID_TANK(Category.STORAGE, false),
        TOOLMAKING_MODULE(Category.MODULES, false),
        COORDINATOR_MODULE(Category.MODULES, false),
        ORDER_LEDGER(Category.MODULES, true),
        SURVEY_MODULE(Category.MODULES, false),
        TRANSIT_MODULE(Category.MODULES, false),
        CRAFTING_MODULE(Category.MODULES, true),
        MECHANICAL_CRAFTER(Category.MODULES, true),
        RECLAMATION_MODULE(Category.MODULES, true),
        COG_CORE_0(Category.DRIVE_POWER, true),
        COG_CORE_1(Category.DRIVE_POWER, true),
        COG_CORE_2(Category.DRIVE_POWER, true),
        COG_CORE_3(Category.DRIVE_POWER, true),
        SOLAR_HEARTH(Category.DRIVE_POWER, true),
        FE_GENERATOR(Category.DRIVE_POWER, true),
        FE_BATTERY(Category.DRIVE_POWER, true),
        THERMAL_CELL(Category.DRIVE_POWER, true),
        WATER_MILL_0(Category.DRIVE_POWER, true),
        WATER_MILL_1(Category.DRIVE_POWER, true),
        WATER_MILL_2(Category.DRIVE_POWER, true),
        WATER_MILL_3(Category.DRIVE_POWER, true),
        MESH_0(Category.MODULES, true),
        MESH_1(Category.MODULES, true),
        MESH_2(Category.MODULES, true),
        MESH_3(Category.MODULES, true),
        MESH_4(Category.MODULES, true),
        MESH_5(Category.MODULES, true),
        MESH_6(Category.MODULES, true),
        CHANNEL_SWITCH(Category.CONTROLS, false),
        CHANNEL_BUTTON(Category.CONTROLS, false),
        PULSE_TIMER(Category.CONTROLS, false),
        POWERED_LATCH(Category.CONTROLS, false),
        TOGGLE_LATCH(Category.CONTROLS, false),
        PULSE_EXTENDER(Category.CONTROLS, false),
        PULSE_REPEATER(Category.CONTROLS, false),
        FORMER(Category.CONTROLS, false), GATE(Category.CONTROLS, false), COUNTER(Category.CONTROLS, false),
        CELL(Category.CONTROLS, false), SEQUENCER(Category.CONTROLS, false);

        public final Category category;
        public final boolean refineryOnly;
        ComponentId(Category category, boolean refineryOnly) {
            this.category = category;
            this.refineryOnly = refineryOnly;
        }
    }

    public record Row(ComponentId id, ItemStack icon, String title, String occupancy, String detail,
                      int installed, int limit, String ejectBlock) {
        public boolean canEject() { return installed > 0 && (ejectBlock == null || ejectBlock.isEmpty()); }
    }

    public record InstallCheck(ComponentId id, boolean allowed, String reason) {}

    public static AdvancedRefineryEntity refinery(ProjectTableEntity table) {
        return StationNavigationState.refinery(table);
    }

    public static List<ComponentId> visibleFor(ProjectTableEntity table, Category category) {
        if (table == null) return List.of();
        var plant = refinery(table);
        var out = new ArrayList<ComponentId>();
        for (var id : ComponentId.values()) {
            if (category != Category.ALL && id.category != category) continue;
            if (id.refineryOnly && plant == null) continue;
            if ((id == ComponentId.COORDINATOR_MODULE || id == ComponentId.ORDER_LEDGER) && table.carrier() != null) continue;
            if (id == ComponentId.TRANSIT_MODULE && table.portable()) continue;
            if (id == ComponentId.RECLAMATION_MODULE && (plant == null || plant.beltWorkshop() == null)) continue;
            if ((id == ComponentId.FE_GENERATOR || id == ComponentId.FE_BATTERY) && (plant == null || plant.portable())) continue;
            out.add(id);
        }
        return List.copyOf(out);
    }

    private static StationNotice.Kind tankRefusal(ProjectTableEntity table, ItemStack stack) {
        if (!RefineryFluidPool.isEmptyCreateTank(stack)) return StationNotice.Kind.TANK_NOT_EMPTY;
        if (!table.hasModule(StationModule.TOOLMAKING)) return StationNotice.Kind.TANK_MODULE;
        if (table.fluidPool().installedTanks() >= RefineryFluidPool.MAX_TANKS) return StationNotice.Kind.TANK_FULL;
        return null;
    }

    /** Classify any item stack against this station's component slots, returning eligibility or the exact gate/capacity reason. */
    public static InstallCheck checkInstall(ProjectTableEntity table, ItemStack stack) {
        return checkInstall(table, stack, null);
    }

    private static InstallCheck checkInstall(ProjectTableEntity table, ItemStack stack, ServerPlayer actor) {
        if (table == null || table.isRemoved() || stack == null || stack.isEmpty())
            return new InstallCheck(null, false, "Pick up a compatible component to install.");
        var plant = refinery(table);
        int drawerUnits = ProjectTableEntity.drawerUnits(stack);
        if (drawerUnits == 1 || drawerUnits == ProjectTableEntity.PACKED_UNITS) {
            var id = drawerUnits == 1 ? ComponentId.BARREL_DRAWER : ComponentId.PACKED_BARREL_DRAWER;
            int pages = table.drawerSlots() / ProjectTableEntity.PAGE;
            int free = ProjectTableEntity.maxPages() - pages;
            if (free < drawerUnits) {
                return new InstallCheck(id, false, free <= 0
                    ? "All " + ProjectTableEntity.maxPages() + " drawer pages are fitted."
                    : "Only " + free + " drawer page" + (free == 1 ? " remains" : "s remain") + "; packed drawer needs " + drawerUnits + ".");
            }
            return new InstallCheck(id, true, null);
        }
        if (stack.getItem() instanceof StorageMatrixItem matrix) {
            int next = table.nextMatrixTier();
            if (next >= ProjectTableContent.MATRICES.size())
                return new InstallCheck(ComponentId.STORAGE_MATRIX, false, "All nine Storage Matrix grades are full.");
            if (matrix.tier != next) {
                var expected = ProjectTableContent.MATRICES.get(next).get().getDescription().getString();
                return new InstallCheck(ComponentId.STORAGE_MATRIX, false, "Open grade requires " + expected + ".");
            }
            return new InstallCheck(ComponentId.STORAGE_MATRIX, true, null);
        }
        if (RefineryFluidPool.isCreateTank(stack)) {
            var refusal = tankRefusal(table, stack);
            // Shift-click has no carried stack for a cursor hint. Only report actual attempts.
            if (refusal != null && actor != null) StationNotice.send(actor, refusal);
            return new InstallCheck(ComponentId.COPPER_FLUID_TANK, refusal == null,
                refusal == null ? null : refusal.text().getString());
        }
        if (stack.is(CoordinatorContent.LEDGER.get())) {
            var id = ComponentId.ORDER_LEDGER;
            if (table.carrier() != null)
                return new InstallCheck(id, false, "Companion workshops do not host docked golem crews.");
            if (plant == null) return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (!table.hasModule(StationModule.COORDINATOR))
                return new InstallCheck(id, false, "Fit a Workshop Coordinator first.");
            if (table.orderLedgers() >= WorkshopCoordinator.MAX_LEDGERS)
                return new InstallCheck(id, false, "All " + WorkshopCoordinator.MAX_LEDGERS + " Order Ledgers are fitted ("
                    + WorkshopCoordinator.LIMIT + " orders).");
            return new InstallCheck(id, true, null);
        }
        var module = StationModule.of(stack);
        if (module != null) {
            var id = switch (module) {
                case TOOLMAKING -> ComponentId.TOOLMAKING_MODULE;
                case COORDINATOR -> ComponentId.COORDINATOR_MODULE;
                case SURVEY_RECEIVER -> ComponentId.SURVEY_MODULE;
                case TRANSIT -> ComponentId.TRANSIT_MODULE;
                case MECHANICAL_CRAFTING -> ComponentId.CRAFTING_MODULE;
            };
            if (module == StationModule.TRANSIT && table.portable())
                return new InstallCheck(id, false, "Fits a placed Project Table or Advanced Refinery only.");
            if (module == StationModule.COORDINATOR && table.carrier() != null)
                return new InstallCheck(id, false, "Companion workshops do not host docked golem crews.");
            if (module.refineryOnly && plant == null)
                return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (table.hasModule(module))
                return new InstallCheck(id, false, stack.getHoverName().getString() + " is already installed.");
            return new InstallCheck(id, true, null);
        }
        if (AllBlocks.MECHANICAL_CRAFTER.isIn(stack)) {
            if (plant == null)
                return new InstallCheck(ComponentId.MECHANICAL_CRAFTER, false, "Requires an Advanced Refinery.");
            if (!plant.gridFitted())
                return new InstallCheck(ComponentId.MECHANICAL_CRAFTER, false, "Fit a Mechanical Crafting Module first.");
            if (plant.crafters() >= AdvancedRefineryEntity.crafterCap())
                return new InstallCheck(ComponentId.MECHANICAL_CRAFTER, false, "All " + AdvancedRefineryEntity.crafterCap() + " crafters are installed.");
            return new InstallCheck(ComponentId.MECHANICAL_CRAFTER, true, null);
        }
        if (stack.is(BeltContent.RECLAMATION.get())) {
            if (plant == null || plant.beltWorkshop() == null)
                return new InstallCheck(ComponentId.RECLAMATION_MODULE, false, "Fits a belt-mounted Advanced Refinery only.");
            if (plant.hasReclamation())
                return new InstallCheck(ComponentId.RECLAMATION_MODULE, false, "Overflow Reclamation Unit is already installed.");
            return new InstallCheck(ComponentId.RECLAMATION_MODULE, true, null);
        }
        int coreTier = AdvancedRefineryEntity.coreTier(stack);
        if (coreTier >= 0) {
            var id = ComponentId.values()[ComponentId.COG_CORE_0.ordinal() + coreTier];
            if (plant == null) return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (plant.coreCount(coreTier) >= AdvancedRefineryEntity.CORE_LIMIT[coreTier])
                return new InstallCheck(id, false, "All sockets for this cog core tier are filled.");
            return new InstallCheck(id, true, null);
        }
        if (RefineryHearth.accepts(stack)) {
            if (plant == null) return new InstallCheck(ComponentId.SOLAR_HEARTH, false, "Requires an Advanced Refinery.");
            if (!plant.hearth.empty()) return new InstallCheck(ComponentId.SOLAR_HEARTH, false, "A Solar Hearth is already installed.");
            return new InstallCheck(ComponentId.SOLAR_HEARTH, true, null);
        }
        if (PowerContent.isGenerator(stack)) {
            if (plant == null) return new InstallCheck(ComponentId.FE_GENERATOR, false, "Requires an Advanced Refinery.");
            if (plant.portable()) return new InstallCheck(ComponentId.FE_GENERATOR, false, "Fits a placed Advanced Refinery only.");
            if (plant.generator.count() >= RefineryGenerator.LIMIT)
                return new InstallCheck(ComponentId.FE_GENERATOR, false, "Generator rack full (" + RefineryGenerator.LIMIT + "/" + RefineryGenerator.LIMIT + ").");
            if (!plant.generator.accepts(stack))
                return new InstallCheck(ComponentId.FE_GENERATOR, false,
                        net.minecraft.network.chat.Component.translatable("message.coppermine.refinery.generator_invalid").getString());
            return new InstallCheck(ComponentId.FE_GENERATOR, true, null);
        }
        if (RefineryBatteries.accepts(stack)) {
            var id = ComponentId.FE_BATTERY;
            if (plant == null) return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (plant.portable()) return new InstallCheck(id, false, "Fits a placed Advanced Refinery only.");
            if (plant.batteries.count() >= RefineryBatteries.LIMIT)
                return new InstallCheck(id, false, "Battery rack full (" + RefineryBatteries.LIMIT + "/" + RefineryBatteries.LIMIT + ").");
            return new InstallCheck(id, true, null);
        }
        if (RefineryThermalCells.accepts(stack)) {
            var id = ComponentId.THERMAL_CELL;
            if (plant == null) return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (plant.hearth.empty()) return new InstallCheck(id, false, "Fit a Solar Hearth first: ThermoCells store its heat.");
            if (plant.thermalCells.count() >= RefineryThermalCells.LIMIT)
                return new InstallCheck(id, false, "ThermoCell rack full (" + RefineryThermalCells.LIMIT + "/" + RefineryThermalCells.LIMIT + ").");
            return new InstallCheck(id, true, null);
        }
        int millTier = RefineryEngines.tier(stack);
        if (millTier >= 0) {
            var id = ComponentId.values()[ComponentId.WATER_MILL_0.ordinal() + millTier];
            if (plant == null) return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (plant.engines.count(millTier) >= RefineryEngines.LIMIT)
                return new InstallCheck(id, false, "Engine rack full (" + RefineryEngines.LIMIT + "/" + RefineryEngines.LIMIT + ").");
            return new InstallCheck(id, true, null);
        }
        var mesh = RefineryMesh.of(stack);
        if (mesh != RefineryMesh.NONE) {
            int slot = mesh.ordinal() - 1;
            var id = ComponentId.values()[ComponentId.MESH_0.ordinal() + slot];
            if (plant == null) return new InstallCheck(id, false, "Requires an Advanced Refinery.");
            if (!plant.meshes.getStackInSlot(slot).isEmpty())
                return new InstallCheck(id, false, mesh.label() + " Mesh is already installed.");
            return new InstallCheck(id, true, null);
        }
        var control = StationControls.kind(stack);
        if (control != null) {
            var id = componentOf(control);
            int free = StationControls.LIMIT - table.controls().count(control), need = StationControls.sockets(stack);
            String plural = switch (control) {
                case LEVER -> "switch"; case BUTTON -> "button"; case TIMER -> "timer"; case LATCH -> "latch";
                case TOGGLE -> "toggle latch"; case EXTENDER -> "extender"; case REPEATER -> "repeater";
                case FORMER, GATE, COUNTER, CELL, SEQUENCER -> control.item().getHoverName().getString();
            };
            if (free <= 0)
                return new InstallCheck(id, false, "All " + StationControls.LIMIT + " " + plural + " sockets are filled.");
            if (need > free)
                return new InstallCheck(id, false, "This panel holds " + need + "; only " + free + " " + plural + " socket" + (free == 1 ? " remains." : "s remain."));
            return new InstallCheck(id, true, null);
        }
        return new InstallCheck(null, false, "Not a compatible station or refinery component.");
    }

    /** Install up to {@code bulk ? stack.getCount() : 1} units from {@code stack}; returns how many units were consumed. */
    public static int install(ProjectTableEntity table, ServerPlayer actor, ItemStack stack, boolean bulk) {
        var check = checkInstall(table, stack, actor);
        if (!check.allowed() || check.id() == null) return 0;
        var plant = refinery(table);
        int maxOffer = bulk ? stack.getCount() : 1;
        return switch (check.id()) {
            case BARREL_DRAWER, PACKED_BARREL_DRAWER -> {
                int used = 0;
                int units = ProjectTableEntity.drawerUnits(stack);
                while (used < maxOffer && table.installDrawer(stack.copyWithCount(1))) {
                    used++;
                    if (actor != null && !table.portable())
                        BuilderSkill.onDrawerFitted(actor, table.getBlockPos(), units);
                }
                yield used;
            }
            case STORAGE_MATRIX -> table.feedMatrices(stack.copyWithCount(maxOffer));
            case COPPER_FLUID_TANK -> table.fluidPool().installTanks(stack, maxOffer);
            case TOOLMAKING_MODULE, COORDINATOR_MODULE, SURVEY_MODULE, TRANSIT_MODULE, CRAFTING_MODULE ->
                table.installModule(stack) ? 1 : 0;
            case ORDER_LEDGER -> {
                int used = 0;
                while (used < maxOffer && table.installLedger(stack.copyWithCount(1))) used++;
                yield used;
            }
            case MECHANICAL_CRAFTER -> plant == null ? 0 : Math.max(0, plant.feedCrafters(maxOffer));
            case RECLAMATION_MODULE -> plant != null && plant.installReclamation(stack) ? 1 : 0;
            case COG_CORE_0, COG_CORE_1, COG_CORE_2, COG_CORE_3 -> {
                if (plant == null) yield 0;
                int used = 0;
                while (used < maxOffer && plant.fitCogCore(stack.copyWithCount(1))) used++;
                yield used;
            }
            case SOLAR_HEARTH -> plant != null && plant.installHearth(stack) ? 1 : 0;
            case FE_GENERATOR -> {
                if (plant == null) yield 0;
                int used = 0;
                while (used < maxOffer && plant.installGenerator(stack.copyWithCount(1))) used++;
                if (used > 0 && actor != null && !plant.portable())
                    PowerQuests.witness(actor, PowerQuests.REFINERY_PLANT, "Power plant · The refinery now makes FE for your line.");
                yield used;
            }
            case FE_BATTERY -> {
                if (plant == null) yield 0;
                int used = 0;
                while (used < maxOffer && plant.installBattery(stack.copyWithCount(1))) used++;
                yield used;
            }
            case THERMAL_CELL -> {
                if (plant == null) yield 0;
                int used = 0;
                while (used < maxOffer && plant.installThermalCell(stack.copyWithCount(1))) used++;
                yield used;
            }
            case WATER_MILL_0, WATER_MILL_1, WATER_MILL_2, WATER_MILL_3 -> {
                if (plant == null) yield 0;
                int used = 0;
                while (used < maxOffer && plant.installEngine(stack.copyWithCount(1))) used++;
                yield used;
            }
            case MESH_0, MESH_1, MESH_2, MESH_3, MESH_4, MESH_5, MESH_6 -> {
                if (plant == null) yield 0;
                int slot = check.id().ordinal() - ComponentId.MESH_0.ordinal();
                yield plant.meshes.insertItem(slot, stack.copyWithCount(1), false).isEmpty() ? 1 : 0;
            }
            case CHANNEL_SWITCH, CHANNEL_BUTTON, PULSE_TIMER, POWERED_LATCH, TOGGLE_LATCH, PULSE_EXTENDER, PULSE_REPEATER, FORMER, GATE, COUNTER, CELL, SEQUENCER ->
                table.controls.install(stack, maxOffer);
        };
    }

    public static Row inspect(ProjectTableEntity table, ComponentId id) {
        var plant = refinery(table);
        int pages = table.drawerSlots() / ProjectTableEntity.PAGE;
        int maxPages = ProjectTableEntity.maxPages();
        return switch (id) {
            case BARREL_DRAWER -> {
                int count = table.removableDrawerCount(false);
                String block = table.drawerEjectBlockReason(false);
                yield new Row(id, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()),
                    "Barrel Drawer", pages + "/" + maxPages + " pg",
                    count + " single · " + table.occupiedDrawerGroups() + "/" + table.drawerSlots() + " slots used",
                    count, maxPages - 1, count > 0 ? block : null);
            }
            case PACKED_BARREL_DRAWER -> {
                int count = table.removableDrawerCount(true);
                String block = table.drawerEjectBlockReason(true);
                yield new Row(id, new ItemStack(ProjectTableContent.PACKED_BARREL_DRAWER.get()),
                    "Packed Barrel Drawer", count + " fitted",
                    "+108 slots (+4 pages) each · " + pages + "/" + maxPages + " pages",
                    count, (maxPages - 1) / ProjectTableEntity.PACKED_UNITS, count > 0 ? block : null);
            }
            case STORAGE_MATRIX -> {
                int total = table.totalInstalledMatrices();
                int high = table.highestRemovableMatrixTier();
                int next = table.nextMatrixTier();
                var icon = new ItemStack(ProjectTableContent.MATRICES.get(Math.max(0, Math.min(ProjectTableContent.MATRICES.size() - 1, high >= 0 ? high : next))).get());
                String nextInfo = next >= ProjectTableContent.MATRICES.size()
                    ? "All 9 grades full"
                    : "Open: G" + (next + 1) + " (" + table.matrixCount(next) + "/" + StorageMatrixItem.sockets(next) + ")";
                String block = total > 0 ? table.matrixEjectBlockReason() : null;
                yield new Row(id, icon, "Storage Matrices", total + "/26",
                    String.format(Locale.ROOT, "%,d stacks/slot · %s", table.stacksPerSlot(), nextInfo),
                    total, 26, block);
            }
            case COPPER_FLUID_TANK -> {
                var pool = table.fluidPool();
                int count = pool.installedTanks();
                boolean gated = !table.hasModule(StationModule.TOOLMAKING);
                String detail = gated && count == 0 ? "Requires Toolmaking Module"
                    : String.format(Locale.ROOT, "%,d/%,d mB · %d/%d fluid types",
                        pool.usedVolume(), pool.totalCapacity(),
                        pool.usedDistinctTypes(), pool.maxDistinctTypes());
                String block = count > 0 ? pool.tankEjectBlockReason() : null;
                yield new Row(id, AllBlocks.FLUID_TANK.asStack(), "Copper Fluid Tanks", count + "/" + RefineryFluidPool.MAX_TANKS,
                    detail, count, RefineryFluidPool.MAX_TANKS, block);
            }
            case TOOLMAKING_MODULE -> {
                boolean has = table.hasModule(StationModule.TOOLMAKING);
                var icon = has ? table.moduleStack(StationModule.TOOLMAKING) : new ItemStack(ToolmakingContent.MODULE.get());
                String block = has && table.fluidPool().installedTanks() > 0
                    ? "Eject installed Copper Fluid Tanks before removing the Toolmaking Module." : null;
                yield new Row(id, icon, "Toolmaking Module", has ? "1/1" : "0/1",
                    has ? "Installed · advanced equipment & fluid tank expansion" : "Not fitted",
                    has ? 1 : 0, 1, block);
            }
            case COORDINATOR_MODULE -> {
                boolean has = table.hasModule(StationModule.COORDINATOR);
                var icon = has ? table.moduleStack(StationModule.COORDINATOR) : new ItemStack(CoordinatorContent.MODULE.get());
                var book = table.coordinator();
                String block = !has ? null
                    : table.orderLedgers() > 0 ? "Eject fitted Order Ledgers first."
                    : book.configured() ? "Clear active Production orders and stock targets first." : null;
                yield new Row(id, icon, "Workshop Coordinator", has ? "1/1" : "0/1",
                    has ? book.size() + "/" + book.limit() + " orders · " + WorkshopCoordinator.BASE + " base" : "Not fitted",
                    has ? 1 : 0, 1, block);
            }
            case ORDER_LEDGER -> {
                int count = table.orderLedgers();
                var book = table.coordinator();
                var icon = count > 0 ? table.ledgerStack() : new ItemStack(CoordinatorContent.LEDGER.get());
                String detail = plant == null ? "Refinery only"
                    : !table.hasModule(StationModule.COORDINATOR) ? "Requires Workshop Coordinator"
                    : book.size() + "/" + book.limit() + " orders · +" + WorkshopCoordinator.PER_LEDGER + " each";
                yield new Row(id, icon, "Order Ledgers", count + "/" + WorkshopCoordinator.MAX_LEDGERS,
                    detail, count, WorkshopCoordinator.MAX_LEDGERS, null);
            }
            case SURVEY_MODULE -> {
                boolean has = table.hasModule(StationModule.SURVEY_RECEIVER);
                var icon = has ? table.moduleStack(StationModule.SURVEY_RECEIVER) : new ItemStack(CompanionContent.RECEIVER.get());
                yield new Row(id, icon, "Survey Receiver", has ? "1/1" : "0/1",
                    has ? "Installed · receives field survey marks" : "Not fitted",
                    has ? 1 : 0, 1, null);
            }
            case TRANSIT_MODULE -> {
                boolean has = table.hasModule(StationModule.TRANSIT);
                var icon = has ? table.moduleStack(StationModule.TRANSIT) : new ItemStack(IntegrationContent.TRANSIT_NODE.get());
                yield new Row(id, icon, "Transit Node", has ? "1/1" : "0/1",
                    has ? "Installed · cross-world freight endpoint" : "Not fitted",
                    has ? 1 : 0, 1, null);
            }
            case CRAFTING_MODULE -> {
                boolean has = table.hasModule(StationModule.MECHANICAL_CRAFTING);
                var icon = has ? table.moduleStack(StationModule.MECHANICAL_CRAFTING) : new ItemStack(GridCraftingContent.MODULE.get());
                String block = null;
                if (has && plant != null && (plant.crafters() > 0 || !plant.isGridCompletelyEmpty() || plant.crafting()))
                    block = "Eject fitted Mechanical Crafters and empty the Craft grid first.";
                yield new Row(id, icon, "Mechanical Crafting Module", has ? "1/1" : "0/1",
                    has ? (plant != null ? plant.gridSize() + "×" + plant.gridSize() + " grid unlocked" : "Installed") : "Not fitted",
                    has ? 1 : 0, 1, block);
            }
            case MECHANICAL_CRAFTER -> {
                int count = plant == null ? 0 : plant.crafters();
                int cap = AdvancedRefineryEntity.crafterCap();
                String detail = plant == null ? "Refinery only"
                    : !plant.gridFitted() ? "Requires Mechanical Crafting Module"
                    : plant.gridSize() + "×" + plant.gridSize() + " grid active";
                String block = plant != null && count > 0 ? plant.crafterEjectBlockReason() : null;
                yield new Row(id, AllBlocks.MECHANICAL_CRAFTER.asStack(), "Mechanical Crafters", count + "/" + cap,
                    detail, count, cap, block);
            }
            case RECLAMATION_MODULE -> {
                boolean has = plant != null && plant.hasReclamation();
                var icon = has ? plant.reclamationSample() : new ItemStack(BeltContent.RECLAMATION.get());
                yield new Row(id, icon, "Overflow Reclamation Unit", has ? "1/1" : "0/1",
                    has ? "Installed · reclaims XP from discarded excess" : "Not fitted",
                    has ? 1 : 0, 1, null);
            }
            case COG_CORE_0, COG_CORE_1, COG_CORE_2, COG_CORE_3 -> {
                int tier = id.ordinal() - ComponentId.COG_CORE_0.ordinal();
                int count = plant == null ? 0 : plant.coreCount(tier);
                int limit = AdvancedRefineryEntity.CORE_LIMIT[tier];
                var item = AdvancedWorksContent.COG_CORES.get(tier).get();
                yield new Row(id, new ItemStack(item), item.getDescription().getString(), count + "/" + limit,
                    "+" + item.driveCredits() + "× drive each · Total " + (plant == null ? 1 : plant.driveMultiplier()) + "×/32×",
                    count, limit, null);
            }
            case SOLAR_HEARTH -> {
                boolean has = plant != null && !plant.hearth.empty();
                var icon = has ? plant.hearth.sample() : new ItemStack(SolarThermalContent.HEARTH.get());
                String detail = !has ? "Not fitted · uses heat below or portable lava fan"
                    : String.format(Locale.ROOT, "%s · %d kW · %,d/%,d kJ",
                        SolarThermalNetwork.heatLabel(plant.hearth.heatLevel()),
                        plant.hearth.watts() / 1000,
                        plant.hearth.storedJoules() / 1000,
                        plant.hearth.capacity() / 1000);
                yield new Row(id, icon, has ? icon.getHoverName().getString() : "Solar Hearth", has ? "1/1" : "0/1",
                    detail, has ? 1 : 0, 1, has && !plant.thermalCells.empty() ? "Eject the ThermoCells first." : null);
            }
            case FE_GENERATOR -> {
                int count = plant == null ? 0 : plant.generator.count();
                var icon = count > 0 ? plant.generator.sample() : new ItemStack(PowerContent.SOLAR_GENERATORS.getFirst().get());
                String detail = count == 0 ? "Solar, glowstone or preloaded fuel generators"
                    : plant.generator.lastOutput() + " / " + plant.generator.rate() + " FE/t · next out " + icon.getHoverName().getString()
                    + (plant.generator.hasFuelGenerator() ? " · eject to refuel" : "");
                yield new Row(id, icon, "Power Generators", count + "/" + RefineryGenerator.LIMIT,
                    detail, count, RefineryGenerator.LIMIT, null);
            }
            case FE_BATTERY -> {
                int count = plant == null ? 0 : plant.batteries.count();
                var icon = count > 0 ? plant.batteries.sample() : new ItemStack(PowerContent.BATTERIES.getFirst().get());
                String detail = count == 0 ? "Not fitted · stores FE for the line"
                    : String.format(Locale.ROOT, "%s / %s FE · %s FE/t", FeNetwork.fe(plant.batteries.stored()),
                        FeNetwork.fe(plant.batteries.capacity()), FeNetwork.fe(plant.batteries.rate()));
                yield new Row(id, icon, "Batteries", count + "/" + RefineryBatteries.LIMIT,
                    detail, count, RefineryBatteries.LIMIT, null);
            }
            case THERMAL_CELL -> {
                int count = plant == null ? 0 : plant.thermalCells.count();
                var icon = count > 0 ? plant.thermalCells.sample() : new ItemStack(SolarThermalContent.THERMAL_CELL.get());
                String detail = count == 0 ? (plant != null && !plant.hearth.empty() ? "Not fitted · stores the hearth's heat"
                        : "Not fitted · needs a Solar Hearth")
                    : String.format(Locale.ROOT, "%,d / %,d kJ", plant.thermalCells.storedJoules() / 1000, plant.thermalCells.capacity() / 1000);
                yield new Row(id, icon, "ThermoCells", count + "/" + RefineryThermalCells.LIMIT,
                    detail, count, RefineryThermalCells.LIMIT, null);
            }
            case WATER_MILL_0, WATER_MILL_1, WATER_MILL_2, WATER_MILL_3 -> {
                int tier = id.ordinal() - ComponentId.WATER_MILL_0.ordinal();
                int count = plant == null ? 0 : plant.engines.count(tier);
                var block = WaterMillContent.MILLS.get(2 + tier).get();
                float su = count * CompactWaterMillEntity.ratedCapacity(RefineryEngines.TIERS.get(tier));
                yield new Row(id, new ItemStack(block), block.getName().getString(), count + "/" + RefineryEngines.LIMIT,
                    count > 0 ? String.format(Locale.ROOT, "%,.0f SU installed", su) : "Not fitted · sealed hydro-engine rack",
                    count, RefineryEngines.LIMIT, null);
            }
            case MESH_0, MESH_1, MESH_2, MESH_3, MESH_4, MESH_5, MESH_6 -> {
                int slot = id.ordinal() - ComponentId.MESH_0.ordinal();
                var kind = RefineryMesh.forSlot(slot);
                var stack = plant == null ? ItemStack.EMPTY : plant.meshes.getStackInSlot(slot);
                boolean has = !stack.isEmpty();
                var icon = has ? stack.copy() : kind.sample();
                String state = !has ? "Not fitted"
                    : plant.activeMesh() == kind ? "Active sifting screen" : "Fitted (standby)";
                yield new Row(id, icon, kind.sample().getHoverName().getString(), has ? "1/1" : "0/1",
                    state, has ? 1 : 0, 1, null);
            }
            case CHANNEL_SWITCH, CHANNEL_BUTTON, PULSE_TIMER, POWERED_LATCH, TOGGLE_LATCH, PULSE_EXTENDER, PULSE_REPEATER, FORMER, GATE, COUNTER, CELL, SEQUENCER -> {
                var kind = kindOf(id);
                var controls = table.controls();
                int count = controls.count(kind);
                String detail = count == 0 ? "Not fitted · " + kind.outputs() + " output(s) per part"
                    : controls.bound(kind) + " bound in Channels"
                        + (kind == StationControls.Kind.LEVER || kind == StationControls.Kind.LATCH || kind == StationControls.Kind.TOGGLE
                            ? " · " + controls.lit(kind) + " on" : "")
                        + (table.portable() ? " · inactive on a belt" : "");
                String title = switch (kind) {
                    case LEVER -> "Channel Switches"; case BUTTON -> "Channel Buttons"; case TIMER -> "Pulse Timers";
                    case LATCH -> "Powered Latches"; case TOGGLE -> "Powered Toggle Latches";
                    case EXTENDER -> "Pulse Extenders"; case REPEATER -> "Pulse Repeaters";
                    case FORMER, GATE, COUNTER, CELL, SEQUENCER -> kind.item().getHoverName().getString();
                };
                yield new Row(id, kind.item(), title, count + "/" + StationControls.LIMIT, detail, count, StationControls.LIMIT, null);
            }
        };
    }

    static ComponentId componentOf(StationControls.Kind kind) {
        return switch (kind) {
            case LEVER -> ComponentId.CHANNEL_SWITCH; case BUTTON -> ComponentId.CHANNEL_BUTTON; case TIMER -> ComponentId.PULSE_TIMER;
            case LATCH -> ComponentId.POWERED_LATCH; case TOGGLE -> ComponentId.TOGGLE_LATCH;
            case EXTENDER -> ComponentId.PULSE_EXTENDER; case REPEATER -> ComponentId.PULSE_REPEATER;
            case FORMER, GATE, COUNTER, CELL, SEQUENCER -> ComponentId.valueOf(kind.name());
        };
    }
    static StationControls.Kind kindOf(ComponentId id) {
        for (var kind : StationControls.Kind.values()) if (componentOf(kind) == id) return kind;
        return null;
    }

    public static String ejectBlockReason(ProjectTableEntity table, ComponentId id) {
        if (table == null || table.isRemoved() || id == null) return "Station unavailable.";
        var row = inspect(table, id);
        if (row.installed() <= 0) return "None installed.";
        return row.ejectBlock();
    }

    /** Eject one unit of {@code id} when eligible and lossless; returns empty if blocked. */
    public static ItemStack eject(ProjectTableEntity table, ServerPlayer actor, ComponentId id) {
        if (ejectBlockReason(table, id) != null) return ItemStack.EMPTY;
        var plant = refinery(table);
        return switch (id) {
            case BARREL_DRAWER -> table.ejectDrawer(false);
            case PACKED_BARREL_DRAWER -> table.ejectDrawer(true);
            case STORAGE_MATRIX -> table.ejectMatrix();
            case COPPER_FLUID_TANK -> table.fluidPool().ejectTank();
            case TOOLMAKING_MODULE -> table.ejectModule(StationModule.TOOLMAKING);
            case COORDINATOR_MODULE -> table.ejectModule(StationModule.COORDINATOR);
            case ORDER_LEDGER -> table.ejectLedger();
            case SURVEY_MODULE -> table.ejectModule(StationModule.SURVEY_RECEIVER);
            case TRANSIT_MODULE -> table.ejectModule(StationModule.TRANSIT);
            case CRAFTING_MODULE -> table.ejectModule(StationModule.MECHANICAL_CRAFTING);
            case MECHANICAL_CRAFTER -> plant != null && plant.removeCrafter() ? AllBlocks.MECHANICAL_CRAFTER.asStack() : ItemStack.EMPTY;
            case RECLAMATION_MODULE -> plant == null ? ItemStack.EMPTY : plant.removeReclamation();
            case COG_CORE_0, COG_CORE_1, COG_CORE_2, COG_CORE_3 ->
                plant == null ? ItemStack.EMPTY : plant.removeCogCoreTier(id.ordinal() - ComponentId.COG_CORE_0.ordinal());
            case SOLAR_HEARTH -> plant == null ? ItemStack.EMPTY : plant.hearth.remove();
            case FE_GENERATOR -> plant == null ? ItemStack.EMPTY : plant.generator.remove();
            case FE_BATTERY -> plant == null ? ItemStack.EMPTY : plant.batteries.remove();
            case THERMAL_CELL -> plant == null ? ItemStack.EMPTY : plant.thermalCells.remove();
            case WATER_MILL_0, WATER_MILL_1, WATER_MILL_2, WATER_MILL_3 ->
                plant == null ? ItemStack.EMPTY : plant.removeEngine(id.ordinal() - ComponentId.WATER_MILL_0.ordinal());
            case MESH_0, MESH_1, MESH_2, MESH_3, MESH_4, MESH_5, MESH_6 ->
                plant == null ? ItemStack.EMPTY : plant.meshes.extractItem(id.ordinal() - ComponentId.MESH_0.ordinal(), 1, false);
            case CHANNEL_SWITCH, CHANNEL_BUTTON, PULSE_TIMER, POWERED_LATCH, TOGGLE_LATCH, PULSE_EXTENDER, PULSE_REPEATER, FORMER, GATE, COUNTER, CELL, SEQUENCER ->
                table.controls.eject(kindOf(id));
        };
    }

    public static CompoundTag buildSnapshot(ProjectTableEntity table, Category category, int page, int rowsPerPage, ItemStack carried) {
        var tag = new CompoundTag();
        var visible = visibleFor(table, category);
        int pages = Math.max(1, Math.ceilDiv(visible.size(), rowsPerPage));
        int clamped = Math.clamp(page, 0, pages - 1);
        tag.putInt("Category", category.ordinal());
        tag.putInt("Page", clamped);
        tag.putInt("Pages", pages);
        tag.putInt("Total", visible.size());
        var check = checkInstall(table, carried);
        tag.putBoolean("CanInstall", check.allowed());
        if (check.reason() != null) tag.putString("InstallHint", check.reason());
        else if (check.id() != null) tag.putString("InstallHint", "Click Install to fit " + carried.getHoverName().getString() + ".");
        var rows = new ListTag();
        int start = clamped * rowsPerPage;
        for (int i = 0; i < rowsPerPage && start + i < visible.size(); i++) {
            var row = inspect(table, visible.get(start + i));
            var entry = new CompoundTag();
            entry.putInt("Id", row.id().ordinal());
            entry.putString("Title", row.title());
            entry.putString("Occupancy", row.occupancy());
            entry.putString("Detail", row.detail());
            entry.putInt("Installed", row.installed());
            entry.putInt("Limit", row.limit());
            if (row.ejectBlock() != null && !row.ejectBlock().isEmpty()) entry.putString("EjectBlock", row.ejectBlock());
            rows.add(entry);
        }
        tag.put("Rows", rows);
        return tag;
    }
}
