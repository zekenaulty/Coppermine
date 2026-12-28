package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.common.ingredients.TypedIngredient;
import mezz.jei.common.transfer.RecipeTransferUtil;
import mezz.jei.common.util.StackHelper;
import mezz.jei.library.ingredients.subtypes.SubtypeInterpreters;
import mezz.jei.library.ingredients.subtypes.SubtypeManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.tags.TagKey;
import java.util.stream.IntStream;
import mezz.jei.common.network.packets.PacketRecipeTransferCountedWithResult;
import mezz.jei.common.network.packets.PacketRecipeTransferWithResult;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import mezz.jei.common.network.IConnectionToClient;
import mezz.jei.common.network.ServerPacketContext;
import mezz.jei.common.network.packets.PacketRecipeTransferResult;
import mezz.jei.common.network.packets.PlayToClientPacket;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Disposable #773 experiment. No client, wire extension or registration in the product. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class Intent773Probe {
    // Slots in the three #587 handler observations at 4041, 4656 and 5749.
    private static final int[] PISTON = {71, 71, 71, 70, 1, 70, 70, 68, 70};

    private record Sample(List<TransferOperation> moves, List<ItemStack> keys) {}

    // Minimal display adapter. Only used for the single-choice vanilla ingot inputs.
    private static final class Input implements IRecipeSlotView {
        final ITypedIngredient<?> value;
        Input(Ingredient ingredient) {
            var options = ingredient.getItems();
            if (options.length != 1) throw new IllegalArgumentException("expected exactly one ingot");
            value = TypedIngredient.createUnvalidated(VanillaTypes.ITEM_STACK, options[0].copy());
        }

        public Stream<ITypedIngredient<?>> getAllIngredients() { return Stream.of(value); }
        public List<ITypedIngredient<?>> getAllIngredientsList() { return List.of(value); }
        public Optional<ITypedIngredient<?>> getDisplayedIngredient() { return Optional.of(value); }
        public Stream<ITypedIngredient<?>> getDisplayedIngredients() { return getAllIngredients(); }
        public Optional<TagKey<?>> getTagKey() { return Optional.empty(); }
        public RecipeIngredientRole getRole() { return RecipeIngredientRole.INPUT; }
        public void drawHighlight(GuiGraphics ignored, int color) { throw new AssertionError(); }
        public Optional<String> getSlotName() { return Optional.empty(); }
    }

    private static final class Rig {
        final GameTestHelper h;
        final BlockPos at;
        final ProjectTableEntity table;
        final ServerPlayer writer, peer;
        final ProjectTableMenu m, other;
        int calls;

        Rig(GameTestHelper helper) {
            h = helper;
            at = h.absolutePos(new BlockPos(3, 3, 3));
            h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
            table = ((AdvancedRefineryEntity) h.getLevel().getBlockEntity(at)).table();
            writer = actor("Writer773");
            peer = actor("Peer773");
            m = open(writer);
            other = open(peer);
        }

        ServerPlayer actor(String name) {
            var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
            player.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
            player.setShiftKeyDown(false);
            return player;
        }

        ProjectTableMenu open(ServerPlayer player) {
            var menu = new ProjectTableMenu(1, player.getInventory(), table);
            player.containerMenu = menu;
            menu.broadcastChanges();
            h.assertTrue(menu.stillValid(player), "dead menu");
            return menu;
        }

        void piston(int sets, ItemStack center) {
            m.getSlot(71).set(new ItemStack(Items.OAK_PLANKS, 3 * sets));
            m.getSlot(70).set(new ItemStack(Items.COBBLESTONE, 4 * sets));
            m.getSlot(68).set(new ItemStack(Items.REDSTONE, sets));
            m.getSlot(72).set(new ItemStack(Items.PISTON));
            table.setItem(0, center);
            m.broadcastChanges();
            other.broadcastChanges();
        }

        void swap(ItemStack replacement) {
            h.assertTrue(other.getSlot(37).getItem().isEmpty(), "peer bag occupied");
            var old = table.getItem(0).copy();
            other.getSlot(37).set(replacement.copy());
            if (!replacement.isEmpty()) other.clicked(37, 0, ClickType.PICKUP, peer);
            other.clicked(1, 0, ClickType.PICKUP, peer);
            other.clicked(37, 0, ClickType.PICKUP, peer);
            h.assertTrue(ItemStack.matches(table.getItem(0), replacement)
                    && ItemStack.matches(other.getSlot(37).getItem(), old)
                    && other.getCarried().isEmpty(), "failed peer swap");
        }

        Sample plan(int[] sources) {
            var moves = IntStream.range(0, sources.length)
                    .mapToObj(i -> new TransferOperation(sources[i], i + 1)).toList();
            var keys = moves.stream().map(op -> m.getSlot(op.inventorySlotId()).getItem().copyWithCount(1)).toList();
            h.assertTrue(keys.stream().noneMatch(ItemStack::isEmpty), "empty preview");
            return new Sample(moves, keys);
        }

        Sample blockPlan(CraftingRecipe recipe) {
            var grid = m.slots.subList(1, 10);
            var views = recipe.getIngredients().stream().<IRecipeSlotView>map(Input::new).toList();
            var stock = Map.of(m.getSlot(1), m.getSlot(1).getItem().copy());
            var helper = new StackHelper(new SubtypeManager(new SubtypeInterpreters()));
            var selected = RecipeTransferUtil.getRecipeTransferOperations(helper, stock, views, grid);
            h.assertTrue(selected.missingItems.isEmpty() && selected.results.size() == 9
                    && RecipeTransferUtil.validateSlots(writer, selected.results, grid, m.transferInventorySlots()),
                    "JEI could not plan this block");
            var sources = new int[9];
            Arrays.fill(sources, 1);
            var order = plan(sources);
            h.assertTrue(selected.results.equals(order.moves), "unexpected JEI operations " + selected.results);
            return new Sample(List.copyOf(selected.results), order.keys);
        }

        CraftingRecipe recipe(String name) {
            return (CraftingRecipe) h.getLevel().getRecipeManager()
                    .byKey(ResourceLocation.withDefaultNamespace(name)).orElseThrow().value();
        }

        // Restricted to these full 3x3 fixtures with one unit per destination.
        boolean matches(Sample order, CraftingRecipe recipe) {
            var input = order.moves.stream().map(op -> m.getSlot(op.inventorySlotId()).getItem().copyWithCount(1)).toList();
            return recipe.matches(CraftingInput.of(3, 3, input), h.getLevel());
        }

        List<ItemStack> custody() {
            var all = new ArrayList<ItemStack>();
            for (var menu : List.of(m, other)) {
                all.add(menu.getCarried().copy());
                for (var slot : menu.slots) all.add(slot.getItem().copy());
            }
            for (var player : List.of(writer, peer)) all.add(player.getOffhandItem().copy());
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3)).isEmpty(), "drop");
            return all;
        }

        void unchanged(List<ItemStack> before) {
            var after = custody();
            h.assertTrue(before.size() == after.size()
                    && IntStream.range(0, before.size()).allMatch(i -> ItemStack.matches(before.get(i), after.get(i))),
                    "slot, cursor or offhand changed");
        }

        boolean stock(Sample order, boolean shift) {
            String payload = encode(order, false, shift, 42);
            var replies = new ArrayList<RecipeTransferResult>();
            var sink = new IConnectionToClient() {
                @Override public <T extends PlayToClientPacket<T>> void sendPacketToClient(T packet, ServerPlayer player) {
                    var result = (PacketRecipeTransferResult) (Object) packet;
                    h.assertTrue(player == writer && result.transferId == 42, "wrong recipient or correlation");
                    replies.add(result.result);
                }
            };
            var buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(ByteBufUtil.decodeHexDump(payload)),
                    h.getLevel().registryAccess());
            try {
                var decoded = PacketRecipeTransferWithResult.STREAM_CODEC.decode(buf);
                h.assertTrue(!buf.isReadable(), "extra bytes");
                calls++;
                decoded.process(new ServerPacketContext(writer, null, sink));
            } finally {
                buf.release();
            }
            h.assertTrue(replies.size() == 1, "expected one receipt");
            return replies.getFirst() == RecipeTransferResult.SUCCESS;
        }

        // Counterfactual only. The test holds the missing keys in memory across the peer edit.
        // No native payment, clearing or stowing is possible on a mismatch.
        boolean guarded(Sample order, boolean shift) {
            for (int i = 0; i < order.moves.size(); i++) {
                var live = m.getSlot(order.moves.get(i).inventorySlotId()).getItem();
                if (live.isEmpty() || !ItemStack.isSameItemSameComponents(order.keys.get(i), live)) return false;
            }
            return stock(order, shift);
        }

        void refuse(Sample order) {
            m.broadcastChanges();
            other.broadcastChanges();
            var before = custody();
            int old = calls;
            for (boolean shift : new boolean[]{false, true}) {
                h.assertTrue(!guarded(order, shift) && calls == old, "guard dispatched stale order");
                unchanged(before);
            }
        }

        void pistonPaid(int sets, ItemStack center) {
            for (int i = 0; i < 9; i++) {
                var expected = switch (i) {
                    case 0, 1, 2 -> new ItemStack(Items.OAK_PLANKS, sets);
                    case 4 -> center;
                    case 7 -> new ItemStack(Items.REDSTONE, sets);
                    default -> new ItemStack(Items.COBBLESTONE, sets);
                };
                h.assertTrue(ItemStack.matches(table.getItem(i), expected), "wrong grid cell " + i);
            }
            m.broadcastChanges();
            other.broadcastChanges();
            h.assertTrue(m.getCarried().isEmpty() && other.getCarried().isEmpty()
                    && ItemStack.matches(m.getSlot(72).getItem(), new ItemStack(Items.PISTON))
                    && writer.getInventory().countItem(Items.PISTON) == 1, "lookup or cursor changed");
            custody();
        }

        String encode(Sample order, boolean counted, boolean shift, int id) {
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
            try {
                List<Slot> grid = m.slots.subList(1, 10), inventory = m.transferInventorySlots();
                if (counted) PacketRecipeTransferCountedWithResult.STREAM_CODEC.encode(buf,
                        PacketRecipeTransferCountedWithResult.fromSlots(order.moves, grid, inventory, shift, true, id));
                else PacketRecipeTransferWithResult.STREAM_CODEC.encode(buf,
                        PacketRecipeTransferWithResult.fromSlots(order.moves, grid, inventory, shift, true, id));
                return ByteBufUtil.hexDump(buf);
            } finally {
                buf.release();
            }
        }
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773GoldInsteadOfIron(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, new ItemStack(Items.IRON_INGOT));
        var request = r.plan(PISTON);
        var piston = r.recipe("piston");
        h.assertTrue(r.matches(request, piston), "bad initial piston");
        r.swap(new ItemStack(Items.GOLD_INGOT));
        h.assertTrue(!r.matches(request, piston), "gold matches piston");
        r.refuse(request);
        h.assertTrue(r.calls == 0 && r.stock(request, false), "stock JEI no longer accepts substitution");
        r.pistonPaid(1, new ItemStack(Items.GOLD_INGOT));
        h.assertTrue(ItemStack.matches(r.other.getSlot(37).getItem(), new ItemStack(Items.IRON_INGOT))
                && IntStream.of(68, 70, 71).allMatch(n -> r.m.getSlot(n).getItem().isEmpty())
                && r.m.getSlot(0).getItem().isEmpty(),
                "iron or result");
        System.out.println("INTENT773 gold guard=refused-both dispatches=0 stock=SUCCESS center=gold peer=iron result=empty");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773EmptyAndFresh(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, new ItemStack(Items.IRON_INGOT));
        var request = r.plan(PISTON);
        r.swap(ItemStack.EMPTY);
        r.refuse(request);
        var before = r.custody();
        h.assertTrue(r.calls == 0 && !r.stock(request, false), "stock JEI accepted missing iron");
        r.unchanged(before);
        for (int i : new int[]{37, 1}) r.other.clicked(i, 0, ClickType.PICKUP, r.peer);
        h.assertTrue(r.other.getCarried().isEmpty() && r.other.getSlot(37).getItem().isEmpty(), "return failed");
        h.assertTrue(r.guarded(r.plan(PISTON), false), "fresh piston refused");
        r.pistonPaid(1, new ItemStack(Items.IRON_INGOT));
        h.assertTrue(r.m.getSlot(0).getItem().is(Items.PISTON), "no fresh piston result");
        System.out.println("INTENT773 empty guard=refused-both dispatches=0 stock=REJECTED returned-iron=SUCCESS");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773CurrentMaximum(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(2, new ItemStack(Items.IRON_INGOT, 2));
        var request = r.plan(PISTON);
        h.assertTrue(r.guarded(request, true), "Shift+ refused");
        r.pistonPaid(2, new ItemStack(Items.IRON_INGOT, 2));
        System.out.println("INTENT773 maximum stock=SUCCESS sets=2");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773CountOnly(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(2, new ItemStack(Items.IRON_INGOT, 2));
        var request = r.plan(PISTON);
        r.other.clicked(1, 1, ClickType.PICKUP, r.peer);
        r.other.clicked(37, 0, ClickType.PICKUP, r.peer);
        h.assertTrue(r.other.getSlot(37).getItem().is(Items.IRON_INGOT)
                && r.table.getItem(0).getCount() == 1, "peer did not remove half");
        h.assertTrue(r.guarded(request, true), "count-only change refused");
        r.pistonPaid(1, new ItemStack(Items.IRON_INGOT));
        h.assertTrue(r.writer.getInventory().countItem(Items.OAK_PLANKS) == 3
                && r.writer.getInventory().countItem(Items.COBBLESTONE) == 4
                && r.writer.getInventory().countItem(Items.REDSTONE) == 1, "partial payment");
        System.out.println("INTENT773 count-only iron=2->1 stock=SUCCESS sets=1 peer=iron");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773Interchangeable(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, new ItemStack(Items.OAK_PLANKS, 3));
        r.m.getSlot(71).set(new ItemStack(Items.IRON_INGOT));
        int[] sources = {1, 1, 1, 70, 71, 70, 70, 68, 70};
        var request = r.plan(sources);
        var piston = r.recipe("piston");
        h.assertTrue(r.matches(request, piston), "oak does not match");
        r.swap(new ItemStack(Items.BIRCH_PLANKS, 3));
        h.assertTrue(r.matches(request, piston), "birch does not match");
        r.refuse(request);
        h.assertTrue(r.guarded(r.plan(sources), false), "fresh birch refused");
        for (int i = 0; i < 3; i++) h.assertTrue(ItemStack.matches(r.table.getItem(i),
                new ItemStack(Items.BIRCH_PLANKS)), "wrong plank");
        h.assertTrue(r.other.getSlot(37).getItem().getCount() == 3 && r.other.getSlot(37).getItem().is(Items.OAK_PLANKS)
                && r.m.getSlot(0).getItem().is(Items.PISTON), "peer or recipe");
        System.out.println("INTENT773 planks oak=true birch=true guard=refused-both dispatches=0 fresh-birch=SUCCESS");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773ComponentOnly(GameTestHelper h) {
        var r = new Rig(h);
        var first = ProjectTableGameTests.marked(Items.IRON_INGOT, "A", 1);
        var second = ProjectTableGameTests.marked(Items.IRON_INGOT, "B", 1);
        Ingredient strict = DataComponentIngredient.of(true, first);
        r.piston(1, first.copy());
        var request = r.plan(PISTON);
        var piston = r.recipe("piston");
        h.assertTrue(r.matches(request, piston) && strict.test(first), "original failed");
        r.swap(second);
        h.assertTrue(r.matches(request, piston) && !strict.test(r.table.getItem(0)), "component test failed");
        r.refuse(request);
        h.assertTrue(r.guarded(r.plan(PISTON), false), "new B piston order refused");
        r.pistonPaid(1, second);
        h.assertTrue(ItemStack.matches(first, r.other.getSlot(37).getItem()), "lost A");
        System.out.println("INTENT773 component piston=both strict=A-only guard=refused-both dispatches=0 fresh-B-piston=SUCCESS");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773Displaced(GameTestHelper h) {
        var r = new Rig(h);
        for (int i = 0; i < 36; i++) r.writer.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        for (int i = 0; i < 9; i++) r.table.setItem(i, new ItemStack(Items.GOLD_INGOT));
        CountedDrawerMenuGameTests.add(h, r.table, 0, new ItemStack(Items.OAK_PLANKS), 200);
        CountedDrawerMenuGameTests.add(h, r.table, 1, new ItemStack(Items.COBBLESTONE), 300);
        CountedDrawerMenuGameTests.add(h, r.table, 2, new ItemStack(Items.IRON_INGOT), 100);
        CountedDrawerMenuGameTests.add(h, r.table, 3, new ItemStack(Items.REDSTONE), 100);
        for (int i = 4; i < r.m.drawerSlots(); i++)
            CountedDrawerMenuGameTests.add(h, r.table, i, ProjectTableGameTests.marked(Items.FLINT, "Group " + i, 1), 1);
        r.m.broadcastChanges();
        r.other.broadcastChanges();
        int[] sources = IntStream.of(0, 0, 0, 1, 2, 1, 1, 3, 1).map(ProjectTableMenu::drawerMenuSlot).toArray();
        var before = r.custody();
        var totals = IntStream.range(0, r.m.drawerSlots()).map(r.m::drawerTotal).toArray();
        for (boolean shift : new boolean[]{false, true}) {
            var current = r.plan(sources);
            h.assertTrue(!r.guarded(current, shift), "no room for nine gold");
            r.other.broadcastChanges();
            r.unchanged(before);
            h.assertTrue(IntStream.range(0, totals.length).allMatch(i ->
                    r.m.drawerTotal(i) == totals[i] && r.other.drawerTotal(i) == totals[i]), "changed counted stock");
        }
        h.assertTrue(r.calls == 2, "stale guard masked #596");
        r.writer.getInventory().setItem(0, ItemStack.EMPTY);
        h.assertTrue(r.guarded(r.plan(sources), false) && r.calls == 3, "refused after making room");
        h.assertTrue(r.writer.getInventory().countItem(Items.GOLD_INGOT) == 9
                && r.m.drawerTotal(0) == 197 && r.m.drawerTotal(1) == 296
                && r.m.drawerTotal(2) == 99 && r.m.drawerTotal(3) == 99
                && r.m.getSlot(0).getItem().is(Items.PISTON), "wrong displaced stock or payment");
        r.custody();
        System.out.println("INTENT773 overflow drawers=" + totals.length
                + " dispatches=2 stock=REJECTED-both freed-slot=SUCCESS stowed=9");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=140)
    public static void intent773EqualPackets(GameTestHelper h) {
        var r = new Rig(h);
        var iron = r.recipe("iron_block");
        var gold = r.recipe("gold_block");
        r.table.setItem(0, new ItemStack(Items.IRON_INGOT, 9));
        var old = r.blockPlan(iron);
        h.assertTrue(r.matches(old, iron) && !r.matches(old, gold), "wrong initial recipe");
        var plain = r.encode(old, false, false, 42);
        var counted = r.encode(old, true, false, 42);
        r.swap(new ItemStack(Items.GOLD_INGOT, 9));
        var current = r.blockPlan(gold);
        h.assertTrue(!r.matches(current, iron) && r.matches(current, gold), "wrong live recipe");
        var freshPlain = r.encode(current, false, false, 42);
        var freshCounted = r.encode(current, true, false, 42);
        h.assertTrue(plain.equals(freshPlain) && counted.equals(freshCounted)
                && !plain.equals(r.encode(current, false, true, 42))
                && !plain.equals(r.encode(current, false, false, 43)), "codec comparison");
        r.refuse(old);
        h.assertTrue(r.guarded(current, false), "fresh gold block refused");
        for (int i = 0; i < 9; i++)
            h.assertTrue(ItemStack.matches(r.table.getItem(i), new ItemStack(Items.GOLD_INGOT)), "wrong grid");
        h.assertTrue(ItemStack.matches(r.other.getSlot(37).getItem(), new ItemStack(Items.IRON_INGOT, 9))
                && r.m.getSlot(0).getItem().is(Items.GOLD_BLOCK), "wrong block or peer");
        System.out.println("INTENT773 iron plain=" + plain + " counted=" + counted);
        System.out.println("INTENT773 block plain=" + freshPlain + " counted=" + freshCounted
                + " planner=JEI same=true shift-diff=true id-diff=true guard=refused-both dispatches=0 fresh-gold=SUCCESS");
        h.succeed();
    }
}
