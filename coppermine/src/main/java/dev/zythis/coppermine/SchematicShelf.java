package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/** Private, player-owned plans. The shared table never holds a player's library or print jobs. */
public final class SchematicShelf {
    static final String SURVEYS = "PrivateSurveys";
    private static final int MAX_CELLS = 4096, MAX_PALETTE = 256, MAX_SURVEYS = 16, MAX_COPIES = 16;

    private SchematicShelf() {}

    public record Catalog(CompoundTag tag) implements CustomPacketPayload {
        static final Type<Catalog> TYPE = new Type<>(Copperline.id("schematic_catalog"));
        static final StreamCodec<RegistryFriendlyByteBuf, Catalog> CODEC = StreamCodec.of(
            (buf, message) -> buf.writeNbt(message.tag), buf -> new Catalog(buf.readNbt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static String act(ServerPlayer player, BlockPos pos, String action, String key) {
        if (!player.canInteractWithBlock(pos, 1) || !player.level().hasChunkAt(pos) || player.isSpectator()
                || !(player.level().getBlockEntity(pos) instanceof SurveyContent.TableEntity)) return "";
        String message = switch (action) {
            case "archive" -> save(player, pos);
            case "print" -> print(player, pos, key);
            case "void_lost" -> voidLost(player, pos);
            default -> "";
        };
        if (player.connection != null && player.connection.getConnection().channel() != null) {
            var tag = catalog(player, action.equals("library") || action.equals("print") ? key : "");
            tag.putLong("Table", pos.asLong());
            tag.putString("Message", message);
            PacketDistributor.sendToPlayer(player, new Catalog(tag));
        }
        return message;
    }

    static String save(ServerPlayer player, BlockPos table) {
        if (!Blueprints.access(player, table)) return "You cannot use this survey here.";
        var level = player.serverLevel();
        var survey = SurveyContent.survey(level, SurveyContent.anchor(level, table));
        var box = survey.box();
        if (box == null) return "Link the table to markers framing a box first.";
        var name = SurveyContent.templateId(survey.name());
        if (name.isEmpty() || name.get().toString().length() > 100) return "Save a short name on the survey first.";
        if ((long) box.getXSpan() * box.getYSpan() * box.getZSpan() > MAX_CELLS)
            return "Frame at most " + MAX_CELLS + " cells for a handheld plan.";
        var book = Copperline.child(VillageCommissions.ledger(player), SURVEYS);
        var key = name.get().toString();
        if (!book.contains(key) && book.size() >= MAX_SURVEYS) return "Survey shelf full. Update an existing name.";
        // A marker stands on the ground plane. Changing Down includes more subfloor without moving it.
        int ground = survey.markers().stream().mapToInt(BlockPos::getY).min().orElseThrow() - 1;
        var palette = new ListTag();
        var indices = new IdentityHashMap<BlockState, Integer>();
        var cells = new ArrayList<Integer>();
        boolean solid = false;
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!Blueprints.access(player, pos)) return "Check access and load the whole survey.";
            var state = level.getBlockState(pos);
            if (state.is(Blocks.STRUCTURE_VOID)) continue;
            if (state.isAir()) state = Blocks.AIR.defaultBlockState();
            else solid = true;
            // Palette only. Never capture inventories, commands, block entity tags or live player data.
            int index = indices.computeIfAbsent(state, block -> {
                palette.add(NbtUtils.writeBlockState(block));
                return palette.size() - 1;
            });
            if (palette.size() > MAX_PALETTE) return "Too many distinct block states. Frame a smaller area.";
            cells.add(pos.getX() - box.minX());
            cells.add(pos.getY() - ground);
            cells.add(pos.getZ() - box.minZ());
            cells.add(index);
        }
        if (!solid) return "The frame has no building yet.";
        var saved = new CompoundTag();
        saved.putString("Title", key);
        saved.put("Palette", palette);
        saved.putIntArray("Cells", cells);
        book.put(key, saved);
        return "Survey saved privately. Existing copies keep their design.";
    }

    private static CompoundTag design(CompoundTag ledger, String key) {
        if (ledger.getCompound(Blueprints.LEARNED).getBoolean(key)) {
            var preset = new CompoundTag();
            preset.putString("Design", key);
            var plan = ConstructionPlan.works(key);
            if (plan != null && plan.secondLayout()) preset.putInt("LayoutVersion", 2);
            return preset;
        }
        return ledger.getCompound(SURVEYS).getCompound(key);
    }

    private static String voidLost(ServerPlayer player, BlockPos table) {
        if (!VillageCommissions.mayBuild(player) || !Blueprints.access(player, table)) return "Check table access.";
        var issued = VillageCommissions.ledger(player).getCompound(Blueprints.ISSUED);
        int before = issued.size();
        for (var id : java.util.Set.copyOf(issued.getAllKeys()))
            if (Blueprints.find(player, issued.getCompound(id)).isEmpty()) issued.remove(id);
        return "Voided " + (before - issued.size()) + " personal copies outside your inventory.";
    }

