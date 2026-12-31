package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.BuildingSession.Door;
import dev.zythis.coppermine.BuildingSession.Kind;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConvertedMillGameTests {
    private static final VillageBlueprint MILL = VillageBlueprint.MILL_HOUSE;

    // Pre-#836 personal starter, from 1886bfb2ee93. No modern registration or player save.
    private static CompoundTag legacy(ServerPlayer p, WorkshopLot lot, UUID id) {
        var record = new CompoundTag();
        record.putUUID("BuildingId", id);
        record.putUUID("Builder", p.getUUID());
        record.putString("Dimension", p.level().dimension().location().toString());
        record.putString("Village", "");
        record.putBoolean("Commissioned", false);
        record.putString("Family", "MILL_HOUSE");
        record.putString("Branch", "manual");
        record.putInt("Stage", 1);
        record.putInt("LayoutVersion", 1);
        record.putLong("Ground", lot.ground().asLong());
        record.putString("Facing", lot.forward().getName());
        record.putLong("Entrance", lot.local(2, 0, 0).asLong());
        record.putLong("Drive", lot.local(1, 1, 2).asLong());
        record.putLong("IndustrialOrigin", lot.local(6, 0, 0).asLong());
        var bounds = lot.bounds();
        record.putLong("Min", BlockPos.asLong(bounds.minX(), bounds.minY(), bounds.minZ()));
        record.putLong("Max", BlockPos.asLong(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
        var root = new CompoundTag();
        Copperline.child(root, "Workshops").put(id.toString(), record);
        return VillageCommissions.Villages.load(root, p.registryAccess()).workshop(id);
    }

    private static void build(ServerPlayer p, WorkshopLot lot, boolean floor) {
        for (var cell : MILL.cells(lot.ground().above(), lot.forward(), floor))
            p.serverLevel().setBlockAndUpdate(cell.pos(), cell.sample(false));
    }

    @GameTest(template = "works_lot", batch = "converted_mill")
    public static void syntheticConversion(GameTestHelper h) {
        var level = h.getLevel();
        var chat = new ArrayList<String>();
        var p = VillageBoardGameTests.viewer(level, "Builder", chat::add);
        p.setGameMode(GameType.SURVIVAL);
        var ground = h.absolutePos(new BlockPos(8, 1, 4));
        var lot = WorkshopLot.of(MILL, ground, Direction.SOUTH, false);
        var id = UUID.randomUUID();
        var registry = VillageCommissions.Villages.in(level);
        var data = legacy(p, lot, id);
        registry.establish(id, data);
        var site = CompletedBuilding.find(level, id);
        var raised = lot.local(1, 2, 2);
        var floor = lot.local(1, 1, 2);
        p.setPos(Vec3.atBottomCenterOf(ground.above().north()));
        build(p, lot, false);
        h.assertTrue(raised.equals(site.machine()) && data.getLong("Drive") == floor.asLong(), "wrong history");
        var saved = data.copy();
        for (String stage : java.util.List.of("unchanged", "partial", "converted", "reloaded", "restored")) {
            if (stage.equals("partial")) {
                level.setBlockAndUpdate(raised, Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(floor, com.simibubi.create.AllBlocks.MILLSTONE.getDefaultState());
            }
            if (stage.equals("converted")) build(p, lot, true);
            if (stage.equals("reloaded")) {
                var copy = VillageCommissions.Villages.load(registry.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
                h.assertTrue(copy.workshop(id).equals(saved) && copy.millAt(floor).isEmpty(), "save identity changed");
                data.merge(copy.workshop(id));
            }
            if (stage.equals("restored")) build(p, lot, false);
            var at = stage.equals("unchanged") || stage.equals("restored") ? raised : floor;
            chat.clear();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            boolean opened = MillUpgrade.open(p, at).hasUUID("Token");
            System.out.println("MILL903 " + stage + " expected=" + raised.toShortString() + " clicked=" + at.toShortString() + " book=" + opened + " " + chat);
            chat.clear();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            Copperline.inspect(p, at, InteractionHand.MAIN_HAND);
            System.out.println("MILL903 " + stage + " Omni " + chat);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var door = new Door(Kind.BOARD, ground, level.dimension().location().toString(), "");
            var overview = BuildingSession.overview(p, door, site, 0, "");
            System.out.println("MILL903 " + stage + " overview " + overview.getString("Issue") + " / " + overview.getString("Detail"));
            h.assertTrue(data.equals(saved), "mutated legacy record");
        }
        h.succeed();
    }
}
