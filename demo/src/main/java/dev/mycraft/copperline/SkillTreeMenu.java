package dev.mycraft.copperline;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The server owns purchases. Every tree is synchronized so changing tabs needs no request or optimistic balance. */
public final class SkillTreeMenu extends AbstractContainerMenu {
    public static final int RESET_BASE = 64;
    public static final int TOGGLE_BASE = 96;
    private static final int RANK_SLOTS = SkillTrees.nodes().size() * 2;
    private static final int DISCOVERY_SLOTS = RANK_SLOTS + SkillTrees.Skill.values().length * 8;
    private static final int MINECRAFT_XP_SLOTS = DISCOVERY_SLOTS + 2;
    private static final int GENERAL_ENABLED_SLOT = MINECRAFT_XP_SLOTS + 4;
    public static final int DATA_SLOTS = GENERAL_ENABLED_SLOT + 1;
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "mycraft");
    public static final Supplier<MenuType<SkillTreeMenu>> TYPE = MENUS.register("skill_trees", () -> IMenuTypeExtension.create(SkillTreeMenu::new));
    private final Player owner;
    private final ContainerData data;
    private final boolean authoritative;
    public SkillTrees.Skill selected;

    static {
        // Native 1.21.1 uses VarInts for button IDs; keep these compact ranges explicitly disjoint.
        if (SkillTrees.nodes().size() > RESET_BASE
                || RESET_BASE + SkillTrees.Skill.values().length > TOGGLE_BASE
                || SkillTrees.nodes(SkillTrees.Skill.GENERAL).size() > 16)
            throw new IllegalStateException("Skill menu action or enabled-mask ranges overlap.");
    }

    static void register(IEventBus bus) { MENUS.register(bus); }
    public static boolean open(ServerPlayer player, SkillTrees.Skill skill) {
        if (player instanceof FakePlayer || !player.isAlive() || player.isSpectator()) return false;
        player.openMenu(new SimpleMenuProvider((id, inventory, user) -> new SkillTreeMenu(id, inventory, skill),
            Component.literal("Skill Trees")), buffer -> buffer.writeVarInt(skill.ordinal()));
        return true;
    }
    public static boolean open(ServerPlayer player) { return open(player, SkillTrees.Skill.MINING); }

    public SkillTreeMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        super(TYPE.get(), id); owner = inventory.player; authoritative = false;
        int initial = buffer.readVarInt();
        selected = SkillTrees.Skill.values()[Math.clamp(initial, 0, SkillTrees.Skill.values().length - 1)];
        data = new SimpleContainerData(DATA_SLOTS); addDataSlots(data);
    }
    public SkillTreeMenu(int id, Inventory inventory, SkillTrees.Skill skill) {
        super(TYPE.get(), id); owner = inventory.player; selected = skill; authoritative = true;
        if (!(owner instanceof ServerPlayer player)) throw new IllegalArgumentException("Server menu requires its owner");
        data = new ContainerData() {
            @Override public int get(int index) {
                if (index < RANK_SLOTS) return SkillTrees.rank(player, SkillTrees.node(index / 2)) >>> ((index & 1) * 16) & 0xffff;
                if (index == GENERAL_ENABLED_SLOT) {
                    int mask = 0;
                    var general = SkillTrees.nodes(SkillTrees.Skill.GENERAL);
                    for (int i = 0; i < general.size(); i++)
                        if (GeneralSkills.enabled(player, general.get(i).id())) mask |= 1 << i;
                    return mask;
                }
                if (index >= MINECRAFT_XP_SLOTS)
                    return (int)(MiningShop.points(player) >>> ((index - MINECRAFT_XP_SLOTS) * 16)) & 0xffff;
                if (index >= DISCOVERY_SLOTS) return SkillTrees.discoveryMask(player,
                        index == DISCOVERY_SLOTS ? SkillTrees.Skill.MINING : SkillTrees.Skill.HARVEST);
                int offset = index - RANK_SLOTS;
                var tree = SkillTrees.Skill.values()[offset / 8];
                long total = offset % 8 < 4 ? SkillTrees.earned(player, tree) : SkillTrees.spent(player, tree);
                return (int)(total >>> ((offset % 4) * 16)) & 0xffff;
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_SLOTS; }
        };
        addDataSlots(data);
    }
    public SkillTrees.Skill selected() { return selected; }
    public void select(SkillTrees.Skill skill) { if (skill != null) selected = skill; }
    public int rank(SkillTrees.Node node) {
        int index = node.index() * 2;
        return (data.get(index) & 0xffff) | (data.get(index + 1) & 0x7fff) << 16;
    }
    public int rank(String nodeId) { return SkillTrees.node(nodeId).map(this::rank).orElse(0); }
    private long total(SkillTrees.Skill skill, boolean spent) {
        int index = RANK_SLOTS + skill.ordinal() * 8 + (spent ? 4 : 0);
        long value = 0;
        for (int part = 0; part < 4; part++) value |= (long)(data.get(index + part) & 0xffff) << (part * 16);
        return Math.max(0, value);
    }
    public long earned(SkillTrees.Skill skill) { return total(skill, false); }
    public long spent(SkillTrees.Skill skill) { return total(skill, true); }
    /** General spends the live Minecraft XP wallet; historical spending never becomes refundable practice. */
    public long minecraftXp() {
        long value = 0;
        for (int part = 0; part < 4; part++) value |= (long)(data.get(MINECRAFT_XP_SLOTS + part) & 0xffff) << (part * 16);
        return Math.max(0, value);
    }
    public long available(SkillTrees.Skill skill) {
        return skill == SkillTrees.Skill.GENERAL ? minecraftXp() : SkillTrees.remaining(earned(skill), spent(skill));
    }
    public boolean enabled(SkillTrees.Node node) {
        if (node.skill() != SkillTrees.Skill.GENERAL) return true;
        int index = SkillTrees.nodes(SkillTrees.Skill.GENERAL).indexOf(node);
        return index >= 0 && rank(node) > 0 && (data.get(GENERAL_ENABLED_SLOT) & (1 << index)) != 0;
    }
    public boolean canToggle(SkillTrees.Node node) {
        return node.skill() == SkillTrees.Skill.GENERAL && rank(node) > 0
                && owner.isAlive() && !owner.isCreative() && !owner.isSpectator();
    }
    public int discoveryMask(SkillTrees.Skill skill) {
        return skill == SkillTrees.Skill.MINING ? data.get(DISCOVERY_SLOTS)
                : skill == SkillTrees.Skill.HARVEST ? data.get(DISCOVERY_SLOTS + 1) : 0;
    }
    public double value(SkillTrees.Node node) { return enabled(node) ? node.value(rank(node)) : 0; }
    public double nextValue(SkillTrees.Node node) {
        int current = rank(node);
        return node.value(current == Integer.MAX_VALUE ? current : current + 1);
    }
    public long nextCost(SkillTrees.Node node) { return node.nextCost(rank(node)); }
    public String lockReason(SkillTrees.Node node) {
        if (!owner.isAlive() || owner.isCreative() || owner.isSpectator())
            return node.skill() == SkillTrees.Skill.GENERAL ? "Learn General abilities while alive in Survival or Adventure."
                    : "Allocate skill XP while alive in Survival or Adventure.";
        String reason = SkillTrees.lockReason(node, this::rank, earned(node.skill()), available(node.skill()));
        if (!reason.isEmpty() || !HeartProgress.isHeart(node)) return reason;
        return HeartProgress.limit(owner, node, rank(HeartProgress.COUNT), rank(HeartProgress.STRENGTH));
    }
    public boolean canPurchase(SkillTrees.Node node) { return lockReason(node).isEmpty(); }
    public static int purchaseButton(SkillTrees.Node node) { return node.index(); }
    public static int resetButton(SkillTrees.Skill skill) { return RESET_BASE + skill.ordinal(); }
    public static int toggleButton(SkillTrees.Node node) {
        int index = SkillTrees.nodes(SkillTrees.Skill.GENERAL).indexOf(node);
        return index < 0 ? -1 : TOGGLE_BASE + index;
    }
    @Override public boolean stillValid(Player player) { return player == owner && player.isAlive() && !player.isSpectator(); }
    @Override public boolean clickMenuButton(Player player, int button) {
        if (!authoritative || !(player instanceof ServerPlayer server) || player.containerMenu != this || !stillValid(player)) return false;
        SkillTrees.Result result;
        if (button >= 0 && button < SkillTrees.nodes().size()) result = SkillTrees.purchase(server, SkillTrees.node(button).id());
        else if (button >= RESET_BASE && button < RESET_BASE + SkillTrees.Skill.values().length)
            result = SkillTrees.reset(server, SkillTrees.Skill.values()[button - RESET_BASE]);
        else if (button >= TOGGLE_BASE && button < TOGGLE_BASE + SkillTrees.nodes(SkillTrees.Skill.GENERAL).size())
            result = GeneralSkills.toggle(server, SkillTrees.nodes(SkillTrees.Skill.GENERAL).get(button - TOGGLE_BASE).id());
        else return false;
        server.displayClientMessage(Component.literal(result.message()), true);
        broadcastChanges();
        return result.success();
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