    static String print(ServerPlayer player, BlockPos table, String key) {
        if (!VillageCommissions.mayBuild(player) || !Blueprints.access(player, table))
            return "Print in survival at an accessible table.";
        var ledger = VillageCommissions.ledger(player);
        var drawing = WorkshopPrint.selected(player, key);
        if (drawing == null && key.contains("@") && key.contains("~"))
            return "Check the drive choices and review the bill again. Paper and ink stay with you.";
        if (drawing != null) {
            String lock = drawing.lock(player);
            if (!lock.isEmpty()) return lock;
        }
        var design = drawing == null ? design(ledger, key) : drawing.drawing();
        if (key.startsWith(WorkshopDesign.PREFIX)) {
            design = WorkshopDesign.find(ledger, key);
            if (design.isEmpty()) return "That revision changed. Check your designs and print again.";
            String lock = WorkshopDesign.lock(player, design);
            if (!lock.isEmpty()) return lock;
        }
        if (design.isEmpty()) return "You haven't learned or surveyed this design.";
        var plan = ConstructionPlan.read(player.level(), design);
        if (plan == null) return "Some blocks in this design are unavailable.";
        var inventory = player.getInventory();
        var paper = inventory.items.stream().filter(s -> s.is(Items.PAPER)).findFirst().orElse(ItemStack.EMPTY);
        var ink = inventory.items.stream().filter(s -> s.is(Items.INK_SAC)).findFirst().orElse(ItemStack.EMPTY);
        if (paper.isEmpty() || ink.isEmpty()) return "Carry one paper and one ink sac in your inventory.";
        var issued = Copperline.child(ledger, Blueprints.ISSUED);
        if (issued.size() + VillageProjects.all(ledger).filter(e -> e.slot().equals(Blueprints.PERSONAL)).count() >= MAX_COPIES)
            return "Finish a personal copy or void lost sheets.";
        int slot = inventory.getFreeSlot();
        if (slot < 0) return "Make one free inventory slot.";
        var ticket = design.copy();
        var copy = Blueprints.print(player, ticket, drawing == null ? plan.title() : drawing.title(), false);
        paper.shrink(1);
        ink.shrink(1);
        inventory.setItem(slot, copy);
        issued.put(ticket.getUUID("Copy").toString(), ticket);
        return "Personal blueprint printed. The design stays on your shelf.";
    }

    static CompoundTag catalog(ServerPlayer player) { return catalog(player, ""); }

    static CompoundTag catalog(ServerPlayer player, String requested) {
        var choice = WorkshopPrint.selected(player, requested);
        var result = new CompoundTag();
        var ledger = VillageCommissions.ledger(player);
        result.putBoolean("Full", ledger.getCompound(Blueprints.ISSUED).size()
            + VillageProjects.all(ledger).filter(e -> e.slot().equals(Blueprints.PERSONAL)).count() >= MAX_COPIES);
        var rows = new ListTag();
        Set<WorkshopPrint> earned = null;
        for (String source : List.of(Blueprints.LEARNED, SURVEYS)) {
            for (var key : ledger.getCompound(source).getAllKeys().stream().sorted().toList()) {
                var plan = ConstructionPlan.read(player.level(), design(ledger, key));
                if (plan == null) continue;
                var row = new CompoundTag();
                row.putString("Key", key);
                row.putString("Title", plan.title());
                row.putBoolean("Learned", source.equals(Blueprints.LEARNED));
                var counts = new TreeMap<String, Integer>();
                boolean hot = player.level().dimensionType().ultraWarm();
                int low = 0, high = 0, sockets = 0;
                for (var cell : plan.cells()) {
                    if (VillagePavilion.socket(cell.symbol())) sockets++;
                    else counts.merge(cell.label(hot), 1, Integer::sum);
                    low = Math.min(low, cell.offset().getY());
                    high = Math.max(high, cell.offset().getY());
                }
                row.putString("Height", "Ground offsets " + low + " to +" + high);
                var lines = new ListTag();
                counts.forEach((label, count) -> lines.add(net.minecraft.nbt.StringTag.valueOf(count + " × " + label)));
                if (sockets != 0) {
                    lines.add(net.minecraft.nbt.StringTag.valueOf(sockets + " clear spaces can hold optional fittings"));
                    lines.add(net.minecraft.nbt.StringTag.valueOf("Bell, Village Noticeboard and Schematic Table"));
                }
                row.put("Materials", lines);
                rows.add(row);
                if (source.equals(Blueprints.LEARNED)) {
                    for (var drawing : WorkshopPrint.OPTIONS) {
                        if (!drawing.design().equals(key)) continue;
                        if (earned == null) earned = WorkshopPrint.earned(player);
                        var shown = choice != null && choice.key().equals(drawing.key()) ? choice : drawing;
                        rows.add(shown.row(player, earned));
                    }
                }
            }
        }
        WorkshopDesign.catalog(player, rows);
        result.put("Rows", rows);
        return result;
    }
}
