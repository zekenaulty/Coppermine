package qa.pickup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Properties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = "pickuptrial", dist = Dist.DEDICATED_SERVER)
public final class Fixture {
    private static boolean enabled;

    public Fixture() throws IOException {
        Path dir = Path.of("").toRealPath();
        if (!dir.endsWith("runs/qa-server-f250s")
                || !Files.isRegularFile(dir.resolve(".mcbotty-disposable"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(dir.resolve(".pickup775"), LinkOption.NOFOLLOW_LINKS)) return;
        var props = new Properties();
        try (var stream = Files.newInputStream(dir.resolve("server.properties"))) { props.load(stream); }
        enabled = "127.0.0.1".equals(props.getProperty("server-ip")) && "484".equals(props.getProperty("level-seed"))
            && "false".equals(props.getProperty("online-mode")) && "world".equals(props.getProperty("level-name"));
        if (enabled) System.out.println("PICKUP775 ready");
    }

    public static boolean active() { return enabled; }
}
