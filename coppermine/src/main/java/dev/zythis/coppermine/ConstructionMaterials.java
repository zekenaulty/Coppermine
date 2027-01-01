package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConstructionSupply.*;
import static dev.zythis.coppermine.IntegratedKilnEntity.*;
import static net.minecraft.world.item.Items.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/** Reprice the next missing masonry cell after every transfer. No speculative or durable unpaid orders. */
final class ConstructionMaterials {
    private ConstructionMaterials() {}

    private static boolean plain(ItemStack stack, Item item) {
        return stack.is(item) && stack.isComponentsPatchEmpty();
    }

    /** One request from the validated shortage path. The worker owns paid outputs until drawer delivery. */
    static String manufacture(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws, Site site,
                              List<List<Item>> parts) {
        var level = player.serverLevel();
        if (!site.player().equals(player.getUUID()) || !site.dimension().equals(level.dimension().location())
                || worker.getLevel() != level || worker.mobility.away() || worker.dispatchPaid()
                || !ws.holdsWorkerLease(worker.workerId()) || !ws.workstationPos().equals(worker.locateCandidateWorkstationPos())
                || worker.isPausedByRedstone() || worker.isOverStressed() || worker.workRpm() == 0
                || !Blueprints.access(player, worker.getBlockPos(), true) || !Blueprints.access(player, ws.workstationPos(), true))
            return "Check worker, station access and power";
        var request = ConstructionProduction.next(level, ws, worker, IntegrationPlan.Mastery.earned(player), site, parts);
        var step = request.step();
        if (step == null) return request.status();
        if (step.kind() == WorkshopPlanner.Kind.SMELT) {
            ws.requestIngredientSmelting(worker.workerId(), step.demand());
            return request.status() + " · check refinery heat and power";
        }
        if (request.maker() != worker) return request.status() + " · waiting for partner";
        if (step.kind() != WorkshopPlanner.Kind.CRAFT || step.producer().outputs().size() != 1)
            return request.status() + " · check processing equipment";
        var table = ws.drawer(level);
        var tx = GolemSupplies.reservePlain(List.of(table), request.payment());
        if (tx == null || !tx.returnContainers() || !tx.commit()) return request.status() + " · check inputs and return space";
        worker.startMasonry(ws, step.producer());
        return request.status();
    }

