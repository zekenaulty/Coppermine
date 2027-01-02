package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** Exact, ordered payment from a workshop drawer and, for an Artisan, its buffer. */
final class GolemSupplies {
    private record Group(int store, int slot, ItemStack sample, int quantity) {}
    private final List<ProjectTableEntity> stores;
    private final List<ProjectTableEntity> staged;
    private final List<Group> payment;
    private final long[] revisions;

    private GolemSupplies(List<ProjectTableEntity> stores, List<Group> payment) {
        this.stores = stores;
        revisions=stores.stream().mapToLong(ProjectTableEntity::revision).toArray();
        this.staged = stores.stream().map(ProjectTableEntity::scratch).toList();
        this.payment = payment;
        for (var group : payment) staged.get(group.store()).withdrawDrawer(group.slot(), 1, false);
    }

    static GolemSupplies reserve(List<ProjectTableEntity> stores, List<Ingredient> order) {
        return reserve(stores, order, false);
    }
    static GolemSupplies reservePlain(List<ProjectTableEntity> stores, List<Ingredient> order) {
        return reserve(stores, order, true);
    }
    private static GolemSupplies reserve(List<ProjectTableEntity> stores, List<Ingredient> order, boolean plain) {
        var needs = order.stream().filter(i -> !i.isEmpty()).toList();
        if (needs.size() > ProjectTableEntity.MAX_ORDER || stores.isEmpty()) return null;
        var groups = new ArrayList<Group>();
        for (int n = 0; n < stores.size(); n++) {
            var store = stores.get(n);
            if (store.isRemoved()) return null;
            for (int slot = store.nextSupplySlot(ProjectTableEntity.GRID); slot >= 0; slot = store.nextSupplySlot(slot + 1)) {
                var sample = store.drawerPreview(slot);
                if (sample.isEmpty()) continue;
                if (plain && !sample.isComponentsPatchEmpty()
                        && !(order instanceof ConstructionProduction.Payment quote && quote.accepts(sample))) continue;
                groups.add(new Group(n, slot, sample.copyWithCount(1), store.automationCount(slot)));
            }
        }
        // Spend ordinary stock before a player's configured machines. Ties keep buffer-first order.
        groups.sort(Comparator.comparing(g -> RefineryUpgrade.hasStock(g.sample())));
        var types = groups.stream().map(Group::sample).toList();
        var counts = groups.stream().map(Group::quantity).toList();
        int[] assigned = new int[needs.size()], used = new int[groups.size()];
        Arrays.fill(assigned, -1);
        var payment = new ArrayList<Group>(needs.size());
        for (int i = 0; i < needs.size(); i++) {
            if (!ProjectTableEntity.augmentSupply(i, needs, types, counts, assigned, used, new boolean[groups.size()])) return null;
        }
        for (int group : assigned) payment.add(groups.get(group));
        return new GolemSupplies(stores, payment);
    }

    ItemStack paid(int position) { return payment.get(position).sample().copy(); }
    boolean put(int store, ItemStack stack) {
        return stack.isEmpty() || staged.get(store).depositDrawer(-1, stack.copy(), false).isEmpty();
    }
    boolean refund(int position, ItemStack stack) { return put(payment.get(position).store(), stack); }
    boolean commit() {
        for(int i=0;i<stores.size();i++)if(stores.get(i).isRemoved()||stores.get(i).revision()!=revisions[i])return false;
        for (int i = 0; i < staged.size(); i++) stores.get(i).applySupply(staged.get(i));
        return true;
    }
    boolean returnContainers() {
        for (int i = 0; i < payment.size(); i++) {
            var paid = paid(i);
            if (paid.hasCraftingRemainingItem() && !refund(i, paid.getCraftingRemainingItem())) return false;
        }
        return true;
    }
    static boolean transform(List<ProjectTableEntity> stores, List<Ingredient> ingredients, List<ItemStack> outs, boolean simulate) {
        var tx = reserve(stores, ingredients);
        if (tx == null || !tx.returnContainers()) return false;
        for (var result : outs) if (!tx.put(0, result)) return false;
        return simulate || tx.commit();
    }
}
