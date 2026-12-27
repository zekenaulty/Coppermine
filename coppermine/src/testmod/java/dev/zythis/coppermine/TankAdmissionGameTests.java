package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** New fittings require a verified empty tank. Recovery returns what the player already paid (#692). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class TankAdmissionGameTests {
    private static final String BATCH = "tank_admission";

    private static ItemStack named(String name, Tag content) {
        var stack = AllBlocks.FLUID_TANK.asStack();
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        var data = new CompoundTag();
        data.putString("id", "create:fluid_tank");
        if (content != null) data.put("TankContent", content);
        stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
        return stack;
    }

    private static CompoundTag direct(GameTestHelper h) {
        return (CompoundTag) new FluidStack(Fluids.WATER, 375).save(h.getLevel().registryAccess());
    }

    private static ItemStack gauge(GameTestHelper h) {
        var wrapped = new CompoundTag();
        wrapped.put("Fluid", direct(h));
        return named("Gauge 375", wrapped);
    }

    private static ItemStack roundTrip(GameTestHelper h, ItemStack item) {
        var r = h.getLevel().registryAccess();
        var read = ItemStack.parseOptional(r, (CompoundTag) item.save(r));
        h.assertTrue(ItemStack.matches(read, item), "tank fixture changed on item serialization");
        return read;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void tankAdmissionChecksTheActualControllerAndBothFluidWriters(GameTestHelper h) {
        var level = h.getLevel();
        var r = level.registryAccess();
        var at = h.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(at, AllBlocks.FLUID_TANK.getDefaultState());
        var be = (FluidTankBlockEntity) level.getBlockEntity(at);
        var empty = AllBlocks.FLUID_TANK.asStack();
        be.saveToItem(empty, r);
        var tag = empty.get(DataComponents.BLOCK_ENTITY_DATA).copyTag();
        h.assertTrue(tag.contains("TankContent", Tag.TAG_COMPOUND) && tag.getCompound("TankContent").isEmpty(),
            "Check the locked empty controller writer");
        be.getTankInventory().setFluid(new FluidStack(Fluids.WATER, 375));
        var full = AllBlocks.FLUID_TANK.asStack();
        be.saveToItem(full, r);
        full.set(DataComponents.CUSTOM_NAME, Component.literal("Gauge 375"));
        var wrapped = full.get(DataComponents.BLOCK_ENTITY_DATA).copyTag().getCompound("TankContent");
        h.assertTrue(new FluidTank(8000).readFromNBT(r, wrapped).getFluidAmount() == 375
            && FluidStack.parseOptional(r, direct(h)).getAmount() == 375, "Check both nonempty tank encodings");
        var pool = new RefineryFluidPool(() -> {});
        for (var valid : List.of(AllBlocks.FLUID_TANK.asStack(), named("No contents field", null), empty)) {
            h.assertTrue(pool.installTanks(roundTrip(h, valid), 1) == 1 && ItemStack.matches(pool.ejectTank(), valid),
                "Could not fit and return an empty tank unchanged");
        }
        var legacy = new CompoundTag();
        legacy.putInt("Amount", 375);
        var zero = new CompoundTag();
        zero.putInt("Amount", 0);
        var negative = direct(h);
        negative.putInt("amount", -1);
        var conflict = wrapped.copy();
        conflict.putInt("Amount", 0);
        var malformed = direct(h);
        malformed.putString("amount", "375");
        var missing = direct(h);
        missing.remove("amount");
        for (var refused : List.of(full, gauge(h), named("Direct", direct(h)), named("Legacy", legacy),
                named("Negative", negative), named("Legacy zero", zero),
                named("Conflict", conflict), named("String", malformed), named("Missing", missing),
                named("Type", StringTag.valueOf("unknown")))) {
            var offered = roundTrip(h, refused);
            h.assertTrue(pool.installTanks(offered, 1) == 0 && ItemStack.matches(offered, refused)
                && pool.installedTanks() == 0 && pool.usedVolume() == 0, "Accepted or changed " + refused.getHoverName().getString());
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void tankAdmissionRestoresOldSocketsInOrderWithoutCreditingTheirContents(GameTestHelper h) {
        var r = h.getLevel().registryAccess();
        var pool = new RefineryFluidPool(() -> {});
        var saved = new CompoundTag();
        saved.putInt("CopperFluidTanks", 2);
        pool.read(saved, r);
        var plain = AllBlocks.FLUID_TANK.asStack();
        h.assertTrue(ItemStack.matches(pool.ejectTank(), plain) && ItemStack.matches(pool.ejectTank(), plain)
            && pool.ejectTank().isEmpty(), "Legacy count-only tanks must be returned once");
        var legacy = new CompoundTag();
        legacy.putInt("Amount", 375);
        var old = List.of(plain, named("Direct", direct(h)), named("Legacy", legacy),
            named("Unknown", StringTag.valueOf("unknown")), gauge(h));
        saved = savedPool(h, old);
        pool.read(saved, r);
        var written = new CompoundTag();
        pool.write(written, r);
        h.assertTrue(saved.get("CopperFluidTankItems").equals(written.get("CopperFluidTankItems")), "Installed tank reordered or replaced during reload");
        pool.read(written, r);
        h.assertTrue(pool.installTanks(plain, 1) == 1 && ItemStack.matches(pool.ejectTank(), plain),
            "A recovered item interfered with a new empty fitting");
        for (int i = old.size() - 1; i > 0; i--)
            h.assertTrue(ItemStack.matches(pool.ejectTank(), old.get(i)), "Wrong tank returned for socket " + i);
        h.assertTrue(pool.ejectTank().isEmpty() && pool.installedTanks() == 1 && pool.usedVolume() == 1125
            && pool.drain(1125, FluidAction.EXECUTE).is(Fluids.WATER) && pool.usedVolume() == 0
            && ItemStack.matches(pool.ejectTank(), plain) && pool.ejectTank().isEmpty(), "Last tank gate or independent pool changed");
        h.succeed();
    }

    private static CompoundTag savedPool(GameTestHelper h, List<ItemStack> old) {
        var r = h.getLevel().registryAccess();
        var saved = new CompoundTag();
        var entries = new ListTag();
        for (var stack : old) entries.add(stack.save(r));
        saved.putInt("CopperFluidTanks", old.size());
        saved.put("CopperFluidTankItems", entries);
        var fluids = new ListTag();
        fluids.add(new FluidStack(Fluids.WATER, 1125).save(r));
        saved.put("FluidPool", fluids);
        return saved;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void tankAdmissionKeepsFittedItemsThroughOneRealDropAndPlacement(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);
        var r = player.registryAccess();
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var legacy = new CompoundTag();
        legacy.putInt("Amount", 375);
        var old = List.of(AllBlocks.FLUID_TANK.asStack(), named("Legacy", legacy), gauge(h));
        var fields = bench.table.saveCustomOnly(r);
        fields.put(RefineryFluidPool.STATION_KEY, savedPool(h, old));
        bench.table.loadCustomOnly(fields, r);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        h.assertTrue(player.gameMode.destroyBlock(bench.at), "Could not mine fitted table");
        var moved = ProjectTableGameTests.pickUpAndPlace(h, player, bench.at, bench.at.east(2), true);
        var pool = moved.fluidPool();
        var id = RefineryComponents.ComponentId.COPPER_FLUID_TANK;
        h.assertTrue(pool.installedTanks() == 3 && pool.usedVolume() == 1125 && pool.pureAmount(Fluids.WATER) == 1125,
            "Moving the table changed the independent water pool");
        for (int i = 2; i > 0; i--) {
            var item = RefineryComponents.eject(moved, player, id);
            h.assertTrue(ItemStack.matches(old.get(i), item) && RefineryComponents.install(moved, player, item, false) == 0
                && ItemStack.matches(old.get(i), item), "Recovered tank changed or could be refitted");
        }
        h.assertTrue(RefineryComponents.eject(moved, player, id).isEmpty()
            && pool.drain(1125, FluidAction.EXECUTE).getAmount() == 1125
            && ItemStack.matches(old.getFirst(), RefineryComponents.eject(moved, player, id))
            && RefineryComponents.eject(moved, player, id).isEmpty(), "Last station socket or stock was lost or duplicated");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void tankAdmissionRejectsCursorAndShiftClickAndStaleEquipmentOutput(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var p = b.p;
        p.setGameMode(GameType.SURVIVAL);
        var table = b.table;
        var pool = table.fluids;
        var plain = AllBlocks.FLUID_TANK.asStack();
        h.assertTrue(RefineryComponents.install(table, p, plain, false) == 0, "Toolmaking gate missing");
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        h.assertTrue(RefineryComponents.install(table, p, plain, false) == 1
            && pool.fill(new FluidStack(Fluids.WATER, 1125), FluidAction.EXECUTE) == 1125, "Fixture");
        var offered = gauge(h);
        var check = RefineryComponents.checkInstall(table, offered);
        h.assertTrue(!check.allowed() && check.reason().contains("empty"), "Missing tank refusal");
        var fluids = new StationFluidsMenu(1, p.getInventory(), table);
        p.containerMenu = fluids;
        fluids.setCarried(offered.copy());
        h.assertTrue(!fluids.clickMenuButton(p, StationFluidsMenu.INSTALL_BULK)
            && ItemStack.matches(offered, fluids.getCarried()), "Fluids took a filled tank");
        fluids.setCarried(ItemStack.EMPTY);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltCursorTransitionGameTests.wear(p, belt);
        var components = new StationComponentsMenu(2, p.getInventory(), table);
        for (StationInventoryMenu menu : List.of(components, fluids)) {
            p.containerMenu = menu;
            menu.broadcastChanges();
            menu.clickMenuButton(p, StationPlayerInventory.BELT);
            h.assertTrue(menu.playerInventory().showingBelt(), "No Belt fallback to test");
            int hotbar = 27 + (menu == fluids ? StationFluidsMenu.PLAYER_FIRST : StationComponentsMenu.PLAYER_FIRST);
            var slot = menu.getSlot(hotbar);
            slot.set(offered.copy());
            var before = belt.copy();
            var notices = new java.util.ArrayList<StationNotice.Kind>();
            StationNotice.sink = (who, kind) -> { if (who == p) notices.add(kind); };
            try {
                h.assertTrue(menu.quickMoveStack(p, hotbar).isEmpty(), "Shift-click reported a rejected tank as moved");
            } finally {
                StationNotice.sink = null;
            }
            h.assertTrue(notices.equals(List.of(StationNotice.Kind.TANK_NOT_EMPTY))
                && ItemStack.matches(offered, slot.getItem()) && ItemStack.matches(before, belt)
                && pool.installedTanks() == 1 && pool.usedVolume() == 1125,
                "Refusal changed the tank or pool, or fell through to belt storage " + notices);
            slot.set(ItemStack.EMPTY);
        }
        var tool = new ToolmakingMenu(3, p.getInventory(), table);
        p.containerMenu = tool;
        var refinery = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        tool.getSlot(ToolmakingMenu.TOOL).set(refinery.copy());
        tool.getSlot(ToolmakingMenu.MATERIAL).set(plain.copy());
        h.assertTrue(tool.status() == ToolmakingMenu.TANK_FIT && !tool.preview().isEmpty(), "No valid tank quote");
        tool.getSlot(ToolmakingMenu.MATERIAL).set(offered.copy());
        tool.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        h.assertTrue(tool.status() == ToolmakingMenu.TANK_NOT_EMPTY && tool.preview().isEmpty()
            && tool.getCarried().isEmpty() && ItemStack.matches(refinery, tool.getSlot(ToolmakingMenu.TOOL).getItem())
            && ItemStack.matches(offered, tool.getSlot(ToolmakingMenu.MATERIAL).getItem()), "Stale quote spent a tank");
        p.containerMenu = p.inventoryMenu;
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void tankAdmissionKeepsBothPortableWorkshopsAndRealHandsIntact(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var player = b.p;
        player.setGameMode(GameType.SURVIVAL);
        var module = new ItemStack(ToolmakingContent.MODULE.get());
        b.table.installModule(module.copy());
        var table = new ItemStack(ProjectTableContent.ITEM.get());
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, table.copy(), player) == 1 && BeltWorkshop.fit(belt, module.copy(), player) == 1,
            "Belt fixture");
        var hand = InteractionHand.MAIN_HAND;
        var offered = gauge(h);
        var before = belt.copy();
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        player.setItemInHand(hand, offered.copy());
        IntegratedKilnGameTests.fit(player, b.at);
        h.assertTrue(ItemStack.matches(offered, player.getMainHandItem()) && ItemStack.matches(before, belt)
            && BeltWorkshop.refusal(belt, offered, player).contains("empty"), "Belt changed on refusal");
        player.setItemInHand(hand, AllBlocks.FLUID_TANK.asStack(2));
        IntegratedKilnGameTests.fit(player, b.at);
        h.assertTrue(player.getMainHandItem().getCount() == 1
            && RefineryFluidPool.inspectItem(belt, player.registryAccess()).tanks() == 1, "Belt did not charge once");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        var golem = CompanionContent.TYPE.get().create(h.getLevel());
        golem.moveTo(b.at.east(), 0, 0);
        golem.deploy(player, new ItemStack(CompanionContent.COMPANION.get()));
        var kit = golem.workshop();
        h.assertTrue(kit.fit(table, false) == 1 && kit.fit(module, false) == 1, "Companion fixture");
        var old = kit.save();
        player.setItemInHand(hand, offered.copy());
        golem.mobInteract(player, hand);
        h.assertTrue(ItemStack.matches(offered, player.getMainHandItem()) && kit.save().equals(old),
            "Companion changed on refusal");
        player.setItemInHand(hand, AllBlocks.FLUID_TANK.asStack(2));
        golem.mobInteract(player, hand);
        h.assertTrue(player.getMainHandItem().getCount() == 1 && kit.table().fluidPool().installedTanks() == 1,
            "Companion did not charge once");
        h.succeed();
    }
}
