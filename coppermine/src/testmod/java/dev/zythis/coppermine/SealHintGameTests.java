package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Ceramic Seal's basin-loading hint (#399): on the seal in every mode, on no other part, and the same in the lang file. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SealHintGameTests {
    private static boolean hasHint(java.util.List<net.minecraft.network.chat.Component> lines) {
        return lines.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents t
                && t.getKey().equals(IndustrialParts.SEAL_LOADING_KEY) && IndustrialParts.SEAL_LOADING.equals(t.getFallback()));
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theSealTellsPlayersHowToLoadTheBasin(GameTestHelper h) throws Exception {
        for (var profile : IndustrialProfile.values()) {
            for (var name : IndustrialParts.NAMES) {
                boolean shown = hasHint(IndustrialParts.hoverLines(name, profile));
                h.assertTrue(shown == name.equals("ceramic_seal"), name + " on " + profile.id() + (shown ? " shows" : " lacks") + " the basin hint");
            }
        }
        try (var in = SealHintGameTests.class.getResourceAsStream("/assets/coppermine/lang/en_us.json")) {
            h.assertTrue(in != null, "the English lang file is not on the classpath");
            var lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            h.assertTrue(lang.has(IndustrialParts.SEAL_LOADING_KEY)
                    && lang.get(IndustrialParts.SEAL_LOADING_KEY).getAsString().equals(IndustrialParts.SEAL_LOADING),
                    "the lang file's basin hint differs from the tooltip's fallback");
        }
        h.succeed();
    }
}
