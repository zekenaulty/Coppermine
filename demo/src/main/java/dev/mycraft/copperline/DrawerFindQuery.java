package dev.mycraft.copperline;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import java.util.Locale;

/** Queries only information the player's local item registry, tags and real stack already expose. */
public final class DrawerFindQuery {
    private final String[] terms;
    public DrawerFindQuery(String text){
        String value=text.strip().toLowerCase(Locale.ROOT);
        terms=value.isEmpty()?new String[0]:value.split("\\s+");
    }
    public boolean matches(ItemStack item){
        if(item.isEmpty()||terms.length==0)return false;
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        String names=null;
        for(String term:terms){
            if(term.startsWith("@")){
                if(term.length()==1||!id.getNamespace().startsWith(term.substring(1)))return false;
            } else if(term.startsWith("#")){
                String tag=term.substring(1);
                if(tag.isEmpty()||item.getTags().noneMatch(t->matchesKey(t.location(),tag)))return false;
            } else if(term.startsWith("%")){
                String component=term.substring(1);
                if(component.isEmpty()||item.getComponents().keySet().stream()
                        .map(BuiltInRegistries.DATA_COMPONENT_TYPE::getKey)
                        .noneMatch(idKey->idKey!=null&&matchesKey(idKey,component)))return false;
            } else {
                if(names==null)names=(item.getHoverName().getString()+" "+item.getItem().getDescription().getString()+" "+id).toLowerCase(Locale.ROOT);
                if(!names.contains(term))return false;
            }
        }
        return true;
    }
    private static boolean matchesKey(net.minecraft.resources.ResourceLocation id,String query){
        return (query.indexOf(':')>=0?id.toString():id.getPath()).startsWith(query);
    }
}
