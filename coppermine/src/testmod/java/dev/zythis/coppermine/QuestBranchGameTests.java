package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.events.common.TickEvent;
import dev.ftb.mods.ftbquests.util.FTBQuestsInventoryListener;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.CommissionRewardGameTests.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class QuestBranchGameTests {
    @GameTest(template="test_room",timeoutTicks=180)
    public static void independentRoutesKeepRealConvergence(GameTestHelper h) {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"BranchReader"));
        login(p);
        var data=team(p);
        for (String key:List.of("homestead.compost","homestead.spring","toolmaking.assembly_golem",
                "toolmaking.clockwork_shotgun","power_line.dynamo","power_line.banked","power_line.power_plant",
                "end_journey.wild_gate","end_journey.eye_supply","end_journey.entered")) {
            var card=quest(key);
            h.assertTrue(card.isVisible(data)&&data.canStartTasks(card),"hidden independent route "+key);
        }
        for (String key:List.of("toolmaking.mixer_golem","toolmaking.press_golem","toolmaking.artisan_golem",
                "power_line.more_cells","power_line.concentrated","end_journey.returned")) {
            h.assertTrue(!data.canStartTasks(quest(key)),"missing prerequisite on "+key);
        }

        // Supply task inputs directly to isolate the loaded quest book from recipes and world generation.
        p.getInventory().setItem(9,new ItemStack(FlintlockContent.SHOTGUN.get()));
        FTBQuestsInventoryListener.detect(p,ItemStack.EMPTY,0L);
        Copperline.record(p,"quarry/solar_kindled");
        Copperline.record(p,"journey/entered");
        Copperline.record(p,"quarry/made_gardener_golem");
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.startSequence().thenWaitUntil(()->h.assertTrue(
                data.isCompleted(quest("toolmaking.clockwork_shotgun"))&&data.isCompleted(quest("quarryworks.solar_foundry"))
                &&data.isCompleted(quest("toolmaking.golemwork"))&&data.isCompleted(quest("end_journey.entered")),
                "waiting for FTB to register four independent starters"))
        .thenExecute(()->{
            h.assertTrue(!data.isCompleted(quest("toolmaking.flintlock")),"shotgun credited the pistol");
            h.assertTrue(data.canStartTasks(quest("toolmaking.mixer_golem"))&&data.canStartTasks(quest("toolmaking.press_golem"))
                    &&!data.canStartTasks(quest("toolmaking.artisan_golem")),"worker branches or Artisan gate incorrect");
            h.assertTrue(data.canStartTasks(quest("power_line.more_cells"))&&!data.canStartTasks(quest("power_line.concentrated")),
                    "foundry alone should open reinforced batteries but leave concentrated solar locked");
            h.assertTrue(data.canStartTasks(quest("end_journey.returned"))&&!data.isCompleted(quest("end_journey.dragon")),
                    "return through a shared portal still needs a personal dragon kill");
            p.getInventory().setItem(10,new ItemStack(PowerContent.SOLAR_GENERATORS.getFirst().get()));
            FTBQuestsInventoryListener.detect(p,ItemStack.EMPTY,0L);
        }).thenWaitUntil(()->h.assertTrue(data.isCompleted(quest("power_line.sun_cell"))
                &&data.canStartTasks(quest("power_line.concentrated")),"base generator plus foundry failed to open concentrated solar"))
        .thenSucceed();
    }
}
