package dev.zythis.coppermine.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import dev.zythis.coppermine.EquipmentProgress;
import dev.zythis.coppermine.Metalwork;
import dev.zythis.coppermine.ToolmakingMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Anonymous, bounded, observational. Runs only on this dedicated fixture's client thread. */
public final class Arrival740 {
    private static final Path ROOT = Path.of("arrival740");
    private static final boolean ENABLED = Files.isRegularFile(Path.of(".mcbotty-disposable"))
            && Files.isRegularFile(ROOT.resolve("permission")) && !Files.isSymbolicLink(ROOT);
    private static int seq;
    private static String previous = "";

    private static String item(ItemStack s) {
        if (s.isEmpty()) return "-";
        if (EquipmentProgress.is(s)) return "gear."+EquipmentProgress.units(s)+"."+s.getMaxDamage();
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()+"."+s.getCount();
    }

    public static void see(int id,String at,List<Component> lines) {
        if (!ENABLED || seq >= 4000) return;
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.player==null || !mc.player.getGameProfile().getName().equals("QA_Quote")
                || mc.getCurrentServer()==null || !"127.0.0.1:25750".equals(mc.getCurrentServer().ip)
                || !(mc.player.containerMenu instanceof ToolmakingMenu m) || (id>=0 && id!=m.containerId)) return;
        var material = m.getSlot(ToolmakingMenu.MATERIAL).getItem();
        var pay = Metalwork.payment(material);
        String snapshot = "id="+m.containerId+" state="+m.getStateId()+" rev="+m.quoteRevision()+" status="+m.status()+" seq="+m.displaySequence()+" ready="+m.quoteReady()+" equipped="+m.equippedMode()
                +" tool="+item(m.getSlot(0).getItem())+" mat="+item(material)+" hand="+item(m.getCarried())
                +" family="+(pay==null?"-":BuiltInRegistries.ITEM.getKey(pay.item()).getPath()+"."+pay.value())
                +" active="+m.getSlot(2).isActive()+" raw="+item(m.getSlot(2).getItem())+" preview="+item(m.preview(false))+"/"+item(m.preview(true))
                +" cost="+m.cost(false)+"/"+m.cost(true)+" change="+m.change(false)+"/"+m.change(true)
                +" bits="+m.changeNuggets(false)+"/"+m.changeNuggets(true)+" shift="+Screen.hasShiftDown();
        if (at.equals("help") && snapshot.equals(previous)) return;
        if (at.equals("help")) previous=snapshot;
        if (lines!=null) {
            String rendered = lines.stream().map(Component::getString).filter(s -> s.startsWith("Returns "))
                    .map(s -> s.replace(' ','_')).collect(Collectors.joining(","));
            if (snapshot.equals(lastOutput) && rendered.equals(lastReturn)) return;
            lastOutput=snapshot;
            lastReturn=rendered;
            snapshot+=" display="+(rendered.isEmpty()?"-":rendered);
        }
        try {
            Files.writeString(ROOT.resolve("trace.rows"),(++seq)+" "+mc.player.tickCount+" "+at+" "+snapshot+"\n",
                    StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException("cannot record fixture",e);
        }
    }

    private static String lastOutput="", lastReturn="";
}
