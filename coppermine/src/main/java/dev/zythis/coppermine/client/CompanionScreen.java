package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CompanionMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The right-hand panel switches between orders and linked sites without moving a single inventory slot. */
public final class CompanionScreen extends TransferDockScreen<CompanionMenu> implements BeltTabHost {
    private static final String[] MODES={"Assist","Defend","Explore","Follow"};
    private static final String[] MODE_TIPS={
            "Gather marked drops when your pockets are full.","Stay near you and guard against hostiles.",
            "Scout nearby terrain and record discoveries.","Stay with you while producing and defending."};
    private static final String[] TIPS={
            "Fit an Omni-Tool for defense, mining and work links. Mend it with its core material.",
            "Spring Cells store drive work for production and refining. Higher tiers hold more charge.",
            "An Advanced or Industrial Water Mill winds the drive. Crouch-use one for the refinery rack.",
            "A thermal panel recharges in open daylight and can feed an installed Solar Hearth.",
            "An Artisan Golem adds processing, cutting, smelting and fabrication.",
            "An Assembly Golem adds sequenced assembly, including tools and fluids.",
            "A Mixer Golem adds mixing and fabrication.",
            "A Press Golem adds pressing and compacting.",
            "A Gardener Golem tends linked pots. Turn on Garden for nearby crops and pots too."};
    private static final int SIDE=173, CARD=72, ROWS=4, FIRST=55, PITCH=29;
    private final List<ItemStack> guides=CompanionMenu.fittingGuides();
    private final Button[] modes=new Button[MODES.length],remove=new Button[ROWS];
    private Button table,refine,run,production,garden,mine,compress,route,link,prev,next,clear,confirm,cancel;
    private int shownDriveState=-1, page, pending=-1, headerX;
    private String question="";
    private boolean routes;
    private List<CompanionMenu.Link> sites=List.of();
    private CompanionMenu.Link current;

