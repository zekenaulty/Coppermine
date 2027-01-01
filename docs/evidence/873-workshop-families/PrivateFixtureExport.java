package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PrivateFixtureExport {
    @GameTest(template="works_lot", batch="fixture_export")
    public static void exportFamilyParts(GameTestHelper h) {
        for (var print : WorkshopPrint.OPTIONS) {
            if (print.family() == VillageBlueprint.MILL_HOUSE || print.tier() < 3 || print.tier() > 4) continue;
            var lot = WorkshopLot.of(print.family(), BlockPos.ZERO, Direction.SOUTH);
            for (var cell : print.target().plan().cells()) {
                if (cell.clearance() || cell.symbol()=='f') continue;
                var at = cell.offset();
                LogUtils.getLogger().info("FPART {} {} {} {} {} {}", print.family(), print.tier(), at.getX(), at.getY(), at.getZ(), BlockStateParser.serialize(cell.sample()));
            }
            var at = lot.drive(print.family());
            LogUtils.getLogger().info("FDRIVE {} {} {} {}", print.family(), at.getX(), at.getY(), at.getZ());
        }
        h.succeed();
    }
}
