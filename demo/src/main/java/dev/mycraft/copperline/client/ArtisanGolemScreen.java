package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ArtisanGolemScreen extends AbstractContainerScreen<ArtisanGolemMenu>{
    private Button mode;
    public ArtisanGolemScreen(ArtisanGolemMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=220;inventoryLabelY=125;}
    private void send(int id){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();
        String[] names={"Clear","<",">"};
        for(int i=0;i<3;i++){final int b=i;addRenderableWidget(Button.builder(Component.literal(names[i]),w->send(b)).bounds(leftPos+40+30*i,topPos+26,28,16).build());}
        mode=addRenderableWidget(Button.builder(Component.empty(),w->send(ArtisanGolemMenu.MODE)).bounds(leftPos+11,topPos+104,72,14).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.mycraft.artisan.buffer"),w->send(ArtisanGolemMenu.BUFFER)).bounds(leftPos+103,topPos+104,72,14).build());
    }
    public void acceptJeiTarget(ItemStack s){PacketDistributor.sendToServer(new SelectGolemTargetPayload(menu.pos(),s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1),Optional.empty()));}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(x>=leftPos+16&&x<leftPos+34&&y>=topPos+25&&y<topPos+43){acceptJeiTarget(menu.getCarried());return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xffc9b88f);g.fill(leftPos+5,topPos+17,leftPos+181,topPos+122,0xff3b3a52);
        g.fill(leftPos+15,topPos+24,leftPos+35,topPos+44,0xff8b806b);
        var e=menu.golem();
        if(e!=null){
            mode.setMessage(Component.literal("Mode: "+e.mode().label()));
            g.renderItem(e.target(),leftPos+17,topPos+26);
            g.drawWordWrap(font,Component.literal(e.status()),leftPos+11,topPos+50,164,0xffeee2c5);
            g.drawString(font,Math.round(Math.abs(e.getSpeed()))+" RPM · "+e.batches()+" batches · "+e.subCrafts()+" parts",leftPos+11,topPos+74,0xffeee2c5,false);
            g.fill(leftPos+11,topPos+85,leftPos+174,topPos+89,0xff182c2a);g.fill(leftPos+11,topPos+85,leftPos+11+163*e.progress()/1000,topPos+89,0xffb59ad6);
            var fluid=e.tank.getFluid();
            g.drawString(font,"Basin "+(fluid.isEmpty()?"empty":fluid.getAmount()+" mB "+fluid.getHoverName().getString())+" / "+ArtisanGolemEntity.TANK,leftPos+11,topPos+92,0xffeee2c5,false);
        }
        g.drawString(font,"Tool",leftPos+148,topPos+16,0xffeee2c5,false);
        for(var slot:menu.slots){int x=leftPos+slot.x-1,y=topPos+slot.y-1;g.fill(x,y,x+18,y+18,0xff655e4d);g.fill(x+1,y+1,x+17,y+17,0xffa8997c);g.fill(x+1,y+1,x+17,y+2,0xff766d5b);g.fill(x+1,y+16,x+17,y+17,0xffe1d0ab);}
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
}
