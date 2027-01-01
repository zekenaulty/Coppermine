package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ConduitClipboard;
import dev.zythis.coppermine.ConduitDomain;
import dev.zythis.coppermine.ConduitFilter;
import dev.zythis.coppermine.ConduitGhostPayload;
import dev.zythis.coppermine.ConduitMenu;
import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.ConduitPrecision;
import dev.zythis.coppermine.ConduitPrecision.Mode;
import dev.zythis.coppermine.CopperlineConduitBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** One face at a time: two directional flow cards, then independent filters and a copy-only palette. */
public final class ConduitScreen extends StationScreen<ConduitMenu> {
    static final String[] FACES = {"Down", "Up", "North", "South", "West", "East"};
    private static final String[] TABS = {"Items", "Fluids", "Energy", "Signal"};
    private static final ConduitIcons.Icon[] TAB_ICONS = {ConduitIcons.Icon.ITEM, ConduitIcons.Icon.FLUID,
        ConduitIcons.Icon.ENERGY, ConduitIcons.Icon.REDSTONE};
    private static final int[] FACE_ORDER = {1, 2, 0, 4, 3, 5};
    public static final int GHOST_X = 8, GHOST_Y = 136, GHOST_STEP = 19;
    private final FaceButton[] faces = new FaceButton[6];
    private final IconButton[] tabs = new IconButton[4];
    private IconButton insert, insertChannel, faceOpen, extract, extractChannel, speed, control, signal,
        priorityDown, priorityUp, roundRobin, selfFeed, invert, strong, deny, components,
        limit, clear, less, more, networkView, shaft;
    private FilterButton takeFilter, sendFilter;
    private InfoBadge heatInfo, paletteInfo;
    private String neighbor = "";
    private boolean compactHeader, wide, compactScene = true;
    private ConduitScene scene;
    private IconButton switchView, configure, turnLeft, turnRight, rule, copyClip, pasteClip, fitting;
    private static final String[] AXES = {"-Y", "+Y", "-Z", "+Z", "-X", "+X"};

    private String heading(){
        String arm=FACES[menu.face];
        if(menu.blockFace>=0)arm+=" → "+FACES[menu.blockFace];
        return arm+" · "+neighbor;
    }

    // Only an explicit choice opens the palette. The server owns navigation and filterSide.
    // An editor instance is also the lifetime of a JEI drag, even if the player navigates back.
    public record FilterTarget(int arm, int domain, int face, int rule, int side, boolean batch) {
        boolean sameRule(ConduitMenu menu) {
            return arm==menu.face && domain==menu.tab && face==menu.blockFace && rule==menu.rule;
        }
    }
    private FilterTarget editor;
    private BatchPanel batch;
    private IconButton applyPaste, cancelPaste;
    private ConduitClipboard.Clip pendingPaste;
    private int pasteArm;
    private String pasteScope = "";

    private boolean batching(){return editor!=null && editor.batch();}
    private boolean activeEditor(){
        return editor!=null && editor.sameRule(menu) && editor.side()==menu.filterSide && flow();
    }

    public FilterTarget sampleTarget(){
        if(!activeEditor() || batching() || editor.side()==1 && menu.precisionBusy())return null;
        return editor;
    }

    private void editFilter(int side,boolean order){
        pendingPaste=null;
        if(editor!=null && editor.side()==side && batching()==order){
            editor=null;
        }else{
            editor=new FilterTarget(menu.face,menu.tab,menu.blockFace,menu.rule,side,order);
            // Always request the named side, even on a rapid switch before the previous reply.
            send(side==1?ConduitMenu.EDIT_EXTRACT:ConduitMenu.EDIT_INSERT);
            if(!order)compactScene=false;
        }
        refresh();
    }

    // Keep a reference sample for each direction in view, even while working on the other one.
    private final class FilterButton extends IconButton {
        private final int side;

        FilterButton(int x,int side){
            super(leftPos+x,topPos+90,102,19,null,ignored->editFilter(side,false));
            this.side=side;
        }

        private ConduitFilter filter(){
            return side==1?menu.port().extractFilter:menu.port().insertFilter;
        }

        // Menu sync can change the domain, route or samples between a widget refresh and a frame.
        private int firstSample(ConduitFilter filter){
            for(int i=0;i<ConduitFilter.SIZE;i++)
                if(takesItems()?!filter.items[i].isEmpty():!filter.fluids[i].isEmpty())return i;
            return -1;
        }

