package dev.zythis.coppermine;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CommissionRouteGameTests {
    private static final int CLAIM = VillageBoardMenu.INSPECT;
    private static final String BATCH = "commission_routes";

    private record Route(GameTestHelper helper, ServerPlayer player, BlockPos floor, BlockPos board,
                         Villager mason, Villager farmer) {
        CompoundTag ledger() { return VillageCommissions.ledger(player); }

        CommissionSession boardAt(BlockPos pos) {
            var menu = new VillageBoardMenu(4, player.getInventory(), pos);
            player.containerMenu = menu;
            menu.commissions.refresh(player);
            return menu.commissions;
        }

        CommissionSession trade(Villager resident) {
            resident.setTradingPlayer(player);
            player.containerMenu = new MerchantMenu(5, player.getInventory(), resident);
            var session = CommissionSession.of(player.containerMenu);
            session.refresh(player);
            return session;
        }

        void start(CommissionSession session, String job) {
            int take = VillageBoardMenu.ACCEPT + VillageBoard.ids().indexOf(job);
            var ticket = token(session, take);
            helper.assertTrue(session.act(player, take, ticket) && !session.act(player, take, ticket)
                    && player.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 1,
                "accept or replay changed the number of copies");
            player.containerMenu = player.inventoryMenu;
            helper.assertTrue(VillageBoard.start(player) == 1 && !ledger().contains(VillageBoard.PENDING)
                    && player.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 0, "anchor failed");
        }

        void finish(String job) {
            boolean walk = job.equals("walk");
            if (walk) VillageBoardGameTests.pave(player.serverLevel(), floor, Direction.SOUTH, false);
            else VillageIndustryGameTests.place(helper, VillageSchematics.get(job), floor, Rotation.NONE);
            var project = ledger().getCompound(walk ? VillageCommissions.PROJECT : VillageIndustry.ACTIVE);
            Blueprints.refresh(player, project);
            helper.assertTrue(project.getBoolean("Built"), "staged structure did not match");
        }

        void collect(CommissionSession session, Villager inspector, boolean walk) {
            var ticket = token(session, CLAIM);
            var village = ledger().getCompound(walk ? VillageCommissions.PROJECT : VillageIndustry.ACTIVE).getString("Village");
            var site = VillageCommissions.Villages.in(player.serverLevel()).site(village);
            int before = site.getInt("VillageXp");
            helper.assertTrue(session.act(player, CLAIM, ticket) && !session.act(player, CLAIM, ticket)
                    && !session.available(CLAIM), "inspection or replay changed the claim");
            String key = walk ? "walk" : "watch_store";
            int trust = walk ? 40 : 48;
            int rep = walk ? 100 : 153;
            helper.assertTrue(player.totalExperience == (walk ? 384 : 768)
                    && (walk ? MiningSkill.marks(player) : BuilderSkill.marks(player)) == (walk ? 256 : 768)
                    && player.getInventory().countItem(walk ? FieldKitContent.SURVEY_CORD.get() : Items.LANTERN) == (walk ? 1 : 12)
                    && ledger().getCompound("Trust").size() == 1
                    && ledger().getCompound("Trust").getInt(inspector.getStringUUID()) == trust
                    && VillageIndustry.jobXp(inspector) == trust && site.getInt("VillageXp") - before == rep
                    && ledger().getCompound("Reputation").getInt(village) == rep
                    && ledger().getCompound(Blueprints.LEARNED).getBoolean(key)
                    && (walk ? VillageCommissions.paid(ledger(), village, VillageBlueprint.WALK)
                        : VillageIndustry.paid(player, village, VillageIndustry.contract(key)))
                    && !Blueprints.occupied(ledger()), "wrong credit, payment, design or job state");
        }
    }

    private static UUID token(CommissionSession view, int button) {
        return view.snapshot().getCompound("Buttons").getUUID(Integer.toString(button));
    }

    private static void scene(GameTestHelper helper, Consumer<Route> test) {
        var v = VillageBoardGameTests.village(helper, "RouteBuilder", new BlockPos(10, 2, 6));
        var mason = VillageBoardGameTests.resident(helper.getLevel(), v.board().east(), VillagerProfession.MASON);
        var farmer = VillageBoardGameTests.resident(helper.getLevel(), v.floor().north().above(), VillagerProfession.FARMER);
        helper.runAfterDelay(3, () -> {
            test.accept(new Route(helper, v.player(), v.floor(), v.board(), mason, farmer));
            mason.discard();
            farmer.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void boardToResidentKeepsTheTradeAndPaysTheNamedInspector(GameTestHelper helper) {
        scene(helper, r -> {
            r.start(r.boardAt(r.board), "walk");
            r.finish("walk");
            var contact = r.ledger().getUUID("Contact");
            var view = r.trade(r.farmer);
            var menu = (MerchantMenu) r.player.containerMenu;
            var offer = new MerchantOffer(new ItemCost(Items.EMERALD, 6), new ItemStack(Items.BREAD), 3, 1, 0);
            menu.getOffers().add(offer);
            menu.setSelectionHint(menu.getOffers().size() - 1);
            menu.getSlot(0).set(new ItemStack(Items.EMERALD, 12));
            menu.setCarried(new ItemStack(Items.APPLE));
            helper.assertTrue(contact.equals(r.mason.getUUID()) && r.ledger().getUUID("Contact").equals(contact)
                    && !view.act(r.player, CLAIM, token(view, CLAIM)) && menu.getCarried().is(Items.APPLE),
                "opening trades switched contact or accepted with a carried stack");
            menu.setCarried(ItemStack.EMPTY);
            r.collect(view, r.farmer, true);
            helper.assertTrue(menu == r.player.containerMenu && menu.getSlot(0).getItem().getCount() == 12
                    && menu.getSlot(2).getItem().is(Items.BREAD) && offer.getUses() == 0
                    && r.ledger().getUUID("Contact").equals(contact) && !r.boardAt(r.board).available(CLAIM),
                "payment disturbed the pending trade, reassigned contact or offered a second claim");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void residentToBoardRetriesWithFullBackpackAndContactAway(GameTestHelper helper) {
        scene(helper, r -> {
            r.start(r.trade(r.farmer), "walk");
            r.finish("walk");
            r.farmer.setPos(r.floor.getX(), r.floor.getY() + 1, r.floor.getZ() + 15);
            var session = r.boardAt(r.board);
            var inventory = r.player.getInventory();
            for (int i = 0; i < inventory.items.size(); i++) inventory.setItem(i, new ItemStack(Items.STICK, 64));
            var before = r.ledger().copy();
            var ticket = token(session, CLAIM);
            helper.assertTrue(!session.act(r.player, CLAIM, ticket) && before.equals(r.ledger()) && r.player.totalExperience == 0
                    && MiningSkill.marks(r.player) == 0 && VillageIndustry.jobXp(r.farmer) == 0
                    && session.snapshot().getString("Feedback").contains("room"), "full backpack paid or hid retry");
            inventory.setItem(10, ItemStack.EMPTY);
            helper.assertTrue(!session.act(r.player, CLAIM, ticket), "stale refusal spent a later opening");
            r.collect(session, r.farmer, true);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void residentToResidentUsesTheOriginalSpecialistAcrossTheVillage(GameTestHelper helper) {
        scene(helper, r -> {
            var farmer = r.trade(r.farmer);
            helper.assertTrue(!farmer.available(VillageBoardMenu.ACCEPT + VillageBoard.ids().indexOf("watch_store")),
                "wrong profession offered a contract");
            r.start(r.trade(r.mason), "watch_store");
            r.finish("watch_store");
            r.mason.setPos(r.floor.getX(), r.floor.getY() + 1, r.floor.getZ() + 16);
            var view = r.trade(r.farmer);
            var old = token(view, CLAIM);
            r.mason.setVillagerData(r.mason.getVillagerData().setProfession(VillagerProfession.FARMER));
            helper.assertTrue(!view.act(r.player, CLAIM, old) && !view.available(CLAIM) && r.player.totalExperience == 0,
                "a profession change kept an ineligible specialist");
            r.mason.setVillagerData(r.mason.getVillagerData().setProfession(VillagerProfession.MASON));
            view.refresh(r.player);
            r.collect(view, r.mason, false);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void secondBoardRechecksStructureAndReachWithoutAChatContact(GameTestHelper helper) {
        scene(helper, r -> {
            r.start(r.boardAt(r.board), "walk");
            helper.assertTrue(!r.boardAt(r.board).available(CLAIM), "unfinished structure offered a claim");
            r.finish("walk");
            var second = r.board.south(17);
            helper.getLevel().setBlock(second, VillageBoardContent.BOARD.get().defaultBlockState(), 3);
            helper.assertTrue(!r.boardAt(second).available(CLAIM), "remote board offered inspection");
            r.player.setPos(second.getX() + .5, second.getY(), second.getZ() + 1);
            var session = r.boardAt(second);
            var ticket = token(session, CLAIM);
            helper.getLevel().setBlock(r.floor, Blocks.AIR.defaultBlockState(), 3);
            helper.assertTrue(!session.act(r.player, CLAIM, ticket) && r.player.totalExperience == 0, "damaged plot paid");
            r.finish("walk");
            session.refresh(r.player);
            r.collect(session, r.mason, true);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void aSubstituteNeedsANewClickAndTheSameProfession(GameTestHelper helper) {
        scene(helper, r -> {
            r.start(r.boardAt(r.board), "watch_store");
            r.finish("watch_store");
            var session = r.boardAt(r.board);
            var ticket = token(session, CLAIM);
            r.mason.discard();
            r.farmer.setVillagerData(r.farmer.getVillagerData().setProfession(VillagerProfession.MASON));
            helper.assertTrue(!session.act(r.player, CLAIM, ticket) && r.player.totalExperience == 0
                    && session.available(CLAIM) && !ticket.equals(token(session, CLAIM)), "silent reassignment");
            r.collect(session, r.farmer, false);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pendingDeliveryCannotPayThroughEitherMenu(GameTestHelper helper) {
        scene(helper, r -> {
            r.farmer.setVillagerData(r.farmer.getVillagerData().setProfession(VillagerProfession.CARTOGRAPHER));
            r.start(r.trade(r.farmer), "dispatch_post");
            r.finish("dispatch_post");
            for (boolean merchant : new boolean[]{true, false}) {
                var view = merchant ? r.trade(r.mason) : r.boardAt(r.board);
                view.refresh(r.player);
                helper.assertTrue(view.available(CLAIM), "missing inspection");
                helper.assertTrue(!view.act(r.player, CLAIM, token(view, CLAIM)) && view.snapshot().getString("Feedback").contains("deliver"),
                    "unfinished cargo paid or gave no reason");
            }
            helper.assertTrue(r.player.totalExperience == 0 && VillageIndustry.active(r.player), "unpaid job disappeared");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void aSheetInThePriceSlotIsNotLost(GameTestHelper helper) {
        scene(helper, r -> {
            var view = r.trade(r.mason);
            int walk = VillageBoardMenu.ACCEPT + VillageBoard.ids().indexOf("walk");
            helper.assertTrue(view.act(r.player, walk, token(view, walk)), "no blueprint");
            var ticket = r.ledger().getCompound(VillageBoard.PENDING).copy();
            var input = r.player.containerMenu.getSlot(0);
            input.set(Blueprints.find(r.player, ticket).split(1));
            for (int button : new int[]{walk, VillageBoardMenu.CANCEL_ACCEPTED}) {
                helper.assertTrue(!view.act(r.player, button, token(view, button))
                        && view.snapshot().getString("Feedback").contains("Trades")
                        && r.ledger().getCompound(VillageBoard.PENDING).equals(ticket)
                        && ticket.getUUID("Copy").equals(Blueprints.copy(input.getItem(), r.player.getUUID()))
                        && r.player.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 0,
                    "trade input silently voided or reissued a live copy");
            }
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void oldMenuWrongVillageAndEndedTradeCannotAct(GameTestHelper helper) {
        scene(helper, r -> {
            r.start(r.trade(r.mason), "walk");
            r.finish("walk");
            var old = r.trade(r.farmer);
            var ticket = token(old, CLAIM);
            var other = r.trade(r.mason);
            helper.assertTrue(!old.act(r.player, CLAIM, ticket) && !other.act(r.player, CLAIM, ticket), "reused container id replayed");
            var live = token(other, CLAIM);
            r.mason.setTradingPlayer(null);
            helper.assertTrue(!other.act(r.player, CLAIM, live), "ended trade paid");
            var project = r.ledger().getCompound(VillageCommissions.PROJECT);
            project.putString("Village", UUID.randomUUID().toString());
            var wrong = r.boardAt(r.board);
            helper.assertTrue(!wrong.available(CLAIM) && !wrong.snapshot().getString("Away").isEmpty()
                    && !r.trade(r.farmer).available(CLAIM) && r.player.totalExperience == 0,
                "a different village offered payment or hid the reason");
        });
    }
}
