package dev.zythis.coppermine.mixin.client;

import dev.ftb.mods.ftblibrary.ui.BlankPanel;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.TextField;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.util.TextUtils;
import dev.zythis.coppermine.client.LiveQuestCard;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Join FTB's scroll layout without changing description indices, editing, payouts or hidden cards. */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.client.gui.quests.ViewQuestPanel", remap = false)
abstract class QuestGlancePanelMixin {
    @Shadow private Quest quest;
    @Shadow private BlankPanel panelText;
    @Shadow private int getCurrentPage() { throw new AssertionError(); }
    @Unique private LiveQuestCard coppermine$card;
    @Unique private Component coppermine$shown;
    @Unique private int coppermine$ticks;
    @Unique private TextField coppermine$field;

    @Inject(method = "setViewedQuest", at = @At("HEAD"))
    private void coppermine$change(Quest next, CallbackInfo ci) {
        if (quest != next) {
            coppermine$card = null;
            coppermine$shown = null;
        }
    }

    @Inject(method = "addDescriptionText", at = @At("HEAD"))
    private void coppermine$summary(boolean editing, Component subtitle, CallbackInfo ci) {
        coppermine$shown = null;
        coppermine$field = null;
        if (editing) return;
        if (coppermine$card == null) coppermine$card = new LiveQuestCard();
        coppermine$shown = coppermine$card.read(quest);
        if (coppermine$shown == null) return;
        var field = new TextField(panelText).setMaxWidth(panelText.width).setSpacing(9).setText(coppermine$shown);
        field.setWidth(panelText.width);
        panelText.add(field);
        coppermine$field = field;
    }

    /** The first page opens with the card's Do line. Progress reads as its answer, so it goes right below (#905). */
    @Inject(method = "addDescriptionText", at = @At("TAIL"))
    private void coppermine$belowDo(boolean editing, Component subtitle, CallbackInfo ci) {
        if (coppermine$field == null || getCurrentPage() != 0) return;
        var widgets = panelText.getWidgets();
        int doLine = widgets.indexOf(coppermine$field) + (TextUtils.isComponentEmpty(subtitle) ? 1 : 2);
        if (doLine >= widgets.size() || !(widgets.get(doLine) instanceof TextField)) return;
        widgets.remove(coppermine$field);
        widgets.add(doLine, coppermine$field);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void coppermine$update(CallbackInfo ci) {
        if (quest == null || coppermine$shown == null || ++coppermine$ticks % 4 != 0) return;
        if (!coppermine$shown.equals(coppermine$card.read(quest))) ((Panel) (Object) this).refreshWidgets();
    }
}
