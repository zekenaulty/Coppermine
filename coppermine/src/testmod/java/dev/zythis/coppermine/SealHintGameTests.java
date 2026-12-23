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

    /** The Fired Carbon Pellet's filter hint (#399): last on the pellet, not on the unfired one, and the same in the lang file. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theFiredPelletTellsPlayersToFilterForDiamond(GameTestHelper h) throws Exception {
        for (var name : java.util.List.of("carbon_pellet", "fired_carbon_pellet")) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id(name));
            var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
            item.appendHoverText(new net.minecraft.world.item.ItemStack(item), net.minecraft.world.item.Item.TooltipContext.EMPTY, lines,
                    net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            boolean last = !lines.isEmpty() && lines.getLast().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(AssayContent.DIAMOND_FILTER_KEY) && AssayContent.DIAMOND_FILTER.equals(t.getFallback());
            h.assertTrue(last == name.equals("fired_carbon_pellet"), name + (last ? " shows" : " lacks") + " the Diamond filter hint");
        }
        try (var in = SealHintGameTests.class.getResourceAsStream("/assets/coppermine/lang/en_us.json")) {
            h.assertTrue(in != null, "the English lang file is not on the classpath");
            var lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            h.assertTrue(lang.has(AssayContent.DIAMOND_FILTER_KEY)
                    && lang.get(AssayContent.DIAMOND_FILTER_KEY).getAsString().equals(AssayContent.DIAMOND_FILTER),
                    "the lang file's Diamond filter hint differs from the tooltip's fallback");
        }
        h.succeed();
    }
}
