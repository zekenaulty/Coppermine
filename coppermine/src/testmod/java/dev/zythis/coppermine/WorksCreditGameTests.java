package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #935: credit follows the work, not the layout. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorksCreditGameTests {
    private static final BlockPos AT = new BlockPos(3, 3, 3);

    private static ServerPlayer player(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    /** The server's own placement hook, as fired for a player's block. */
    private static void place(GameTestHelper h, ServerPlayer p, BlockPos at, Block block) {
        var level = h.getLevel();
        level.setBlockAndUpdate(at, block.defaultBlockState());
        WorksCredit.placed(new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, at), Blocks.STONE.defaultBlockState(), p));
    }

    private static AbstractFurnaceBlockEntity furnace(GameTestHelper h, BlockPos at, Item input, int count) {
        var f = (AbstractFurnaceBlockEntity) h.getLevel().getBlockEntity(at);
        f.setItem(0, new ItemStack(input, count));
        f.setItem(1, new ItemStack(Items.COAL));
        return f;
    }

    private static HopperBlockEntity hopper(GameTestHelper h, BlockPos at, Direction out) {
        h.getLevel().setBlockAndUpdate(at, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, out));
        return (HopperBlockEntity) h.getLevel().getBlockEntity(at);
    }

    private static boolean fact(ServerPlayer p, String fact) {
        WorksCredit.sync(p);
        return Copperline.has(p, fact);
    }

    private static MechanicalPressBlockEntity press(GameTestHelper h, ServerPlayer owner, BlockPos depot) {
        var level = h.getLevel();
        var at = depot.above(2);
        level.setBlockAndUpdate(depot, AllBlocks.DEPOT.getDefaultState());
        level.setBlockAndUpdate(at, AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        level.setBlockAndUpdate(at.west(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        if (owner != null) WorksCredit.placed(new BlockEvent.EntityPlaceEvent(
            BlockSnapshot.create(level.dimension(), level, at), Blocks.STONE.defaultBlockState(), owner));
        return (MechanicalPressBlockEntity) level.getBlockEntity(at);
    }

    @GameTest(template = "test_room", timeoutTicks = 260)
    public static void oneSmokedPotatoThroughASidewaysHopperIsEnough(GameTestHelper h) {
        var p = player(h, "Smoker");
        var at = h.absolutePos(AT);
        place(h, p, at, Blocks.SMOKER);
        hopper(h, at.below(), Direction.EAST);
        furnace(h, at, Items.POTATO, 1);
        h.succeedWhen(() -> h.assertTrue(fact(p, Copperline.KILN), "one smoked potato into a sideways hopper was not credited"));
    }

    @GameTest(template = "test_room", timeoutTicks = 260)
    public static void anItemHandlerEmptyingABlastFurnaceIsEnough(GameTestHelper h) {
        var p = player(h, "Blaster");
        var at = h.absolutePos(AT);
        place(h, p, at, Blocks.BLAST_FURNACE);
        furnace(h, at, Items.RAW_IRON, 1);
        h.onEachTick(() -> {
            // Chutes, funnels and conduits all use this handler. Asking without taking must not count.
            var port = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.DOWN);
            for (int i = 0; i < port.getSlots(); i++) port.extractItem(i, 64, h.getTick() < 150);
            if (h.getTick() == 140) {
                h.assertTrue(((AbstractFurnaceBlockEntity) h.getLevel().getBlockEntity(at)).getItem(2).is(Items.IRON_INGOT), "nothing smelted");
                h.assertTrue(!fact(p, Copperline.KILN), "a simulated extraction was credited");
            }
        });
        h.succeedWhen(() -> h.assertTrue(fact(p, Copperline.KILN), "a real item handler extraction was not credited"));
    }

    @GameTest(template = "test_room", timeoutTicks = 420)
    public static void theIntegratedKilnSignsWhenAHopperEmptiesIt(GameTestHelper h) {
        var p = player(h, "Integrated");
        var at = h.absolutePos(AT);
        // Nobody is recorded as its placer, as in an older save. Opening it is enough.
        h.getLevel().setBlockAndUpdate(at, IntegrationContent.KILN.get().defaultBlockState());
        WorksCredit.opened(new net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Open(p,
            new IntegratedKilnMenu(1, p.getInventory(), (IntegratedKilnEntity) h.getLevel().getBlockEntity(at))));
        hopper(h, at.below(), Direction.DOWN);
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(at);
        kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, 0), new ItemStack(Items.SAND));
        kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.FUEL, 0), new ItemStack(Items.COAL));
        h.succeedWhen(() -> h.assertTrue(fact(p, Copperline.KILN), "the Integrated Kiln was not credited"));
    }

    @GameTest(template = "test_room", timeoutTicks = 520)
    public static void aFullHopperAndUnsmeltedStockNeverCount(GameTestHelper h) {
        var p = player(h, "Jammed");
        var at = h.absolutePos(AT);
        place(h, p, at, Blocks.SMOKER);
        var hopper = hopper(h, at.below(), Direction.EAST);
        for (int i = 0; i < 5; i++) hopper.setItem(i, new ItemStack(Items.DIRT, 64));
        // Someone else's product in the output slot has no smelt behind it.
        var f = furnace(h, at, Items.POTATO, 1);
        h.runAtTickTime(140, () -> {
            h.assertTrue(f.getItem(2).is(Items.BAKED_POTATO) && !fact(p, Copperline.KILN), "a jammed outlet was credited");
            f.setItem(2, new ItemStack(Items.STONE, 1));
            hopper.clearContent();
        });
        h.runAtTickTime(180, () -> {
            h.assertTrue(f.getItem(2).isEmpty() && !fact(p, Copperline.KILN), "stocked stone was credited as a smelt");
            f.setItem(0, new ItemStack(Items.POTATO));
        });
        h.runAtTickTime(480, () -> {
            h.assertTrue(fact(p, Copperline.KILN), "the cleared outlet did not recover");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 420)
    public static void anInstallationFromAnOlderSaveNeedsNoRebuild(GameTestHelper h) {
        var p = player(h, "OldKiln");
        var visitor = player(h, "KilnVisitor");
        var at = h.absolutePos(AT);
        var level = h.getLevel();
        level.setBlockAndUpdate(at, Blocks.FURNACE.defaultBlockState());
        hopper(h, at.below(), Direction.DOWN);
        furnace(h, at, Items.COBBLESTONE, 1);
        h.runAtTickTime(300, () -> {
            h.assertTrue(!fact(p, Copperline.KILN), "an unclaimed furnace credited a bystander");
            CopperlineGameTests.use(p, at, Items.COPPER_INGOT, 1);
            h.assertTrue(Copperline.has(p, Copperline.KILN), "a running older kiln had to run again");
            var saved = level.getBlockEntity(at).saveWithFullMetadata(level.registryAccess());
            level.getBlockEntity(at).loadWithComponents(saved, level.registryAccess());
            CopperlineGameTests.use(visitor, at, Items.COPPER_INGOT, 1);
            h.assertTrue(Copperline.has(visitor, Copperline.KILN), "a reloaded installation forgot that it works");
            // Breaking and placing it again starts over.
            var buyer = player(h, "KilnBuyer");
            place(h, buyer, at, Blocks.STONE);
            place(h, buyer, at, Blocks.FURNACE);
            CopperlineGameTests.use(buyer, at, Items.COPPER_INGOT, 1);
            h.assertTrue(!Copperline.has(buyer, Copperline.KILN), "a fresh furnace inherited credit");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aPackedKilnCarriesItsCargoButNotItsOperator(GameTestHelper h) {
        var p = player(h, "Packer");
        var at = h.absolutePos(AT);
        place(h, p, at, IntegrationContent.KILN.get());
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(at);
        var fresh = Block.getDrops(kiln.getBlockState(), h.getLevel(), at, kiln).getFirst();
        h.assertTrue(ItemStack.matches(fresh, new ItemStack(IntegrationContent.KILN_ITEM.get())), "an owner tag stopped fresh kilns from stacking");
        kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, 0), new ItemStack(Items.SAND, 5));
        kiln.getPersistentData().putBoolean("AnotherMod", true);
        var packed = Block.getDrops(kiln.getBlockState(), h.getLevel(), at, kiln).getFirst();
        var saved = packed.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        h.assertTrue(PackedWorkshop.isPacked(packed) && saved != null && saved.copyTag().getCompound("NeoForgeData").getBoolean("AnotherMod")
            && !saved.copyTag().getCompound("NeoForgeData").contains(WorksCredit.OPERATOR), "packing kept the operator or lost other data");
        h.assertTrue(kiln.getPersistentData().hasUUID(WorksCredit.OPERATOR), "asking for drops changed the placed kiln");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 420)
    public static void aBatchWitnessedBeforeTheUpdateFinishesUnderTheNewRule(GameTestHelper h) {
        var p = player(h, "MidBatch");
        var at = h.absolutePos(AT);
        h.getLevel().setBlockAndUpdate(at, Blocks.FURNACE.defaultBlockState());
        var batch = Copperline.child(Copperline.data(p), "batch");
        batch.putLong("pos", at.asLong());
        batch.putString("Dim", h.getLevel().dimension().location().toString());
        WorksCredit.adoptBatch(p);
        h.assertTrue(!Copperline.data(p).contains("batch"), "the old witness was kept");
        hopper(h, at.below(), Direction.DOWN);
        furnace(h, at, Items.COBBLESTONE, 1);
        h.succeedWhen(() -> h.assertTrue(fact(p, Copperline.KILN), "the adopted batch was not credited"));
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aPressCountsBeforeTheKilnEvenWhenItsSheetLeavesAtOnce(GameTestHelper h) {
        var p = player(h, "Presser");
        var depot = h.absolutePos(new BlockPos(4, 2, 3));
        press(h, p, depot);
        var d = (DepotBlockEntity) h.getLevel().getBlockEntity(depot);
        d.setHeldItem(new ItemStack(Items.IRON_INGOT));
        h.onEachTick(() -> { if (AllItems.IRON_SHEET.isIn(d.getHeldItem())) d.setHeldItem(ItemStack.EMPTY); });
        h.succeedWhen(() -> {
            h.assertTrue(fact(p, Copperline.PRESS) && Copperline.has(p, WorksCredit.PRESSING), "a removed sheet lost its credit");
            h.assertTrue(!Copperline.has(p, Copperline.KILN) && !Copperline.has(p, Copperline.AGE), "the press granted another milestone");
            // Freight keeps its own gates.
            var home = h.absolutePos(new BlockPos(1, 2, 1));
            CopperlineGameTests.station(h.getLevel(), home);
            h.assertTrue(CopperlineGameTests.use(p, home, AllItems.COPPER_SHEET.get(), 2) == 2 && !Copperline.has(p, Copperline.TUNED),
                "the press alone opened freight");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void aSheetSetUnderATurningPressIsNotManufacturing(GameTestHelper h) {
        var p = player(h, "Placer");
        var depot = h.absolutePos(new BlockPos(4, 2, 3));
        press(h, p, depot);
        ((DepotBlockEntity) h.getLevel().getBlockEntity(depot)).setHeldItem(AllItems.COPPER_SHEET.asStack());
        h.runAtTickTime(60, () -> {
            CopperlineGameTests.use(p, depot, Items.COPPER_INGOT, 1);
            h.assertTrue(Copperline.has(p, Copperline.PRESS), "the existing installation check stopped working");
            p.getInventory().add(AllItems.COPPER_SHEET.asStack());
            ShopDiscovery.reconcile(p);
            var offer = MaterialsShopGameTests.offer("create:copper_sheet");
            h.assertTrue(!Copperline.has(p, WorksCredit.PRESSING) && !offer.unlocked(p), "a placed sheet counted as production");
            h.assertTrue(offer.denial(p, IndustrialProfile.active(p.server)).startsWith("Press one item"), "the shop did not name the missing half");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void inspectingAnotherPlayersPressNeverGrantsTheirProduction(GameTestHelper h) {
        var owner = player(h, "PressOwner");
        var visitor = player(h, "PressVisitor");
        var depot = h.absolutePos(new BlockPos(4, 2, 3));
        var press = press(h, owner, depot);
        WorksCredit.pressed(press, AllItems.COPPER_SHEET.asStack());
        CopperlineGameTests.use(visitor, press.getBlockPos(), Items.COPPER_INGOT, 1);
        h.assertTrue(Copperline.has(visitor, Copperline.PRESS) && !fact(visitor, WorksCredit.PRESSING), "a visitor took the owner's production");
        h.assertTrue(fact(owner, WorksCredit.PRESSING), "the owner lost the credit");
        // An unclaimed press that a player adopts credits its next item, not its last.
        var adopter = player(h, "Adopter");
        var other = press(h, null, h.absolutePos(new BlockPos(4, 2, 6)));
        WorksCredit.pressed(other, AllItems.COPPER_SHEET.asStack());
        CopperlineGameTests.use(adopter, other.getBlockPos(), Items.COPPER_INGOT, 1);
        h.assertTrue(Copperline.has(adopter, Copperline.PRESS) && !fact(adopter, WorksCredit.PRESSING), "adoption claimed earlier work");
        WorksCredit.pressed(other, AllItems.COPPER_SHEET.asStack());
        h.assertTrue(fact(adopter, WorksCredit.PRESSING), "an adopted press did not credit its operator");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void createsOwnPressRecordAndOldShelfUnlocksStayValid(GameTestHelper h) {
        var veteran = player(h, "Bonk");
        var bonk = veteran.server.getAdvancements().get(ResourceLocation.parse("create:mechanical_press"));
        h.assertTrue(bonk != null, "Create renamed its press advancement");
        for (var criterion : bonk.value().criteria().keySet()) veteran.getAdvancements().award(bonk, criterion);
        h.assertTrue(fact(veteran, WorksCredit.PRESSING) && Copperline.has(veteran, Copperline.PRESS), "an older press record was ignored");
        var shopper = player(h, "OldShelf");
        var iron = MaterialsShopGameTests.offer("create:iron_sheet");
        var brass = MaterialsShopGameTests.offer("create:brass_sheet");
        Copperline.record(shopper, MiningShop.stockFact(iron));
        ShopDiscovery.reconcile(shopper);
        h.assertTrue(iron.unlocked(shopper) && !brass.unlocked(shopper) && !Copperline.has(shopper, WorksCredit.PRESSING),
            "an existing sheet unlock was lost or widened");
        // Pressing alone never replaces holding the exact sheet.
        h.assertTrue(!brass.unlocked(veteran), "pressing opened a sheet nobody has held");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void golemOrdersAndSavedLedgersCarryPressingButCompactionDoesNot(GameTestHelper h) {
        var level = h.getLevel();
        var issuer = player(h, "GolemPresser");
        var producer = WorkshopPlanner.producer(level, ResourceLocation.parse("create:pressing/copper_ingot"));
        var credit = ProductionMastery.paid(level, issuer.getUUID(), producer);
        h.assertTrue(credit != null && !fact(issuer, WorksCredit.PRESSING), "payment alone was credited, or a pressing order had no credit");
        var saved = ProductionMastery.Credit.read(credit.save());
        h.assertTrue(credit.equals(saved), "a paid pressing lost its issuer on save");
        saved.delivered(level, List.of(), 1);
        h.assertTrue(!fact(issuer, WorksCredit.PRESSING), "an empty delivery counted");
        saved.delivered(level, producer.outputs(), 1);
        h.assertTrue(fact(issuer, WorksCredit.PRESSING) && !Copperline.has(issuer, Copperline.PRESS), "a golem's sheet was not its issuer's pressing");
        var reloaded = ProductionMastery.load(ProductionMastery.of(level.getServer()).save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        h.assertTrue(reloaded.proven(issuer.getUUID(), WorksCredit.PRESSED), "the ledger dropped pressing on reload");
        var compactor = player(h, "Compactor");
        var press = press(h, compactor, h.absolutePos(new BlockPos(4, 2, 3)));
        level.setBlockAndUpdate(press.getBlockPos().below(2), AllBlocks.BASIN.getDefaultState());
        WorksCredit.compacted(level.getBlockEntity(press.getBlockPos().below(2)));
        h.assertTrue(fact(compactor, Copperline.PRESS) && !Copperline.has(compactor, WorksCredit.PRESSING), "basin compaction opened sheets");
        h.succeed();
    }

    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template = "test_room", timeoutTicks = 120, batch = "ftb_party_oneTeammatesPressTeachesTheTeamButNotWhichSheets")
    public static void oneTeammatesPressTeachesTheTeamButNotWhichSheets(GameTestHelper h) throws Exception {
        var first = player(h, "TeamPress");
        var second = player(h, "TeamBuyer");
        var outsider = player(h, "TeamOther");
        CommissionRewardGameTests.login(first);
        CommissionRewardGameTests.login(second);
        var party = ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).createParty(first, "Press-" + first.getUUID().toString().substring(0, 8));
        party.join(second);
        // The owner need not be online: credit is stored by player id.
        WorksCredit.pressed(press(h, first, h.absolutePos(new BlockPos(4, 2, 3))), AllItems.COPPER_SHEET.asStack());
        var copper = MaterialsShopGameTests.offer("create:copper_sheet");
        h.assertTrue(fact(second, WorksCredit.PRESSING) && !copper.unlocked(second) && !Copperline.has(second, Copperline.PRESS),
            "a teammate's press was ignored, opened an unheld sheet or signed a personal installation");
        second.getInventory().add(AllItems.COPPER_SHEET.asStack());
        ShopDiscovery.reconcile(second);
        h.assertTrue(copper.unlocked(second), "a held sheet with team pressing stayed locked");
        h.assertTrue(!fact(outsider, WorksCredit.PRESSING), "pressing leaked outside the team");
        h.succeed();
    }
}
