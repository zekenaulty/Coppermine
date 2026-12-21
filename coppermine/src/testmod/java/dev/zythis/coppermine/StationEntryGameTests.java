package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class StationEntryGameTests {
    @GameTest(template="test_room", timeoutTicks=100)
    public static void keeperWritesAtOwnStation(GameTestHelper h) throws Exception {
        var level=h.getLevel();
        var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"KeeperPage"));
        h.assertTrue(Journal.content(p).pages().get(0).raw().getString().endsWith("I · Fieldwork."),
                "The opening quest-book direction was split across pages");
        var at=h.absolutePos(new BlockPos(3,2,3));
        CopperlineGameTests.station(level,at);
        CopperlineGameTests.use(p,at,Items.COPPER_INGOT,1);
        var dispatcher=level.getServer().getCommands().getDispatcher();
        var sender=p.createCommandSourceStack().withPermission(0);
        h.assertTrue(dispatcher.execute("coppermine entry Before the first run",sender)==0,"wrote before making a delivery");
        // Only this isolated command test supplies the prerequisite. The full route test earns it in play.
        Copperline.record(p,Copperline.DELIVERY);
        p.setPos(at.getX()+12,at.getY(),at.getZ());
        h.assertTrue(dispatcher.execute("coppermine entry Too far",p.createCommandSourceStack().withPermission(0))==0,"wrote remotely");
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1);
        h.assertTrue(dispatcher.execute("coppermine entry Lamps for the night shift",p.createCommandSourceStack().withPermission(0))==1,"ordinary player could not sign");
        h.assertTrue(dispatcher.execute("coppermine entry The lamps made it",p.createCommandSourceStack().withPermission(0))==1,"could not revise own entry");
        var pages=Journal.content(p).pages().stream().map(page->page.raw().getString()).toList();
        h.assertTrue(pages.stream().anyMatch(s->s.contains("The lamps made it") && s.contains(Copperline.coords(at))),"no signed page for the real site");
        h.assertTrue(pages.stream().noneMatch(s->s.contains("Lamps for the night shift")),"revisions left two entries");
        h.assertTrue(StationEntry.write(p,"A".repeat(121))==0,"oversized note accepted");
        var other=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"GuestPage"));
        h.assertTrue(Journal.content(other).pages().stream().noneMatch(page->page.raw().getString().contains("The lamps made it")),"other player's folio inherited this page");
        h.succeed();
    }
}