    CompanionScreen(CompanionMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=CompanionMenu.WIDTH;
        imageHeight=240;
    }
    @Override protected void init(){
        super.init();
        // Reserve the real transfer slot even at Minecraft's smallest GUI width.
        leftPos=Math.min(leftPos,Math.max(2,width-imageWidth-TransferDockUi.MIN_WIDTH-6));
        initTransferDock();
        for(int i=0;i<MODES.length;i++){
            int id=i==3?CompanionMenu.FOLLOW:i;
            modes[i]=button(7+(i%2)*82,15+(i/2)*17,80,MODES[i],
                    MODE_TIPS[i]+" A mode change recalls your companion and clears its links.",
                    ()->recall(id));
        }
        cancel=button(7,32,80,"Cancel","Keep the route.",this::cancelPrompt);
        confirm=button(89,32,80,"Unlink","Confirm removing the link or links shown above.",()->{
            if(pending>=0&&menu.getCarried().isEmpty()){stationButton(pending);cancelPrompt();}
        });
        route=button(SIDE,17,CARD,"Links","Manage linked work sites. Tend pots in batches, mine between jobs and unload at a table when space runs low.",()->{
            routes=!routes;
            page=Math.max(0,sites.indexOf(current))/ROWS;
            cancelPrompt();
        });
        link=command(CompanionMenu.LINK,35,"Link site","Fit an Omni-Tool here. Then click Link site and crouch-use your own Omni-Tool on a pot, Cobbleforge, Hand Crank, Project Table or Advanced Refinery.");
        production=command(CompanionMenu.PRODUCTION,55,"Production","Assign a recipe to craft while travelling or working.");
        table=command(CompanionMenu.WORKBENCH,73,"Workbench","Use a Project Table on your companion to fit the workshop.");
        refine=command(CompanionMenu.REFINERY,91,"Refinery","Fit an Advanced Refinery. Use water and lava buckets on the companion to fill it.");
        run=command(CompanionMenu.TOGGLE,109,"Start","Start the refinery.");
        garden=command(CompanionMenu.GARDEN,129,"Garden","With a Gardener fitted, tend nearby pots and replant ripe crops. Linked pots stay on the route either way.");
        mine=command(CompanionMenu.MINE,147,"Mine","Spend heat to mine the block you look at within eight blocks. Requires a suitable Omni-Tool and a clear view.");
        compress=command(CompanionMenu.COMPRESS,218,"Compress","Pack nine matching resources into one block to free space. Craft a block back into nine at any time. Protected reserves stay put.");
        for(int i=0;i<ROWS;i++){
            int row=i;
            remove[i]=button(SIDE+CARD-18,FIRST+PITCH*i+12,16,"×","Unlink this work site.",()->{
                var site=at(row);
                if(site!=null)prompt(site.removeButton(),"Unlink "+site.site()+"?");
            });
        }
        prev=button(SIDE,173,19,"<","Previous sites.",()->{page--;cancelPrompt();});
        next=button(SIDE+CARD-19,173,19,">","Next sites.",()->{page++;cancelPrompt();});
        clear=button(SIDE,194,CARD,"Unlink all","Call your companion back and clear every linked site.",()->recall(CompanionMenu.CLEAR_LINKS));
        shownDriveState=-1;
        headerX=-1;
        updateButtons();
    }
    private Button button(int x,int y,int w,String caption,String tip,Runnable action){
        return addRenderableWidget(StationUi.button(Component.literal(caption),b->action.run())
                .tooltip(Tooltip.create(Component.literal(tip))).bounds(leftPos+x,topPos+y,w,16).build());
    }
    private Button command(int id,int y,String caption,String tip){
        return button(SIDE,y,CARD,caption,tip,()->{
            if(menu.getCarried().isEmpty()){cancelPrompt();stationButton(id);}
        });
    }
    private void recall(int id){
        if(!menu.getCarried().isEmpty())return;
        if(menu.links().isEmpty())stationButton(id);
        else prompt(id,"Unlink all "+sites.size()+" "+(sites.size()==1?"site":"sites")+"?");
    }
    private void prompt(int id,String text){
        pending=id;
        question=text;
        confirm.setMessage(Component.literal(id==CompanionMenu.FOLLOW?"Follow":id>=0&&id<3?MODES[id]:"Unlink"));
        updateButtons();
    }
    private void cancelPrompt(){prompt(-1,"");}
    private CompanionMenu.Link at(int row){
        int index=page*ROWS+row;
        return index<sites.size()?sites.get(index):null;
    }
    /** On/off buttons name what a click does and light up while on (#548). */
    private static void toggle(Button button,String name,boolean on){
        StationUi.select(button,on);
        button.setMessage(Component.literal((on?"Stop ":"Start ")+name));
    }
    private void updateButtons(){
        sites=menu.links();
        current=sites.stream().filter(CompanionMenu.Link::active).findFirst().orElse(null);
        page=Math.clamp(page,0,Math.max(0,sites.size()-1)/ROWS);
        confirm.visible=cancel.visible=pending>=0;
        for(int i=0;i<modes.length;i++){
            modes[i].visible=pending<0;
            StationUi.select(modes[i],sites.isEmpty()&&menu.mode()==i);
        }
        route.setMessage(Component.literal(routes?"< Controls":"Links "+sites.size()+"/"+CompanionMenu.MAX_LINKS));
        StationUi.select(route,routes);
        link.setMessage(Component.literal(menu.linking()?"Cancel link":"Link site"));
        link.active=menu.linking()||sites.size()<CompanionMenu.MAX_LINKS&&menu.getSlot(0).hasItem();
        for(int i=0;i<ROWS;i++)remove[i].visible=routes&&at(i)!=null;
        prev.visible=next.visible=routes&&sites.size()>ROWS;
        prev.active=page>0;
        next.active=(page+1)*ROWS<sites.size();
        clear.visible=routes;
        clear.active=!sites.isEmpty();
        production.visible=garden.visible=mine.visible=table.visible=refine.visible=run.visible=!routes;
        toggle(garden,"garden",menu.gardening());
        toggle(mine,"mining",menu.laserMining());
        toggle(compress,"packing",menu.compressing());
        garden.active=menu.gardening()||menu.getSlot(CompanionMenu.FITTINGS-1).hasItem();
        mine.active=menu.laserMining()||menu.getSlot(0).hasItem();
        table.active=menu.workshopTier()>0;
        refine.active=run.active=menu.workshopTier()>1;
        run.setMessage(Component.literal(menu.running()?"Pause plant":"Start plant"));
        if(shownDriveState!=menu.driveState()){
            shownDriveState=menu.driveState();
            String status=switch(shownDriveState){
                case 1->"Production pauses in the public Exchange.";
                case 2->"Waiting for water and lava. Use filled buckets on the companion.";
                case 3->"Waiting for drive. Wind a Spring Cell or fit an eligible water mill.";
                case 4->"Waiting for a smelting job or an enabled production lane.";
                case 5->"Refinery is turning. Click to pause production.";
                default->"Start the companion's refinery.";
            };
            run.setTooltip(Tooltip.create(Component.literal(status)));
        }
    }
    /** Practice also buys player skill-tree nodes, automatically and in a fixed order. */
    private List<net.minecraft.util.FormattedCharSequence> talents(){
        var lines=new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        int wrap=Math.min(width-28,226);
        lines.add(Component.literal("Cobbleforge pockets · Rank "+menu.pocketRank()+"/40")
                .withStyle(net.minecraft.ChatFormatting.GOLD).getVisualOrderText());
        lines.addAll(font.split(Component.literal(menu.capped()?"The lower Mining rank sets the reward tier."
                :"Only the golem's Mining rank sets the reward tier."),wrap));
        lines.addAll(font.split(Component.literal(menu.pocketGuide()).withStyle(net.minecraft.ChatFormatting.AQUA),wrap));
        lines.add(Component.literal("Work levels · Mining speed "+menu.mining()).withStyle(net.minecraft.ChatFormatting.GOLD).getVisualOrderText());
        lines.addAll(font.split(Component.literal("Salvage "+menu.skill(0)+" · Guard "+menu.skill(1)+" · Scout "+menu.skill(2)+" · Mend "+menu.skill(3)),wrap));
        lines.add(Component.literal("Talents · Automatic purchases").withStyle(net.minecraft.ChatFormatting.GOLD).getVisualOrderText());
        for(int i=0;i<CompanionMenu.TALENTS.length;i++){
            var node=dev.zythis.coppermine.SkillTrees.node(CompanionMenu.TALENTS[i]).orElse(null);
            if(node==null)continue;
            int rank=menu.talentRank(i);
            String progress=node.mastery()?Integer.toString(rank):rank+"/"+node.maxRank();
            lines.addAll(font.split(Component.literal(node.name()+" "+progress+(rank>0?" · "+node.formattedValue(rank):""))
                    .withStyle(rank>0?net.minecraft.ChatFormatting.WHITE:net.minecraft.ChatFormatting.GRAY),wrap));
        }
        return lines;
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics graphics,float partialTick,int mouseX,int mouseY){
        stationFrame(graphics,StationArt.ASSEMBLY);
        renderTransferDock(graphics);
        for(var slot:menu.slots){
            if(slot.index==menu.transferDock().slotIndex())continue;
            int x=leftPos+slot.x,y=topPos+slot.y;
            StationUi.slot(graphics,x,y,slot.isActive());
            if(slot.index<CompanionMenu.FITTINGS&&!slot.hasItem()){
                graphics.renderFakeItem(guides.get(slot.index),x,y);
                graphics.fill(RenderType.guiGhostRecipeOverlay(),x,y,x+16,y+16,0xa1c6baa2);
            }
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY){
        int ink=StationUi.INK;
        String work=menu.workLabel();
        int statusWidth=work==null?0:font.width(work)+5;
        StationUi.line(g,font,title,headerX+1,6,imageWidth-headerX-9-statusWidth,ink);
        if(work!=null)g.drawString(font,work,imageWidth-3-statusWidth,6,StationUi.MUTED,false);
        if(pending>=0)StationUi.line(g,font,Component.literal(question),headerX+1,19,168-headerX,ink);
        g.drawString(font,"Equipment",8,54,ink,false);
        g.drawString(font,"Professions",80,54,ink,false);
        String drive=menu.charge()<0?"No spring":"Spring "+menu.charge()+"%";
        StationUi.line(g,font,Component.literal("Cargo "+menu.cargoSlots()+"  |  "+drive),8,84,160,ink);
        String skills="Pockets "+menu.pocketRank()+" · Golem "+menu.workerRank()+" · You "+menu.operatorRank();
        g.pose().pushPose();
        g.pose().translate(8,150,0);
        float room=BeltSwitchClient.available(this)?142f-BeltSwitchClient.width():144f;
        g.pose().scale(Math.min(1f,room/font.width(skills)),1,1);
        g.drawString(font,skills,0,0,ink,false);
        g.pose().popPose();
        if(routes)renderSites(g);
        else{
            StationUi.panel(g,SIDE,166,CARD,48);
            line(g,current!=null?current.site():"No links",170,StationUi.WARNING);
            line(g,menu.workshopTier()==2?menu.rpm()+" RPM":"No refinery",182,StationUi.PANEL_TEXT);
            line(g,"Heat "+menu.heat(),194,StationUi.PANEL_TEXT);
            StationUi.progress(g,SIDE+3,205,CARD-6,4,(double)menu.heat()/CompanionMenu.HEAT_CAPACITY,StationUi.COPPER);
        }
    }
    /** Between the rank line and the sorter above the bag. */
    @Override public net.minecraft.client.renderer.Rect2i beltTab(int width,int height){
        return new net.minecraft.client.renderer.Rect2i(leftPos+152-width,topPos+149,width,height);
    }
    private void line(GuiGraphics g,String text,int y,int color){
        StationUi.line(g,font,Component.literal(text),SIDE+3,y,CARD-6,color);
    }
    private void renderSites(GuiGraphics g){
        if(sites.isEmpty()){
            StationUi.panel(g,SIDE,FIRST,CARD,114);
            StationUi.status(g,font,Component.literal("Fit an Omni-Tool, choose Link site, then crouch-use your own Omni-Tool on a block."),SIDE+4,FIRST+5,CARD-8,10,StationUi.PANEL_TEXT);
        }
        for(int row=0;row<ROWS;row++){
            var site=at(row);
            if(site==null)break;
            int y=FIRST+PITCH*row;
            StationUi.panel(g,SIDE,y,CARD,PITCH-1);
            if(site.active())g.fill(SIDE,y,SIDE+2,y+PITCH-1,StationUi.WARNING);
            line(g,site.site(),y+3,site.active()?StationUi.WARNING:StationUi.PANEL_TEXT);
            StationUi.line(g,font,Component.literal(site.pos().toShortString()),SIDE+3,y+15,CARD-22,StationUi.PANEL_TEXT);
        }
        if(prev.visible)StationUi.pageLabel(g,font,page,(sites.size()+ROWS-1)/ROWS,SIDE+CARD/2,177,CARD-40,StationUi.INK);
    }
    // InvTweaks anchors beside the first slot it finds (sometimes the transfer dock).
    // Keep both sorters above their own slots, and make room for the FTB sidebar at small GUI sizes.
    private void fitOverlays(){
        int start=7;
        for(var child:children()){
            if(!(child instanceof AbstractWidget widget)||!widget.visible)continue;
            if(widget instanceof invtweaks.gui.InvTweaksButton){
                widget.setPosition(leftPos+154,topPos+(widget.getY()<topPos+CompanionMenu.CARGO_Y?49:147));
            }else if(child.getClass().getName().equals("dev.ftb.mods.ftblibrary.sidebar.SidebarGroupGuiButton")
                    &&widget.getX()<leftPos+70&&widget.getY()<topPos+49&&widget.getY()+widget.getHeight()>topPos){
                start=Math.max(start,Math.min(72,widget.getX()+widget.getWidth()+3-leftPos));
            }
        }
        if(start==headerX)return;
        headerX=start;
        int width=(169-start-2)/2;
        for(int i=0;i<modes.length+2;i++){
            var button=i<modes.length?modes[i]:i==modes.length?cancel:confirm;
            button.setX(leftPos+start+(i%2)*(width+2));
            button.setWidth(width);
        }
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partialTick){
        fitOverlays();
        super.render(graphics,mouseX,mouseY,partialTick);
        renderTooltip(graphics,mouseX,mouseY);
        if(!menu.getCarried().isEmpty())return;
        if(isHovering(8,149,144,11,mouseX,mouseY))graphics.renderTooltip(font,talents(),mouseX,mouseY);
        for(int i=0;i<CompanionMenu.FITTINGS;i++){
            var slot=menu.getSlot(i);
            if(slot.hasItem()||!isHovering(slot.x,slot.y,16,16,mouseX,mouseY))continue;
            var help=guides.get(i).getHoverName().copy().append("\n"+TIPS[i]);
            if(i==3&&menu.hearth())help.append(" A Solar Hearth is fitted.");
            graphics.renderTooltip(font,font.split(help,Math.min(width-28,210)),mouseX,mouseY);
        }
        if(menu.cargoSlots()>0&&menu.cargoSlots()<CompanionMenu.CARGO
                &&isHovering(8,CompanionMenu.CARGO_Y+menu.cargoSlots()*2,160,2*(CompanionMenu.CARGO-menu.cargoSlots()),mouseX,mouseY))
            graphics.renderTooltip(font,Component.literal("Use a Companion Cargo Rack for nine more slots."),mouseX,mouseY);
        if(routes)for(int i=0;i<ROWS;i++){
            var site=at(i);
            if(site!=null&&!remove[i].isHovered()&&isHovering(SIDE,FIRST+PITCH*i,CARD,PITCH-1,mouseX,mouseY))
                graphics.renderTooltip(font,font.split(Component.literal((site.active()?"Current · ":"")+site.site()
                        +"\n"+site.pos().toShortString()+"\n"+site.task()),Math.min(width-28,210)),mouseX,mouseY);
        }
    }
}
