package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The physical weave at the rolls. The blockstate mirrors the installed item for rendering. */
public enum RefineryMesh implements StringRepresentable {
    NONE("none",0), FIBER("fiber",1), COPPER("copper",3), BRASS("brass",4), IRON("iron",2),
    GOLD("gold",5), DIAMOND("diamond",6), NETHERITE("netherite",7);
    /** One refinery slot per weave, in this order (new weaves are appended so saved slots keep their place). */
    public static final int SLOTS=values().length-1;

    private final String id;
    private final int tier;
    RefineryMesh(String id,int tier){this.id=id;this.tier=tier;}
    public String getSerializedName(){return id;}
    /** Progression is independent of the original, persisted bay order. */
    public int tier(){return tier;}
    public static RefineryMesh of(ItemStack stack){
        return stack.getItem() instanceof MeshItem part ? part.kind : NONE;
    }
    public ItemStack sample(){
        return switch(this){
            case FIBER -> new ItemStack(RefinerContent.FIBER_MESH.get());
            case COPPER -> new ItemStack(RefinerContent.COPPER_MESH.get());
            case BRASS -> new ItemStack(RefinerContent.BRASS_MESH.get());
            case IRON -> new ItemStack(RefinerContent.IRON_MESH.get());
            case GOLD -> new ItemStack(RefinerContent.GOLD_MESH.get());
            case DIAMOND -> new ItemStack(RefinerContent.DIAMOND_MESH.get());
            case NETHERITE -> new ItemStack(RefinerContent.NETHERITE_MESH.get());
            default -> ItemStack.EMPTY;
        };
    }
    /** The weave that belongs in refinery slot {@code slot}. */
    public static RefineryMesh forSlot(int slot){return values()[slot+1];}
    public String label(){return Character.toUpperCase(id.charAt(0))+id.substring(1);}
    static RefineryMesh fromName(String id){
        for(var kind:values())if(kind.id.equals(id))return kind;
        return NONE;
    }
    public static final class MeshItem extends Item {
        private final RefineryMesh kind;
        MeshItem(RefineryMesh kind){super(kind==NETHERITE?new Item.Properties().stacksTo(1).fireResistant():new Item.Properties().stacksTo(1));this.kind=kind;}
        @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand){
            return HandSifting.use(level,player,hand);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){
            super.appendHoverText(stack,context,lines,flags);
            lines.add(Component.translatable(getDescriptionId()+".hint"));
            lines.add(Component.translatable("item.coppermine.mesh.hand_hint"));
        }
    }
}
