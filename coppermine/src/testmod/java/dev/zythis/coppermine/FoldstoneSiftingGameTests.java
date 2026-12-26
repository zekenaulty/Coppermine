package dev.zythis.coppermine;

import static dev.zythis.coppermine.CumulativeHandSiftingGameTests.actor;
import static dev.zythis.coppermine.CumulativeHandSiftingGameTests.belt;
import static dev.zythis.coppermine.CumulativeHandSiftingGameTests.ready;
import static dev.zythis.coppermine.CumulativeHandSiftingGameTests.river;
import static dev.zythis.coppermine.CumulativeHandSiftingGameTests.use;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The hand-only discovery shares the existing stream, four-unit payment and mesh cooldown. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FoldstoneSiftingGameTests {
    private static ServerPlayer sifter(GameTestHelper h, BlockPos stream) {
        var player = actor(h, stream);
        // These same-tick sifts measure recipe counts. An independent bonus pocket may also contain iron.
        Copperline.child(Copperline.data(player), "Mining").putLong("LastStroke", player.server.overworld().getGameTime());
        return player;
    }

    private static int grains(ServerPlayer player) {
        return player.getInventory().countItem(FoldstoneContent.GRAIN.get());
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void legacySifterDiscoversOnceThenDeliberatelyReplacesALostGrain(GameTestHelper h) {
        river(h, stream -> {
            var p = sifter(h, stream);
            Copperline.record(p, "quarry/first_hand_sift");
            p.setItemInHand(MAIN_HAND, RefineryMesh.FIBER.sample());
            p.setItemInHand(OFF_HAND, new ItemStack(Items.SAND, 8));
            p.setShiftKeyDown(true);
            use(p);
            h.assertTrue(grains(p) == 1 && p.getOffhandItem().getCount() == 4 && FoldstoneContent.discovered(p)
                    && Copperline.has(p, FoldstoneContent.DISCOVERY), "old first sift blocked a first grain in sand");
            ready(p);
            use(p);
            ready(p);
            p.setItemInHand(OFF_HAND, new ItemStack(Items.GRAVEL, 4));
            use(p);
            h.assertTrue(grains(p) == 1 && p.getOffhandItem().isEmpty(), "a repeat sand or gravel rinse paid a grain");

            var inventory = p.getInventory();
            inventory.removeItemNoUpdate(inventory.findSlotMatchingItem(new ItemStack(FoldstoneContent.GRAIN.get())));
            for (var id : List.of("quarry/first_hand_sift", FoldstoneContent.DISCOVERY))
                p.getAdvancements().revoke(p.server.getAdvancements().get(Copperline.id(id)), "witnessed");
            p.setShiftKeyDown(false);
            p.setItemInHand(OFF_HAND, new ItemStack(Items.COBBLESTONE, 12));
            ready(p);
            use(p);
            h.assertTrue(grains(p) == 0 && FoldstoneContent.discovered(p) && !Copperline.has(p, FoldstoneContent.DISCOVERY),
                    "revocation reset the receipt or an ordinary repeat gave a free grain");
            p.setShiftKeyDown(true);
            use(p);
            h.assertTrue(grains(p) == 0 && p.getOffhandItem().getCount() == 8, "crouching bypassed the cooldown");
            for (int n = 1; n <= 2; n++) {
                ready(p);
                use(p);
                h.assertTrue(grains(p) == n && p.getOffhandItem().getCount() == 8 - 4 * n
                        && inventory.countItem(Items.ANDESITE) == n + 1 && inventory.countItem(Items.IRON_NUGGET) == n + 1
                        && Copperline.has(p, FoldstoneContent.DISCOVERY), "repeat lost a binder, grain, payment or fact");
            }
            h.assertTrue(inventory.countItem(AllItems.COPPER_NUGGET.get()) == 4,
                    "the original sift and two replacements must pay Ada's four nuggets just once");
        });
    }

    private static void fill(ServerPlayer player) {
        var items = player.getInventory().items;
        for (int i = 0; i < items.size(); i++) items.set(i, new ItemStack(Items.DIRT, 64));
        player.setItemInHand(MAIN_HAND, RefineryMesh.FIBER.sample());
        player.setShiftKeyDown(true);
    }

    private static void refused(GameTestHelper h, ServerPlayer p, int hand) {
        h.assertTrue(p.getOffhandItem().getCount() == hand && !FoldstoneContent.discovered(p)
                && !Copperline.has(p, FoldstoneContent.DISCOVERY) && !Copperline.has(p, "quarry/first_hand_sift")
                && !p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem()) && MiningSkill.marks(p) == 0
                && h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                    e -> e.getItem().is(FoldstoneContent.GRAIN.get())).isEmpty(),
                "no space for the grain but the player paid, gained credit or dropped it");
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void fullInventoryRequiresAnExactGrainSlotEvenOnRepeat(GameTestHelper h) {
        river(h, stream -> {
            var p = sifter(h, stream);
            fill(p);
            p.setItemInHand(OFF_HAND, new ItemStack(Items.COBBLESTONE, 8));
            var inv = p.getInventory();
            var gift = new ItemStack(FoldstoneContent.GRAIN.get(), 63);
            gift.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
            inv.setItem(9, gift);
            inv.setItem(10, new ItemStack(Items.ANDESITE));
            inv.setItem(11, new ItemStack(Items.IRON_NUGGET));
            use(p);
            refused(h, p, 8);
            h.assertTrue(grains(p) == 63 && inv.countItem(Items.ANDESITE) == 1, "a named gift absorbed a plain grain");
            inv.setItem(9, new ItemStack(FoldstoneContent.GRAIN.get(), 63));
            use(p);
            h.assertTrue(grains(p) == 64 && p.getOffhandItem().getCount() == 4 && FoldstoneContent.discovered(p)
                    && inv.countItem(Items.ANDESITE) == 2 && inv.countItem(Items.IRON_NUGGET) == 2,
                    "first crouch paid twice or failed to use the last place in an exact stack");
            ready(p);
            use(p);
            h.assertTrue(grains(p) == 64 && p.getOffhandItem().getCount() == 4 && MiningSkill.marks(p) == 2
                    && !p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem()), "full repeat paid or armed cooldown");
            inv.setItem(12, ItemStack.EMPTY);
            use(p);
            h.assertTrue(grains(p) == 65 && p.getOffhandItem().isEmpty() && MiningSkill.marks(p) == 4,
                    "retry failed to consume exactly one handful");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void chargedFeedMayFreeTheLastBeltCellButPartialPaymentCannotEscape(GameTestHelper h) {
        river(h, stream -> {
            var p = sifter(h, stream);
            fill(p);
            var belt = belt(p);
            var data = BeltContent.read(belt);
            var stock = BeltContent.storage(data, p.registryAccess());
            for (var stack : List.of(new ItemStack(Items.COBBLESTONE, 3), new ItemStack(Items.ANDESITE),
                    new ItemStack(Items.IRON_NUGGET), new ItemStack(AllItems.COPPER_NUGGET.get())))
                h.assertTrue(BeltContent.insert(stock, stack).isEmpty(), "could not seed the belt");
            for (int i = 4; i < stock.size(); i++) {
                var filler = new ItemStack(Items.DIRT);
                filler.set(DataComponents.CUSTOM_NAME, Component.literal("Parcel " + i));
                h.assertTrue(BeltContent.insert(stock, filler).isEmpty(), "could not fill the belt");
            }
            BeltContent.saveStorage(belt, data, stock, p.registryAccess());
            var before = belt.copy();
            p.setItemInHand(OFF_HAND, new ItemStack(Items.COBBLESTONE, 2));
            use(p);
            refused(h, p, 2);
            h.assertTrue(ItemStack.matches(before, belt) && grains(p) == 0, "a failed top-up changed the equipped belt");
            p.getOffhandItem().shrink(1);
            use(p);
            var after = BeltContent.storage(BeltContent.read(belt), p.registryAccess());
            h.assertTrue(p.getOffhandItem().isEmpty() && after.typeCount(Items.COBBLESTONE) == 0
                    && grains(p) == 0 && after.typeCount(FoldstoneContent.GRAIN.get()) == 1
                    && after.typeCount(Items.ANDESITE) == 2 && after.typeCount(Items.IRON_NUGGET) == 2
                    && after.typeCount(AllItems.COPPER_NUGGET.get()) == 5
                    && p.getInventory().countItem(AllItems.COPPER_NUGGET.get()) == 0
                    && after.typeCount(Items.DIRT) == stock.size() - 4 && FoldstoneContent.discovered(p),
                    "a grain did not take the cell vacated by the last three belt cobble");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void unearnedSiftsCannotSignTheDiscovery(GameTestHelper h) {
        river(h, stream -> {
            var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "MeshWorker"));
            var creative = actor(h, stream);
            creative.setGameMode(GameType.CREATIVE);
            var dead = actor(h, stream);
            dead.setHealth(0);
            for (ServerPlayer p : List.of(fake, creative, dead)) {
                p.setPos(stream.getX() + .5, stream.getY() + 1.05, stream.getZ() + .5);
                p.setXRot(90);
                p.setItemInHand(MAIN_HAND, RefineryMesh.FIBER.sample());
                p.setItemInHand(OFF_HAND, new ItemStack(Items.COBBLESTONE, 4));
                HandSifting.use(p.serverLevel(), p, MAIN_HAND);
                h.assertTrue(grains(p) == 0 && !FoldstoneContent.discovered(p),
                        "a simulated or ineligible rinse earned a grain");
            }
        });
    }

    @GameTest(template = "test_room")
    public static void firstFittingUsesExactlyThreePartsInThePersonalGrid(GameTestHelper h) {
        var level = h.getLevel();
        var grain = new ItemStack(FoldstoneContent.GRAIN.get());
        var stone = new ItemStack(Items.ANDESITE);
        var iron = new ItemStack(Items.IRON_NUGGET);
        for (var parts : List.of(List.of(grain, stone, ItemStack.EMPTY, iron), List.of(iron, ItemStack.EMPTY, stone, grain))) {
            var grid = CraftingInput.of(2, 2, parts);
            var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
            h.assertTrue(matches.size() == 1 && matches.getFirst().id().equals(Copperline.id("foldstone_fitting")),
                    "missing or ambiguous shapeless fitting in the personal grid");
            var recipe = matches.getFirst().value();
            var result = recipe.assemble(grid, level.registryAccess());
            h.assertTrue(result.is(FoldstoneContent.FITTING.get()) && result.getCount() == 1
                    && recipe.getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty), "wrong fitting yield or refund");
            for (var part : List.of(grain, stone, iron)) {
                var missing = CraftingInput.of(2, 2, parts.stream().map(s -> s == part ? ItemStack.EMPTY : s).toList());
                h.assertTrue(!recipe.matches(missing, level), "fitting recipe skipped " + part);
            }
        }
        h.succeed();
    }
}
