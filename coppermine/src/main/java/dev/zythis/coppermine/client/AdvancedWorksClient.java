package dev.zythis.coppermine.client;

import dev.zythis.coppermine.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class AdvancedWorksClient {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(AdvancedWorksContent.PLANT_MENU.get(),PlantScreen::new);}
    public static final class PlantScreen extends TransferDockScreen<AdvancedRefineryMenu> {
        private static final String[] LANE_NAMES={"Cobble","Deep","Refine","Andes."};
        private static final String[] LANE_HELP={"Generate and process cobblestone on the selected line.","Generate and process deepslate.",
                "Pack and wash mineral fines, then fire their washed piles in the kiln. Also packs Netherite Flecks and fires any Ancient Debris in the drawers, yours or packed, to scrap. Paused, it leaves both alone.","Produce andesite using spare lava above the operating reserve."};
        private static final AdvancedRefineryEntity.CobbleRoute[] ROUTES=AdvancedRefineryEntity.CobbleRoute.values();
        private static final String ROUTE_KEY="gui.coppermine.refinery.route.";
        private final Button[] toggles = new Button[4];
        private final int[] toggleStates={-1,-1,-1,-1};
        private StationNavigation capabilities;
        @Override protected StationNavigation navigation() { return capabilities; }
        private Button ejectHearth, openComponents, unpack, enableEngines, reverseEngines, slower, faster, route, smeltTray, kilnBatch;
        private AdvancedRefineryEntity.CobbleRoute displayedRoute;
        private final Button[] removeMill=new Button[4];
        private final Button[] buckets=new Button[4];
        private final ItemStack waterBucket=new ItemStack(Items.WATER_BUCKET),lavaBucket=new ItemStack(Items.LAVA_BUCKET);
        private Button installEngine,beltPower,overflowButton,installTank,ejectTank,poolContainer;
        private OverflowPanel overflow;
        private static final String[] MILL_NAMES={"Advanced compact","Advanced heavy","Industrial compact","Industrial heavy"};
        public PlantScreen(AdvancedRefineryMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title); imageWidth=186; imageHeight=224; inventoryLabelY=130;
        }
        private void send(int action) {
            stationButton(action);
        }
        private void tab(int view){
            send(AdvancedRefineryMenu.OPEN_TAB+view);
        }
        private Button engineButton(int action,String text,String help,int x,int y,int width,int height){
            return addRenderableWidget(StationUi.button(Component.literal(text),button->send(action))
                    .bounds(leftPos+x,topPos+y,width,height)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(help))).build());
        }
        @Override protected void init() {
            super.init();
            positionStationInventory();
            initTransferDock();
            capabilities=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
                this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),this::send);
            smeltTray=addRenderableWidget(StationUi.button(StationUi.text("smelt_tray","Trays"),button->tab(AdvancedRefineryMenu.SMELT))
                .bounds(leftPos+72,topPos+2,48,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(StationUi.text("smelt_tray.help","Place furnace inputs and take their finished results."))).build());
            kilnBatch=addRenderableWidget(StationUi.button(StationUi.text("kiln","Kiln bay"),button->tab(AdvancedRefineryMenu.KILN))
                .bounds(leftPos+122,topPos+2,58,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(StationUi.text("kiln.help","Inspect the current shared kiln batch."))).build());
            route=addRenderableWidget(StationUi.button(Component.empty(),button->send(AdvancedRefineryMenu.routeButton(nextRoute())))
                    .bounds(leftPos+8,topPos+53,170,16).build());
            overflowButton=addRenderableWidget(StationUi.button(Component.empty(),b->{
                if(menu.view==AdvancedRefineryMenu.OVERFLOW)tab(AdvancedRefineryMenu.PLANT);
                else send(AdvancedRefineryMenu.OPEN_OVERFLOW);
            }).bounds(leftPos+110,topPos+2,70,14).build());
            overflow=new OverflowPanel(leftPos+5,topPos+21,false,menu.overflow,this::addRenderableWidget,this::send);
            displayedRoute=null;
            for(int i=0;i<toggles.length;i++) {
                final int action=i<3?i+1:5;
                toggles[i]=addRenderableWidget(StationUi.button(Component.literal(LANE_NAMES[i]),button->send(action))
                        .bounds(leftPos+7+43*i,topPos+94,42,14).build());
                toggleStates[i]=-1;
            }
            openComponents=addRenderableWidget(StationUi.button(Component.literal("Components"),button->send(AdvancedRefineryMenu.OPEN_COMPONENTS))
                    .bounds(leftPos+7,topPos+111,64,16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Install, inspect and eject modules, storage expansions, cog cores, hearths, generators and engines."))).build());
            ejectHearth=engineButton(AdvancedRefineryMenu.EJECT_HEARTH,"Hearth","Return the installed Solar Hearth with its stored heat and cap, or the installed generator.",73,111,58,16);
            unpack=addRenderableWidget(StationUi.button(StationUi.text("unpack","Unpack"),button->send(4))
                    .bounds(leftPos+133,topPos+111,47,16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(StationUi.text("unpack.help",
                            "Return the fitted machine parts. First empty all supplies and trays, finish pending work, and drain the reservoirs."))).build());
            for(int i=0;i<MILL_NAMES.length;i++)removeMill[i]=engineButton(AdvancedRefineryMenu.ENGINE_EJECT+i,
                    "Eject","Return one "+MILL_NAMES[i].toLowerCase(java.util.Locale.ROOT)+" water mill to your inventory.",145,18+i*13,32,12);
            enableEngines=engineButton(AdvancedRefineryMenu.ENGINE_ENABLE,"Stop bank","Start or stop the internal engine bank.",8,111,58,16);
            reverseEngines=engineButton(AdvancedRefineryMenu.ENGINE_REVERSE,"Dir +","Reverse the common gearbox.",68,111,30,16);
            slower=engineButton(AdvancedRefineryMenu.ENGINE_SLOWER,"-","Halve the selected output speed.",100,111,15,16);
            faster=engineButton(AdvancedRefineryMenu.ENGINE_FASTER,"+","Double the selected output speed.",163,111,15,16);
            for(int i=0;i<buckets.length;i++){
                int action=AdvancedRefineryMenu.FILL_WATER+i;
                boolean fill=i%2==0;
                var fluid=StationUi.text(i<2?"water":"lava",i<2?"Water":"Lava");
                var help=fill?StationUi.text("fill.help","Pick up a filled bucket to add 1,000 mB of %s.",fluid)
                    :StationUi.text("drain.help","Pick up an empty bucket to remove 1,000 mB of %s. Stacked empties need a free inventory slot.",fluid);
                buckets[i]=addRenderableWidget(StationUi.button(fill?StationUi.text("fill","Fill"):StationUi.text("drain","Drain"),b->send(action))
                    .bounds(leftPos+(fill?108:141),topPos+24+32*(i/2),fill?31:36,18)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(help)).build());
            }
            installEngine=engineButton(AdvancedRefineryMenu.INSTALL_ENGINE,"Install",
                    "Pick up a sealed water mill to install one in its matching rack. Each rack holds "+RefineryEngines.LIMIT+".",120,2,58,14);
            beltPower=engineButton(AdvancedRefineryMenu.TOGGLE_BELT,"Start","Start or pause the refinery on this belt.",132,2,46,14);
            installTank=addRenderableWidget(StationUi.button(Component.literal("+Tank"),b->send(net.minecraft.client.gui.screens.Screen.hasShiftDown()
                    ?AdvancedRefineryMenu.INSTALL_FLUID_TANK_BULK:AdvancedRefineryMenu.INSTALL_FLUID_TANK))
                    .bounds(leftPos+62,topPos+2,34,14)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Pick up an empty Create Copper Fluid Tank. Each adds 8,000 mB and one fluid type. Requires a Toolmaking Module. Hold Shift to fit a stack."))).build());
            ejectTank=engineButton(AdvancedRefineryMenu.EJECT_FLUID_TANK,"-Tank",
                    "Return one Copper Fluid Tank when stored volume and fluid types fit within reduced capacity.",97,2,33,14);
            poolContainer=engineButton(AdvancedRefineryMenu.EXCHANGE_POOL_CONTAINER,"Pool",
                    "Pick up any fluid bucket or bottle to empty into or fill from the shared fluid pool.",133,88,45,16);
            sync();
        }
        public java.util.List<net.minecraft.client.renderer.Rect2i> capabilityAreas() {
            return withTransferArea(capabilities==null?java.util.List.of():capabilities.areas());
        }
        private void sync() {
            capabilities.sync();
            boolean showing=menu.view==AdvancedRefineryMenu.OVERFLOW;
            overflowButton.visible=showing||menu.view==AdvancedRefineryMenu.PLANT;
            overflowButton.active=menu.getCarried().isEmpty();
            overflowButton.setMessage(Component.literal(showing?"< Refine":menu.overflow.data().contains("Blocked")?"Overflow !":"Overflow"));
            overflow.sync(showing,menu.getCarried().isEmpty());
            boolean engine=menu.view==AdvancedRefineryMenu.ENGINE;
            boolean fluids=menu.view==AdvancedRefineryMenu.FLUIDS;
            for(int i=0;i<buckets.length;i++){
                buckets[i].visible=fluids;
                buckets[i].active=fluids&&menu.canExchangeBucket(AdvancedRefineryMenu.FILL_WATER+i);
            }
            installEngine.visible=engine;
            installEngine.active=menu.canInstallEngine();
            installTank.visible=ejectTank.visible=poolContainer.visible=fluids;
            installTank.active=menu.canInstallFluidTank();
            ejectTank.active=menu.canEjectFluidTank();
            poolContainer.active=menu.canExchangePoolContainer();
            beltPower.visible=fluids&&menu.beltWorkshop();
            beltPower.active=beltPower.visible&&menu.getCarried().isEmpty();
            beltPower.setMessage(menu.beltRunning()?StationUi.text("pause","Pause"):StationUi.text("start","Start"));
            StationUi.select(beltPower,menu.beltRunning());
            smeltTray.visible=kilnBatch.visible=menu.view==AdvancedRefineryMenu.SMELT||menu.view==AdvancedRefineryMenu.KILN;
            StationUi.select(smeltTray,menu.view==AdvancedRefineryMenu.SMELT);
            StationUi.select(kilnBatch,menu.view==AdvancedRefineryMenu.KILN);
            smeltTray.active=menu.getCarried().isEmpty()&&menu.view!=AdvancedRefineryMenu.SMELT;
            kilnBatch.active=menu.getCarried().isEmpty()&&menu.view!=AdvancedRefineryMenu.KILN;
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
            unpack.visible=!showing&&!engine&&!fluids&&!menu.mobile();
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
            enableEngines.setMessage(Component.literal(menu.enginesEnabled()?"Stop bank":"Start bank"));
            reverseEngines.setMessage(Component.literal(menu.enginesReversed()?"Dir -":"Dir +"));
            openComponents.visible=menu.view==AdvancedRefineryMenu.PLANT;
            openComponents.active=menu.getCarried().isEmpty();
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
            stationFrame(g, switch (menu.view) {
                case AdvancedRefineryMenu.KILN -> StationArt.FURNACE;
                case AdvancedRefineryMenu.SMELT -> StationArt.SMELT;
                case AdvancedRefineryMenu.ENGINE -> StationArt.ENGINE;
                case AdvancedRefineryMenu.FLUIDS -> StationArt.PORTS;
                case AdvancedRefineryMenu.OVERFLOW -> StationArt.DRAWER;
                default -> StationArt.PLANT;
            });
            capabilities.render(g,font);
            renderTransferDock(g);
            if(menu.view!=AdvancedRefineryMenu.OVERFLOW)StationUi.panel(g,leftPos+5,topPos+17,176,menu.view==AdvancedRefineryMenu.ENGINE?92:menu.view==AdvancedRefineryMenu.PLANT?76:72);
            if(menu.view==AdvancedRefineryMenu.OVERFLOW)overflow.render(g,font,mouseX,mouseY);
            else if(menu.view==AdvancedRefineryMenu.FLUIDS) fluids(g);
            else if(menu.view==AdvancedRefineryMenu.KILN) kilnBay(g);
            else if(menu.view==AdvancedRefineryMenu.SMELT) tray(g);
            else if(menu.view==AdvancedRefineryMenu.ENGINE) engines(g);
            else {
                for(int i=0;i<AdvancedRefineryMenu.MESHES;i++) {
                    int x=leftPos+AdvancedRefineryMenu.meshX(i);
                    StationUi.slot(g,x,topPos+32);
                    var kind=RefineryMesh.forSlot(i);String name=meshCaption(kind);
                    g.drawString(font,name,x+8-font.width(name)/2,topPos+20,
                            menu.activeMesh()==kind?StationUi.SUCCESS:StationUi.PAPER,false);
                    if(menu.activeMesh()==kind)g.fill(x,topPos+49,x+16,topPos+51,StationUi.SUCCESS);
                }
                String fluids="Water "+menu.value(0)+" / Lava "+menu.value(1)+" mB";
                StationUi.line(g,font,Component.literal(fluids),leftPos+11,topPos+72,164,StationUi.PANEL_TEXT);
                StationUi.line(g,font,Component.literal(shaftState()+" · "+Math.max(1,menu.value(16))+"× · "+SolarThermalNetwork.heatLabel(menu.heatLevel())),leftPos+11,topPos+83,164,
                        menu.value(8)!=0?StationUi.WARNING:
                        menu.heatLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)?StationUi.SUCCESS:StationUi.WARNING);
            }
            for(var slot:menu.slots)
                if(slot.isActive()&&slot.index>=AdvancedRefineryMenu.PLAYER_FIRST && slot.index<AdvancedRefineryMenu.BAY_FIRST)
                    StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        }
        @Override protected boolean overStationControls(double x,double y){
            // Consume the whole bucket gesture, including release after the exchanged item arrives.
            if(menu.view==AdvancedRefineryMenu.FLUIDS){
                for(var button:buckets)if(button.visible&&button.isMouseOver(x,y))return true;
                if(poolContainer.visible&&poolContainer.isMouseOver(x,y))return true;
            }
            return super.overStationControls(x,y);
        }
        private void fluids(GuiGraphics g){
            reservoir(g,true,topPos+21);
            reservoir(g,false,topPos+53);
            String poolSummary=String.format(java.util.Locale.ROOT,"Tanks %d/%d · %,d/%,d mB · %d/%d",
                    menu.installedFluidTanks(),RefineryFluidPool.MAX_TANKS,
                    menu.poolUsedVolume(),menu.poolTotalCapacity(),
                    menu.poolUsedTypes(),menu.poolMaxTypes());
            StationUi.line(g,font,Component.literal(poolSummary),leftPos+10,topPos+92,121,StationUi.INK);
            if(menu.needsEmptyTank())
                StationUi.line(g,font,StationNotice.Kind.TANK_NOT_EMPTY.text(),leftPos+10,topPos+104,168,StationUi.ERROR);
            else StationUi.line(g,font,Component.literal(menu.fluidToolmakingFitted()
                    ?"Shared pool · hover for stored fluids":"Fit Toolmaking Module to add tanks"),leftPos+10,topPos+104,168,StationUi.MUTED);
            String problem=kilnProblem();
            StationUi.line(g,font,Component.literal(problem==null?"Reservoirs ready":problem),leftPos+10,topPos+117,168,
                    problem==null?StationUi.INK:StationUi.ERROR);
        }
        private void reservoir(GuiGraphics g,boolean water,int y){
            int amount=water?menu.waterAmount():menu.lavaAmount();
            int capacity=menu.installedFluidTanks()>0?menu.poolTotalCapacity()
                    :(water?AdvancedRefineryEntity.OPERATING:AdvancedRefineryEntity.LAVA_CAPACITY);
            g.renderItem(water?waterBucket:lavaBucket,leftPos+10,y+2);
            g.drawString(font,water?StationUi.text("water","Water"):StationUi.text("lava","Lava"),leftPos+30,y,StationUi.PANEL_TEXT,false);
            g.drawString(font,String.format(java.util.Locale.ROOT,"%,d/%,d mB",amount,capacity),leftPos+30,y+11,
                    amount<AdvancedRefineryEntity.OPERATING?StationUi.WARNING:StationUi.SUCCESS,false);
            StationUi.progress(g,leftPos+10,y+23,93,4,capacity<=0?0:Math.min(1.0,amount/(double)capacity),water?0xff68b9ef:0xffff9943);
        }
        private String kilnProblem(){
            boolean water=menu.waterAmount()<AdvancedRefineryEntity.OPERATING,lava=menu.lavaAmount()<AdvancedRefineryEntity.OPERATING;
            if(water||lava)return (menu.view==AdvancedRefineryMenu.FLUIDS?"Add ":"Open Fluids for ")+(water&&lava?"water and lava":water?"water":"lava");
            if(menu.beltWorkshop()){
                if(!menu.beltEquipped())return "Equip the Work Belt";
                if(menu.inHub())return "Paused in the Exchange";
                if(!menu.beltRunning())return menu.view==AdvancedRefineryMenu.FLUIDS?"Press Start to run the refinery":"Start the refinery in Fluids";
                if(menu.ratedCapacity()<=0)return "Fit a mill in Equipment";
                if(!menu.enginesEnabled())return "Turn on the bank in Engines";
                if(!menu.needsDrive())return null;
            }
            if(menu.value(9)!=0||menu.value(8)!=0||menu.value(2)==0)return shaftState();
            if(!menu.heatLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED))
                return menu.hearthFitted()?"Hearth needs Kindled heat":"Kiln needs Kindled heat";
            return null;
        }
        private static Component routeName(AdvancedRefineryEntity.CobbleRoute value){return Component.translatable(ROUTE_KEY+value.key());}
        /** Short labels keep all seven material slots readable; hovering the label shows the full screen name. */
        private static String meshCaption(RefineryMesh kind){return switch(kind){
            case FIBER->"Fib";case IRON->"Fe";case COPPER->"Cu";case BRASS->"Br";case GOLD->"Au";case DIAMOND->"Dia";case NETHERITE->"Nth";default->"";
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
                        Component.translatable("gui.coppermine.refinery.mesh."+status,kind.label())),mx,my);return;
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
                    menu.shaftRpm()!=0?(menu.mobile()?"Portable drive":"External drive"):"At rest";
            StationUi.line(g,font,Component.literal(state+"   Shaft "+signed(menu.shaftRpm())+" RPM"),leftPos+11,topPos+73,164,
                    menu.value(8)!=0?StationUi.WARNING:StationUi.PANEL_TEXT);
            StationUi.line(g,font,Component.literal(menu.enginesEnabled()?"Bank "+stress(generatedSu())+" SU":"Bank off"),leftPos+11,topPos+84,164,StationUi.SUCCESS);
            StationUi.line(g,font,Component.literal("Load "+stress(menu.networkLoad())+" / "+stress(menu.networkBudget())+" SU"),leftPos+11,topPos+95,164,StationUi.PANEL_TEXT);
            String speed=signed(menu.enginesReversed()?-menu.engineRpm():menu.engineRpm());
            g.drawString(font,speed,leftPos+139-font.width(speed)/2,topPos+115,StationUi.INK,false);
        }
        private void engineTooltip(GuiGraphics g,int mx,int my){
            if(menu.view!=AdvancedRefineryMenu.ENGINE||mx<leftPos+7||mx>=leftPos+179)return;
            if(my>=topPos+18&&my<topPos+70&&mx<leftPos+144)
                g.renderTooltip(font,Component.literal("Pick up a matching sealed mill and click Install."),mx,my);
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
            String problem=kilnProblem();
            String line=problem!=null?problem:cooking?"Firing "+menu.value(10)+(menu.value(10)==1?" stack / ":" stacks / ")+menu.value(11)+(menu.value(11)==1?" item":" items"):"Waiting for a kiln batch";
            StationUi.line(g,font,Component.literal(line),leftPos+11,topPos+93,164,problem!=null?StationUi.ERROR:StationUi.INK);
            if(cooking) StationUi.progress(g,leftPos+11,topPos+104,164,3,menu.value(12)/1000.0,StationUi.COPPER);
        }
        private void tray(GuiGraphics g) {
            for(var slot:menu.slots) if(slot.index>=AdvancedRefineryMenu.TRAY_IN_FIRST&&slot.index<AdvancedRefineryMenu.SLOT_COUNT) StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
            g.drawString(font,StationUi.text("input","Input"),leftPos+22,topPos+80,StationUi.PANEL_TEXT,false);
            g.drawString(font,StationUi.text("result","Result"),leftPos+112,topPos+80,StationUi.PANEL_TEXT,false);
            int cooking=menu.value(14);
            StationUi.progress(g,leftPos+80,topPos+46,24,6,cooking>0?menu.value(12)/1000.0:0,StationUi.WARNING);
            g.fill(leftPos+104,topPos+43,leftPos+107,topPos+55,cooking>0?StationUi.WARNING:0xff617368);
            String problem=kilnProblem();
            String line=problem!=null?problem:cooking>0?"Firing "+cooking+(cooking==1?" stack / ":" stacks / ")+menu.value(12)/10+"%":"Inputs join the next kiln batch";
            StationUi.line(g,font,Component.literal(line),leftPos+11,topPos+93,164,problem!=null?StationUi.ERROR:StationUi.INK);
        }
        @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {
            if(menu.view==AdvancedRefineryMenu.OVERFLOW){
                StationUi.line(g,font,Component.literal("Overflow"),8,5,100,StationUi.INK);return;
            }
            if(menu.view==AdvancedRefineryMenu.ENGINE){
                StationUi.line(g,font,Component.literal("Engine bank"),8,5,108,StationUi.INK);
                return;
            }
            if(menu.view==AdvancedRefineryMenu.FLUIDS){
                StationUi.line(g,font,Component.literal("Fluids"),8,5,52,StationUi.INK);
                return;
            }
            StationUi.line(g,font,smeltTray.visible?StationUi.text("smelt","Smelt"):title,8,5,smeltTray.visible?60:overflowButton.visible?99:170,StationUi.INK);
            if(menu.view!=AdvancedRefineryMenu.ENGINE&&!openComponents.visible)g.drawString(font,StationUi.text("shared_slots","%s supply slots",menu.value(7)),11,115,StationUi.MUTED,false);
        }
        @Override protected void containerTick() {super.containerTick();sync();}
        private void fluidTooltip(GuiGraphics g,int mx,int my){
            if(menu.view!=AdvancedRefineryMenu.FLUIDS||mx<leftPos+8||mx>=leftPos+132||my<topPos+88||my>=topPos+115)return;
            var lines=new java.util.ArrayList<Component>();
            lines.add(Component.literal(String.format(java.util.Locale.ROOT,"Copper Fluid Tanks: %d / %d",menu.installedFluidTanks(),RefineryFluidPool.MAX_TANKS)));
            lines.add(Component.literal(String.format(java.util.Locale.ROOT,"Shared volume: %,d / %,d mB",menu.poolUsedVolume(),menu.poolTotalCapacity())));
            lines.add(Component.literal("Fluid types: "+menu.poolUsedTypes()+" / "+menu.poolMaxTypes()));
            var data=menu.overflow.data();
            if(data.contains("TankEjectBlock"))lines.add(Component.literal("Eject guard: "+data.getString("TankEjectBlock")));
            if(minecraft!=null&&minecraft.level!=null&&data.contains("PoolFluids",net.minecraft.nbt.Tag.TAG_LIST)){
                var list=data.getList("PoolFluids",net.minecraft.nbt.Tag.TAG_COMPOUND);
                for(int i=0;i<list.size();i++){
                    var fs=net.neoforged.neoforge.fluids.FluidStack.parseOptional(minecraft.level.registryAccess(),list.getCompound(i));
                    if(!fs.isEmpty())lines.add(Component.literal(String.format(java.util.Locale.ROOT,"• %s: %,d mB",fs.getHoverName().getString(),fs.getAmount())));
                }
            }
            g.renderComponentTooltip(font,lines,mx,my);
        }
        @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta) {
            super.render(g,mouseX,mouseY,delta);renderTooltip(g,mouseX,mouseY);
            engineTooltip(g,mouseX,mouseY);plantTooltip(g,mouseX,mouseY);meshTooltip(g,mouseX,mouseY);fluidTooltip(g,mouseX,mouseY);
        }
    }
}
