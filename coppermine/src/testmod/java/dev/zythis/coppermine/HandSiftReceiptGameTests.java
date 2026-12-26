package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class HandSiftReceiptGameTests {
    private static final class Sifter extends ServerPlayer {
        final List<Component> overlays = new ArrayList<>(), chat = new ArrayList<>();

        Sifter(GameTestHelper h, BlockPos stream, RefineryMesh mesh) {
            super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "Sifter"), ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), this,
                    CommonListenerCookie.createInitial(getGameProfile(), false));
            setPos(stream.getX() + .5, stream.getY() + 1.05, stream.getZ() + .5);
            setXRot(90);
            setItemInHand(InteractionHand.MAIN_HAND, mesh.sample());
            setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 8));
        }

        void returning() {
            // A returning sifter can still request a grain without Ada's separate introductory parcel.
            Copperline.data(this).putBoolean(FoldstoneContent.RECEIPT, true);
            Copperline.record(this, "quarry/first_hand_sift");
        }

        @Override public void displayClientMessage(Component message, boolean overlay) {
            if (overlay) overlays.add(message);
        }
        @Override public void sendSystemMessage(Component message) { chat.add(message); }
    }

    // Check the actual translation arguments even when the dedicated server has no client language pack.
    private static Object argument(Component line, String label) {
        for (var part : line.getSiblings())
            if (part.getContents() instanceof TranslatableContents text
                    && text.getKey().equals("message.coppermine.sifting." + label)) return text.getArgs()[0];
        throw new AssertionError("Missing " + label + " in " + line);
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void firstGrainKeepsOneFullChatReceiptSeparateFromAdasParcel(GameTestHelper h) {
        CumulativeHandSiftingGameTests.river(h, stream -> {
            for (boolean legacy : new boolean[]{false, true}) {
                var player = new Sifter(h, stream, legacy ? RefineryMesh.NETHERITE : RefineryMesh.FIBER);
                if (legacy) Copperline.record(player, "quarry/first_hand_sift");
                // Isolate Ada's copper from a possible copper pocket.
                Copperline.child(Copperline.data(player), "Mining").putLong("LastStroke", player.server.overworld().getGameTime());
                CumulativeHandSiftingGameTests.use(player);
                var receipts = player.chat.stream().filter(line -> line.getContents() instanceof TranslatableContents text
                        && text.getKey().equals("message.coppermine.sifting.hand_yield")).toList();
                h.assertTrue(player.overlays.isEmpty() && receipts.size() == 1 && receipts.getFirst() == player.chat.getLast(),
                        "the tutorial should end with one receipt in chat only");
                var detail = receipts.getFirst().getString();
                var copper = AllItems.COPPER_NUGGET.get();
                var inv = player.getInventory();
                h.assertTrue(inv.countItem(copper) == 4 && !detail.contains(copper.getDescription().getString())
                        && inv.countItem(FoldstoneContent.GRAIN.get()) == 1 && inv.countItem(Items.ANDESITE) == 1
                        && inv.countItem(Items.IRON_NUGGET) == 1, "first grain or separate copper parcel miscounted");
                for (var stack : inv.items) {
                    if (stack.isEmpty() || stack.is(copper) || stack == player.getMainHandItem()) continue;
                    var item = stack.getItem();
                    h.assertTrue(detail.contains(inv.countItem(item) + " " + item.getDescription().getString()),
                            "tutorial receipt missed " + item + " or its combined quantity");
                }
            }
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void oneReceiptIncludesMasteredBeltProductsAndTheSimultaneousFind(GameTestHelper h) {
        CumulativeHandSiftingGameTests.river(h, stream -> {
            for (boolean pocket : new boolean[]{true, false}) {
                var player = new Sifter(h, stream, RefineryMesh.FIBER);
                player.returning();
                var belt = CumulativeHandSiftingGameTests.belt(player);
                var ranks = Copperline.child(SkillTrees.allocation(player, SkillTrees.Skill.MINING), "Ranks");
                ranks.putInt("mining_mastery", 20);
                ranks.putInt("mining_rich_seams", 3);
                var ledger = Copperline.child(Copperline.data(player), "Mining");
                if (pocket) ledger.putInt("Dry", 11);
                else ledger.putLong("Marks", 32);
                // The same two seeded mastery rolls used in MiningMasteryGameTests.
                player.getRandom().setSeed(pocket ? 4109 : 7143);
                int beforeXp = player.totalExperience; // The first-sift advancement already paid during setup.
                CumulativeHandSiftingGameTests.use(player);
                var stock = BeltContent.storage(BeltContent.read(belt), player.registryAccess());
                var bonus = pocket ? AllItems.COPPER_NUGGET.get() : BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
                h.assertTrue(player.overlays.size() == 1 && stock.typeCount(bonus) == (pocket ? 6 : 2)
                        && stock.typeCount(Items.ANDESITE) == (pocket ? 2 : 1)
                        && stock.typeCount(Items.IRON_NUGGET) == (pocket ? 1 : 2), "sift missed a reward or replaced its overlay");
                var line = player.overlays.getFirst();
                for (var item : List.of(Items.ANDESITE, Items.IRON_NUGGET))
                    h.assertTrue(line.getString().contains(stock.typeCount(item) + " " + item.getDescription().getString()),
                            "receipt missed the paid quantity of " + item);
                var find = (Component) argument(line, pocket ? "pocket" : "fleck");
                h.assertTrue(find.getString().equals(stock.typeCount(bonus) + " " + bonus.getDescription().getString()),
                        "receipt miscounted the find");
                int earnedXp = player.totalExperience - beforeXp;
                h.assertTrue(earnedXp == (pocket ? MiningSkill.pocketXp(1) + MiningSkill.strokeXp(1) : 0),
                        "unexpected XP for the seeded stroke");
                if (pocket) h.assertTrue(argument(line, "xp").equals(earnedXp), "receipt differs from the wallet change");
            }
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void longSiftKeepsAnItemizedReceiptAfterARefusedRetry(GameTestHelper h) {
        CumulativeHandSiftingGameTests.river(h, stream -> {
            var player = new Sifter(h, stream, RefineryMesh.NETHERITE);
            player.returning();
            player.setShiftKeyDown(true);
            // Another stroke in this tick has used the pocket roll. The paid recipe and grain still count.
            Copperline.child(Copperline.data(player), "Mining").putLong("LastStroke", player.server.overworld().getGameTime());
            CumulativeHandSiftingGameTests.use(player);
            CumulativeHandSiftingGameTests.use(player);
            var summary = player.overlays.getFirst();
            var outputs = player.getInventory().items.stream().filter(s -> !s.isEmpty() && !s.is(player.getMainHandItem().getItem()))
                    .map(ItemStack::getItem).distinct().toList();
            int total = outputs.stream().mapToInt(player.getInventory()::countItem).sum();
            h.assertTrue(player.overlays.size() == 1 && summary.getString().contains("/coppermine mining")
                    && player.getInventory().countItem(FoldstoneContent.GRAIN.get()) == 1
                    && argument(summary, "total").equals(total - 1), "long sift lost the grain, summary or detail hint");
            player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "coppermine mining");
            var detail = player.chat.getLast().getString();
            for (var item : outputs)
                h.assertTrue(detail.contains(player.getInventory().countItem(item) + " " + item.getDescription().getString()),
                        "full receipt missed " + item + " or its combined quantity");
            h.assertTrue(player.getOffhandItem().getCount() == 4 && MiningSkill.marks(player) == 2,
                    "cooldown retry or reading the receipt changed the payment");
        });
    }
}
