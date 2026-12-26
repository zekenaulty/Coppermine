package dev.zythis.coppermine.incident;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Local export. No player files, raw stack components, screenshots, chat, paths or server addresses. */
final class IncidentArchive {
    private static final int MAX_BUNDLES = 32;
    private static final Gson JSON = new Gson();
    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), Thread.ofPlatform().daemon().name("Coppermine incident writer").factory());

    record Build(String profile, String minecraft, String neoforge, String coppermine, String create,
                 boolean squareCompaction, String pressFacing, Path jar) {}

    static void save(Path root, IncidentLog.Capture capture, Build build, Consumer<String> status) {
        try {
            WRITER.execute(() -> {
                try {
                    write(root, capture, build);
                    status.accept(capture.gaps().isEmpty() ? "saved" : "partial");
                } catch (IOException | RuntimeException problem) {
                    status.accept("failed");
                }
            });
        } catch (RejectedExecutionException busy) {
            status.accept("busy");
        }
    }

    // Apply modes at creation, including the manifest staging file. Other providers inherit local ACLs.
    private static FileAttribute<?>[] ownerOnly(Path path, String mode) {
        if (!path.getFileSystem().supportedFileAttributeViews().contains("posix")) return new FileAttribute<?>[0];
        return new FileAttribute<?>[]{PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(mode))};
    }

    private static void writeNew(Path path, byte[] bytes) throws IOException {
        var options = Set.of(StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW);
        try (var channel = Files.newByteChannel(path, options, ownerOnly(path, "rw-------"))) {
            var data = ByteBuffer.wrap(bytes);
            while (data.hasRemaining()) channel.write(data);
        }
    }

    static void write(Path root, IncidentLog.Capture capture, Build build) throws IOException {
        var directories = ownerOnly(root, "rwx------");
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(root, directories);
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe incident folder");
        try (var bundles = Files.list(root)) {
            if (bundles.limit(MAX_BUNDLES).count() >= MAX_BUNDLES) throw new IOException("Incident folder full");
        }
        // Creating a new directory fails closed on ID collision. A missing manifest means incomplete.
        Path dir = Files.createDirectory(root.resolve(capture.incident()), directories);
        var lines = new StringBuilder();
        var timeline = new StringBuilder("Incident " + capture.incident() + " · " + build.profile
                + "\nServer ticks. Client ticks are independent. Gaps " + capture.gaps() + "\n");
        for (var event : capture.events()) {
            JsonObject row = JSON.toJsonTree(event).getAsJsonObject();
            row.addProperty("schema", 1);
            row.addProperty("session_id", capture.session());
            row.addProperty("incident_id", capture.incident());
            row.addProperty("side", "server");
            lines.append(JSON.toJson(row)).append('\n');
            timeline.append(event.tick()).append(" #").append(event.seq()).append(' ')
                    .append(event.kind()).append(' ').append(event.outcome());
            var evidence = event.evidence();
            if (evidence.recipe() != null) timeline.append(' ').append(evidence.recipe());
            if (evidence.client_tick() != null) timeline.append(" (client tick ").append(evidence.client_tick()).append(')');
            var state = evidence.state();
            if (state != null) {
                timeline.append(" · ").append(state.rpm()).append(" RPM · in ").append(state.in())
                        .append(" · out ").append(state.out()).append(" · player ").append(state.player())
                        .append(" · drops ").append(state.drops());
            }
            timeline.append('\n');
        }
        byte[] bytes = lines.toString().getBytes(StandardCharsets.UTF_8);
        writeNew(dir.resolve("events.jsonl"), bytes);
        writeNew(dir.resolve("timeline.txt"), timeline.toString().getBytes(StandardCharsets.UTF_8));
        JsonObject manifest = manifest(capture, build);
        manifest.addProperty("events_sha256", HexFormat.of().formatHex(sha256().digest(bytes)));
        manifest.addProperty("coppermine_sha256", jarDigest(build.jar));
        manifest.addProperty("saved_at", Instant.now().toString());
        var staging = dir.resolve("manifest.part");
        writeNew(staging, (JSON.toJson(manifest) + "\n").getBytes(StandardCharsets.UTF_8));
        Files.move(staging, dir.resolve("manifest.json"));
    }

    static JsonObject manifest(IncidentLog.Capture capture, Build build) {
        var report = new JsonObject();
        report.addProperty("schema", 1);
        report.addProperty("incident_id", capture.incident());
        report.addProperty("session_id", capture.session());
        report.addProperty("records", capture.events().size());
        report.addProperty("profile", build.profile);
        report.addProperty("minecraft", build.minecraft);
        report.addProperty("neoforge", build.neoforge);
        report.addProperty("coppermine", build.coppermine);
        report.addProperty("create", build.create);
        report.addProperty("allow_square_compaction", build.squareCompaction);
        report.addProperty("press_facing", build.pressFacing);
        report.addProperty("partial", !capture.gaps().isEmpty());
        report.add("gaps", JSON.toJsonTree(capture.gaps()));
        var times = capture.timings().clone();
        Arrays.sort(times);
        report.addProperty("server_samples", times.length);
        for (int p : new int[]{50, 95, 99, 100}) {
            String key = p == 100 ? "sample_max_ns" : "sample_p" + p + "_ns";
            report.addProperty(key, times.length == 0 ? 0 : times[(times.length * p - 1) / 100]);
        }
        return report;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String jarDigest(Path jar) throws IOException {
        if (!Files.isRegularFile(jar)) return "unavailable";
        var digest = sha256();
        try (var in = Files.newInputStream(jar)) {
            byte[] buffer = new byte[32768];
            for (int n; (n = in.read(buffer)) >= 0;) digest.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
