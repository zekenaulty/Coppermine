package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomLoading.*;
import static dev.zythis.coppermine.FoldRoomRegistry.*;
import static java.nio.file.StandardOpenOption.*;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.Level;

/** Standalone one-site model. No Minecraft server, real player files, chunks or tickets. */
public final class ColdDoor {
    static final UUID SAVE = id(1), OWNER = id(2), OTHER = id(3), BLANK = id(4), SPARE = id(5), OP = id(6);
    static final GlobalPos SITE = GlobalPos.of(Level.OVERWORLD, new BlockPos(40, -60, 40));
    static final List<String> WORLD = List.of("registry", "payments", "cells", "entrances", "roster",
            "owner", "offline", "drops", "chunk", "stock");
    final Path base;
    final String fault;

    ColdDoor(Path base, String fault) {
        this.base = base;
        this.fault = fault;
    }

    static UUID id(long n) { return new UUID(396, n); }

    static void expect(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static CompoundTag number(String name, int value) {
        var tag = new CompoundTag();
        tag.putInt(name, value);
        return tag;
    }

    CompoundTag read(String file) throws IOException {
        Path path = base.resolve(file);
        if (!Files.isRegularFile(path) || Files.size(path) > 65536) throw new IOException(file);
        return Objects.requireNonNull(NbtIo.read(path));
    }

    // Same-directory replacement, no copy/delete fallback. Refuse authority on a failed barrier.
    void save(String file, CompoundTag value) throws IOException {
        if (fault.equals("unwritable") && file.equals("custody/head")) throw new IOException("injected");
        Path target = base.resolve(file);
        Path temp = Files.createTempFile(target.getParent(), "pending-", ".nbt");
        NbtIo.write(value, temp);
        try (var bytes = FileChannel.open(temp, WRITE)) { bytes.force(true); }
        Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try (var dir = FileChannel.open(target.getParent(), READ)) { dir.force(true); }
        expect(read(file).equals(value), "bad readback " + file);
    }

    void interrupt(String point) {
        if (point.equals(fault)) {
            System.out.println(base + " interrupted " + point);
            System.out.flush();
            Runtime.getRuntime().halt(75);
        }
    }

    CompoundTag image() throws IOException {
        var result = new CompoundTag();
        for (var name : WORLD) result.put(name, read("world/" + name));
        return result;
    }

    // Synthetic native action. This is the only point that can create an installation.
    void provision() throws IOException {
        Files.createDirectory(base.resolve("world"));
        var disk = new RoomBindingStore();
        disk.seed(OWNER, BLANK);
        disk.seed(OTHER, SPARE);
        save("world/roster", disk.payments);
        var book = new FoldRoomRegistry(SAVE, disk);
        expect(book.reserve(OWNER, OP, BLANK), "reserve");
        var key = book.issued(OWNER, OP).orElseThrow();
        var door = book.prepare(OWNER, key, SITE).orElseThrow();
        expect(!book.recover(), "premature recovery");
        // The consumed portable serial is generation 1. The session binding is generation 2.
        var consumed = new Entrance(SITE, door.instance(), key);
        var stamp = fault.equals("wrong-generation") ? door : consumed;
        var nativeReceipt = FoldRoomData.entrance(stamp);
        nativeReceipt.putUUID("Owner", OWNER);
        save("custody/event", nativeReceipt);
        save("request", FoldRoomData.entrance(door)); // A stale access attempt, never authoritative.
        save("replay", FoldRoomData.entrance(consumed));
        save("world/chunk", FoldRoomData.entrance(stamp));
        for (var name : List.of("owner", "offline", "drops")) save("world/" + name, number("Copies", 0));
        var stock = number("Input", 13);
        stock.putInt("Output", 7);
        save("world/stock", stock);
        // Rescue is a separate obligation. Both possible landings initially blocked.
        save("return", number("Pending", 1));
        disk.installations.put(door.instance(), new FoldRoomPlacement(new FoldRoomPlacement.Census(key, 0, 1),
                new FoldRoomPlacement.Block(SITE, key, door.instance()),
                new FoldRoomPlacement.Receipt(OWNER, key, SITE, door.instance())));
        expect(book.recover(), "install");
        save("world/registry", disk.registry);
        save("world/payments", disk.payments);
        save("world/cells", disk.cells);
        save("world/entrances", disk.entrances);
        seal(1, nativeReceipt, image());
    }

    // In this fixture nothing moves while the writer is active. Any change must stop the seal.
    void seal(int epoch, CompoundTag event, CompoundTag expected) throws IOException {
        expect(expected.equals(image()) && event.equals(read("custody/event")), "changed before close");
        var receipt = number("Epoch", epoch);
        receipt.putUUID("Save", SAVE);
        receipt.putUUID("Instance", event.getUUID("Instance"));
        receipt.putUUID("Nonce", UUID.randomUUID());
        interrupt("before-receipt");
        save("world/receipt", receipt);
        interrupt("after-receipt");
        var closed = new CompoundTag();
        closed.putString("State", "SEALED");
        closed.put("Receipt", receipt);
        closed.put("Event", event);
        closed.put("Images", expected);
        save("custody/head", closed);
        interrupt("after-seal");
    }

    record Open(int epoch, CompoundTag event, CompoundTag images) {}

    Open consume() throws IOException {
        var sealed = read("custody/head");
        if (!sealed.getString("State").equals("SEALED")) return null;
        var marker = new CompoundTag();
        marker.putString("State", "OPEN");
        interrupt("before-open");
        save("custody/head", marker);
        interrupt("after-open");
        var event = read("custody/event");
        var images = image();
        var receipt = read("world/receipt");
        int epoch = receipt.getInt("Epoch");
        if (epoch <= 0 || epoch == Integer.MAX_VALUE || !SAVE.equals(receipt.getUUID("Save"))
                || !event.getUUID("Instance").equals(receipt.getUUID("Instance"))
                || !receipt.equals(sealed.get("Receipt")) || !event.equals(sealed.get("Event"))
                || !images.equals(sealed.get("Images"))
                || !event.getUUID("Instance").equals(images.getCompound("chunk").getUUID("Instance"))) return null;
        return new Open(epoch, event, images);
    }

    // Establish a break in custody before allowing an edit that restores the original bytes.
    void retire() throws IOException {
        var current = Objects.requireNonNull(consume());
        var retired = new CompoundTag();
        retired.putString("State", "RETIRED");
        save("custody/head", retired);
        save("world/chunk", new CompoundTag());
        save("world/chunk", current.images.getCompound("chunk"));
        expect(image().equals(current.images), "edit did not restore the original data");
    }

    // Construct an empty observer. No inherited reference, simulated placement or in-memory reopen.
    RoomBindingStore restore(Open open) throws IOException {
        var disk = new RoomBindingStore();
        if (open == null) {
            disk.missing = RoomBindingStore.Source.INSTALLATIONS;
            return disk; // An unavailable source must not block the independent return.
        }
        disk.registry = read("world/registry");
        disk.payments = read("world/payments");
        disk.cells = read("world/cells");
        disk.entrances = read("world/entrances");
        var roster = read("world/roster");
        for (String serial : roster.getAllKeys()) disk.issuedBlanks.put(UUID.fromString(serial), roster.getUUID(serial));
        var origin = FoldRoomData.entrance(open.event);
        var carrier = FoldRoomData.entrance(open.images.getCompound("chunk"));
        int copies = 0;
        for (var name : List.of("owner", "offline", "drops")) {
            var items = open.images.getCompound(name);
            expect(items.contains("Copies", 3) && items.getInt("Copies") >= 0, "bad carrier record");
            copies = Math.addExact(copies, items.getInt("Copies"));
        }
        var observation = new FoldRoomPlacement(new FoldRoomPlacement.Census(origin.binding(), copies, 1),
                new FoldRoomPlacement.Block(carrier.site(), carrier.binding(), origin.instance()),
                new FoldRoomPlacement.Receipt(open.event.getUUID("Owner"), origin.binding(), origin.site(), origin.instance()));
        disk.installations.put(origin.instance(), observation);
        return disk;
    }

    // A pending return must not itself sponsor the workshop. Model the fallback result independently.
    boolean exit(boolean safeFallback) throws IOException {
        if (!safeFallback || read("return").getInt("Pending") != 1) return false;
        save("return", number("Pending", 0));
        return true;
    }

    void assess(boolean fallback) throws IOException {
        Open open;
        try {
            open = consume();
        } catch (IOException | RuntimeException unreadable) {
            open = null;
        }
        boolean recorded = true;
        if (open == null) {
            var hold = new CompoundTag();
            hold.putString("State", "FROZEN");
            try {
                save("custody/head", hold);
            } catch (IOException failedHold) {
                recorded = false; // A real operator must quarantine externally before the next start.
            }
        }
        expect(exit(fallback) == fallback && !exit(fallback)
                && read("return").getInt("Pending") == (fallback ? 0 : 1), "return or duplicate exit");
        var disk = restore(open);
        var book = new FoldRoomRegistry(SAVE, disk);
        var door = FoldRoomData.entrance(read("request"));
        var spent = FoldRoomData.entrance(read("replay")).binding();
        var key = door.binding();
        var room = key.room();
        boolean recovered = book.recover();
        boolean usable = book.permits(SITE, door.instance(), key, OWNER, 0, true);
        expect((!recovered || open != null) && usable == recovered && book.room(room).isPresent() == usable
                && book.permits(SITE, door.instance(), key, OWNER, 0, false) == usable
                && !book.permits(SITE, door.instance(), spent, OWNER, 0, true)
                && !book.permits(SITE, door.instance(), key, OTHER, 0, false), "admission");
        expect(book.issued(OWNER, OP).isEmpty() && book.prepare(OWNER, spent, SITE).isEmpty()
                && !book.refund(OWNER, spent) && (usable || !book.access(OWNER, room, 0, OTHER, Optional.of(Role.VISITOR)))
                && disk.writes == 0 && disk.credits() == 0, "room accounting");
        if (usable) expect(disk.debits() == 1 && disk.available(OTHER, SPARE)
                && disk.cells().size() == 1 && disk.entrances().size() == 1, "saved accounting");

        var inside = new Interior(usable ? Binding.PLACED : Binding.INVALID, Optional.empty(),
                true, Set.of(17L), List.of());
        var exterior = new Exterior(id(7), Optional.empty(), true, true, List.of(room));
        var visit = new Visit(OWNER, room, true, true);
        var plan = FoldRoomLoading.plan(List.of(exterior, visit), Map.of(), Map.of(room, inside), 1, 16);
        expect(plan.producing().equals(usable ? Set.of(room) : Set.of())
                && plan.chunks().equals(usable ? Set.of(17L) : Set.of())
                && plan.roomSources().size() == (usable ? 1 : 0), "tick authority");
        String amount = "unknown";
        if (Files.exists(base.resolve("world/stock"))) {
            var stock = read("world/stock");
            expect(stock.getInt("Input") == 13 && stock.getInt("Output") == 7, "stock");
            amount = stock.getInt("Input") + "/" + stock.getInt("Output");
        }
        if (usable) seal(open.epoch + 1, open.event, open.images);
        String result = usable ? "ADMIT" : recorded ? "HOLD" : "EXTERNAL";
        System.out.printf("%s %s epoch=%d access=%b ticks=%d credit=%d writes=%d stock=%s exit=%s%n",
                base, result, usable ? open.epoch : 0, usable, plan.producing().size(), disk.credits(), disk.writes,
                amount, fallback ? "fallback" : "pending");
    }

    public static void main(String[] args) throws Exception {
        // The launcher works exclusively within a fresh private temporary folder.
        Path cwd = Path.of("").toRealPath();
        expect(cwd.getFileName().toString().startsWith("checkpoint396-")
                && Files.readString(cwd.resolve(".disposable")).equals("396"), "wrong sandbox");
        for (int i = 1; i < args.length; i++) {
            expect(args[i].matches("[a-z-]+"), "case name");
            Path dir = Path.of(args[i]);
            String action = args[0];
            if (action.equals("provision") || action.equals("wrong-generation")) Files.createDirectories(dir.resolve("custody"));
            var model = new ColdDoor(dir, action);
            // Lock a stable sibling. Replacing a locked head would leave the new inode unlocked.
            try (var channel = FileChannel.open(dir.resolve("custody/lock"), CREATE, WRITE);
                 var lock = channel.tryLock()) {
                if (lock == null) {
                    System.out.println(dir + " BUSY");
                    continue;
                }
                switch (action) {
                    case "provision", "wrong-generation" -> model.provision();
                    case "retire" -> model.retire();
                    case "copy" -> model.save("world/offline", number("Copies", 1));
                    case "stale" -> model.save("world/owner", number("Copies", 1));
                    case "substitute" -> {
                        var chunk = model.read("world/chunk");
                        chunk.putUUID("Instance", id(9));
                        model.save("world/chunk", chunk);
                    }
                    case "conflict" -> {
                        var event = model.read("custody/event");
                        event.putUUID("Owner", OTHER);
                        model.save("custody/event", event);
                    }
                    case "hold" -> {
                        System.out.println("LOCKED");
                        System.out.flush();
                        System.in.read();
                    }
                    case "before-open", "after-open", "before-receipt", "after-receipt",
                         "after-seal", "unwritable", "first", "second" ->
                            model.assess(action.equals("second"));
                    default -> throw new IllegalArgumentException(action);
                }
            }
        }
    }
}
