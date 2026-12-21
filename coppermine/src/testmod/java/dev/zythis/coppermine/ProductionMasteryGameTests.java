package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ProductionMasteryGameTests {
    private static final ResourceLocation SHAFT = ResourceLocation.parse("create:shaft");
    private static final ResourceLocation SHAFT_RECIPE = ResourceLocation.parse("create:crafting/kinetics/shaft");

    @GameTest(template = "test_room")
    public static void onlyPaidConstructionCountsAndAPlayerCannotRecycleAReversibleGearbox(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);
        var menu = bench.open(player);
        bench.item(0, AllItems.ANDESITE_ALLOY.get(), 2);
        bench.item(3, AllItems.ANDESITE_ALLOY.get(), 2);
        bench.sync(menu);
        h.assertTrue(ProductionMastery.count(player, SHAFT) == 0, "preview counted");
        bench.shift(menu, player);
        h.assertTrue(player.getInventory().countItem(AllBlocks.SHAFT.asItem()) >= 16
                && ProductionMastery.count(player, SHAFT) == 16, "expected two paid eight-shaft recipes");
        ShopDiscovery.reconcile(player);
        var other = bench.viewer("Other");
        h.assertTrue(ProductionMastery.count(other, SHAFT) == 0 && ProductionMastery.count(player, SHAFT) == 16,
                "another player or a discovery scan changed production");
        bench.item(0, AllItems.VERTICAL_GEARBOX.asItem(), 1);
        bench.sync(menu);
        bench.normal(menu, player);
        bench.cursor(menu, AllBlocks.GEARBOX.asItem(), 1);
        h.assertTrue(ProductionMastery.count(player, ResourceLocation.parse("create:gearbox")) == 0,
                "rotating a gearbox manufactured one");
        var snapshot = ProductionMastery.of(player.server).save(new CompoundTag(), player.registryAccess());
        var restored = ProductionMastery.load(snapshot, player.registryAccess());
        h.assertTrue(restored.units(new ProductionMastery.Credit(player.getUUID(),
                IndustrialProfile.active(player.server), SHAFT)) == 16, "save lost manufacturing history");
        h.succeed();
    }

    private static void apply(ServerPlayer player, BlockPos at, ItemStack held) {
        var level = player.serverLevel();
        level.setBlockAndUpdate(at, Blocks.STRIPPED_OAK_LOG.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    @GameTest(template = "test_room")
    public static void onlyPaidCreateApplicationsCertifyCasings(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        var copper = ResourceLocation.parse("create:copper_casing");
        var brass = ResourceLocation.parse("create:brass_casing");
        h.getLevel().setBlockAndUpdate(at, AllBlocks.COPPER_CASING.getDefaultState());
        h.assertTrue(ProductionMastery.count(player, copper) == 0, "placing a casing counted");
        apply(player, at, new ItemStack(Items.COPPER_INGOT));
        h.assertTrue(AllBlocks.COPPER_CASING.has(h.getLevel().getBlockState(at)) && player.getMainHandItem().isEmpty()
                && ProductionMastery.count(player, copper) == 1 && ProductionMastery.count(player, brass) == 0,
                "a paid copper casing should count exactly once");
        apply(player, at, AllItems.BRASS_INGOT.asStack());
        h.assertTrue(ProductionMastery.count(player, brass) == 1, "brass application not credited");
        player.setGameMode(GameType.CREATIVE);
        apply(player, at, AllItems.BRASS_INGOT.asStack());
        h.assertTrue(ProductionMastery.count(player, brass) == 1, "a free creative application counted");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void blockedCompanionKeepsPaymentProfileThroughReloadAndDepositsExactlyOnce(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var owner = IntegratedKilnGameTests.actor(h, pos);
        owner.setGameMode(GameType.SURVIVAL);
        var golem = CompanionContent.TYPE.get().create(level);
        golem.moveTo(pos, 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        var kit = golem.workshop();
        var spring = new ItemStack(EquipmentContent.CELL_MATRIX.get());
        DriveBattery.set(spring, DriveBattery.capacity(spring));
        kit.fit(spring, false);
        kit.cargo.setStackInSlot(0, AllItems.ANDESITE_ALLOY.asStack(2));
        kit.production.configure(ProductionSettings.NEW_ORDER);
        kit.production.select(owner, AllBlocks.SHAFT.asStack(), SHAFT_RECIPE);
        kit.tick(level);
        h.assertTrue(kit.production.paid(), "shaft ingredients not paid");
        for (int slot = 0; slot < kit.cargoSlots(); slot++)
            kit.cargo.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        for (int i = 0; i < 150; i++) { golem.tickCount++; kit.tick(level); }
        h.assertTrue(kit.production.outputBlocked() && ProductionMastery.count(owner, SHAFT) == 0,
                "a blocked output credited the shop");
        // Restore a batch from a previous difficulty without changing the shared GameTest server.
        var previous = IndustrialProfile.active(owner.server) == IndustrialProfile.EASY
                ? IndustrialProfile.NORMAL : IndustrialProfile.EASY;
        var save = kit.save();
        save.getCompound("Production").getCompound("PaidProduction").putString("Profile", previous.id());
        kit.load(save);
        kit.cargo.setStackInSlot(0, ItemStack.EMPTY);
        for (int i = 0; i < 60; i++) { golem.tickCount++; kit.tick(level); }
        h.assertTrue(kit.production.physical() == 8 && ProductionMastery.count(owner, SHAFT) == 0
                && ProductionMastery.count(owner, SHAFT, previous) == 8, "paid delivery changed profiles or counted twice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void commissionedCasingBelongsToTheOrderIssuerAfterTheBookReloads(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var issuer = IntegratedKilnGameTests.actor(h, table.getBlockPos());
        var mechanic = IntegratedKilnGameTests.actor(h, worker.getBlockPos());
        issuer.setGameMode(GameType.SURVIVAL);
        mechanic.setGameMode(GameType.SURVIVAL);
        worker.commission(mechanic);
        h.assertTrue(table.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "coordinator refused");
        AdvancedWorksGameTests.put(table, "minecraft:stripped_oak_log", 1);
        AdvancedWorksGameTests.put(table, "minecraft:copper_ingot", 1);
        var book = table.coordinator();
        var recipe = ResourceLocation.parse("create:item_application/copper_casing_from_log");
        h.assertTrue(book.add(h.getLevel(), AllBlocks.COPPER_CASING.asStack(), recipe, true, 1, 0, false,
                ProductionMastery.issuer(issuer)) > 0, "could not request a casing");
        var save = new CompoundTag();
        book.write(save, issuer.registryAccess());
        book.read(save, issuer.registryAccess());
        var item = ResourceLocation.parse("create:copper_casing");
        h.succeedWhen(() -> h.assertTrue(table.countItem(AllBlocks.COPPER_CASING.asItem()) == 1
                && ProductionMastery.count(issuer, item) == 1 && ProductionMastery.count(mechanic, item) == 0,
                "expected one casing for the customer, worker state " + worker.status()));
    }
}
