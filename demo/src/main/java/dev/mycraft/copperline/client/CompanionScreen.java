package dev.mycraft.copperline.client;

import dev.mycraft.copperline.CompanionMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class CompanionScreen extends TransferDockScreen<CompanionMenu> {
    private static final String[] MODES={"Assist","Defend","Explore"};
    private static final String[] FITTINGS={"Tool","Spring","Drive","Solar"};
    private static final String[] TIPS={
            "Fit an Omni-Tool to improve defense and to work a Cobbleforge. Repair it with its core material.",
            "Spring Cells store drive work for the refinery. Higher tiers hold more charge.",
            "An Advanced or Industrial Water Mill charges the drive. Crouch-use a mill to fit it to the refinery rack.",
            "A thermal panel recharges in open daylight and can feed an installed Solar Hearth."};
    private final Button[] modes=new Button[MODES.length];
    private Button table,refine,run;
    private int shownDriveState=-1;
    private Boolean shownWorking;

    CompanionScreen(CompanionMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=176;
        imageHeight=233;
    }
    @Override protected void init(){
        super.init();
        initTransferDock();
        for(int i=0;i<MODES.length;i++)modes[i]=button(i,7+i*55,17,52,MODES[i]);
        table=button(CompanionMenu.WORKBENCH,7,35,61,"Workbench");
        refine=button(CompanionMenu.REFINERY,70,35,52,"Refinery");
        run=button(CompanionMenu.TOGGLE,124,35,45,"Start");
        shownDriveState=-1;
        shownWorking=null;
        table.setTooltip(Tooltip.create(Component.literal("Use a Project Table on your companion to fit the workshop.")));
        refine.setTooltip(Tooltip.create(Component.literal("Fit an Advanced Refinery. Use water and lava buckets on the companion to fill it.")));
        updateButtons();
    }
    private Button button(int id,int x,int y,int w,String caption){
        return addRenderableWidget(StationUi.button(Component.literal(caption),b->{
            if(minecraft!=null&&minecraft.gameMode!=null&&menu.getCarried().isEmpty())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }).bounds(leftPos+x,topPos+y,w,16).build());
    }
    private void updateButtons(){
        for(int i=0;i<modes.length;i++)StationUi.select(modes[i],menu.mode()==i);
        boolean working=menu.workLabel()!=null;
        if(!Boolean.valueOf(working).equals(shownWorking)){
            shownWorking=working;
            for(var mode:modes)mode.setTooltip(working?Tooltip.create(Component.literal("Pick a mode to call your companion back from its work.")):null);
        }
        table.active=menu.workshopTier()>0;
        refine.active=run.active=menu.workshopTier()>1;
        run.setMessage(Component.literal(menu.running()?"Pause":"Start"));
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
    private java.util.List<Component> talents(){
        var lines=new java.util.ArrayList<Component>();
        lines.add(Component.literal("Skill trees · bought automatically from practice"));
        for(int i=0;i<CompanionMenu.TALENTS.length;i++){
            var node=dev.mycraft.copperline.SkillTrees.node(CompanionMenu.TALENTS[i]).orElse(null);
            if(node==null)continue;
            int rank=menu.talentRank(i);
            lines.add(Component.literal(node.name()+" "+rank+"/"+node.maxRank()+(rank>0?" · "+node.formattedValue(rank):""))
                    .withStyle(rank>0?net.minecraft.ChatFormatting.GOLD:net.minecraft.ChatFormatting.GRAY));
        }
        lines.add(Component.literal("Mining buys Quarry Rhythm; Guarding buys Battle Guard, Monster Slayer and Finishing Blow;"
                +" Scouting buys Trail Stride.").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        return lines;
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics graphics,float partialTick,int mouseX,int mouseY){
        stationFrame(graphics, StationArt.ASSEMBLY);
        renderTransferDock(graphics);
        for(var slot:menu.slots){
            if(slot.index==menu.transferDock().slotIndex())continue;
            int x=leftPos+slot.x,y=topPos+slot.y;
            StationUi.slot(graphics,x,y,slot.isActive());
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY){
        int ink=StationUi.INK;
        var work=menu.workLabel();
        StationUi.line(graphics,font,work==null?title:title.copy().append(" · "+work),8,6,160,ink);
        for(int i=0;i<FITTINGS.length;i++)graphics.drawString(font,FITTINGS[i],31+38*i-font.width(FITTINGS[i])/2,53,ink,false);
        String drive=menu.charge()<0?"No spring":"Spring "+menu.charge()+"%";
        if(menu.workshopTier()==2)drive+=" · "+menu.rpm()+" RPM";
        StationUi.line(graphics,font,Component.literal("Cargo "+menu.cargoSlots()+"  |  "+drive),8,83,160,ink);
        String skills="Salvage "+menu.skill(0)+" Guard "+menu.skill(1)+" Scout "+menu.skill(2)+" Mend "+menu.skill(3)+" Mine "+menu.mining();
        graphics.pose().pushPose();
        graphics.pose().translate(8,148,0);
        graphics.pose().scale(Math.min(1f,160f/font.width(skills)),1,1);
        graphics.drawString(font,skills,0,0,ink,false);
        graphics.pose().popPose();
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partialTick){
        super.render(graphics,mouseX,mouseY,partialTick);
        renderTooltip(graphics,mouseX,mouseY);
        if(isHovering(8,146,160,11,mouseX,mouseY))graphics.renderComponentTooltip(font,talents(),mouseX,mouseY);
        for(int i=0;i<FITTINGS.length;i++){
            if(menu.getSlot(i).hasItem()||!isHovering(23+38*i,CompanionMenu.FITTINGS_Y,16,16,mouseX,mouseY))continue;
            String help=TIPS[i];
            if(i==3&&menu.hearth())help+=" A Solar Hearth is fitted.";
            graphics.renderTooltip(font,Component.literal(help),mouseX,mouseY);
        }
    }
}