    static String supply(ServerPlayer player, ArtisanGolemEntity worker, GolemWorkstation ws, Site site, Item target,
                         Predicate<Item> finished) {
        var level = player.serverLevel();
        var table = ws.drawer(level);
        var stock = new HashMap<Item, Long>();
        for (var group : table.spendableGroups()) {
            var stack = group.getKey();
            if (stack.isComponentsPatchEmpty()) stock.merge(stack.getItem(), group.getValue(), Long::sum);
        }
        var routes = new HashMap<Item, Route>();
        var stone = new ItemStack(STONE);
        var craft = WorkshopPlanner.producersFor(level, STONE_BRICKS).stream()
                .filter(p -> p.kind() == WorkshopPlanner.Kind.CRAFT && !p.inputs().isEmpty()
                        && p.inputs().size() <= stone.getMaxStackSize() && p.inputs().stream().allMatch(i -> i.test(stone))
                        && p.outputs().size() == 1 && plain(p.outputs().getFirst(), STONE_BRICKS))
                .findFirst().orElse(null);
        int need = 1;
        if (target == STONE_BRICKS) {
            if (craft == null) return "supply Stone Bricks · recipe unavailable";
            var fit = table.coordinator().fitness(craft, ws, List.of(worker), IntegrationPlan.Mastery.earned(player));
            if (fit == null || !fit.isEmpty()) return fit == null ? "need a crafting worker" : fit;
            need = craft.inputs().size();
            routes.put(target, new Route(craft.id(), Map.of(STONE, need), craft.outputs().getFirst().getCount(), 0, craft.work(), ""));
        }
        // A paid lease remains visible if its worker unloads. Never enqueue a competing final batch.
        boolean fire = stock.getOrDefault(STONE, 0L) < need;
        for (var lease : ws.activeWorkerLeases())
            for (var item : lease.pending().keySet())
                if (finished.test(BuiltInRegistries.ITEM.get(item))) return "waiting for paid stock";
        if (fire && ProductionSettings.pending(ws, level, stone) > 0) return "waiting for paid Stone";
        for (var order : table.coordinator().orders(ws)) {
            if (order.paused() || order.keepStock() && order.stock() >= order.quantity()) continue;
            if (finished.test(order.target().getItem()) || fire && order.target().is(STONE)) {
                var crew = table.coordinator().crew(ws).stream().filter(w -> w != worker).toList();
                var partner = table.coordinator().fitness(level, order.recipe(), ws, crew, 0);
                return "existing order for " + order.target().getHoverName().getString() + " · "
                        + (partner == null ? "attach a production partner or pause that order" : order.status());
            }
        }
        var below = ws.workstationPos().below();
        IntegratedKilnEntity kiln = null;
        int burn = 0;
        int ticks = new ItemStack(COAL).getBurnTime(RecipeType.SMELTING);
        if (fire) {
            if (!Blueprints.access(player, below, true) || !(level.getBlockEntity(below) instanceof IntegratedKilnEntity k)
                    || k.heatMode() != HeatMode.FUEL_ONLY)
                return "supply Stone or fit a fuel-only Integrated Kiln under the station";
            kiln = k;
            int shortage = need - stock.getOrDefault(STONE, 0L).intValue();
            for (int i = 0; i < k.capacity(); i++) {
                int slot = baySlot(OUTPUT, i);
                if (!plain(k.getItem(slot), STONE)) continue;
                int n = Math.min(shortage, k.getItem(slot).getCount());
                if (!table.depositDrawer(-1, new ItemStack(STONE, n), true).isEmpty()) return "make drawer space for Stone";
                var left = table.depositDrawer(-1, k.removeItem(slot, n), false);
                if (!left.isEmpty()) k.deposit(OUTPUT, left);
                k.setChanged();
                return "collected Stone";
            }
            var raw = new SingleRecipeInput(new ItemStack(COBBLESTONE));
            var smelt = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, raw, level).orElse(null);
            if (smelt == null || !ItemStack.matches(stone, k.cooked(raw.item())) || ticks <= 0)
                return "supply Stone · no cobblestone firing recipe";
            routes.put(STONE, new Route(smelt.id(), Map.of(COBBLESTONE, 1), 1, smelt.value().getCookingTime(), 0, ""));
            burn = k.furnaceData(0);
            boolean fuel = k.isCharge(k.getItem(1));
            boolean busy = !k.getItem(0).isEmpty() || !k.getItem(2).isEmpty();
            for (int i = 0; i < k.capacity(); i++) {
                fuel |= k.isCharge(k.getItem(baySlot(FUEL, i)));
                busy |= !k.getItem(baySlot(INTAKE, i)).isEmpty();
            }
            if (busy) {
                // Never pay from the drawer for somebody else's queued intake.
                if (!fuel && burn <= 1) return "add fuel directly to the kiln to resume";
                return "waiting for the kiln · " + k.furnaceData(2) + "/" + k.furnaceData(3);
            }
            if (k.space(OUTPUT, stone) < shortage) return "clear kiln output";
            if (!fuel && k.space(FUEL, new ItemStack(COAL)) == 0) return "clear kiln fuel bay";
            if (fuel) burn = Math.max(burn, ticks);
        }

        var quote = quote(List.of(new Assignment(site, List.of(List.of(target)), routes)), stock, Map.of(), new Fuel(COAL, Math.max(1, ticks), burn));
        if (quote.next().isEmpty()) {
            if (quote.blocked().isEmpty()) return "waiting for supply";
            var lack = quote.blocked().getFirst().shortage();
            return "supply " + lack.count() + " " + new ItemStack(lack.item()).getHoverName().getString();
        }
        var step = quote.next().get();
        if (step.order().item() == STONE && kiln != null) {
            int units = Math.toIntExact(step.runs());
            if (kiln.space(INTAKE, new ItemStack(COBBLESTONE)) < units) return "clear kiln intake";
            var cobble = table.tryWithdrawMatching(s -> plain(s, COBBLESTONE), units);
            if (cobble.isEmpty()) return "supply Cobblestone";
            kiln.deposit(INTAKE, cobble);
            if (step.fuelItems() > 0) kiln.deposit(FUEL, table.tryWithdrawMatching(s -> plain(s, COAL), 1));
            return "firing " + units + " Cobblestone";
        }
        if (step.order().item() != STONE_BRICKS || craft == null) return "supply Stone";
        if (table.tryWithdrawMatching(s -> plain(s, STONE), need).isEmpty()) return "supply Stone";
        worker.startMasonry(ws, craft);
        return "crafting Stone Bricks";
    }
}
