package dev.mycraft.copperline;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import java.util.*;

final class Journal {
    private Journal() {}
    static final String MARK="mycraft_copperline_folio";
    static boolean isFolio(ItemStack s) {
        return s.is(Items.WRITTEN_BOOK) && s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(MARK);
    }
    static String pitches(int[] n) {
        StringJoiner j=new StringJoiner(" / ");for(int v:n)j.add(v<0?"missing":String.valueOf(v));return j.toString();
    }
    static String service(ServerPlayer p) {
        var d=Copperline.data(p);
        String line;
        if (!d.contains(Copperline.HOME)) line="Choose a home address. Crouch-use copper on a barrel topped by an upright lightning rod.";
        else if (!d.contains(Copperline.FIELD)) line="Home is signed. Sign a second barrel and upright rod at least 96 horizontal blocks away.";
        else if (!Copperline.has(p,Copperline.AGE)) line="Both addresses are signed. The barrels still store items separately. Witness four stone reaching the kiln chest to open Resonance.";
        else if (!Copperline.has(p,Copperline.PRESS)) line="Both addresses are signed. Freight is closed. Leave a copper sheet on the depot under a turning press. Crouch-use a copper ingot or an Omni-Tool on the depot.";
        else if (!d.getBoolean("attuned")) line="Freight is closed. Tune the three note blocks at home, then crouch-use a copper sheet on the home barrel.";
        else if (!Copperline.has(p,Copperline.DELIVERY)) line="Freight is open. Put cargo in either barrel and crouch-use one redstone dust there. Up to eight items from the first occupied slot go to the other end.";
        else if (!Copperline.has(p,Copperline.RETURN_FREIGHT)) {
            String reverse=switch(d.getString("firstDirection")) {
                case Copperline.HOME -> " from the field barrel to home";
                case Copperline.FIELD -> " from the home barrel to the field";
                default -> " in the opposite direction";
            };
            line="Freight is open. To open passenger service, send a return load"+reverse+" using one redstone dust.";
        } else line="Freight and passenger service are open. Crouch-use redstone dust to send cargo or one sheet of paper to ride.";
        return line;
    }
    static String status(ServerPlayer p) {
        var d=Copperline.data(p);
        String line=service(p);
        if(d.contains("batch"))line+=" Kiln witness active.";
        if(!d.getBoolean("attuned")&&Copperline.has(p,Copperline.PRESS)&&Copperline.inSiteWorld(p,d,"home") &&
            p.blockPosition().closerThan(Copperline.site(d,"home"),12))
            line+=" North row (W–E): "+pitches(Copperline.notes(p.serverLevel(),Copperline.site(d,"home")))+".";
        return line;
    }
    static String stationStatus(ServerPlayer p,String here) {
        var d=Copperline.data(p);
        String there=here.equals(Copperline.HOME)?Copperline.FIELD:Copperline.HOME;
        String line=Copperline.label(d,here)+(d.contains(there)?" → "+Copperline.label(d,there):"")+". "+status(p);
        if(Copperline.inSiteWorld(p,d,there)&&d.getBoolean("attuned")&&!Postmark.loaded(p.serverLevel(),Copperline.site(d,there)))
            line+=" The far chunk is unloaded. Use the FTB map (M, then C) to claim and force-load the station chunk.";
        return line;
    }
    static void page(List<Filterable<Component>> pages,String title,String body) {
        // Player data such as custom cargo names can be long. Keep pages comfortably within vanilla's book viewport.
        StringBuilder b=new StringBuilder(title+"\n\n");int limit=175;
        for(String word:body.split("\\s+")){
            if(b.length()+word.length()+1>limit){pages.add(Filterable.passThrough(Component.literal(b.toString().stripTrailing())));b.setLength(0);}
            b.append(word.length()>45?word.substring(0,44)+"…":word).append(' ');
        }
        if(!b.isEmpty())pages.add(Filterable.passThrough(Component.literal(b.toString().stripTrailing())));
    }
    static WrittenBookContent content(ServerPlayer p) {
        var d=Copperline.data(p);var pages=new ArrayList<Filterable<Component>>();
        page(pages,"THE COPPERLINE","Ada Pike • field copy. Two addresses left blank. “If the far end can answer, the line is still there.” Press E. Open the quest book to I · Fieldwork.");
        page(pages,"AT THE WORKSHOP","Open “Your first Project Table” in Fieldwork. Set out a torch recipe and pin it. When you return from a shift, the next batch is already laid out.");
        page(pages,"HOW TO READ THE LINE","Crouch and use a copper ingot or a working Omni-Tool on a furnace, station barrel or press depot to inspect it. Both are kept. Ordinary use still opens containers.");
        if(d.contains(Copperline.HOME)||d.contains(Copperline.FIELD))page(pages,"STATION SERVICE",service(p));
        var res=p.server.getResourceManager().getResource(Copperline.id("copperline/journal.json"));
        if(res.isPresent())try(var reader=res.get().openAsReader()){
            for(var json:JsonParser.parseReader(reader).getAsJsonArray()){
                var entry=json.getAsJsonObject();boolean visible=true;
                for(var req:entry.getAsJsonArray("requires")){
                    var id=net.minecraft.resources.ResourceLocation.parse(req.getAsString());
                    var a=p.server.getAdvancements().get(id);
                    visible &= a!=null && p.getAdvancements().getOrStartProgress(a).isDone();
                }
                if(visible) {
                    String body=entry.get("text").getAsString();
                    if (entry.get("id").getAsString().equals("assay.quarry_postage") && d.contains(Copperline.QUARRY_MANIFEST))
                        body+=" "+d.getString(Copperline.QUARRY_MANIFEST);
                    page(pages,entry.get("title").getAsString(),body);
                }
            }
        }catch(Exception ex){LogUtils.getLogger().warn("Cannot read the Copperline journal entries",ex);}
        Postmark.appendPages(p,pages);
        for(String k:List.of("home","field"))if(d.contains(k)){
            BlockPos pos=Copperline.site(d,k);
            page(pages,k.equals("home")?"HOME REGISTER":"FIELD REGISTER",Copperline.label(d,k)+" · "+Copperline.worldName(Copperline.siteDimension(d,k))+" · "+d.getString(k+"Biome")+". Recorded at "+Copperline.coords(pos)+". The place you chose can be found again without a map marker.");
        }
        if(d.contains("home")&&d.contains("field")){
            var h=Copperline.site(d,"home");var f=Copperline.site(d,"field");
            int dx=f.getX()-h.getX(), dz=f.getZ()-h.getZ();
            page(pages,"ROUTE SKETCH","Home to field: "+Math.abs(dx)+(dx<0?" west":" east")+", "+Math.abs(dz)+(dz<0?" north":" south")+". Straight-line distance "+Math.round(Math.hypot(dx,dz))+" blocks. The safe path is yours to find.");
        }
        if(d.contains("firstCargo"))page(pages,"FIRST POSTMARK",d.getString("firstCargo")+" travelled from "+d.getString("firstFrom")+" to "+d.getString("firstTo")+" at "+Copperline.coords(BlockPos.of(d.getLong("firstDestination")))+". "+firstCargoLine(d.getString("firstCargoKind")));
        if(d.getInt("trips")>0)page(pages,"FREIGHT RECEIPT","Last received at "+d.getString("arrival")+": "+d.getString("cargo")+". Successful dispatches: "+d.getInt("trips")+". That fourth note was the receiver answering.");
        if(d.getInt("rides")>0)page(pages,"PASSENGER REGISTER","Last arrival at "+d.getString("lastPassengerArrival")+" · "+Copperline.coords(BlockPos.of(d.getLong("lastPassengerSite")))+". Journeys taken: "+d.getInt("rides")+".");
        StationEntry.appendPages(p,pages);
        page(pages,"LOOSE LEAF","/copperline status shows the next operation. /copperline journal restores a lost copy.");
        page(pages,"STATION LABELS","Stand by a station to name it with /copperline name home NAME or /copperline name field NAME. Use /copperline release home or field at its spot to relocate it.");
        return new WrittenBookContent(Filterable.passThrough("The Copperline"),"Ada Pike",0,pages,true);
    }
    static String firstCargoLine(String kind) {
        return switch(kind){
            case "light" -> "Light, on the very first ticket. Ada drew a little flame beside that column.";
            case "provisions" -> "Provisions on the first ticket. There is a crumb pressed into Ada’s copy.";
            case "building" -> "Building stock on the first ticket. Ada ruled the margin like the outline of a window.";
            default -> "Ada left two blank addresses because the next keeper would choose where the line went.";
        };
    }
    static void issue(ServerPlayer p) {
        var inventory=p.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++)if(isFolio(inventory.getItem(i))){refresh(p);Copperline.say(p,"Your Copperline folio is up to date.");return;}
        ItemStack s=new ItemStack(Items.WRITTEN_BOOK);var tag=new CompoundTag();tag.putBoolean(MARK,true);
        s.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        s.set(DataComponents.WRITTEN_BOOK_CONTENT,content(p));
        // A full inventory should never throw a book on the ground or grant an endless stream of drops.
        if(inventory.add(s)){Copperline.data(p).putBoolean("issued",true);p.inventoryMenu.broadcastChanges();}
        else Copperline.say(p,"Make one inventory slot available, then use /copperline journal.");
    }
    static void refresh(ServerPlayer p) {
        WrittenBookContent c=null;var inv=p.getInventory();for(int i=0;i<inv.getContainerSize();i++){
            var s=inv.getItem(i);if(isFolio(s)){if(c==null)c=content(p);s.set(DataComponents.WRITTEN_BOOK_CONTENT,c);}
        }
        if(c!=null){inv.setChanged();p.inventoryMenu.broadcastChanges();}
    }
}
