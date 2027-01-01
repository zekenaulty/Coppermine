package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.VillageBlueprint.BLAST_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.WASH_HOUSE;
import static dev.zythis.coppermine.WashHouseJobs.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashParityGameTests {
    @GameTest(template = "works_lot", batch = "wash_link", timeoutTicks = 3600)
    public static void sameLoadAndDriveEitherSideOfTheFrontUpgrade(GameTestHelper h) {
        var level = h.getLevel();
        var line = new Line(h, 2, Direction.SOUTH);
        var lot = line.lot;
        var blast = WorkshopLot.of(BLAST_HOUSE, lot.local(0, 0, -9), lot.forward());
        h.assertFalse(lot.bounds().intersects(blast.bounds()), "shared ground");
        var fire = WorkshopPlan.of(BLAST_HOUSE, 3, "automatic");
        WorkshopPortsGameTests.fit(h, blast, fire);
        var exit = (PrecisionExtractorEntity) level.getBlockEntity(blast.local(1, 1, 1));
        exit.policy.ghosts[0] = new ItemStack(Items.IRON_NUGGET);
        exit.changed();
        var fired = (BarrelBlockEntity) level.getBlockEntity(blast.local(1, 1, 0));
        var raw = item("iron_fines");
        var grain = item("washed_iron_grain");
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        for (int d = 5; d <= 8; d++) level.setBlockAndUpdate(blast.local(1, 1, d), pipe);
        var start = (CopperlineConduitEntity) level.getBlockEntity(blast.local(1, 1, 8));
        var end = (CopperlineConduitEntity) level.getBlockEntity(blast.local(1, 1, 5));
        var take = start.port(ITEM, lot.forward());
        take.extract = true;
        take.extractFilter.limit = true;
        take.extractFilter.items[0] = new ItemStack(grain);
        var receive = end.port(ITEM, lot.forward().getOpposite());
        receive.insert = true;
        start.portsChanged();
        end.portsChanged();
        var fan = (EncasedFanBlockEntity) level.getBlockEntity(lot.local(3, 1, 2));
        var site = new WashCommissionGameTests.Site(line);
        line.source.setItem(1, new ItemStack(Items.STICK, 3));
        line.street.setItem(0, new ItemStack(Items.CLAY_BALL, 7));
        // Both timed batches start with the same staged reserve and must send four more to the fire.
        line.street.setItem(1, new ItemStack(grain));
        class Load {
            long tick;
            float speed;
            void upgrade(int action) {
                site.player.getInventory().selected = 8;
                site.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
                var menu = MillUpgrade.open(site.player, WorkshopPlan.anchor(lot, WASH_HOUSE), "assay");
                h.assertTrue(menu.hasUUID("Token") && MillUpgrade.choose(site.player,
                    new MillUpgrade.Choice(menu.getUUID("Token"), action)), "Wash upgrade " + action + " " + menu.getString("Status"));
            }

            void run() {
                line.safe();
                h.assertTrue(WorkshopFanDrive.safe(level, blast, BLAST_HOUSE), "cold or unguarded fire");
                if (speed == 0) speed = fan.getSpeed();
                h.assertTrue(fan.getSpeed() == speed && !fan.isOverStressed(), "changed drive");
                tick = h.getTick();
                line.source.setItem(0, new ItemStack(raw, 2));
            }
            void settled(int total) {
                h.assertTrue(fired.countItem(Items.IRON_NUGGET) == total && WorkshopLink.total(fired) == total
                    && line.street.countItem(grain) == 1 && line.street.countItem(Items.CLAY_BALL) == 7
                    && WorkshopLink.total(line.street) == 8 && line.source.countItem(Items.STICK) == 3
                    && WorkshopLink.total(line.source) == 3 && WorkshopFanDrive.safe(level, blast, BLAST_HOUSE),
                    "expected " + total + " fired, one kept. Actual " + fired.countItem(Items.IRON_NUGGET)
                        + " and " + line.street.countItem(grain));
            }
            void log(int stage) {
                LogUtils.getLogger().info("WASH971 link tier={} two fines ticks={} RPM={} fan stress={} fired={} retained={}",
                    stage, h.getTick() - tick, speed, fan.calculateStressApplied() * Math.abs(speed),
                    fired.countItem(Items.IRON_NUGGET), line.street.countItem(grain));
            }
        }
        var run = new Load();
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            h.assertTrue(site.view().job.key().equals("wash_fines"), "wrong stock job");
            run.run();
        }).thenWaitUntil(() -> run.settled(4))
            .thenExecute(() -> {
                run.log(2);
                run.upgrade(-1);
                var next = WorkshopPlan.of(WASH_HOUSE, 3, "automatic");
                WorkshopPortsGameTests.fit(h, lot, next);
                var target = next.routes().jobs().installed(level, lot, 3).getFirst().targets().getFirst();
                h.assertTrue(target.key().equals("wash.relief"), "new outlet missing");
                var nodes = site.view().line.nodes;
                h.assertTrue(nodes.size() == 3 && !nodes.getFirst().ready()
                    && nodes.get(1).ready() && nodes.get(2).ready(), "existing setup lost");
                site.teach(false);
                run.upgrade(21);
                h.assertTrue(site.record.getInt("Stage") == 3 && site.view().trained(), "unregistered III");
                h.assertTrue(level.getBlockEntity(lot.local(1, 1, 0)) == line.street && next.ready(level, lot)
                    && fire.ready(level, blast) && take.extractFilter.limit && take.extract && receive.insert,
                    "upgrade displaced stock, link or neighbor");
            }).thenIdle(60).thenExecute(run::run).thenWaitUntil(() -> run.settled(8))
            .thenExecute(() -> {
                run.log(3);
                receive.insert = false;
                end.portsChanged();
                run.run();
            }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(grain) == 5, "no stopped stock"))
            .thenIdle(80).thenExecute(() -> {
                h.assertTrue(fired.countItem(Items.IRON_NUGGET) == 8, "receiver bypass");
                receive.insert = true;
                end.portsChanged();
            }).thenWaitUntil(() -> run.settled(12)).thenIdle(60).thenExecute(() -> {
                run.settled(12);
                line.safe();
                h.assertTrue(fire.ready(level, blast) && line.side.isEmpty(), "damaged fire or loose sides");
            }).thenSucceed();
    }
}
