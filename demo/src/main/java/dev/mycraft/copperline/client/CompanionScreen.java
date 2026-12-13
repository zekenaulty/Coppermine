package dev.mycraft.copperline.client;

import dev.mycraft.copperline.CompanionMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class CompanionScreen extends AbstractContainerScreen<CompanionMenu> {
    private static final String[] MODES={"Assist","Defend","Explore","Follow"};
    private static final String[] FITTINGS={"Tool","Spring","Drive","Solar","Artisan","Assembly","Mixer","Press","Gardener"};
    private static final String[] TIPS={
            "Fit an Omni-Tool to improve defense. Repair it with its core material.",
            "Spring Cells store drive work for the refinery. Higher tiers hold more charge.",
            "An Advanced or Industrial Water Mill charges the drive. Crouch-use a mill to fit it to the refinery rack.",
            "A thermal panel recharges in open daylight and can feed an installed Solar Hearth.",
            "Fit an Artisan Golem: processing, cutting, smelting and fabrication.",
            "Fit an Assembly Golem: sequenced assembly, including held tools and fluids.",
            "Fit a Mixer Golem: native mixing and fabrication.",
            "Fit a Press Golem: pressing and compacting.",
            "Fit a Gardener Golem, then enable Garden to tend nearby pots and harvest ripe crops."};
    private final Button[] modes=new Button[MODES.length];
    private Button table,refine,run,garden,mine;
    private int shownDriveState=-1;

    CompanionScreen(CompanionMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=248;
        imageHeight=240;
    }
    @Override protected void init(){
        super.init();
        for(int i=0;i<MODES.length;i++)modes[i]=button(i==3?CompanionMenu.FOLLOW:i,8+i*58,17,56,MODES[i]);
        table=button(CompanionMenu.WORKBENCH,8,35,83,"Workbench");
        refine=button(CompanionMenu.REFINERY,93,35,72,"Refinery");
        run=button(CompanionMenu.TOGGLE,167,35,73,"Start");
        button(CompanionMenu.PRODUCTION,8,53,83,"Production");
        garden=button(CompanionMenu.GARDEN,93,53,72,"Garden");
        mine=button(CompanionMenu.MINE,167,53,73,"Mine");
        garden.setTooltip(Tooltip.create(Component.literal("With a Gardener fitted, tend reachable pots and harvest ripe crops while following. Defense stays active.")));
        mine.setTooltip(Tooltip.create(Component.literal("Laser mine the block you look at within 8 blocks. Requires a suitable Omni-Tool and heat; blocks behind walls are ignored.")));
        shownDriveState=-1;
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
        StationUi.select(garden,menu.gardening());StationUi.select(mine,menu.mining());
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
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics graphics,float partialTick,int mouseX,int mouseY){
        StationUi.frame(graphics,leftPos,topPos,imageWidth,imageHeight);
        for(var slot:menu.slots){
            int x=leftPos+slot.x,y=topPos+slot.y;
            StationUi.slot(graphics,x,y,slot.isActive());
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY){
        int ink=StationUi.INK;
        StationUi.line(graphics,font,title,8,6,232,ink);

        String drive=menu.charge()<0?"No spring":"Spring "+menu.charge()+"%";
        if(menu.workshopTier()==2)drive+=" · "+menu.rpm()+" RPM";
        StationUi.line(graphics,font,Component.literal("Cargo "+menu.cargoSlots()+" | "+drive+" | Heat "+menu.heat()),8,90,232,ink);
        String skills="Salvage "+menu.skill(0)+" Guard "+menu.skill(1)+" Scout "+menu.skill(2)+" Mend "+menu.skill(3);
        graphics.pose().pushPose();
        graphics.pose().translate(8,154,0);
        graphics.pose().scale(Math.min(1f,232f/font.width(skills)),1,1);
        graphics.drawString(font,skills,0,0,ink,false);
        graphics.pose().popPose();
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partialTick){
        super.render(graphics,mouseX,mouseY,partialTick);
        renderTooltip(graphics,mouseX,mouseY);
        for(int i=0;i<FITTINGS.length;i++){
            if(menu.getSlot(i).hasItem()||!isHovering(12+26*i,CompanionMenu.FITTINGS_Y,16,16,mouseX,mouseY))continue;
            String help=FITTINGS[i]+": "+TIPS[i];
            if(i==3&&menu.hearth())help+=" A Solar Hearth is fitted.";
            graphics.renderTooltip(font,Component.literal(help),mouseX,mouseY);
        }
    }
}
