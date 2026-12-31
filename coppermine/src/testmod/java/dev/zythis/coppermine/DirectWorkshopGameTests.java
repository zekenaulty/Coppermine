package dev.zythis.coppermine;

import dev.zythis.coppermine.DirectMillGameTests.Build;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DirectWorkshopGameTests {
    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMillWater(GameTestHelper h) {
        new Build(h, VillageBlueprint.MILL_HOUSE, 2, "water").run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMillAutomatic(GameTestHelper h) {
        new Build(h, VillageBlueprint.MILL_HOUSE, 3, "automatic").run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMillOre(GameTestHelper h) {
        new Build(h, VillageBlueprint.MILL_HOUSE, 4, "ore").run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMillCrusher(GameTestHelper h) {
        new Build(h, VillageBlueprint.MILL_HOUSE, 4, "crusher").run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopPressII(GameTestHelper h) {
        new Build(h, VillageBlueprint.PRESS_HOUSE, 2).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopPressIII(GameTestHelper h) {
        new Build(h, VillageBlueprint.PRESS_HOUSE, 3).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopPressIV(GameTestHelper h) {
        new Build(h, VillageBlueprint.PRESS_HOUSE, 4).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopPressV(GameTestHelper h) {
        new Build(h, VillageBlueprint.PRESS_HOUSE, 5).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMixII(GameTestHelper h) {
        new Build(h, VillageBlueprint.MIX_HOUSE, 2).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMixIII(GameTestHelper h) {
        new Build(h, VillageBlueprint.MIX_HOUSE, 3).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMixIV(GameTestHelper h) {
        new Build(h, VillageBlueprint.MIX_HOUSE, 4).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopMixV(GameTestHelper h) {
        new Build(h, VillageBlueprint.MIX_HOUSE, 5).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopSawII(GameTestHelper h) {
        new Build(h, VillageBlueprint.SAWMILL, 2).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopSawIII(GameTestHelper h) {
        new Build(h, VillageBlueprint.SAWMILL, 3).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopSawIV(GameTestHelper h) {
        new Build(h, VillageBlueprint.SAWMILL, 4).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopSawV(GameTestHelper h) {
        new Build(h, VillageBlueprint.SAWMILL, 5).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopWashII(GameTestHelper h) {
        new Build(h, VillageBlueprint.WASH_HOUSE, 2).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopWashIII(GameTestHelper h) {
        new Build(h, VillageBlueprint.WASH_HOUSE, 3).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopWashIV(GameTestHelper h) {
        new Build(h, VillageBlueprint.WASH_HOUSE, 4).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopWashV(GameTestHelper h) {
        new Build(h, VillageBlueprint.WASH_HOUSE, 5).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopBlastII(GameTestHelper h) {
        new Build(h, VillageBlueprint.BLAST_HOUSE, 2).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopBlastIII(GameTestHelper h) {
        new Build(h, VillageBlueprint.BLAST_HOUSE, 3).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopBlastIV(GameTestHelper h) {
        new Build(h, VillageBlueprint.BLAST_HOUSE, 4).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops", timeoutTicks = 1200)
    public static void directWorkshopBlastV(GameTestHelper h) {
        new Build(h, VillageBlueprint.BLAST_HOUSE, 5).run();
    }

    @GameTest(template = "works_lot", batch = "direct_workshops")
    public static void directWorkshopFamiliesAreSeparate(GameTestHelper h) {
        var level = h.getLevel();
        var owner = VillageBoardGameTests.viewer(level, "WorkshopOwner");
        var neighbor = VillageBoardGameTests.viewer(level, "WorkshopOther");
        var mill = VillageBlueprint.MILL_HOUSE;
        var lot = WorkshopLot.of(mill, h.absolutePos(new BlockPos(9, 1, 8)), Direction.SOUTH, true);
        lot.record(owner, mill, new CompoundTag(), "");
        var site = VillageCommissions.Villages.in(level).millAt(WorkshopPlan.anchor(lot, mill));
        site.putInt("Stage", 5);
        site.putString("Branch", "crusher");
        var earned = WorkshopPrint.earned(owner);
        h.assertTrue(earned.size() == 4 && earned.stream().allMatch(p -> p.family() == mill)
            && WorkshopPrint.earned(neighbor).isEmpty(), "another owner or family inherited a mill");
        h.assertTrue(WorkshopPrint.OPTIONS.size() == 26, "expected six mills and four of each other family");
        for (var print : WorkshopPrint.OPTIONS) {
            var tag = print.drawing();
            h.assertTrue(print.equals(WorkshopPrint.read(tag)) && WorkshopPlan.valid(print.family(), print.tier(), print.branch()),
                "unknown option " + print);
            h.assertFalse(print.lock(owner).isEmpty(), "unlearned design");
            tag.putString("Design", print.family() == mill ? "sawmill" : "mill_house");
            h.assertTrue(WorkshopPrint.read(tag) == null, "drawing key borrowed by another family");
            tag = print.drawing();
            tag.putInt("LayoutVersion", print.family() == mill ? 1 : 2);
            h.assertTrue(WorkshopPrint.read(tag) == null, "wrong layout " + print);
        }
        // A completed mill and five other learned starters must still leave their water tiers locked.
        owner.setGameMode(GameType.SURVIVAL);
        var table = lot.ground().north(2).above();
        owner.setPos(Vec3.atBottomCenterOf(lot.ground().above()));
        level.setBlockAndUpdate(table, SurveyContent.TABLE.get().defaultBlockState());
        for (var family : VillageBlueprint.values())
            if (family.workshop()) Blueprints.learn(owner, family.name(), family.title);
        var inventory = owner.getInventory();
        inventory.add(new ItemStack(Items.PAPER));
        inventory.add(new ItemStack(Items.INK_SAC));
        var rows = SchematicShelf.catalog(owner).getList("Rows", 10);
        h.assertTrue(rows.size() == 32, "six starters plus 26 tier drawings");
        for (var print : WorkshopPrint.OPTIONS) {
            var row = rows.stream().map(CompoundTag.class::cast)
                .filter(r -> print.key().equals(r.getString("Key"))).findFirst().orElseThrow();
            h.assertTrue(row.getString("Lock").isEmpty() == earned.contains(print), "wrong shelf lock " + print);
            if (!earned.contains(print))
                h.assertTrue(SchematicShelf.act(owner, table, "print", print.key()).equals(row.getString("Lock")),
                    "server disagrees with locked row " + print);
        }
        h.assertTrue(inventory.countItem(Items.PAPER) == 1 && inventory.countItem(Items.INK_SAC) == 1
            && VillageCommissions.ledger(owner).getCompound(Blueprints.ISSUED).isEmpty(), "locked copy charged");
        var old = new CompoundTag();
        old.putString("Design", "mill_house");
        old.putString("MillDrawing", "mill_house@5_crusher");
        old.putInt("LayoutVersion", 2);
        h.assertTrue(ConstructionPlan.read(level, old).equals(WorkshopPlan.of(mill, 5, "crusher", true).plan()),
            "outstanding roll foundry print");
        h.succeed();
    }
}
