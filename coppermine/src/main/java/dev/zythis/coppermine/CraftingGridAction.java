package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;

/** Rearranges physical ingredients in an open 3-by-3 grid. The result slot never participates. */
public enum CraftingGridAction {
    SPREAD, BALANCE, ROTATE, EMPTY;

    public void apply(ServerPlayer player, int containerId) {
        var menu = player.containerMenu;
        if (menu.containerId != containerId || player.isSpectator() || !menu.stillValid(player)
                || !menu.getCarried().isEmpty()) return;

        if (menu instanceof ProjectTableMenu project) {
            if (project.showingSides()) return; // the grid is covered
            if (!(menu.getSlot(1).container instanceof ProjectTableEntity table)
                    || !IntegrationContent.mayModify(player, table.getBlockPos(), InteractionHand.MAIN_HAND)) return;
            if (this == EMPTY) table.stowGrid();
            else if (this != ROTATE || !table.isPinned()) rearrangeTable(table);
        } else if (menu instanceof CraftingMenu vanilla && vanilla.getGridWidth() == 3 && vanilla.getGridHeight() == 3) {
            vanilla.beginPlacingRecipe();
            try {
                if (this == EMPTY) {
                    for (int i = 1; i <= 9; i++) vanilla.quickMoveStack(player, i);
                } else {
                    ItemStack[] grid = new ItemStack[9];
                    for (int i = 0; i < grid.length; i++) grid[i] = vanilla.getSlot(i + 1).getItem().copy();
                    var next = this == ROTATE ? rotate(grid) : distribute(grid, null);
                    for (int i = 0; i < grid.length; i++)
                        if (!ItemStack.matches(grid[i], next[i])) vanilla.getSlot(i + 1).set(next[i]);
                }
            } finally {
                vanilla.finishPlacingRecipe(null);
            }
        } else {
            return;
        }
        menu.broadcastChanges();
    }

    private void rearrangeTable(ProjectTableEntity table) {
        ItemStack[] grid = new ItemStack[9];
        for (int i = 0; i < grid.length; i++) grid[i] = table.getItem(i).copy();
        var next = this == ROTATE ? rotate(grid) : distribute(grid, table.isPinned() ? table : null);
        var changes = new ItemStack[table.getContainerSize()];
        var counts = new int[changes.length];
        boolean changed = false;
        for (int i = 0; i < grid.length; i++) {
            if (ItemStack.matches(grid[i], next[i])) continue;
            changes[i] = next[i];
            counts[i] = next[i].getCount();
            changed = true;
        }
        if (changed) table.commitCounted(changes, counts, null);
    }

    private static ItemStack[] rotate(ItemStack[] grid) {
        var next = new ItemStack[9];
        for (int i = 0; i < grid.length; i++) next[3 * (i % 3) + 2 - i / 3] = grid[i];
        return next;
    }

    private static final class Group {
        final ItemStack sample;
        final List<Integer> cells = new ArrayList<>(9);
        int total;

        Group(ItemStack sample) { this.sample = sample; }
    }

    /** Balance keeps the shape. Spread also fills vacant cells from the largest remaining stacks. */
    private ItemStack[] distribute(ItemStack[] grid, ProjectTableEntity pin) {
        var groups = new ArrayList<Group>();
        for (int i = 0; i < grid.length; i++) {
            var stack = grid[i];
            if (stack.isEmpty()) continue;
            var group = groups.stream().filter(g -> ItemStack.isSameItemSameComponents(g.sample, stack))
                    .findFirst().orElse(null);
            if (group == null) {
                group = new Group(stack);
                groups.add(group);
            }
            group.cells.add(i);
            group.total += stack.getCount();
        }
        if (this == SPREAD) {
            for (int i = 0; i < grid.length; i++) {
                if (!grid[i].isEmpty()) continue;
                Group best = null;
                for (var group : groups) {
                    if (group.total <= group.cells.size()) continue;
                    if (pin != null && !ItemStack.isSameItemSameComponents(group.sample, pin.pattern(i))) continue;
                    if (best == null || group.total * best.cells.size() > best.total * group.cells.size())
                        best = group;
                }
                if (best != null) best.cells.add(i);
            }
        }
        var next = grid.clone();
        for (var group : groups) {
            int cells = group.cells.size();
            for (int j = 0; j < cells; j++) {
                int count = group.total / cells + (j < group.total % cells ? 1 : 0);
                next[group.cells.get(j)] = group.sample.copyWithCount(count);
            }
        }
        return next;
    }
}
