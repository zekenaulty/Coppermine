package dev.mycraft.copperline;

import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.Optional;

@EventBusSubscriber(modid = "mycraft")
public final class SurveyCompass extends CompassItem {
    enum Mode {
        POSTMARK("Postmarks", null), LANDFORM("Landforms and caverns", ExplorationSites.Type.LANDFORM),
        VILLAGE("Villages", ExplorationSites.Type.VILLAGE), DUNGEON("Vaults", ExplorationSites.Type.DUNGEON);
        final String title;
        final ExplorationSites.Type type;
        Mode(String title, ExplorationSites.Type type) { this.title = title; this.type = type; }
    }
    SurveyCompass() { super(new Properties().stacksTo(1)); }
    @Override public String getDescriptionId(ItemStack stack) { return getDescriptionId(); }
    static Mode mode(ItemStack stack) {
        String stored = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("SurveyMode");
        for (Mode mode : Mode.values()) if (mode.name().equals(stored)) return mode;
        return Mode.POSTMARK;
    }
    static boolean canReadPostmarks(ItemStack stack) { return stack.is(Items.COMPASS) || stack.is(ExpeditionContent.COMPASS.get()); }
    @Override public InteractionResult useOn(UseOnContext ctx) { return InteractionResult.PASS; }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            Mode selected = mode(stack);
            if (p.isShiftKeyDown()) {
                selected = Mode.values()[(selected.ordinal()+1) % Mode.values().length];
                String stored = selected.name();
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("SurveyMode", stored));
                stack.remove(DataComponents.LODESTONE_TRACKER);
            }
            if (selected == Mode.POSTMARK) {
                p.displayClientMessage(Component.literal("Postmarks · Crouch-use copper ore, amethyst or a signed station. Crouch-use the air to change mode."), true);
            } else {
                var at = p.blockPosition();
                var target = ExplorationSites.nearest(p.serverLevel(), at, selected.type);
                if (target.isPresent()) {
                    var site = target.get();
                    stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(world.dimension(),site)), false));
                    long distance = Math.round(Math.hypot((double)site.getX()-at.getX(), (double)site.getZ()-at.getZ()));
                    String depth = ExplorationSkill.rank(ExplorationSkill.atlas(p).getLong("Charted")) > 0
                            || !EquipmentContent.accessory(p,EquipmentContent.LENS.get()).isEmpty() ? " · elevation " + site.getY() : "";
                    p.displayClientMessage(Component.literal(selected.title + " · " + distance + " blocks" + depth), true);
                } else {
                    stack.remove(DataComponents.LODESTONE_TRACKER);
                    p.displayClientMessage(Component.literal(selected.title + " · No charted bearing from here."), true);
                }
            }
            p.getCooldowns().addCooldown(this, 8);
        }
        return InteractionResultHolder.sidedSuccess(stack,world.isClientSide);
    }

    /** Earlier rewards were named vanilla compasses. Calibrate one on first use after the survey lesson. */
    @SubscribeEvent static void legacyUse(PlayerInteractEvent.RightClickItem e) {
        ItemStack stack = e.getItemStack();
        if (!stack.is(Items.COMPASS) || !stack.has(DataComponents.CUSTOM_NAME)
                || !"Ada’s Survey Compass".equals(stack.getHoverName().getString())
                || !(e.getEntity() instanceof ServerPlayer p) || !IntegrationPlan.Mastery.SURVEY.in(IntegrationPlan.Mastery.earned(p))) return;
        ItemStack compass = stack.transmuteCopy(ExpeditionContent.COMPASS.get(), 1);
        if (stack.getCount() > 1) {
            var rest = stack.copyWithCount(stack.getCount()-1);
            p.setItemInHand(e.getHand(), compass);
            if (!p.getInventory().add(rest)) p.drop(rest,false);
        } else p.setItemInHand(e.getHand(), compass);
        compass.use(p.level(),p,e.getHand());
        e.setCancellationResult(InteractionResult.CONSUME);
        e.setCanceled(true);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.literal("Mode · " + mode(stack).title).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.mycraft.survey_compass.hint").withStyle(ChatFormatting.GRAY));
    }
}
