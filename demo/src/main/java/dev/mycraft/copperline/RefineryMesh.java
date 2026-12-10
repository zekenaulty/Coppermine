package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The physical weave at the rolls. The blockstate mirrors the installed item for rendering. */
public enum RefineryMesh implements StringRepresentable {
    NONE("none"), FIBER("fiber"), COPPER("copper"), BRASS("brass");

    private final String id;
    RefineryMesh(String id){this.id=id;}
    public String getSerializedName(){return id;}
    public static RefineryMesh of(ItemStack stack){
        return stack.getItem() instanceof MeshItem part ? part.kind : NONE;
    }
    ItemStack sample(){
        return switch(this){
            case FIBER -> new ItemStack(RefinerContent.FIBER_MESH.get());
            case COPPER -> new ItemStack(RefinerContent.COPPER_MESH.get());
            case BRASS -> new ItemStack(RefinerContent.BRASS_MESH.get());
            default -> ItemStack.EMPTY;
        };
    }
    static RefineryMesh fromName(String id){
        for(var kind:values())if(kind.id.equals(id))return kind;
        return NONE;
    }
    public static final class MeshItem extends Item {
        private final RefineryMesh kind;
        MeshItem(RefineryMesh kind){super(new Item.Properties().stacksTo(1));this.kind=kind;}
        @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand){
            return kind==FIBER?HandSifting.use(level,player,hand):super.use(level,player,hand);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){
            super.appendHoverText(stack,context,lines,flags);
            lines.add(Component.translatable(getDescriptionId()+".hint"));
        }
    }
}
