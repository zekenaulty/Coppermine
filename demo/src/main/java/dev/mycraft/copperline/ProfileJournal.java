package dev.mycraft.copperline;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Written under the server's world lock. The next server confirms a request only after a successful start. */
record ProfileJournal(int schema, String active, String pending, List<Entry> history) {
    static final String FILE = "copperline-industrial.json";
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    record Entry(String time, String actor, String action, String from, String to) {
        String summary() { return time + " • " + actor + " • " + action + " " + from + " → " + to; }
    }

    ProfileJournal {
        if (schema != 1) throw new IllegalArgumentException("Unsupported industrial profile journal version");
        IndustrialProfile.parse(active);
        if (pending != null) IndustrialProfile.parse(pending);
        history = List.copyOf(history);
    }

    static ProfileJournal read(Path world) {
        Path file = world.resolve(FILE);
        if (Files.notExists(file)) return new ProfileJournal(1, "normal", null, List.of());
        try (var reader = Files.newBufferedReader(file)) {
            var result = JSON.fromJson(reader, ProfileJournal.class);
            if (result == null) throw new IOException("Empty profile file");
            return result;
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Check " + file + " before changing industrial difficulty.", ex);
        }
    }

    IndustrialProfile next() { return IndustrialProfile.parse(pending == null ? active : pending); }

    ProfileJournal request(Path world, IndustrialProfile target, String actor) throws IOException {
        if (target == next()) return this;
        boolean cancel = target.id().equals(active);
        return save(world, active, cancel ? null : target.id(), actor, cancel ? "cancelled" : "queued", next().id(), target.id());
    }

    void confirm(Path world, IndustrialProfile loaded) throws IOException {
        if (loaded != next()) throw new IllegalStateException("The industrial profile changed during world startup");
        if (pending != null) save(world, loaded.id(), null, "server", "activated", active, loaded.id());
    }

    private ProfileJournal save(Path world, String current, String queued, String actor, String action,
                                String from, String to) throws IOException {
        var entries = new ArrayList<>(history);
        entries.add(new Entry(Instant.now().toString(), actor, action, from, to));
        var result = new ProfileJournal(schema, current, queued, entries);
        Path temp = Files.createTempFile(world, "industrial-", ".tmp");
        try {
            var data = ByteBuffer.wrap(JSON.toJson(result).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            try (var channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                while (data.hasRemaining()) channel.write(data);
                channel.force(true);
            }
            Files.move(temp, world.resolve(FILE), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        return result;
    }
}
