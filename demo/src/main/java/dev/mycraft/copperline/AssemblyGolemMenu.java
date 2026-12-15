package dev.mycraft.copperline;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Container menu for the Mechanical Assembly Golem.
 * Exposes a ghost target slot (populated via JEI drag-and-drop or inventory sample click),
 * multi-recipe variant cycling, live Project Table ingredient counts, progress, and idle diagnostics.
 */
public final class AssemblyGolemMenu extends DockedWorkerMenu {
    public static final int BTN_CLEAR = 1;
    public static final int BTN_PREV_RECIPE = 2;
    public static final int BTN_NEXT_RECIPE = 3;
    public static final int BTN_SAMPLE_BASE = 100; // 100 .. 135 -> player inventory slots 0..35

    public static final int GHOST_SLOT_X = 14;
    public static final int GHOST_SLOT_Y = 26;

    private static final int DATA_SLOTS = 18;

    private final AssemblyGolemEntity golem;
    private final Inventory playerInv;
    private final BlockPos pos;
    private final ContainerData data;

    public AssemblyGolemMenu(int id, Inventory inv, AssemblyGolemEntity golem) {
        this(id, inv, golem.getBlockPos(), golem);
    }

    public AssemblyGolemMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos(),mirror(inv,buf,AssemblyGolemEntity.class));
    }

    private AssemblyGolemMenu(int id, Inventory inv, BlockPos pos, AssemblyGolemEntity serverGolem) {
        super(GolemContent.ASSEMBLY_GOLEM_MENU.get(), id);
        this.playerInv = inv;
        this.pos = pos.immutable();
        this.golem = serverGolem != null
                ? serverGolem
                : (inv.player.level().getBlockEntity(pos) instanceof AssemblyGolemEntity clientBe ? clientBe : null);

        this.data = serverGolem == null || inv.player.level().isClientSide ? new SimpleContainerData(DATA_SLOTS) : new ContainerData() {
            @Override
            public int get(int idx) {
                var holder = serverGolem.resolveActiveRecipe();
                int totalSteps = holder == null ? 0 : SequencedAssemblyHelper.totalSteps(holder.value());
                return switch (idx) {
                    case 0 -> serverGolem.targetItemId() & 0xFFFF;
                    case 1 -> (serverGolem.targetItemId() >>> 16) & 0xFFFF;
                    case 2 -> serverGolem.activeRecipeIndex();
                    case 3 -> serverGolem.candidateRecipes().size();
                    case 4 -> serverGolem.status().ordinal();
                    case 5 -> Math.min(32_767, Math.round(Math.abs(serverGolem.workRpm())));
                    case 6 -> serverGolem.completedSteps();
                    case 7 -> totalSteps;
                    case 8 -> Math.min(1000, Math.round(1000f * serverGolem.stepProgress() / AssemblyGolemEntity.WORK_PER_STEP));
                    case 9 -> inv.player instanceof ServerPlayer sp && editable(sp) ? 1 : 0;
                    default -> (idx >= 10 && idx < 18) ? serverGolem.availableRequirementCount(idx - 10) : 0;
                };
            }

            @Override
            public void set(int idx, int val) {}

            @Override
            public int getCount() {
                return DATA_SLOTS;
            }
        };
        addDataSlots(this.data);

        // Read-only player inventory palette so players can also click any item in their pack to set the ghost target.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new ReadOnlyPlayerSlot(inv, 9 + row * 9 + col, 44 + col * 18, 138 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new ReadOnlyPlayerSlot(inv, col, 44 + col * 18, 196));
        }
    }

    private static final class ReadOnlyPlayerSlot extends Slot {
        ReadOnlyPlayerSlot(Inventory inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // Ghost-target UI never moves or consumes items from the player's inventory.
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    public BlockPos golemPos() {
        return pos;
    }

    @Override AssemblyGolemEntity subject(){return golem;}
    public AssemblyGolemEntity golem() { return golem; }

    public ItemStack targetStack() {
        int rawId = (data.get(0) & 0xFFFF) | ((data.get(1) & 0xFFFF) << 16);
        if (rawId <= 0) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.byId(rawId);
        return item == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    public int recipeIndex() {
        return data.get(2);
    }

    public int recipeCount() {
        return data.get(3);
    }

    public AssemblyGolemEntity.Status status() {
        int ord = data.get(4);
        var vals = AssemblyGolemEntity.Status.values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : AssemblyGolemEntity.Status.NO_TARGET;
    }

    public int rpm() {
        return data.get(5);
    }

    public int completedSteps() {
        return data.get(6);
    }

    public int totalSteps() {
        return data.get(7);
    }

    public int stepPermille() {
        return data.get(8);
    }

    public boolean mayEdit() {
        return data.get(9) != 0;
    }

    public int availableForRow(int row) {
        return (row >= 0 && row < 8) ? data.get(10 + row) : 0;
    }

    public RecipeHolder<SequencedAssemblyRecipe> clientResolvedRecipe() {
        ItemStack target = targetStack();
        if (target.isEmpty() || playerInv.player.level() == null) return null;
        List<RecipeHolder<SequencedAssemblyRecipe>> list =
                SequencedAssemblyHelper.findRecipesForProduct(playerInv.player.level(), target.getItem());
        if (list.isEmpty()) return null;
        int idx = Math.max(0, Math.min(recipeIndex(), list.size() - 1));
        return list.get(idx);
    }

    private boolean present(Player p) {
        return p == playerInv.player
                && (golem == null || (p.level() == golem.getLevel()
                        && !golem.isRemoved()
                        && p.canInteractWithBlock(pos, 0)
                        && p.level().hasChunkAt(pos)
                        && p.level().getBlockEntity(pos) == golem));
    }

    private boolean editable(ServerPlayer sp) {
        if(mounted())return sp==playerInv.player&&validDock(sp);
        return present(sp) && IntegrationContent.mayModify(sp, pos, InteractionHand.MAIN_HAND);
    }

    @Override
    public boolean stillValid(Player player) {
        if(mounted())return player==playerInv.player&&validDock(player);
        if (!present(player)) return false;
        if (player instanceof ServerPlayer sp) {
            return Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND);
        }
        return true;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if(id>=BACK&&id<=POTS)return super.clickMenuButton(player,id);
        if (golem == null || !(player instanceof ServerPlayer sp)
                || sp.containerMenu != this || !stillValid(sp) || !editable(sp)) {
            return false;
        }
        boolean changed = false;
        if(id==WorkerProductionMenu.OPEN)return WorkerProductionMenu.open(sp,golem);
        if (id == BTN_CLEAR) {
            changed = golem.applyPlayerTargetSelection(sp, ItemStack.EMPTY, null);
        } else if (id == BTN_PREV_RECIPE) {
            changed = golem.cycleRecipeChoice(sp, -1);
        } else if (id == BTN_NEXT_RECIPE) {
            changed = golem.cycleRecipeChoice(sp, 1);
        } else if (id >= BTN_SAMPLE_BASE && id < BTN_SAMPLE_BASE + 36) {
            ItemStack sample = playerInv.getItem(id - BTN_SAMPLE_BASE);
            if (!sample.isEmpty()) {
                changed = golem.applyPlayerTargetSelection(sp, sample, null);
            }
        }
        if (changed) broadcastChanges();
        return changed;
    }
}