        String preview(){
            if(!visible||!active||!flow())return "";
            var filter=filter();
            int first=firstSample(filter);
            if(first<0)return " · Empty";
            var name=takesItems()?filter.items[first].getHoverName():filter.fluids[first].getHoverName();
            return " · "+summary(filter)+" · First sample: "+name.getString();
        }

        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial){
            if(!flow())return;
            var filter=filter();
            int first=active?firstSample(filter):-1;
            if(first<0){
                super.renderWidget(g,mouseX,mouseY,partial);
                return;
            }
            background(g);
            int x=getX()+2,y=getY()+2;
            if(takesItems())g.renderItem(filter.items[first],x,y);
            else fluid(g,filter.fluids[first],x,y);
            StationUi.line(g,font,Component.literal(label),x+18,y+3,getWidth()-21,StationUi.buttonInk(active,selected));
        }
    }

    private void select(int face){
        send((menu.blockFace < 0 ? 0 : ConduitMenu.TARGET) + face);
    }
    private final String[] neighbors = new String[6];

    @Override public List<Rect2i> portraitAreas() {
        return wide ? List.of(new Rect2i(leftPos-164,topPos,160,238)) : List.of();
    }

    private boolean mapping(){return wide || compactScene&&!batching();}

    public ConduitScreen(ConduitMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 300;
        imageHeight = 238;
    }

    private IconButton button(int x, int y, int width, int action, ConduitIcons.Icon icon) {
        return addRenderableWidget(new IconButton(leftPos+x,topPos+y,width,18,icon,ignored->send(
            action==ConduitMenu.SHAFT&&Screen.hasShiftDown()?ConduitMenu.SHAFT_PAIR:
            action==ConduitMenu.LESS&&Screen.hasShiftDown()?ConduitMenu.MUCH_LESS:
            action==ConduitMenu.MORE&&Screen.hasShiftDown()?ConduitMenu.MUCH_MORE:action)));
    }

    private void send(int id) {
        if(pendingPaste!=null){
            pendingPaste=null;
            refresh();
        }
        // A new path or flow selection always returns to routing, even before the next menu update.
        if(id<20 || id==ConduitMenu.INSERT || id==ConduitMenu.EXTRACT || id==ConduitMenu.FACE
                || id>=ConduitMenu.CONFIGURE && id<=ConduitMenu.PREVIOUS_RULE || id==ConduitMenu.PASTE
                || id==ConduitMenu.FIT || id==ConduitMenu.REMOVE){
            editor=null;
            refresh();
        }
        if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }

    @Override protected void init() {
        super.init();
        compactHeader=false;
        wide=width>=464;
        if(wide)leftPos+=82;
        scene=wide?new ConduitScene(leftPos-84,topPos+118,false):new ConduitScene(leftPos+149,topPos+195,true);
        switchView=addRenderableWidget(new IconButton(leftPos+7,topPos+211,56,18,null,ignored->{
            compactScene=!compactScene;
            refresh();
        }));
        switchView.visible=!wide;
        configure=button(wide?-155:7,wide?214:164,wide?142:56,ConduitMenu.CONFIGURE,null);
        turnLeft=addRenderableWidget(new IconButton(leftPos+(wide?-155:7),topPos+(wide?214:186),26,18,null,ignored->scene.turn(-1)));
        turnRight=addRenderableWidget(new IconButton(leftPos+(wide?-39:37),topPos+(wide?214:186),26,18,null,ignored->scene.turn(1)));
        rule=button(9,87,68,ConduitMenu.NEXT_RULE,null);
        for(int i=0;i<4;i++)tabs[i]=button(8+i*71,21,69,10+i,TAB_ICONS[i]);
        for(int cell=0;cell<6;cell++){
            int face=FACE_ORDER[cell];
            faces[face]=addRenderableWidget(new FaceButton(leftPos+9+cell%3*23,topPos+44+cell/3*21,face));
        }
        faceOpen=button(9,87,68,ConduitMenu.FACE,ConduitIcons.Icon.OPEN);
        networkView=button(232,3,60,ConduitMenu.NETWORK_VIEW,ConduitIcons.Icon.COPPER_CASING);
        // The clipboard (#231): Shift widens a copy to every kind, Ctrl to every face.
        copyClip=addRenderableWidget(new IconButton(leftPos+162,topPos+3,32,18,null,ignored->send(ConduitMenu.COPY
            +ConduitClipboard.Scope.of(Screen.hasControlDown(),Screen.hasShiftDown()).ordinal())));
        pasteClip=addRenderableWidget(new IconButton(leftPos+196,topPos+3,34,18,null,ignored->{
            pendingPaste=heldClip();
            pasteArm=menu.face;
            editor=null;
            refresh();
        }));
        cancelPaste=addRenderableWidget(new IconButton(leftPos+80,topPos+66,66,21,null,ignored->cancelPaste()));
        cancelPaste.state("Back","Cancel paste","Leave both directions unchanged.",false);
        applyPaste=addRenderableWidget(new IconButton(leftPos+148,topPos+66,144,21,null,ignored->{
            if(pendingPaste!=null && pasteArm==menu.face && pendingPaste.equals(heldClip()))send(ConduitMenu.PASTE);
            else cancelPaste();
        }));
        extract=button(80,43,155,ConduitMenu.EXTRACT,ConduitIcons.Icon.EXTRACT);
        insert=button(80,66,155,ConduitMenu.INSERT,ConduitIcons.Icon.INSERT);
        extract.setHeight(21);insert.setHeight(21);
        extractChannel=button(237,43,55,ConduitMenu.EXTRACT_CHANNEL,ConduitIcons.Icon.ITEM);
        insertChannel=button(237,66,55,ConduitMenu.INSERT_CHANNEL,ConduitIcons.Icon.ITEM);
        extractChannel.setHeight(21);insertChannel.setHeight(21);
        takeFilter=addRenderableWidget(new FilterButton(80,1));
        sendFilter=addRenderableWidget(new FilterButton(190,0));
        batch=new BatchPanel();
        speed=button(8,114,75,ConduitMenu.SPEED,ConduitIcons.Icon.RATE);
        control=button(85,114,115,ConduitMenu.CONTROL,ConduitIcons.Icon.WITHOUT_SIGNAL);
        signal=button(202,114,90,ConduitMenu.SIGNAL,ConduitIcons.Icon.DIRECT);
        priorityDown=button(8,136,18,ConduitMenu.PRIORITY_DOWN,ConduitIcons.Icon.MINUS);
        priorityUp=button(88,136,18,ConduitMenu.PRIORITY_UP,ConduitIcons.Icon.PLUS);
        roundRobin=button(109,136,93,ConduitMenu.ROUND_ROBIN,ConduitIcons.Icon.ROUND_ROBIN);
        selfFeed=button(204,136,88,ConduitMenu.SELF_FEED,ConduitIcons.Icon.NO_SELF_FEED);
        invert=button(84,90,102,ConduitMenu.INVERT,ConduitIcons.Icon.INVERT);
        strong=button(190,90,102,ConduitMenu.STRONG,ConduitIcons.Icon.STRONG);
        deny=button(110,114,60,ConduitMenu.DENY,ConduitIcons.Icon.ALLOW);
        components=button(172,114,60,ConduitMenu.COMPONENTS,ConduitIcons.Icon.ANY_DATA);
        limit=button(234,114,58,ConduitMenu.LIMIT,ConduitIcons.Icon.NO_STOCK);
        less=button(183,GHOST_Y,16,ConduitMenu.LESS,ConduitIcons.Icon.MINUS);
        more=button(246,GHOST_Y,16,ConduitMenu.MORE,ConduitIcons.Icon.PLUS);
        clear=button(274,GHOST_Y,18,ConduitMenu.CLEAR,ConduitIcons.Icon.CLEAR);
        paletteInfo=addRenderableWidget(new InfoBadge(leftPos+8,topPos+161,53,47,ConduitIcons.Icon.HELP,"Samples","Copy only"));
        heatInfo=addRenderableWidget(new InfoBadge(leftPos+240,topPos+161,52,27,ConduitIcons.Icon.HEAT,"Heat","Shared"));
        fitting=addRenderableWidget(new IconButton(leftPos+237,topPos+165,57,18,null,ignored->{
            if(!menu.conduit.fitted(menu.side()))send(ConduitMenu.FIT);
            else if(Screen.hasShiftDown())send(ConduitMenu.REMOVE);
        }));
        shaft=button(237,191,57,ConduitMenu.SHAFT,null);
        refresh();
    }

    /** FTB attaches its sidebar after init. Keep its controls reachable on a 320 by 240 GUI
     * by wrapping the face grid below it. Slots and JEI targets stay fixed on both layouts. */
    private void fitOverlays(){
        boolean compact=false;
        for(var child:children()){
            if(!(child instanceof AbstractWidget widget)||!widget.visible)continue;
            if(widget instanceof invtweaks.gui.InvTweaksButton){
                // InvTweaks places its sort button over the final inventory sample.
                widget.setPosition(leftPos+259,topPos+214);
            }else if(child.getClass().getName().equals("dev.ftb.mods.ftblibrary.sidebar.SidebarGroupGuiButton")
                    &&widget.getX()<leftPos+70&&widget.getX()+widget.getWidth()>leftPos+7
                    &&widget.getY()<topPos+52&&widget.getY()+widget.getHeight()>topPos){
                compact=true;
            }
        }
        if(compact==compactHeader)return;
        compactHeader=compact;
        for(int i=0;i<tabs.length;i++){
            tabs[i].setX(leftPos+(compact?62+i*58:8+i*71));
            tabs[i].setWidth(compact?56:69);
        }
        for(int i=0;i<FACE_ORDER.length;i++)faces[FACE_ORDER[i]].setY(topPos+(compact?52:44)+i/3*21);
        faceOpen.setY(topPos+(compact?94:87));
        rule.setY(faceOpen.getY());
    }

    @Override protected void containerTick(){super.containerTick();refresh();}

    private ConduitClipboard.Clip heldClip(){
        return minecraft.player==null?null:ConduitClipboard.clip(ConduitClipboard.tool(minecraft.player));
    }

    private void cancelPaste(){
        pendingPaste=null;
        refresh();
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && pendingPaste!=null){
            cancelPaste();
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    /** Copy names the scope its modifiers pick; Paste previews what would change. The server checks both again. */
    private void clipboard(){
        var player=Minecraft.getInstance().player;
        var tool=player==null?ItemStack.EMPTY:ConduitClipboard.tool(player);
        var scope=ConduitClipboard.Scope.of(Screen.hasControlDown(),Screen.hasShiftDown());
        String kind=menu.domain().label().toLowerCase(java.util.Locale.ROOT);
        copyClip.active=!tool.isEmpty();
        copyClip.state("Copy","Copy "+ConduitClipboard.describe(scope,menu.side(),menu.domain()),
            (tool.isEmpty()?"Hold an Omni-Tool to copy.\n":"")+"Both directions. Click: this face's "+kind+". Shift: this face, every kind.\n"
            +"Ctrl: every face's "+kind+". Ctrl+Shift: the whole conduit.\nThe settings go on your Omni-Tool. Items, signals, "
            +"covers, casing and open or closed faces are never copied.",false);
        var clip=ConduitClipboard.clip(tool);
        if(pendingPaste!=null && (pasteArm!=menu.face || !pendingPaste.equals(clip)))pendingPaste=null;
        pasteClip.active=clip!=null;
        if(clip==null){
            pasteClip.state("Paste","Paste conduit settings",tool.isEmpty()?"Hold an Omni-Tool with settings copied."
                :"This Omni-Tool has nothing copied yet.",false);
            return;
        }
        var level=menu.conduit.getLevel();
        if(level==null)return;
        var preview=ConduitClipboard.paste(menu.conduit,clip,menu.side(),face->{
            var at=menu.pos.relative(face);
            return level.hasChunkAt(at)&&!level.isEmptyBlock(at)&&!(level.getBlockState(at).getBlock() instanceof CopperlineConduitBlock);
        },level.registryAccess(),false);
        int changed=preview.changed();
        pasteScope=(clip.scope().oneFace()?FACES[menu.face]:"All faces")+" · "+
            (clip.scope().oneDomain()?clip.domain().label():"All kinds")+" · Both directions";
        String description="Paste "+ConduitClipboard.describe(clip)+" onto "+ConduitClipboard.target(clip,menu.side());
        String details="Includes both directions and block-face rules.\n"
            +(changed==0?"No changes predicted.":changed+" port setting"+(changed==1?" changes.":"s change.")+" "+preview.unchanged()+" already match.")
            +(preview.skippedRules()>0?"\n"+preview.skippedRules()+" skipped. Check busy orders, fittings and available blocks.":"")
            +"\nRules for a block you may not use are left out.";
        pasteClip.state("Paste","Preview paste · "+pasteScope,description+". "+details,false);
        applyPaste.state("Apply both directions",description+" · Both directions",details,true);
    }

    private static String enabled(boolean value){return value?"on":"off";}
    private String fittingState(Direction side,ConduitPort port){
        boolean nozzle=menu.conduit.nozzle(side);
        return (nozzle?"Nozzle":"Intake")+((nozzle?port.insert:port.extract)?" armed":" off");
    }
    static boolean inputPaused(ConduitPort port){
        return port.domain==ConduitDomain.REDSTONE&&port.insert&&port.extract;
    }
    private static boolean stockActive(ConduitFilter filter){return filter.limit&&!filter.deny;}
    private boolean flow(){return takesItems()||takesFluids();}
    private static String colour(int channel){return channel<0?"Direct":ConduitPort.channelName(channel);}
    private static String shortRate(ConduitPort port){
        return switch(port.domain){
            case ITEM->port.rate()+"/s";
            case FLUID->(port.rate()>=1000?port.rate()/1000+"B":port.rate()+"mB")+"/t";
            case ENERGY->port.rate()+"/t";
            default->"";
        };
    }
    private void channel(IconButton button,int channel,String purpose){
        button.swatch=channel;
        button.icon=ConduitIcons.Icon.DIRECT;
        String label=colour(channel).replace("light ","lt. ");
        button.state(label,purpose+": "+colour(channel),
            purpose+". Only matching colours connect.\nLeft-click: next colour. Right-click: previous colour.",false);
    }

    private void direction(IconButton button,String label,boolean on,boolean paused,String where,String help){
        button.detail=!button.active?"Locked":paused?"Paused":on?"ON":"OFF";
        button.state(label,where+" · "+label+" · "+button.detail,
            button.active?help+" Click to turn "+enabled(!on)+". Filters stay unchanged.":"This fitting uses only the other direction.",on&&!paused);
    }

    private String sampleLabel(){
        String action=menu.filterSide==1?"Take":"Send";
        if(takesItems()&&menu.conduit.fitted(menu.side()))action=menu.filterSide==1?"Intake":"Eject";
        return action+" · "+(menu.blockFace<0?FACES[menu.face]:"R"+(menu.rule+1))+" #"+(menu.selected+1);
    }

    private void filterAction(FilterButton button,int side,String name,String where){
        boolean chosen=editor!=null&&!batching()&&editor.side()==side;
        String label=button.active?name+" filter":"Locked";
        button.state(chosen?"Done · "+name:label,where+" · "+name+" filter"+(chosen?" · Editing":"")+button.preview(),
            !button.active?"This fitting only supports the other direction.":chosen?"Return to flow settings. This filter is saved.":
            "Edit what "+(side==1?"leaves":"enters")+" this neighbor. Inventory and JEI copy only to this filter. Flow stays unchanged.",chosen);
    }

    private String summary(ConduitFilter filter){
        int n=0;
        for(int i=0;i<ConduitFilter.SIZE;i++)if(takesItems()?!filter.items[i].isEmpty():!filter.fluids[i].isEmpty())n++;
        if(n==0)return "All";
        return (filter.deny?"Deny ":"Allow ")+n+(filter.matchComponents?" · Exact":"");
    }

    private void overview(GuiGraphics g){
        var p=menu.port();
        boolean fitting=takesItems()&&menu.conduit.fitted(menu.side());
        String state=menu.conduit.isSideClosed(menu.side())?"Closed · Reopen face":
            fitting?fittingState(menu.side(),p):!menu.hasTarget()?"No adjacent target":
            p.insert&&p.extract?"Both directions on":p.extract?"Take only":p.insert?"Send only":"Both directions off";
        StationUi.line(g,font,Component.literal(state),75,164,150,StationUi.WARNING);
        if(fitting){
            StationUi.status(g,font,Component.literal("Use Allow samples and check the signal rule."),75,178,150,3,StationUi.PANEL_TEXT);
        }else{
            g.drawString(font,"Take",75,179,StationUi.PANEL_TEXT,false);
            g.drawString(font,"Send",75,192,StationUi.PANEL_TEXT,false);
            g.drawString(font,summary(p.extractFilter),111,179,StationUi.PANEL_TEXT,false);
            g.drawString(font,summary(p.insertFilter),111,192,StationUi.PANEL_TEXT,false);
        }
        String status=menu.precisionStatus();
        StationUi.status(g,font,Component.literal(status.isEmpty()?"Pick a filter to copy samples.":status),75,206,150,2,StationUi.PANEL_TEXT);
    }

    private void refresh(){
        if(insert==null)return;
        // A menu can arrive before its block update. Disabled widgets still render, and this
        // menu must never bind itself to a later block at the same position.
        if(menu.conduit==null){
            editor=null;
            menu.showPalette=false;
            for(var child:children())if(child instanceof AbstractWidget widget
                    &&(widget instanceof IconButton||widget instanceof InfoBadge))widget.visible=widget.active=false;
            return;
        }
        var port=menu.port();var filter=menu.filter();
        boolean flow=flow(),energy=menu.domain()==ConduitDomain.ENERGY,redstone=menu.domain()==ConduitDomain.REDSTONE;
        boolean closed=menu.conduit.isSideClosed(menu.side());
        var level=menu.conduit.getLevel();
        boolean installed=takesItems()&&menu.conduit.fitted(menu.side());
        if(editor!=null && (!editor.sameRule(menu) ||
                installed && editor.side()!=(menu.conduit.nozzle(menu.side())?0:1)))editor=null;
        if(batching()&&!menu.precisionAvailable())editor=null;
        boolean sampling=activeEditor()&&!batching();
        switchView.visible=!wide;
        control.active=extractChannel.active=selfFeed.active=true;
        menu.showPalette=(!flow||sampleTarget()!=null)&&(wide||!compactScene);
        String view=flow&&!sampling?"Details":"Samples";
        switchView.state(compactScene?view:"Map",compactScene?"Show "+view:"Show port map",
            compactScene?"Switch from the map to "+view+".":"Click a neighbor in the map to select its face.",compactScene);
        boolean editing=menu.blockFace>=0;
        scene.focus(menu.blockFace);
        configure.visible=editing||menu.hasTarget();
        configure.setX(leftPos+(wide?(editing?-126:-155):7));
        configure.setWidth(wide?(editing?84:142):56);
        configure.state(editing?(wide?"Port map":"Back"):(wide?"Configure block":"Faces"),
            editing?"Back to the port map":"Configure selected block",
            editing?"Return to neighboring blocks. Changes are saved as you go.":
            "Pick a face, choose a resource and set its flow. Aim the Omni Tool at this conduit to see exposed faces. Gold feeds the block, teal pulls from it.",editing);
        turnLeft.visible=turnRight.visible=editing&&mapping();
        turnLeft.state("<","Rotate left","Rotate the preview 90 degrees. World directions stay fixed.",false);
        turnRight.state(">","Rotate right","Rotate the preview 90 degrees. World directions stay fixed.",false);
        rule.visible=editing&&flow&&!closed;
        faceOpen.visible=!rule.visible;
        if(rule.visible)rule.state("Rule "+(menu.rule+1)+"/16","Independent colour rules",
            "Left or right click to cycle rules. Each has its own channels and filters. All enabled rules run together.\n"+
                menu.conduit.activeRules(menu.domain(),menu.side(),port.target),port.active());
        paletteInfo.visible=menu.showPalette&&(wide||!configure.visible);
        neighbor=level==null||!level.hasChunkAt(menu.pos.relative(menu.side()))?"Unloaded":
            level.getBlockState(menu.pos.relative(menu.side())).getBlock().getName().getString();
        for(int i=0;i<6;i++){
            var side=Direction.values()[i];var p=menu.conduit.port(menu.domain(),side);
            var pos=menu.pos.relative(side);
            neighbors[i]=level==null||!level.hasChunkAt(pos)?"Unloaded":level.getBlockState(pos).getBlock().getName().getString();
            if(editing){
                var face=faces[i];
                face.closed=closed;
                face.connected=menu.conduit.configured(menu.domain(),menu.side(),side);
                String title=FACES[i]+" ("+AXES[i]+") · "+neighbor;
                face.state("",title,"World face of the block "+FACES[menu.face].toLowerCase(java.util.Locale.ROOT)+
                    " of the conduit. "+(face.connected?"Configured for ":"No active rules for ")+TABS[menu.tab]+".",i==menu.blockFace);
                continue;
            }
            faces[i].selected=i==menu.face;faces[i].closed=menu.conduit.isSideClosed(side);
            faces[i].connected=CopperlineConduitBlock.connected(menu.conduit.getBlockState(),side);
            boolean extra=menu.conduit.hasAdditionalRoutes(menu.domain(),side);
            String state=faces[i].closed?"Closed to all transport":
                takesItems()&&menu.conduit.fitted(side)?fittingState(side,p):
                extra?"Block faces configured":inputPaused(p)?"Output on, input paused":p.active()?
                (p.insert&&p.extract?"Both directions":p.insert?"Send only":"Take only"):"Off for "+menu.domain().label().toLowerCase(java.util.Locale.ROOT);
            faces[i].state("",FACES[i]+" · "+neighbors[i]+" · "+state,FACES[i]+" face. "+state+".\n"+
                (faces[i].closed?"Select this face, then click Reopen to reconnect it.":
                    faces[i].connected?"A conduit or active connection is attached.":"No active arm is attached."),i==menu.face);
        }
        for(int i=0;i<4;i++)tabs[i].state(TABS[i],i==3?"Redstone ports":TABS[i]+" ports",
            i==3?"Read and send redstone through colour channels.":"Configure "+TABS[i].toLowerCase(java.util.Locale.ROOT)+" on this face.",i==menu.tab);
        insert.active=extract.active=true;
        boolean paused=inputPaused(port);
        String target=level!=null&&level.hasChunkAt(menu.pos.relative(menu.side()))
            &&level.getBlockState(menu.pos.relative(menu.side())).is(Blocks.BARREL)?"this barrel":"block";
        String where=heading()+(editing&&flow?" · Rule "+(menu.rule+1):"");
        String whenClosed=closed?"Face closed. Reopen to allow traffic. ":"";
        direction(extract,redstone?"Read signal":("Take from "+target),port.extract,paused,where,
            whenClosed+(redstone?"Read this block’s signal. Output pauses input.":"Pull "+TABS[menu.tab].toLowerCase(java.util.Locale.ROOT)+" from this neighbor."));
        direction(insert,redstone?"Send signal":("Send into "+target),port.insert,false,where,
            whenClosed+(redstone?"Send this channel’s signal and pause input.":"Deliver "+TABS[menu.tab].toLowerCase(java.util.Locale.ROOT)+" into this neighbor."));
        extract.setWidth(energy?212:155);
        insert.setWidth(energy?212:155);
        faceOpen.icon=closed?ConduitIcons.Icon.CLOSED:ConduitIcons.Icon.OPEN;
        faceOpen.state(closed?"Reopen":"Close","Whole face: "+(closed?"closed":"open"),
            (closed?"Click to reopen this face, including heat.":"Click to disconnect this face, including heat.")+
            "\nIts neighbour's facing conduit end changes too.",!closed);
        boolean transparent=menu.conduit.getBlockState().getValue(CopperlineConduitBlock.TRANSPARENT);
        networkView.icon=transparent?ConduitIcons.Icon.CLEAR_CASING:ConduitIcons.Icon.COPPER_CASING;
        networkView.state(transparent?"Clear":"Copper","Connected network casing: "+(transparent?"clear":"copper"),
            "Switch the connected network between clear and copper casing.\nClear shows moving items; copper stops those visuals.\n"+
            "You can also Shift-use the central hub with your wrench or Omni Tool. Arms still control their face.",transparent);
        clipboard();
        channel(insertChannel,port.insertChannel,redstone?"Output channel":"Send channel");
        channel(extractChannel,port.extractChannel,redstone?"Input channel":"Take channel");
        speed.state(shortRate(port),"Extraction rate: "+port.rateLabel(),
            "Extraction rate: "+port.rateLabel()+".\nClick to cycle the available rates. Every rate is free.",false);
        control.icon=switch(port.control){
            case ALWAYS->ConduitIcons.Icon.ALWAYS;case WITH_SIGNAL->ConduitIcons.Icon.WITH_SIGNAL;
            case WITHOUT_SIGNAL->ConduitIcons.Icon.WITHOUT_SIGNAL;case NEVER->ConduitIcons.Icon.NEVER;
        };
        control.state(port.control.label(),"Extraction redstone rule: "+port.control.label(),
            "Extract: "+port.control.label()+".\nClick to change when this face may pull.",port.control==ConduitPort.Control.ALWAYS);
        signal.swatch=port.signalChannel;signal.icon=ConduitIcons.Icon.DIRECT;
        signal.state(colour(port.signalChannel),"Extraction signal source: "+colour(port.signalChannel),
            (port.signalChannel<0?"Read redstone directly at this conduit.":"Read the "+colour(port.signalChannel)+" redstone channel.")+
            "\nLeft-click: next source. Right-click: previous source.",false);
        priorityDown.state("","Lower insertion priority","Higher-priority receivers are served first. Minimum: "+ConduitPort.MIN_PRIORITY+".",false);
        priorityUp.state("","Raise insertion priority","Higher-priority receivers are served first. Maximum: "+ConduitPort.MAX_PRIORITY+".",false);
        priorityDown.active=port.priority>ConduitPort.MIN_PRIORITY;priorityUp.active=port.priority<ConduitPort.MAX_PRIORITY;
        roundRobin.icon=port.roundRobin?ConduitIcons.Icon.ROUND_ROBIN:ConduitIcons.Icon.NEAREST;
        roundRobin.state(port.roundRobin?"Round robin":"Nearest","Routing: "+(port.roundRobin?"round robin":"nearest first"),
            port.roundRobin?"Round robin: receivers of equal priority take turns.\nClick for nearest first.":
                "Nearest first: always serve the closest receiver of equal priority.\nClick for round robin.",port.roundRobin);
        selfFeed.icon=port.selfFeed?ConduitIcons.Icon.SELF_FEED:ConduitIcons.Icon.NO_SELF_FEED;
        selfFeed.state("Self-feed","Self-feed: "+enabled(port.selfFeed),
            "Allow this face to return items or fluid to the same block it pulls from.\nCurrently "+enabled(port.selfFeed)+".",port.selfFeed);
        invert.state("Invert","Invert output: "+enabled(port.invert),
            "When enabled, output 15 while the channel is off, and nothing while it is on.",port.invert);
        strong.state("Strong","Strong output: "+enabled(port.strong),
            "Power the adjacent block strongly so it also powers what touches it.",port.strong);
        takeFilter.visible=sendFilter.visible=flow;
        takeFilter.active=!installed||!menu.conduit.nozzle(menu.side());
        sendFilter.active=!installed||menu.conduit.nozzle(menu.side());
        filterAction(takeFilter,1,installed?"Intake":"Take",where);
        filterAction(sendFilter,0,installed?"Eject":"Send",where);
        deny.icon=filter.deny?ConduitIcons.Icon.DENY:ConduitIcons.Icon.ALLOW;
        deny.state(filter.deny?"Deny":"Allow","Filter: "+(filter.deny?"deny samples":"allow samples"),
            filter.deny?"Allow everything except these samples. An empty filter allows everything.\nStock levels apply only in Allow mode.":
                "Allow only these samples. An empty filter allows everything.",filter.deny);
        components.icon=filter.matchComponents?ConduitIcons.Icon.EXACT:ConduitIcons.Icon.ANY_DATA;
        components.state(filter.matchComponents?"Exact":"Any","Match "+(filter.matchComponents?"exact data":"any data"),
            "Exact also matches damage, enchantments and other item or fluid data.\nCurrently "+(filter.matchComponents?"exact":"any data")+".",filter.matchComponents);
        boolean stock=stockActive(filter);
        limit.active=!filter.deny;
        limit.icon=stock?ConduitIcons.Icon.STOCK:ConduitIcons.Icon.NO_STOCK;
        limit.state(menu.filterSide==1?"Keep":"Cap","Stock levels: "+(filter.deny&&filter.limit?"paused":enabled(stock)),
            filter.deny?"Switch to Allow to "+(filter.limit?"resume saved stock levels.":"enable stock levels."):
                (menu.filterSide==1?"Leave this many in the source.":"Fill the destination up to this amount.")+" This is a stock level, not a batch size.",stock);
        less.state("","Lower selected sample amount","Lower this sample by "+(takesFluids()?"100 mB":"one")+". Hold Shift for "+(takesFluids()?"1,000 mB":"eight")+".",false);
        more.state("","Raise selected sample amount","Raise this sample by "+(takesFluids()?"100 mB":"one")+". Hold Shift for "+(takesFluids()?"1,000 mB":"eight")+".",false);
        clear.state("","Clear selected filter","Remove all nine samples and reset the switches of this filter.",false);
        boolean sample=takesItems()?!filter.items[menu.selected].isEmpty():takesFluids()&&!filter.fluids[menu.selected].isEmpty();
        less.active=more.active=sample;
        insertChannel.visible=extractChannel.visible=!energy;
        speed.visible=control.visible=signal.visible=!redstone&&editor==null;
        priorityDown.visible=priorityUp.visible=roundRobin.visible=selfFeed.visible=flow&&editor==null;
        invert.visible=strong.visible=redstone;
        deny.visible=components.visible=limit.visible=less.visible=more.visible=clear.visible=sampling;
        paletteInfo.detail(flow?where+" · "+(menu.filterSide==1?"Take":"Send")+" filter · Slot "+(menu.selected+1):"Read-only inventory",
            flow?"Click an inventory item to copy a sample; nothing is moved or consumed.\n"+
                (takesFluids()?"Fluid containers supply their contained fluid. ":"")+"You can also drag from JEI.\n"+
                "Select a sample to edit its amount. Right-click a sample to remove it.":
                "Your inventory is shown for reference. Items and fluids use it as a copy-only filter palette.");
        paletteInfo.caption=flow?"Copy only":"Read only";
        boolean coupled=menu.conduit.shaftOpen(menu.side());
        shaft.visible=!editing;
        shaft.active=!closed;
        String speedLabel=menu.conduit.isOverStressed()?"Overstressed":menu.conduit.shaftSpeed(menu.side())+" RPM";
        shaft.state(coupled?"Cut shaft":"Link shaft","Shaft · "+FACES[menu.face]+" · "+(coupled?"linked · ":"cut · ")+speedLabel,
                closed?"Reopen this arm to change its shaft.":
                "Click to "+(coupled?"cut":"link")+" this end. Shift-click for both ends. Fit another axis for a 1:1 bevel turn. Conflicting drives can break blocks.",coupled);
        deny.active=components.active=clear.active=true;
        if(sampling&&menu.filterSide==1&&menu.precisionBusy()){
            deny.active=components.active=clear.active=less.active=more.active=limit.active=false;
        }
        refreshFitting(port,editing,closed);
        batch.refresh(where);
        // Preview the actual Omni-Tool scope instead of implying that a settings paste edits one filter.
        applyPaste.visible=cancelPaste.visible=pendingPaste!=null;
        extract.visible=insert.visible=pendingPaste==null;
        if(pendingPaste!=null)insertChannel.visible=extractChannel.visible=false;
        heatInfo.detail("Heat: shared automatically","Heat flows automatically across open connected faces. It has no separate insert or extract switches.\n"+
            "Closing a whole face also disconnects heat."+(menu.conduit.telemetry().isEmpty()?"":"\n\n"+menu.conduit.telemetry()));
    }

    private void refreshFitting(ConduitPort port,boolean editing,boolean closed){
        var side=menu.side();
        var filter=menu.filter();
        var level=menu.conduit.getLevel();
        var at=menu.pos.relative(side);
        boolean installed=takesItems()&&menu.conduit.fitted(side);
        var state=level!=null&&level.hasChunkAt(at)?level.getBlockState(at):null;
        boolean open=state!=null&&(state.is(Blocks.AIR)||state.is(Blocks.CAVE_AIR)||state.is(Blocks.WATER));
        fitting.visible=takesItems()&&!editing&&(installed||open);
        heatInfo.visible=!fitting.visible;
        insert.active=extract.active=true;
        shaft.active=!closed&&!menu.conduit.fitted(side);
        if(!fitting.visible)return;
        boolean nozzle=menu.conduit.nozzle(side);
        var part=minecraft.player.getOffhandItem();
        boolean dropper=part.is(net.minecraft.world.item.Items.DROPPER);
        boolean hopper=part.is(net.minecraft.world.item.Items.HOPPER);
        fitting.active=installed||!closed&&(dropper||hopper)&&!menu.conduit.shaftOpen(side)
            &&!menu.conduit.hasAdditionalRoutes(ConduitDomain.ITEM,side);
        if(!installed){
            fitting.state(dropper?"Fit out":hopper?"Fit in":"Fit port","World fitting · "+FACES[menu.face],
                "Put a plain Dropper (eject) or Hopper (collect) in your off hand. Click to install one on this open arm. Disconnect shafts and extra item rules first. Starts paused.",false);
            return;
        }
        String name=nozzle?"Nozzle":"Intake";
        fitting.state(name,name+" · "+menu.fittingStatus(),
            (nozzle?"Use an opposite barrel set to Send on the same colour. Release into water or over a solid floor.":
                "Collect unowned, pickup-ready items in the adjacent cell into matching receivers.")+
            "\nSet Allow samples and signal first. Click Eject or Collect last. Stay online in this dimension. Shift-click to recover.",true);
        insert.active=nozzle;
        extract.active=!nozzle;
        direction(insert,"Eject",nozzle&&port.insert,false,heading(),"World nozzle. Release from the opposite barrel.");
        direction(extract,"Collect",!nozzle&&port.extract,false,heading(),"World intake. Collect from this cell.");
        insertChannel.visible=nozzle;
        extractChannel.visible=!nozzle;
        priorityDown.visible=priorityUp.visible=selfFeed.visible=false;
        roundRobin.visible=!nozzle&&editor==null;
        int rate=Math.min(8,port.rate());
        speed.state(rate+"/s","World transfer · "+rate+" items/s","One packet per pulse, up to four items every ten ticks. Click to cycle 1, 4 or 8 items/s.",false);
        control.state(port.control.label(),name+" · "+port.control.label(),"Click to change when this fitting may run.",port.control==ConduitPort.Control.ALWAYS);
        deny.state(filter.deny?"Paused":"Allow","Fitting allowlist","An empty list or Deny pauses transfers.",filter.deny);
        limit.state(nozzle?"Cap":"Keep","Adjacent cell stock",nozzle?"Fill to the sample count.":"Leave the sample count in the cell.",stockActive(filter));
    }

    /** Shared with JEI; ghost samples never consume the player's items. */
    public boolean overGhost(int i,double x,double y){
        int sx=leftPos+GHOST_X+i*GHOST_STEP,sy=topPos+GHOST_Y;
        return x>=sx&&x<sx+18&&y>=sy&&y<sy+18;
    }
    public boolean takesItems(){return menu.conduit!=null&&menu.domain()==ConduitDomain.ITEM;}
    public boolean takesFluids(){return menu.conduit!=null&&menu.domain()==ConduitDomain.FLUID;}
    public void acceptJei(FilterTarget target,int slot,ItemStack item,FluidStack fluid){
        if(target==null||target!=sampleTarget()||menu.conduit==null||minecraft==null||minecraft.screen!=this)return;
        PacketDistributor.sendToServer(ConduitGhostPayload.forMenu(menu,slot,item.isEmpty()?ItemStack.EMPTY:item.copyWithCount(1),
            fluid.isEmpty()?FluidStack.EMPTY:fluid.copyWithAmount(ConduitFilter.BUCKET)));
    }

    @Override protected void slotClicked(Slot slot,int index,int button,ClickType type){
        // A hotkey can still refer to the old hovered slot after closing the palette.
        if(slot!=null && menu.showPalette && sampleTarget()!=null)super.slotClicked(slot,index,button,type);
    }

    @Override public boolean mouseClicked(double x,double y,int button){
        if(menu.conduit!=null&&mapping()&&button==0){
            int i=scene.pick(x,y);
            if(i>=0){faces[i].playDownSound(minecraft.getSoundManager());select(i);return true;}
        }
        if(activeEditor())for(int i=0;i<ConduitFilter.SIZE;i++)if(overGhost(i,x,y)){
            if(batching()||sampleTarget()==null){
                if(button==0)send(100+i);
                return true;
            }
            if(button==0||button==1)send(button==1?110+i:100+i);return true;
        }
        if(button==1){
            if(rule.visible&&rule.isMouseOver(x,y)){send(ConduitMenu.PREVIOUS_RULE);return true;}
            IconButton[] colours={insertChannel,extractChannel,signal};
            int[] actions={ConduitMenu.INSERT_CHANNEL_BACK,ConduitMenu.EXTRACT_CHANNEL_BACK,ConduitMenu.SIGNAL_BACK};
            for(int i=0;i<colours.length;i++)if(colours[i]!=null&&colours[i].visible&&colours[i].active&&colours[i].isMouseOver(x,y)){
                colours[i].playDownSound(minecraft.getSoundManager());send(actions[i]);return true;
            }
        }
        return super.mouseClicked(x,y,button);
    }

    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY){
        int x=leftPos,y=topPos;
        StationUi.frame(graphics,x,y,imageWidth,imageHeight,StationArt.PORTS);
        if(menu.conduit==null)return;
        if(mapping()){
            if(!wide&&!configure.visible){
                StationUi.rim(graphics,x+9,y+157,52,52);
                StationArt.PORTS.draw(graphics,x+12,y+160,46,46);
                StationLoop.draw(graphics::fill,net.minecraft.Util.getMillis(),x+12,y+160,46,46,StationArt.PORTS.sparkColor(),true);
            }
            int hover=scene.pick(mouseX,mouseY);
            var port=menu.port();
            String state=menu.conduit.isSideClosed(menu.side())?"Face closed":
                takesItems()&&menu.conduit.fitted(menu.side())?fittingState(menu.side(),port):
                inputPaused(port)?"Output only":
                port.insert&&port.extract?"Both directions":port.insert?"Send only":port.extract?"Take only":"Off";
            scene.draw(graphics,menu,hover,menu.blockFace<0?heading():FACES[menu.face]+" · "+neighbor+" · "+state,TABS[menu.tab]+" · "+state);
        }
        if(compactHeader)StationUi.panel(graphics,x+1,y+2,59,49);
        if(flow()&&editor==null&&(wide||!compactScene))StationUi.panel(graphics,x+68,y+158,163,74);
        if(flow()&&editor==null)StationUi.panel(graphics,x+7,y+135,100,20);
        if(batching())StationUi.panel(graphics,x+8,y+182,284,50);
        if(activeEditor())StationUi.panel(graphics,x+7,y+113,101,20);
        for(var slot:menu.slots)if(slot.isActive())StationUi.slot(graphics,x+slot.x,y+slot.y,flow());
        if(!activeEditor())return;
        var filter=menu.filter();
        for(int i=0;i<ConduitFilter.SIZE;i++){
            int sx=x+GHOST_X+i*GHOST_STEP,sy=y+GHOST_Y;
            StationUi.ghostSlot(graphics,sx+1,sy+1);
            if(i==menu.selected)graphics.renderOutline(sx-1,sy-1,20,20,StationUi.COPPER);
            if(takesItems()&&!filter.items[i].isEmpty()){
                graphics.renderItem(filter.items[i],sx+1,sy+1);
                if(batching()&&menu.port().precision().mode()==Mode.RECIPE_RATIO)
                    graphics.renderItemDecorations(font,filter.items[i],sx+1,sy+1,Integer.toString(menu.port().precision().count(i)));
                else if(!batching()&&stockActive(filter))graphics.renderItemDecorations(font,filter.items[i],sx+1,sy+1);
            }else if(takesFluids()&&!filter.fluids[i].isEmpty()){
                fluid(graphics,filter.fluids[i],sx+1,sy+1);
                if(stockActive(filter)){
                    String amount=fluidAmount(filter.fluids[i].getAmount());
                    float scale=Math.min(1f,16f/font.width(amount));
                    graphics.pose().pushPose();graphics.pose().translate(sx+17,sy+17,200);graphics.pose().scale(scale,scale,1f);
                    graphics.drawString(font,amount,-font.width(amount),-9,0xffffff,true);graphics.pose().popPose();
                }
            }
        }
    }
    private static String fluidAmount(int amount){return amount%1000==0?amount/1000+"B":amount+"mB";}
    private void fluid(GuiGraphics graphics,FluidStack fluid,int x,int y){
        if(fluid.isEmpty())return;
        var extension=IClientFluidTypeExtensions.of(fluid.getFluid());
        var texture=extension.getStillTexture(fluid);
        if(texture==null)return;
        var sprite=minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
        int tint=extension.getTintColor(fluid);
        graphics.blit(x,y,0,16,16,sprite,((tint>>16)&255)/255f,((tint>>8)&255)/255f,(tint&255)/255f,1f);
    }

    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY){
        if(menu.conduit==null){
            StationUi.status(graphics,font,Component.literal("Conduit unavailable. Close this screen and reopen the conduit once it loads."),12,83,276,3,StationUi.INK);
            return;
        }
        int start=compactHeader?62:8;
        String header=heading();
        if(compactHeader&&menu.blockFace>=0)header=FACES[menu.face].charAt(0)+" → "+FACES[menu.blockFace]+" · "+neighbor;
        if(menu.conduit.isSideClosed(menu.side()))header=FACES[menu.face]+" · Closed · "+neighbor;
        StationUi.line(graphics,font,Component.literal(header),start,7,159-start,StationUi.INK);
        if(pendingPaste!=null){
            StationUi.panel(graphics,80,43,212,21);
            graphics.drawCenteredString(font,pasteScope,186,49,StationUi.WARNING);
        }
        if(flow()){
            if(editor!=null){
                if(!activeEditor()){
                    graphics.drawString(font,"Waiting for the selected filter…",9,124,StationUi.INK,false);
                    return;
                }
                graphics.drawCenteredString(font,sampleLabel(),58,119,StationUi.PANEL_TEXT);
                if(batching()){
                    batch.draw(graphics);
                    return;
                }
                if(sampleTarget()==null)StationUi.status(graphics,font,Component.literal("Finish the current batch before editing Take samples."),76,167,149,4,StationUi.INK);
                var filter=menu.filter();
                String amount=takesItems()?(filter.items[menu.selected].isEmpty()?"Empty":"×"+filter.items[menu.selected].getCount()):
                    filter.fluids[menu.selected].isEmpty()?"Empty":fluidAmount(filter.fluids[menu.selected].getAmount());
                StationUi.line(graphics,font,Component.literal(amount),202,141,42,StationUi.INK);
            }else{
                boolean fitted=takesItems()&&menu.conduit.fitted(menu.side());
                if(!fitted)graphics.drawCenteredString(font,"Prio "+menu.port().priority,57,141,StationUi.PANEL_TEXT);
                else StationUi.line(graphics,font,Component.literal(menu.fittingStatus()),12,141,91,StationUi.PANEL_TEXT);
                if(wide||!compactScene)overview(graphics);
            }
        }else{
            String text=menu.domain()==ConduitDomain.REDSTONE?
                "Output pauses input on this face. Each direction has its own signal channel.":
                "Generators can push FE through an open face. Default FE delivery is "+
                (menu.blockFace<0||menu.port().target==menu.side().getOpposite()?"on.":"off.");
            StationUi.status(graphics,font,Component.literal(text),9,speed.visible?138:116,281,2,StationUi.MUTED);
        }
    }

    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partial){
        fitOverlays();
        super.render(graphics,mouseX,mouseY,partial);
        renderTooltip(graphics,mouseX,mouseY);
        if(menu.conduit!=null&&mapping()){
            int i=scene.pick(mouseX,mouseY);
            if(i>=0)graphics.renderTooltip(font,faces[i].getMessage(),mouseX,mouseY);
        }
        if(!activeEditor())return;
        var filter=menu.filter();
        for(int i=0;i<ConduitFilter.SIZE;i++)if(overGhost(i,mouseX,mouseY)){
            if(takesItems()&&!filter.items[i].isEmpty())graphics.renderTooltip(font,filter.items[i],mouseX,mouseY);
            else if(takesFluids()&&!filter.fluids[i].isEmpty()){
                List<Component> lines=new ArrayList<>();lines.add(filter.fluids[i].getHoverName());
                if(stockActive(filter))lines.add(Component.literal(filter.fluids[i].getAmount()+" mB stock level"));
                graphics.renderComponentTooltip(font,lines,mouseX,mouseY);
            }
        }
    }

    /** A separate view of Take. Ghost clicks select a ratio ingredient, never replace it or set a reserve. */
    private final class BatchPanel {
        private final IconButton open=addRenderableWidget(new IconButton(leftPos+244,topPos+90,48,19,null,
            ignored->editFilter(1,true)));
        private final IconButton mode=button(110,114,182,ConduitMenu.PRECISION_MODE,null);
        private final IconButton smaller=button(183,GHOST_Y,18,ConduitMenu.AMOUNT_DOWN,ConduitIcons.Icon.MINUS);
        private final IconButton larger=button(274,GHOST_Y,18,ConduitMenu.AMOUNT_UP,ConduitIcons.Icon.PLUS);
        private final IconButton fewer=button(183,GHOST_Y,18,ConduitMenu.RATIO_DOWN,ConduitIcons.Icon.MINUS);
        private final IconButton extra=button(274,GHOST_Y,18,ConduitMenu.RATIO_UP,ConduitIcons.Icon.PLUS);
        private final IconButton cap=button(8,159,92,ConduitMenu.BATCH_CAP,null);
        private final IconButton pulse=button(104,159,92,ConduitMenu.BATCH_PULSE,null);
        private final IconButton wait=button(200,159,92,ConduitMenu.BATCH_WAIT,null);

        void refresh(String where){
            boolean available=menu.precisionAvailable();
            open.visible=available;
            takeFilter.setWidth(available?80:102);
            sendFilter.setX(leftPos+(available?162:190));
            sendFilter.setWidth(available?80:102);
            var settings=menu.port().precision();
            boolean enabled=available&&settings.mode()!=Mode.OFF;
            boolean ratio=settings.mode()==Mode.RECIPE_RATIO;
            boolean held=menu.precisionBusy();
            boolean show=batching()&&activeEditor();
            open.state(batching()?"Done":enabled?"Batch ON":"Batch",where+" · Take batches · "+label(settings),
                batching()?"Return to flow settings.":"Set the Take order and quantity. Set aside stock separately in Take filter.",batching()||enabled);
            if(held)extractChannel.active=selfFeed.active=false;
            if(enabled&&settings.pulse()){
                control.active=false;
                control.state("Per pulse","One order per pulse","Use Batch to change this. Pick the signal source on the right.",true);
            }
            if(batching()){
                switchView.visible=shaft.visible=heatInfo.visible=fitting.visible=false;
                if(!wide)configure.visible=turnLeft.visible=turnRight.visible=false;
            }
            mode.visible=show;
            cap.visible=pulse.visible=show&&enabled;
            wait.visible=fewer.visible=extra.visible=show&&ratio;
            smaller.visible=larger.visible=show&&enabled&&!ratio;
            if(!show)return;

            boolean sample=!menu.filter().items[menu.selected].isEmpty();
            mode.active=cap.active=pulse.active=wait.active=!held;
            fewer.active=!held&&sample&&settings.count(menu.selected)>1;
            extra.active=!held&&sample&&settings.count(menu.selected)<64;
            smaller.active=!held&&settings.amount()>1;
            larger.active=!held&&settings.amount()<64;
            mode.state("Take order · "+label(settings),"Take order · "+label(settings)+" · "+menu.precisionStatus(),
                "Cycle first match, source slots, item types, recipe ratio and off. Switching off resets batch settings.",enabled);
            smaller.state("","Reduce turn size · "+settings.amount(),"Take up to one fewer item per turn.",false);
            larger.state("","Increase turn size · "+settings.amount(),"Take up to one more item per turn.",false);
            fewer.state("","Reduce ingredient "+(menu.selected+1)+" · "+settings.count(menu.selected),"Use one fewer per recipe. Keep stays unchanged.",false);
            extra.state("","Increase ingredient "+(menu.selected+1)+" · "+settings.count(menu.selected),"Use one more per recipe. Keep stays unchanged.",false);
            String ceiling=settings.cap()==0?"No batch cap":"Batch cap "+settings.cap();
            cap.state(ceiling,"Receiver · "+ceiling,"Maximum of each item at the receiver. Its Send filter still applies.",settings.cap()!=0);
            pulse.state(settings.pulse()?"Per pulse":"Signal rule","Take · "+(settings.pulse()?"One order per pulse":"Use signal rule"),
                "Per pulse starts one order on a rising edge. Signal rule uses the normal Take control.",settings.pulse());
            wait.state(settings.waitForBatch()?"Wait for all":"Stream parts","Recipe delivery",
                "Wait for all ingredients or send in slot order as stocked. An unfinished order holds its receiver.",settings.waitForBatch());
        }

        private String label(ConduitPrecision settings){
            return switch(settings.mode()){
                case OFF->"Off";
                case FIRST_MATCH->"First match";
                case SLOT_ROUND_ROBIN->"Rotate slots";
                case ITEM_ROUND_ROBIN->"Rotate items";
                case RECIPE_RATIO->"Recipe ratio";
            };
        }

        void draw(GuiGraphics g){
            var settings=menu.port().precision();
            String hint=switch(settings.mode()){
                case OFF->"Choose a Take order above. Use Take filter for samples and Keep for stock left behind.";
                case FIRST_MATCH->"Use the first matching stack. Turn size is a maximum, subject to the transfer rate.";
                case SLOT_ROUND_ROBIN->"Take turns by source slot. Turn size is a maximum.";
                case ITEM_ROUND_ROBIN->"Take turns by distinct item. Extra stacks of one type share its turn.";
                case RECIPE_RATIO->"Pick a Take sample above for its recipe count. Set Allow and Keep separately in Take filter.";
            };
            if(settings.mode()==Mode.RECIPE_RATIO){
                String text=menu.filter().items[menu.selected].isEmpty()?"Pick sample":"Recipe ×"+settings.count(menu.selected);
                g.drawString(font,text,237-font.width(text)/2,141,StationUi.INK,false);
            }else if(settings.mode()!=Mode.OFF){
                String text="Up to "+settings.amount();
                g.drawString(font,text,237-font.width(text)/2,141,StationUi.INK,false);
            }
            String status=menu.precisionStatus();
            if(menu.precisionBusy()){
                status+=" · "+menu.precisionRemaining()+" left";
                hint="Finish this order before changing the Take filter, channel or batch. Keep the original receiver connected.";
            }
            if(status.isEmpty())status="Ordinary transfers";
            StationUi.line(g,font,Component.literal(status),14,188,272,StationUi.WARNING);
            StationUi.status(g,font,Component.literal(hint),14,201,237,3,StationUi.PANEL_TEXT);
        }
    }

    private static class IconButton extends Button {
        ConduitIcons.Icon icon;
        boolean selected;
        int swatch=-2;
        String label="",tip="",detail="";
        IconButton(int x,int y,int width,int height,ConduitIcons.Icon icon,OnPress action){
            super(x,y,width,height,Component.empty(),action,DEFAULT_NARRATION);
            this.icon=icon;setTooltipDelay(java.time.Duration.ofMillis(250));
        }
        void state(String label,String name,String explanation,boolean selected){
            this.label=label;this.selected=selected;
            Component message=Component.literal(name);
            if(!getMessage().equals(message))setMessage(message);
            String full=name+"\n"+explanation;
            if(!tip.equals(full)){tip=full;setTooltip(Tooltip.create(Component.literal(full)));}
        }
        protected void background(GuiGraphics graphics){
            int x=getX(),y=getY(),width=getWidth(),height=getHeight();
            StationUi.buttonFace(graphics,x,y,width,height,active,isHoveredOrFocused(),selected,false);
        }
        @Override protected void renderWidget(GuiGraphics graphics,int mouseX,int mouseY,float partial){
            background(graphics);
            int x=getX(),y=getY(),ink=StationUi.buttonInk(active,selected);
            if(icon==null){
                var font=Minecraft.getInstance().font;
                graphics.drawString(font,label,x+(getWidth()-font.width(label))/2,y+5,ink,false);
                return;
            }
            if(swatch>=0){
                int rgb=DyeColor.byId(swatch).getTextureDiffuseColor();
                int light=299*((rgb>>16)&255)+587*((rgb>>8)&255)+114*(rgb&255);
                graphics.fill(x+3,y+3,x+15,y+15,0xff000000|rgb);
                graphics.renderOutline(x+3,y+3,12,12,StationUi.PAPER_LIGHT);
                String number=Integer.toString(swatch+1);
                graphics.drawString(Minecraft.getInstance().font,number,x+9-Minecraft.getInstance().font.width(number)/2,y+6,light>140000?0xff161612:0xffffffff,false);
            }else ConduitIcons.draw(graphics,icon,x+(label.isEmpty()?(getWidth()-16)/2:2),y+(getHeight()-16)/2,ink);
            if(!detail.isEmpty()){
                var font=Minecraft.getInstance().font;
                int edge=x+getWidth()-font.width(detail)-5;
                StationUi.line(graphics,font,Component.literal(label),x+19,y+6,edge-x-21,ink);
                graphics.drawString(font,detail,edge,y+6,!active?ink:selected?StationUi.SUCCESS:StationUi.WARNING,false);
            }else if(!label.isEmpty()){
                int inset=swatch>=0?17:getWidth()==56?18:20;
                StationUi.line(graphics,Minecraft.getInstance().font,Component.literal(label),x+inset,y+(getHeight()-8)/2,getWidth()-inset-2,ink);
            }
        }
    }

    private final class FaceButton extends IconButton {
        final int face;
        boolean closed,connected;
        FaceButton(int x,int y,int face){super(x,y,22,20,ConduitIcons.Icon.ITEM,ignored->select(face));this.face=face;}
        @Override protected void renderWidget(GuiGraphics graphics,int mouseX,int mouseY,float partial){
            background(graphics);
            ConduitIcons.face(graphics,Direction.values()[face],getX()+2,getY()+2,closed?StationUi.ERROR:StationUi.PANEL_TEXT);
            graphics.drawString(font,FACES[face].substring(0,1),getX()+14,getY()+10,StationUi.PANEL_TEXT,false);
            if(menu.blockFace<0&&menu.conduit.shaftOpen(Direction.values()[face]))
                graphics.fill(getX()+2,getY()+16,getX()+11,getY()+18,StationUi.WARNING);
            if(closed)graphics.fill(getX()+16,getY()+3,getX()+20,getY()+5,StationUi.ERROR);
            else if(connected)graphics.fill(getX()+17,getY()+2,getX()+20,getY()+5,StationUi.SUCCESS);
        }
    }

    private static final class InfoBadge extends AbstractWidget {
        final ConduitIcons.Icon icon;
        final String title;
        String caption,tip="";
        InfoBadge(int x,int y,int width,int height,ConduitIcons.Icon icon,String title,String caption){
            super(x,y,width,height,Component.literal(title));this.icon=icon;this.title=title;this.caption=caption;
        }
        void detail(String name,String explanation){
            Component message=Component.literal(name);if(!getMessage().equals(message))setMessage(message);
            if(!tip.equals(explanation)){tip=explanation;setTooltip(Tooltip.create(Component.literal(explanation)));}
        }
        @Override protected void renderWidget(GuiGraphics graphics,int mouseX,int mouseY,float partial){
            var font=Minecraft.getInstance().font;
            if(getHeight()<32){
                ConduitIcons.draw(graphics,icon,getX()+2,getY()+5,StationUi.COPPER);
                graphics.drawString(font,title,getX()+22,getY()+9,StationUi.INK,false);
                return;
            }
            ConduitIcons.draw(graphics,icon,getX()+getWidth()/2-8,getY()+3,icon==ConduitIcons.Icon.HEAT?StationUi.COPPER:StationUi.MUTED);
            graphics.drawString(font,title,getX()+(getWidth()-font.width(title))/2,getY()+23,StationUi.INK,false);
            graphics.drawString(font,caption,getX()+(getWidth()-font.width(caption))/2,getY()+35,StationUi.MUTED,false);
            if(isFocused())graphics.renderOutline(getX(),getY(),getWidth(),getHeight(),StationUi.COPPER);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output){
            output.add(NarratedElementType.TITLE,getMessage());output.add(NarratedElementType.USAGE,Component.literal(tip));
        }
    }

    public int guiLeft(){return leftPos;}
    public int guiTop(){return topPos;}
}
