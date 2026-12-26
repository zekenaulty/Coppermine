package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Opt-in placement trial. Horizontal input only, in a disposable superflat server. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StairRouteGameTests {
    private static final String[] LOTS = {
        "landfall/armorer", "landfall/cartographer", "landfall/farmer", "landfall/fisherman",
        "landfall/fletcher", "landfall/librarian", "landfall/mason", "landfall/shepherd", "landfall/toolsmith",
        "astra/inn", "astra/gate", "astra/mayor", "astra/barracks", "astra/ore_mill"
    };

    @GameTest(template="works_lot", batch="stairs606", timeoutTicks=1200)
    public static void freshHouses(GameTestHelper h) throws Exception {
        // Stack orientations above the 24 x 18 x 28 test shell and its barriers.
        var baseline = System.getProperty("coppermine.houseBaseline");
        if (baseline != null) {
            for (String id : new String[]{"landfall/farmer", "astra/inn"}) {
                var file = Path.of(baseline).resolve(id + ".nbt");
                var old = new StructureTemplate();
                old.load(h.getLevel().holderLookup(Registries.BLOCK),
                    NbtIo.readCompressed(file, NbtAccounter.create(16 * 1024 * 1024)));
                var control = place(h, id, old, Rotation.NONE, 4);
                boolean inn = id.equals("astra/inn");
                for (int y = 1; y <= (inn ? 21 : 6); y++) {
                    var pos = inn ? control.at(37,y,26) : control.at(9,y,2);
                    h.assertTrue(h.getLevel().getBlockState(pos).is(Blocks.LADDER), "Wrong baseline " + id);
                }
                LogUtils.getLogger().info("STAIRS606 before {} ladderHeight={}", id, inn ? 21 : 6);
            }
        }
        next(h, 0);
    }

    private static void next(GameTestHelper h, int index) {
        var rotation = Rotation.values()[index % 4];
        int lot = index / 4;
        String id = LOTS[lot];
        var template = h.getLevel().getStructureManager().get(Copperline.id(id)).orElseThrow();
        var site = place(h, id, template, rotation, rotation.ordinal());
        if (id.startsWith("landfall/")) {
            // Street, open arch, job, landing, loft. Visit the ground bed aisle separately.
            site.walk(p(6,1,11), p(6,1,5), p(3,1,5), p(3,1,2), p(9,6,2), p(9,6,6), p(3,6,6));
            site.walk(p(6,1,11), p(6,1,6), p(8,1,6), p(8,1,4));
        } else if (id.equals("astra/inn")) {
            for (int x : new int[]{39,40}) {
                site.walk(p(22,1,0), p(22,1,18), p(29,1,18), p(29,1,21), p(37,1,21),
                    p(37,1,20), p(x,1,20), p(x,7,27), p(37,7,27), p(37,7,22), p(36,7,22),
                    p(37,7,22), p(37,7,20), p(x,7,20), p(x,13,27), p(37,13,27), p(37,13,22),
                    p(36,13,22), p(37,13,22), p(37,13,20), p(x,13,20), p(x,16,25),
                    p(37,16,25), p(37,16,22), p(36,16,22));
            }
            site.mainHall(18,20);
            site.walk(p(22,1,0), p(22,1,16), p(15,1,16), p(15,1,20), p(9,1,20), p(9,1,21),
                p(9,7,28), p(6,7,28), p(6,7,27), p(5,7,27), p(5,7,19));
        } else if (id.equals("astra/gate")) {
            site.walk(p(22,1,0), p(22,1,21), p(10,1,21), p(10,1,19), p(9,1,19),
                p(9,7,26), p(6,7,26), p(6,7,25), p(5,7,25), p(5,7,17));
        } else if (id.equals("astra/ore_mill")) {
            site.walk(p(22,2,0), p(22,2,11), p(11,2,11), p(11,2,25), p(15,2,25),
                p(15,8,18), p(15,8,17), p(10,8,17), p(10,8,18), p(6,8,18));
        } else {
            site.mainHall(19, id.equals("astra/mayor") ? 20 : 27);
        }
        if (index+1 == LOTS.length*4) h.succeed();
        else h.runAfterDelay(1, () -> next(h, index+1));
    }

    private static BlockPos p(int x, int y, int z) { return new BlockPos(x,y,z); }

    private static Site place(GameTestHelper h, String id, StructureTemplate t, Rotation r, int layer) {
        int slot = java.util.Arrays.asList(LOTS).indexOf(id);
        var origin = h.absolutePos(p((slot%4-2)*52+10, 22+layer*52, (slot/4-2)*52+10))
            .offset(t.getZeroPositionWithTransform(BlockPos.ZERO, Mirror.NONE, r));
        var settings = new StructurePlaceSettings().setIgnoreEntities(true).setRotation(r);
        h.assertTrue(t.placeInWorld(h.getLevel(), origin, origin, settings, RandomSource.create(606), 3),
            "Placement failed " + id);
        return new Site(h, id, origin, r);
    }

    private record Site(GameTestHelper h, String id, BlockPos origin, Rotation rotation) {
        BlockPos at(int x, int y, int z) { return origin.offset(p(x,y,z).rotate(rotation)); }

        void mainHall(int approach, int x) {
            walk(p(22,1,0), p(22,1,approach+7), p(x,1,approach+7), p(x,7,approach),
                p(16,7,approach), p(16,7,19));
        }

        void walk(BlockPos... path) {
            var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Foundry"));
            player.setShiftKeyDown(false);
            player.setPos(Vec3.atBottomCenterOf(origin.offset(path[0].rotate(rotation))));
            String label = id + " " + rotation;
            h.assertTrue(player.maxUpStep() <= .601 && !player.noPhysics && !player.getAbilities().flying
                && !player.isSpectator() && h.getLevel().noCollision(player), label + " invalid start");
            double fall = 0, peak = player.getY(), drop = 0;
            for (int i = 1; i <= 2*(path.length-1); i++) {
                var step = path[i < path.length ? i : 2*(path.length-1)-i];
                var target = Vec3.atBottomCenterOf(origin.offset(step.rotate(rotation)));
                for (int tick = 0; tick < 320; tick++) {
                    var delta = target.subtract(player.position()).multiply(1,0,1);
                    if (delta.length() < .001 && player.onGround()) break;
                    var stride = delta.length() > .09 ? delta.normalize().scale(.09) : delta;
                    fall = (player.onGround() ? 0 : fall)*.98 - .08;
                    player.move(MoverType.SELF, stride.add(0,fall,0));
                    drop = Math.max(drop, peak - player.getY());
                    peak = player.onGround() ? player.getY() : Math.max(peak, player.getY());
                    h.assertTrue(!player.onClimbable() && drop <= .57 && h.getLevel().noCollision(player,
                        player.getBoundingBox().deflate(1e-6)), label + " collision, ladder or drop at " + step);
                }
                if (!player.onGround() || target.distanceTo(player.position()) > .063) {
                    var cell = BlockPos.containing(player.position().add(
                        target.subtract(player.position()).normalize().scale(.35)));
                    LogUtils.getLogger().error("STAIRS606 blocked {} {} / {} / {}", cell,
                        h.getLevel().getBlockState(cell.below()), h.getLevel().getBlockState(cell),
                        h.getLevel().getBlockState(cell.above()));
                }
                h.assertTrue(player.onGround() && target.distanceTo(player.position()) <= .063,
                    label + " missed " + step + " at " + player.position().subtract(Vec3.atLowerCornerOf(origin)));
            }
            LogUtils.getLogger().info("STAIRS606 returned {} via {} drop={}", label, path[path.length-1], drop);
        }
    }
}
