package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompanionMenuGameTests {
    @GameTest(template="test_room")
    public static void companionPocketsShowBothMiningRanksAndRespectTheWorldCap(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,2,3));
        var owner=IntegratedKilnGameTests.actor(h,at);
        var golem=CompanionContent.TYPE.get().create(h.getLevel());
        golem.moveTo(at,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        golem.assign(new CompanionWork(CompanionWork.COBBLEFORGE,h.getLevel().dimension(),at));
        var skills=golem.workshop().skills;
        skills.award(GolemSkills.Discipline.MINING,TradeRanks.START[8]);
        var operator=Copperline.child(Copperline.data(owner),"Mining");
        operator.putLong("Marks",TradeRanks.START[1]);
        var live=new CompanionMenu(3,owner.getInventory(),golem);
        var wire=new RegistryFriendlyByteBuf(Unpooled.buffer(),owner.registryAccess());
        wire.writeUtf(live.pocketGuide());
        var mirror=new CompanionMenu(3,owner.getInventory(),wire);
        wire.release();
        live.addSlotListener(new ContainerListener(){
            @Override public void slotChanged(AbstractContainerMenu menu,int slot,ItemStack stack){}
            @Override public void dataChanged(AbstractContainerMenu menu,int field,int value){mirror.setData(field,(short)value);}
        });
        live.broadcastChanges();
        boolean cap=ProgressionConfig.capByOperator(owner.server);
        h.assertTrue(mirror.workerRank()==9&&mirror.operatorRank()==2&&mirror.capped()==cap
                &&mirror.pocketRank()==(cap?2:9)&&mirror.mining()!=mirror.workerRank(),
                "control panel mixed up the operator, mining speed and reward rank");
        h.assertTrue(!mirror.pocketGuide().isBlank()&&mirror.links().getFirst().task().equals(MiningSkill.companionInfo(skills,owner)),
                "missing server guide on the linked forge");
        for(int i=0;i<CompanionMenu.TALENTS.length;i++){
            var node=SkillTrees.node(CompanionMenu.TALENTS[i]).orElseThrow();
            h.assertTrue(mirror.talentRank(i)==skills.rank(node),"controls lost the rank for "+node.name());
        }
        operator.putLong("Marks",TradeRanks.START[39]);
        owner.tickCount=20;
        live.broadcastChanges();
        h.assertTrue(mirror.operatorRank()==40&&mirror.pocketRank()==9,"operator rank overrode the worker or the cap went stale");
        h.assertTrue(live.pocketGuide().equals(MiningSkill.companionInfo(skills,owner)),"server kept the previous pocket milestone");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aLateUnlinkCannotDeleteTheNextCompanionSite(GameTestHelper h){
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,3));
        var owner=IntegratedKilnGameTests.actor(h,at);
        var golem=CompanionContent.TYPE.get().create(level);
        golem.moveTo(at,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));

        // Exercise all four words of a saved coordinate. No block or chunk access is needed to edit a route.
        var distant=new BlockPos(-20_000_007,-47,27_420_202);
        golem.assign(new CompanionWork(CompanionWork.POT,level.dimension(),distant));
        golem.assign(new CompanionWork(CompanionWork.COBBLEFORGE,level.dimension(),at));
        golem.assign(new CompanionWork(CompanionWork.TABLE,level.dimension(),at.east()));
        var menu=new CompanionMenu(3,owner.getInventory(),golem);
        owner.containerMenu=menu;
        var stops=menu.links();
        h.assertTrue(stops.size()==3&&stops.getFirst().active()&&stops.getFirst().pos().equals(distant)
                &&stops.get(1).site().equals(CompanionWork.COBBLEFORGE.label()),"route lost its active site, type or coordinates");
        var stranger=IntegratedKilnGameTests.actor(h,at);
        stranger.containerMenu=menu;
        h.assertTrue(!menu.clickMenuButton(stranger,CompanionMenu.CLEAR_LINKS)&&golem.links().size()==3,
                "a stranger could clear the owner's route");
        menu.setCarried(new ItemStack(Items.DIRT));
        h.assertTrue(!menu.clickMenuButton(owner,CompanionMenu.COMPRESS)&&!menu.compressing(),
                "compression started with an occupied cursor");
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(menu.clickMenuButton(owner,CompanionMenu.COMPRESS)&&menu.compressing()&&golem.compressing(),
                "the owner could not enable compression");
        int first=stops.getFirst().removeButton();
        h.assertTrue(menu.clickMenuButton(owner,first)&&!menu.clickMenuButton(owner,first)&&menu.links().size()==2
                &&menu.links().getFirst().active()&&golem.work().pos.equals(at),"a duplicate unlink took the next site");
        h.assertTrue(menu.clickMenuButton(owner,stops.getLast().removeButton())&&golem.links().size()==1
                &&golem.work().pos.equals(at),"a shifted row lost its unlink button");
        h.assertTrue(menu.clickMenuButton(owner,CompanionMenu.CLEAR_LINKS)&&menu.links().isEmpty()&&golem.work()==null,
                "clear links left an assigned site");
        owner.containerMenu=owner.inventoryMenu;
        h.assertTrue(!menu.clickMenuButton(owner,CompanionMenu.COMPRESS)&&golem.compressing(),
                "a stale menu changed the compression setting");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void companionSocketsAcceptTheirOwnFittingsAndKeepPaidComponents(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,2,3));
        var owner=IntegratedKilnGameTests.actor(h,at);
        var golem=CompanionContent.TYPE.get().create(h.getLevel());
        golem.moveTo(at,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        var menu=new CompanionMenu(3,owner.getInventory(),golem);
        owner.containerMenu=menu;
        var examples=CompanionMenu.fittingGuides();
        for(int i=0;i<CompanionMenu.FITTINGS;i++)for(int j=0;j<examples.size();j++)
            h.assertTrue(menu.getSlot(i).mayPlace(examples.get(j))==(i==j),"wrong guide for socket "+i+" and sample "+j);
        var packed=new ItemStack(GardenContent.GARDENER_ITEM.get());
        packed.set(DataComponents.CUSTOM_NAME,Component.literal("Clover"));
        owner.getInventory().setItem(9,packed.copy());
        menu.clicked(CompanionMenu.FITTINGS+CompanionMenu.CARGO,0,ClickType.QUICK_MOVE,owner);
        int gardener=CompanionMenu.GEAR+CompanionWorkshop.GARDENER;
        h.assertTrue(owner.getInventory().getItem(9).isEmpty()&&ItemStack.matches(menu.getSlot(gardener).getItem(),packed)
                &&menu.clickMenuButton(owner,CompanionMenu.GARDEN)&&menu.gardening(),
                "shift-click lost or misrouted the named Gardener");
        menu.clicked(gardener,0,ClickType.PICKUP,owner);
        h.assertTrue(ItemStack.matches(menu.getCarried(),packed)&&!golem.workshop().hasProfession(CompanionWorkshop.GARDENER),
                "removing the Gardener lost its components or left a second copy");
        h.succeed();
    }
}
