package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class AdvancedWorksClient {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(AdvancedWorksContent.PLANT_MENU.get(),PlantScreen::new);}
    public static final class PlantScreen extends TransferDockScreen<AdvancedRefineryMenu> {
        private static final String[] LANE_NAMES={"Cobble","Deep","Refine","Andes."};
        private static final String[] LANE_HELP={"Generate and process cobblestone on the selected line.","Generate and process deepslate.",
                "Pack and wash mineral fines, then fire their washed piles in the kiln.","Produce andesite using spare lava above the operating reserve."};
        private static final AdvancedRefineryEntity.CobbleRoute[] ROUTES=AdvancedRefineryEntity.CobbleRoute.values();
        private static final String ROUTE_KEY="gui.mycraft.refinery.route.";
        private final Button[] toggles = new Button[4];
        private final int[] toggleStates={-1,-1,-1,-1};
        private StationNavigation capabilities;
        private Button ejectHearth, ejectCore, unpack, enableEngines, reverseEngines, slower, faster, route;
        private AdvancedRefineryEntity.CobbleRoute displayedRoute;
        private final Button[] removeMill=new Button[4];
        private static final String[] MILL_NAMES={"Advanced compact","Advanced heavy","Industrial compact","Industrial heavy"};
        public PlantScreen(AdvancedRefineryMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title); imageWidth=186; imageHeight=224; inventoryLabelY=130;
        }
        private void send(int action) {
            if (minecraft!=null && minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
        }
        private void tab(int view){
            menu.view=view;send(AdvancedRefineryMenu.OPEN_TAB+view);sync();
        }
        private Button engineButton(int action,String text,String help,int x,int y,int width,int height){
            return addRenderableWidget(StationUi.button(Component.literal(text),button->send(action))
                    .bounds(leftPos+x,topPos+y,width,height)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(help))).build());
        }
        @Override protected void init() {
            super.init();
            leftPos=Math.max(StationNavigation.WIDTH+StationNavigation.GAP+2,leftPos);
            initTransferDock();
            capabilities=new StationNavigation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
                    this::addRenderableWidget,()->menu.getCarried().isEmpty(),StationNavigation.withPlayer(java.util.List.of(
                    StationNavigation.entry("workbench","Workbench","Craft by hand and manage this station's shared supplies.",
                            ()->true,()->false,()->send(0)),
                    StationNavigation.entry("companion","Companion","Open the companion's controls and fittings.",
                            ()->menu.mobile()&&!menu.beltWorkshop(),()->false,()->send(AdvancedRefineryMenu.OPEN_COMPANION)),
                    StationNavigation.entry("belt","Work Belt","Return to your belt's supplies, collection filters and refinery controls.",
                            menu::beltWorkshop,()->false,()->send(AdvancedRefineryMenu.OPEN_COMPANION)),
                    StationNavigation.entry("refine","Refine","Install meshes and choose the production lanes that run.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.PLANT,()->tab(AdvancedRefineryMenu.PLANT)),
                    StationNavigation.entry("engines","Engines","Set the refinery gearbox and see its stress load and capacity.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.ENGINE,()->tab(AdvancedRefineryMenu.ENGINE)),
                    StationNavigation.entry("kiln","Kiln bay","See the shared kiln batch. Items here are already being processed.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.KILN,()->tab(AdvancedRefineryMenu.KILN)),
                    StationNavigation.entry("smelt","Smelt","Your furnace input and result trays use the same kiln cycle.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.SMELT,()->tab(AdvancedRefineryMenu.SMELT)),
                    StationNavigation.entry("production","Production","Configure orders for this station's crew.",
                            ()->!menu.mobile()&&menu.coordinatorFitted(),()->false,()->send(AdvancedRefineryMenu.OPEN_COORDINATOR)),
                    StationNavigation.entry("grid","Craft grid","Use the fitted mechanical crafters for larger recipes.",
                            menu::gridFitted,()->false,()->send(AdvancedRefineryMenu.OPEN_GRID))),menu::beltWorkshop));
            route=addRenderableWidget(StationUi.button(Component.empty(),button->send(AdvancedRefineryMenu.routeButton(nextRoute())))
                    .bounds(leftPos+8,topPos+53,170,16).build());
            displayedRoute=null;
            for(int i=0;i<toggles.length;i++) {
                final int action=i<3?i+1:5;
                toggles[i]=addRenderableWidget(StationUi.button(Component.literal(LANE_NAMES[i]),button->send(action))
                        .bounds(leftPos+7+43*i,topPos+94,42,14).build());
                toggleStates[i]=-1;
            }
            ejectCore=addRenderableWidget(StationUi.button(Component.literal("Eject core"),button->send(AdvancedRefineryMenu.EJECT_CORE))
                    .bounds(leftPos+7,topPos+111,64,16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Return one highest-tier cog core to your inventory."))).build());
            ejectHearth=engineButton(AdvancedRefineryMenu.EJECT_HEARTH,"Hearth","Return the installed Solar Hearth with its stored heat and cap, or the installed generator.",73,111,58,16);
            unpack=addRenderableWidget(StationUi.button(StationUi.text("unpack","Unpack"),button->send(4))
                    .bounds(leftPos+133,topPos+111,47,16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(StationUi.text("unpack.help",
                            "Return the fitted machine parts. First empty all supplies and trays, finish pending work, and drain the reservoirs."))).build());
            for(int i=0;i<MILL_NAMES.length;i++)removeMill[i]=engineButton(AdvancedRefineryMenu.ENGINE_EJECT+i,
                    "Eject","Return one "+MILL_NAMES[i].toLowerCase(java.util.Locale.ROOT)+" water mill to your inventory.",145,18+i*13,32,12);
            enableEngines=engineButton(AdvancedRefineryMenu.ENGINE_ENABLE,"Bank on","Switch the internal engine bank on or off.",8,111,47,16);
            reverseEngines=engineButton(AdvancedRefineryMenu.ENGINE_REVERSE,"Dir +","Reverse the common gearbox.",57,111,39,16);
            slower=engineButton(AdvancedRefineryMenu.ENGINE_SLOWER,"-","Halve the selected output speed.",100,111,15,16);
            faster=engineButton(AdvancedRefineryMenu.ENGINE_FASTER,"+","Double the selected output speed.",163,111,15,16);
            sync();
        }
        public java.util.List<net.minecraft.client.renderer.Rect2i> capabilityAreas() {
            return withTransferArea(capabilities==null?java.util.List.of():java.util.List.of(capabilities.area()));
        }
        private void sync() {
            capabilities.sync();
            boolean engine=menu.view==AdvancedRefineryMenu.ENGINE;
            route.visible=menu.view==AdvancedRefineryMenu.PLANT;route.active=menu.getCarried().isEmpty();
            if(displayedRoute!=menu.cobbleRoute()){
                displayedRoute=menu.cobbleRoute();
                route.setMessage(Component.translatable(ROUTE_KEY+"selector",routeName(displayedRoute)));
                route.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable(ROUTE_KEY+displayedRoute.key()+".help").append("\n\n")
                                .append(Component.translatable(ROUTE_KEY+"next",routeName(nextRoute())))));
            }
            ejectHearth.visible=menu.view==AdvancedRefineryMenu.PLANT;
            ejectHearth.active=(menu.hearthFitted()||menu.generatorFitted())&&menu.getCarried().isEmpty();
            ejectHearth.setMessage(Component.literal(!menu.hearthFitted()&&menu.generatorFitted()?"Generator":"Hearth"));
            unpack.visible=!engine&&!menu.mobile();
            int installed=0;
            for(int i=0;i<MILL_NAMES.length;i++){
                int count=menu.engineCount(i);installed+=count;
                removeMill[i].visible=engine;removeMill[i].active=count>0&&menu.getCarried().isEmpty();
            }
            enableEngines.visible=reverseEngines.visible=slower.visible=faster.visible=engine;
            boolean controllable=engine&&installed>0&&menu.getCarried().isEmpty();
            enableEngines.active=reverseEngines.active=controllable;
            slower.active=controllable&&menu.engineRpm()>menu.minimumRpm();
            faster.active=controllable&&menu.engineRpm()<menu.maximumRpm();
            enableEngines.setMessage(Component.literal(menu.enginesEnabled()?"Bank on":"Bank off"));
            reverseEngines.setMessage(Component.literal(menu.enginesReversed()?"Dir -":"Dir +"));
            ejectCore.visible=menu.view==AdvancedRefineryMenu.PLANT&&menu.value(16)>1;
            ejectCore.active=menu.getCarried().isEmpty();
            for(int i=0;i<toggles.length;i++) {
                boolean enabled=menu.value(i<3?i+3:13)==1;
                toggles[i].visible=menu.view==AdvancedRefineryMenu.PLANT;
                toggles[i].active=menu.getCarried().isEmpty();
                StationUi.select(toggles[i],enabled);
                int state=enabled?1:0;
                if(toggleStates[i]!=state) {
                    toggles[i].setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                            (enabled?"Enabled. Click to pause. ":"Paused. Click to enable. ")+LANE_HELP[i])));
                    toggleStates[i]=state;
                }
            }
        }
        @Override protected void renderBg(GuiGraphics g,float delta,int mouseX,int mouseY) {
            sync();
            StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
            capabilities.render(g,font);
            renderTransferDock(g);
            StationUi.panel(g,leftPos+5,topPos+17,176,menu.view==AdvancedRefineryMenu.ENGINE?92:menu.view==AdvancedRefineryMenu.PLANT?76:72);
            if(menu.view==AdvancedRefineryMenu.KILN) kilnBay(g);
            else if(menu.view==AdvancedRefineryMenu.SMELT) tray(g);
            else if(menu.view==AdvancedRefineryMenu.ENGINE) engines(g);
            else {
                for(int i=0;i<AdvancedRefineryMenu.MESHES;i++) {
                    int x=leftPos+AdvancedRefineryMenu.meshX(i);
                    StationUi.slot(g,x,topPos+32);
                    var kind=RefineryMesh.forSlot(i);String name=meshCaption(kind);
                    g.drawString(font,name,x+8-font.width(name)/2,topPos+20,
                            menu.activeMesh()==kind?StationUi.SUCCESS:StationUi.MUTED,false);
                    if(menu.activeMesh()==kind)g.fill(x,topPos+49,x+16,topPos+51,StationUi.SUCCESS);
                }
                String fluids="Water "+menu.value(0)+" / Lava "+menu.value(1)+" mB";
                StationUi.line(g,font,Component.literal(fluids),leftPos+11,topPos+72,164,StationUi.PANEL_TEXT);
                StationUi.line(g,font,Component.literal(shaftState()+" · "+Math.max(1,menu.value(16))+"× · "+SolarThermalNetwork.heatLabel(menu.heatLevel())),leftPos+11,topPos+83,164,
                        menu.value(8)!=0?StationUi.WARNING:
                        menu.heatLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)?StationUi.SUCCESS:StationUi.WARNING);
            }
            for(var slot:menu.slots)
                if(slot.index>=AdvancedRefineryMenu.PLAYER_FIRST && slot.index<AdvancedRefineryMenu.BAY_FIRST)
                    StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        }
        private static Component routeName(AdvancedRefineryEntity.CobbleRoute value){return Component.translatable(ROUTE_KEY+value.key());}
        /** Short labels keep all six material slots readable; hovering the label shows the full screen name. */
        private static String meshCaption(RefineryMesh kind){return switch(kind){
            case FIBER->"Fib";case IRON->"Fe";case COPPER->"Cu";case BRASS->"Br";case GOLD->"Au";case DIAMOND->"Dia";default->"";
        };}
        private void meshTooltip(GuiGraphics g,int mx,int my){
            if(menu.view!=AdvancedRefineryMenu.PLANT||my<topPos+18||my>=topPos+51)return;
            for(int i=0;i<AdvancedRefineryMenu.MESHES;i++){
                int x=leftPos+AdvancedRefineryMenu.meshX(i);
                if(mx<x-4||mx>=x+22||my>=topPos+31&&menu.getSlot(i).hasItem())continue;
                var kind=RefineryMesh.forSlot(i);String status;
                if(!menu.getSlot(i).hasItem())status="empty";
                else if(menu.cobbleRoute()!=AdvancedRefineryEntity.CobbleRoute.GRAVEL_CRUSH)status="bypassed";
                else if(menu.activeMesh()==kind)status="active";
                else status=menu.activeMesh().tier()<kind.tier()?"missing_recipe":"standby";
                g.renderComponentTooltip(font,java.util.List.of(kind.sample().getHoverName(),
                        Component.translatable("gui.mycraft.refinery.mesh."+status,kind.label())),mx,my);return;
            }
        }
        private AdvancedRefineryEntity.CobbleRoute nextRoute(){return ROUTES[(menu.cobbleRoute().ordinal()+1)%ROUTES.length];}
        private String shaftState(){return menu.value(9)!=0?"Paused by redstone":menu.value(8)!=0?"Overstressed":menu.value(2)==0?"Needs rotation":menu.value(2)+" RPM";}
        private String drive(){return shaftState()+" · Drive "+Math.max(1,menu.value(16))+"×";}
        private void plantTooltip(GuiGraphics g,int mx,int my){
            if(menu.view!=AdvancedRefineryMenu.PLANT||mx<leftPos+8||mx>=leftPos+178||my<topPos+71||my>=topPos+93)return;
            g.renderComponentTooltip(font,java.util.List.of(Component.literal("Water "+menu.value(0)+" / Lava "+menu.value(1)+" mB"),
                    Component.literal(drive()),Component.literal((menu.hearthFitted()?"Hearth: ":menu.mobile()?"Lava fan: ":"Below: ")+SolarThermalNetwork.heatLabel(menu.heatLevel()))),mx,my);
        }
        private static String signed(int rpm){return rpm>0?"+"+rpm:Integer.toString(rpm);}
        private static String stress(float su){return String.format(java.util.Locale.ROOT,"%,.0f",su);}
        private float generatedSu(){return menu.generatedRpm()==0?0:menu.ratedCapacity();}
        private void engines(GuiGraphics g){
            for(int i=0;i<MILL_NAMES.length;i++){
                int y=topPos+20+i*13,count=menu.engineCount(i);
                StationUi.line(g,font,Component.literal(MILL_NAMES[i]),leftPos+11,y,103,StationUi.PANEL_TEXT);
                String occupancy=count+"/"+RefineryEngines.LIMIT;
                g.drawString(font,occupancy,leftPos+142-font.width(occupancy),y,StationUi.PANEL_TEXT,false);
            }
            String state=menu.value(8)!=0?"Overstressed":menu.generatedRpm()!=0?"Driving":
                    menu.shaftRpm()!=0?(menu.mobile()?"Portable drive":"External drive"):menu.enginesEnabled()?"At rest":"Bank off";
            StationUi.line(g,font,Component.literal(state+"   Shaft "+signed(menu.shaftRpm())+" RPM"),leftPos+11,topPos+73,164,
                    menu.value(8)!=0?StationUi.WARNING:StationUi.PANEL_TEXT);
            StationUi.line(g,font,Component.literal("Bank "+stress(generatedSu())+" SU"),leftPos+11,topPos+84,164,StationUi.SUCCESS);
            StationUi.line(g,font,Component.literal("Load "+stress(menu.networkLoad())+" / "+stress(menu.networkBudget())+" SU"),leftPos+11,topPos+95,164,StationUi.PANEL_TEXT);
            String speed=signed(menu.enginesReversed()?-menu.engineRpm():menu.engineRpm());
            g.drawString(font,speed,leftPos+139-font.width(speed)/2,topPos+115,StationUi.INK,false);
        }
        private void engineTooltip(GuiGraphics g,int mx,int my){
            if(menu.view!=AdvancedRefineryMenu.ENGINE||mx<leftPos+7||mx>=leftPos+179)return;
            if(my>=topPos+18&&my<topPos+70&&mx<leftPos+144)
                g.renderTooltip(font,Component.literal("Crouch-use a matching sealed mill on the refinery to install it."),mx,my);
            if(my>=topPos+72&&my<topPos+109)
                g.renderComponentTooltip(font,java.util.List.of(
                        Component.literal("Bank providing "+stress(generatedSu())+" SU of "+stress(menu.ratedCapacity())+" SU installed"),
                        Component.literal("Network load "+stress(menu.networkLoad())+" SU"),
                        Component.literal("Network capacity "+stress(menu.networkBudget())+" SU")),mx,my);
        }
        private void kilnBay(GuiGraphics g) {
            boolean cooking=menu.value(10)>0;
            for(var slot:menu.slots) if(slot.index>=AdvancedRefineryMenu.BAY_FIRST && slot.index<AdvancedRefineryMenu.TRAY_IN_FIRST) {
                int x=leftPos+slot.x,y=topPos+slot.y;
                StationUi.slot(g,x,y);
                if(cooking && slot.hasItem()) StationUi.progress(g,x,y+15,16,1,menu.value(12)/1000.0,StationUi.WARNING);
            }
            String line=cooking?"Firing "+menu.value(10)+" stacks / "+menu.value(11)+" items":"Waiting for a kiln batch";
            StationUi.line(g,font,Component.literal(line),leftPos+11,topPos+93,164,StationUi.INK);
            if(cooking) StationUi.progress(g,leftPos+11,topPos+104,164,3,menu.value(12)/1000.0,StationUi.COPPER);
        }
        private void tray(GuiGraphics g) {
            for(var slot:menu.slots) if(slot.index>=AdvancedRefineryMenu.TRAY_IN_FIRST&&slot.index<AdvancedRefineryMenu.SLOT_COUNT) StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
            g.drawString(font,StationUi.text("input","Input"),leftPos+22,topPos+80,StationUi.PANEL_TEXT,false);
            g.drawString(font,StationUi.text("result","Result"),leftPos+112,topPos+80,StationUi.PANEL_TEXT,false);
            int cooking=menu.value(14);
            StationUi.progress(g,leftPos+80,topPos+46,24,6,cooking>0?menu.value(12)/1000.0:0,StationUi.WARNING);
            g.fill(leftPos+104,topPos+43,leftPos+107,topPos+55,cooking>0?StationUi.WARNING:0xff617368);
            String line=cooking>0?"Firing "+cooking+" stacks / "+menu.value(12)/10+"%":
                    menu.value(9)!=0?"Paused by redstone":menu.value(8)!=0?"Overstressed":
                    menu.value(2)==0?"Needs rotation":"Inputs join the next kiln batch";
            StationUi.line(g,font,Component.literal(line),leftPos+11,topPos+93,164,StationUi.INK);
        }
        @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {
            StationUi.line(g,font,title,8,5,170,StationUi.INK);
            if(menu.view!=AdvancedRefineryMenu.ENGINE&&!ejectCore.visible)g.drawString(font,(ejectHearth.visible?Component.literal(menu.value(7)+" slots"):StationUi.text("shared_slots","%s supply slots",menu.value(7))),11,115,StationUi.MUTED,false);
            g.drawString(font,playerInventoryTitle,12,130,StationUi.INK,false);
        }
        @Override protected void containerTick() {super.containerTick();sync();}
        @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta) {
            super.render(g,mouseX,mouseY,delta);renderTooltip(g,mouseX,mouseY);
            capabilities.renderTooltip(g,font,mouseX,mouseY);engineTooltip(g,mouseX,mouseY);plantTooltip(g,mouseX,mouseY);meshTooltip(g,mouseX,mouseY);
        }
    }
}
