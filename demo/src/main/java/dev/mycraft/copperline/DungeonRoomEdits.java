package dev.mycraft.copperline;

import java.io.IOException;
import java.util.List;
import javax.annotation.Nullable;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/** An encounter's native seal is the source of its anchors and signals. Its runtime ledger belongs to the world. */
final class DungeonRoomEdits {
    static final String EXHIBIT_MESSAGE = "This is a drafting copy. Edit the room and export it at the Schematic Table.";
    private DungeonRoomEdits() {}

    static boolean isExhibit(ServerLevel level, BlockPos pos) {
        if (level.dimension() != ProvingGround.DIMENSION) return false;
        for (var plot : ProvingGroundSite.State.of(level).plots)
            if (plot.dungeon() && plot.box().isInside(pos)) return true;
        return false;
    }

    private static List<StructureTemplate.StructureBlockInfo> seals(StructureTemplate template) {
        return template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), ExpeditionContent.VAULT.get());
    }

    static boolean configured(@Nullable StructureTemplate template) {
        return template != null && seals(template).stream().anyMatch(info -> info.nbt() != null && info.nbt().contains("Schematic"));
    }

    static JsonArray describe(StructureTemplate template) {
        var records = new JsonArray();
        for (var seal : seals(template)) {
            var record = new JsonObject();
            record.add("pos", ProvingGroundTemplates.vector(seal.pos()));
            record.addProperty("facing", seal.state().getValue(SurveyVault.FACING).getSerializedName());
            String json = seal.nbt() == null ? "" : seal.nbt().getString("Schematic");
            if (!json.isEmpty()) {
                try {
                    SurveySignals.read(json);
                    record.add("schematic", JsonParser.parseString(json));
                } catch (RuntimeException invalid) {
                    record.addProperty("problem", invalid.getMessage());
                }
            }
            records.add(record);
        }
        return records;
    }

    /** Reject incomplete encounter overrides before replacing a working live template. Draft exports can be partial. */
    static void validate(StructureTemplate template, boolean replacingRoom) throws IOException {
        var seals = seals(template);
        if (replacingRoom && seals.size() != 1)
            throw new IOException("An Underworks room needs exactly one survey seal. Check the marker bounds.");
        Vec3i size = template.getSize();
        int width = DungeonArchitecture.COURT_MAX - DungeonArchitecture.COURT_MIN + 1;
        int height = DungeonArchitecture.COURT_HEADROOM + 1; // Deck floor and the clear volume above it.
        if (replacingRoom && (size.getX() > width || size.getZ() > width || size.getY() > height))
            throw new IOException("Underworks courts fit up to " + width + " × " + height + " × " + width
                + " blocks (X × Y × Z). Export this edit as a draft or bring the markers inside that footprint.");
        var frame = new AABB(0, 0, 0, size.getX(), size.getY(), size.getZ());
        for (var seal : seals) {
            String json = seal.nbt() == null ? "" : seal.nbt().getString("Schematic");
            if (json.isEmpty() && !replacingRoom) continue; // Ordinary, unscripted Copperline vault.
            if (json.isEmpty()) throw new IOException("The room's seal has lost its Schematic. Rebuild the plot to restore it.");
            try {
                var encounter = SurveySignals.read(json);
                var bounds = encounter.bounds().at(seal.pos(), SurveyVaultEntity.rotation(seal.state()));
                if (!SurveyVaultEntity.fullyInside(frame, bounds))
                    throw new IOException(encounter.title() + " extends outside the framed box. Check the markers and the seal's facing.");
            } catch (RuntimeException invalid) {
                throw new IOException("Invalid survey seal at " + seal.pos().toShortString() + ": " + invalid.getMessage(), invalid);
            }
        }
    }
}
