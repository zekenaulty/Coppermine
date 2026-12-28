package jeitrace587;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Disposable dedicated server only. Records plain QA stacks, never their components. */
@Mod(value = "jeitrace587", dist = Dist.DEDICATED_SERVER)
public final class Witness {
    private static final Gson JSON = new GsonBuilder().serializeNulls().create();
    private static BufferedWriter out;
    private static int sequence;
    private static boolean failed;

    public Witness() throws IOException {
        Path root = Path.of("").toRealPath();
        Path marker = root.resolve(".jeitrace587");
        Path config = root.resolve("server.properties");
        if (!root.endsWith("runs/qa-server-jei587")
                || !Files.isRegularFile(root.resolve(".mcbotty-disposable"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)
                || !Files.readString(marker).strip().equals("jeitrace587")
                || !Files.isRegularFile(config, LinkOption.NOFOLLOW_LINKS)) return;
        Properties properties = new Properties();
        try (var in = Files.newBufferedReader(config)) { properties.load(in); }
        if (!"127.0.0.1".equals(properties.getProperty("server-ip"))) return;
        out = Files.newBufferedWriter(root.resolve("jeitrace587.jsonl"), StandardOpenOption.CREATE_NEW);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> close());
    }

    private record Move(int from, int to, int count, List<?> source, List<?> target) {}
    private record Row(int id, String phase, long tick, int serverTick, String player, int menu, int state,
            boolean maximum, boolean complete, List<Move> operations, Map<Integer, List<?>> grid,
            Map<Integer, List<?>> bag, List<?> cursor, List<?> offhand, List<?> preview, Boolean accepted) {}

    private static List<?> stack(ItemStack item) {
        return item.isEmpty() ? null : List.of(BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), item.getCount());
    }

    private static List<?> cell(AbstractContainerMenu menu, int index) {
        return index >= 0 && index < menu.slots.size() ? stack(menu.getSlot(index).getItem()) : null;
    }

    public static synchronized int sample(Player player, List<TransferOperation> operations, List<Slot> grid,
            boolean maximum, boolean complete, int id, Boolean accepted) {
        if (out == null || failed || !(player instanceof ServerPlayer serverPlayer)) return 0;
        try {
            var level = serverPlayer.serverLevel();
            var server = level.getServer();
            var menu = player.containerMenu;
            if (!"127.0.0.1".equals(server.getLocalIp()) || !server.isSameThread()
                    || !menu.getClass().getName().equals("dev.zythis.coppermine.ProjectTableMenu")) return 0;
            if (id == 0) id = ++sequence;
            if (id > 256) throw new IOException("trace limit");
            var moves = operations.stream().map(op -> new Move(op.inventorySlotId(), op.craftingSlotId(), op.count(),
                    cell(menu, op.inventorySlotId()), cell(menu, op.craftingSlotId()))).toList();
            var cells = new LinkedHashMap<Integer, List<?>>();
            for (var slot : grid) cells.put(slot.index, stack(slot.getItem()));
            var bag = new LinkedHashMap<Integer, List<?>>();
            var items = player.getInventory().items;
            for (int i = 0; i < items.size(); i++) if (!items.get(i).isEmpty()) bag.put(i, stack(items.get(i)));
            out.write(JSON.toJson(new Row(id, accepted == null ? "entry" : "return",
                    level.getGameTime(), server.getTickCount(), player.getGameProfile().getName(),
                    menu.containerId, menu.getStateId(), maximum, complete, moves, cells, bag,
                    stack(menu.getCarried()), stack(player.getOffhandItem()), cell(menu, 0), accepted)));
            out.newLine();
            out.flush();
            return id;
        } catch (IOException | RuntimeException error) {
            failed = true;
            System.err.println("jeitrace587 sampling failed. Discard this trial. " + error);
            return 0;
        }
    }

    private static synchronized void close() {
        try {
            out.close();
        } catch (IOException error) {
            System.err.println("jeitrace587 close failed. Discard this trial. " + error);
        } finally {
            out = null;
        }
    }
}
