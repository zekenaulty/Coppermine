package dev.zythis.coppermine;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A knot belongs to one physical cord. Measurements require only the two coordinates. */
@EventBusSubscriber(modid="coppermine")
public final class SurveyCordItem extends Item {
    static final String MARK="coppermine:survey_knot", MEASURE_ROUTE="field/measure_route";
    public SurveyCordItem(Item.Properties properties) { super(properties.stacksTo(1)); }

    record Knot(String dimension, BlockPos pos) {}
    record Span(double horizontal, int rise, boolean enough) {}
    static Knot knot(ItemStack cord) {
        var mark=cord.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(MARK);
        if (!mark.contains("pos",Tag.TAG_LONG) || mark.getString("dimension").isBlank()) return null;
        return new Knot(mark.getString("dimension"),BlockPos.of(mark.getLong("pos")));
    }
    static Span span(BlockPos from,BlockPos to) {
        long x=(long)to.getX()-from.getX(), z=(long)to.getZ()-from.getZ();
        return new Span(Math.hypot(x,z),to.getY()-from.getY(),x*x+z*z>=96L*96);
    }
    static String readout(Span span) {
        String unit=Math.abs(span.rise)==1?" block":" blocks";
        String height=span.rise>0?"+"+span.rise+unit+" up":span.rise<0?span.rise+unit+" down":"level (0 blocks)";
        String spacing=span.enough?"This clears the 96-block station spacing.":"This is short of the 96-block station spacing.";
        return String.format(Locale.ROOT,"%.2f blocks horizontally, %s. %s",span.horizontal,height,spacing);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void click(PlayerInteractEvent.RightClickBlock e) {
        var held=e.getItemStack();
        boolean attached=OmniTool.is(held)&&OmniTool.mode(held)==OmniTool.Mode.SURVEY_CORD
                &&!OmniWrench.ctrlDown(e.getEntity())&&OmniAttachments.has(held,OmniAttachments.Type.SURVEY_CORD);
        if (!(held.getItem() instanceof SurveyCordItem)&&!attached) return;
        // Resolve the tool before vanilla uses the clicked block. A lever must stay put and a barrel must stay closed.
        // Respect prior block/item denial as well as normal cancellations (this listener does not receive cancelled events).
        InteractionResult result=InteractionResult.FAIL;
        if (e.getUseBlock()!=TriState.FALSE && e.getUseItem()!=TriState.FALSE && !e.getEntity().isSpectator()) {
            if (e.getLevel().isClientSide) result=InteractionResult.SUCCESS;
            else if (e.getEntity() instanceof ServerPlayer player && (attached
                    ? OmniAttachments.measure(player,held,e.getPos(),e.getHand())
                    : survey(player,held,e.getPos(),e.getHand()))) result=InteractionResult.CONSUME;
        }
        e.setCancellationResult(result);
        e.setCanceled(true);
    }
    /** Both the standalone cord and its installed copy use the same permission checks and saved knot. */
    static boolean survey(ServerPlayer p,ItemStack cord,BlockPos to,InteractionHand hand) {
        var level=p.serverLevel();
        if (!p.isAlive() || !p.canInteractWithBlock(to,0) || level.isOutsideBuildHeight(to)
                || !level.getWorldBorder().isWithinBounds(to) || !Postmark.loaded(level,to)
                || !Copperline.canUse(p,to,hand) || level.isEmptyBlock(to)) return false;
        String dimension=level.dimension().location().toString();
        var from=knot(cord);
        if (from==null || p.isShiftKeyDown()) {
            var mark=new CompoundTag();
            mark.putString("dimension",dimension); mark.putLong("pos",to.asLong());
            CustomData.update(DataComponents.CUSTOM_DATA,cord,t->t.put(MARK,mark));
            p.getInventory().setChanged();
            Copperline.say(p,"First knot tied at "+Copperline.coords(to)+". Use the cord on another block to measure from here.");
            return true;
        }
        if (!from.dimension.equals(dimension)) {
            Copperline.say(p,"Your first knot is in "+from.dimension+". Return there to measure, or crouch-use a block here to retie it.");
            return true;
        }
        Span measured=span(from.pos,to);
        Copperline.say(p,readout(measured));
        if (measured.enough && !Copperline.has(p,MEASURE_ROUTE)) Copperline.record(p,MEASURE_ROUTE);
        return true;
    }
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        var mark=knot(stack);
        if (mark!=null) lines.add(Component.literal("First knot at "+Copperline.coords(mark.pos)+" in "+mark.dimension).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(mark==null?"Use on a block to tie the first knot.":"Use on a block to measure. Crouch-use to retie.").withStyle(ChatFormatting.GRAY));
    }
}
