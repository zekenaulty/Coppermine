package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftblibrary.config.Tristate;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.util.FTBQuestsInventoryListener;
import dev.ftb.mods.ftbquests.util.PlayerInventorySummary;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import static dev.zythis.coppermine.CommissionRewardGameTests.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltQuestDetectionGameTests {
    private static ServerPlayer actor(GameTestHelper h,String name){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));login(p);return p;
    }
    private static ItemStack belt(){
        var b=new ItemStack(BeltContent.BELT.get());BeltContent.identify(b);
        BeltContent.install(b,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));return b;
    }
    private static void stock(ServerPlayer p,ItemStack belt,ItemStack item){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,p.registryAccess());var remaining=item.copy();
        while(!remaining.isEmpty()){
            var part=remaining.split(Math.min(remaining.getCount(),remaining.getMaxStackSize()));
            if(!BeltContent.insert(drawer,part).isEmpty())throw new IllegalStateException("Quest fixture exceeds belt capacity");
        }
        BeltContent.saveStorage(belt,data,drawer,p.registryAccess());
    }
    private static ItemTask detached(ItemStack sample,int count){
        // No fixture is added to the shared quest file or changes a published task definition.
        var q=new Quest(UUID.randomUUID().getMostSignificantBits()&Long.MAX_VALUE,quest("homestead.hammer").getChapter());
        var task=new ItemTask(UUID.randomUUID().getMostSignificantBits()&Long.MAX_VALUE,q).setStackAndCount(sample,count);
        q.addTask(task);return task;
    }
    private static void configure(ServerPlayer p,ItemTask task,Consumer<CompoundTag> edits){
        var data=new CompoundTag();task.writeData(data,p.registryAccess());edits.accept(data);task.readData(data,p.registryAccess());
    }
    private static void submit(ServerPlayer p,ItemTask task,ItemStack crafted){
        PlayerInventorySummary.build(p);
        ServerQuestFile.INSTANCE.withPlayerContext(p,()->task.submitTask(team(p),p,crafted));
    }

    @GameTest(template="test_room")
    public static void realOwnershipObjectivesDetectCuriosEquipAndDirectPayoutWithoutVanillaSlotChanges(GameTestHelper h){
        var p=actor(h,"BeltDetect");var b=belt();stock(p,b,new ItemStack(Items.GRAVEL,3));stock(p,b,new ItemStack(Items.WHEAT,3));
        var tasks=ServerQuestFile.INSTANCE.collect(ItemTask.class);
        // Six optional flintlock/Marksmanship ownership cards extend the nineteen existing item tasks,
        // and the Clockwork Shotgun and its Double Barrel add two more.
        // The opening Fiber Mesh and Work Belt acquisition cards add two ownership tasks.
        // The six mesh upgrade cards, Iron through Netherite (#430), add six more: a mesh carried on the belt counts as held.
        h.assertTrue(tasks.size()==35&&tasks.stream().noneMatch(t->t.consumesResources()||t.isOnlyFromCrafting()||t.isTaskScreenOnly()),
                "authored item-task ownership defaults changed; review belt detection scope (count="+tasks.size()+")");
        var gravel=(ItemTask)quest("homestead.hammer").getTasks().iterator().next();
        var wheat=(ItemTask)quest("homestead.wheat").getTasks().iterator().next();
        p.getInventory().items.set(9,b);p.getInventory().items.set(10,new ItemStack(Items.GRAVEL,2));
        int[] checks={0};Consumer<ServerPlayer> detect=player->{checks[0]++;FTBQuestsInventoryListener.detect(player,ItemStack.EMPTY,0L);};
        BeltQuestDetection.poll(List.of(p),detect);
        h.assertTrue(checks[0]==0&&team(p).getProgress(gravel)==0,"carried belt triggered worn-stock detection");
        p.getInventory().items.set(9,ItemStack.EMPTY);
        var worn=CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("belt").orElseThrow().getStacks();worn.setStackInSlot(0,b);
        BeltQuestDetection.poll(List.of(p),detect);BeltQuestDetection.poll(List.of(p),detect);
        h.assertTrue(checks[0]==1&&team(p).getProgress(gravel)==5&&team(p).getProgress(wheat)==3,
                "native detector missed worn-belt plus backpack ownership or repeated an unchanged snapshot");
        var settings=BeltContent.read(b);settings.putBoolean("Pickup",true);BeltContent.write(b,settings);
        BeltQuestDetection.poll(List.of(p),detect);
        h.assertTrue(checks[0]==1,"non-storage belt settings caused an unnecessary inventory check");
        RewardDelivery.give(p,new ItemStack(Items.GRAVEL,3));RewardDelivery.give(p,new ItemStack(Items.WHEAT,13));
        var before=b.copy();BeltQuestDetection.poll(List.of(p),detect);BeltQuestDetection.poll(List.of(p),detect);
        h.assertTrue(checks[0]==2&&team(p).isCompleted(gravel)&&team(p).isCompleted(wheat)&&ItemStack.matches(before,b)
                &&p.getInventory().countItem(Items.GRAVEL)==2&&p.getInventory().countItem(Items.WHEAT)==0,
                "direct belt payout failed ownership completion, consumed stock or replayed detection");
        worn.setStackInSlot(0,ItemStack.EMPTY);BeltQuestDetection.poll(List.of(p),detect);BeltQuestDetection.poll(List.of(p),detect);
        p.setItemInHand(InteractionHand.OFF_HAND,b);BeltQuestDetection.poll(List.of(p),detect);
        h.assertTrue(checks[0]==4&&team(p).isCompleted(gravel)&&ItemStack.matches(before,b),"unequip/re-equip lost native progress or missed equipment changes");h.succeed();
    }

    @GameTest(template="test_room")
    public static void actualItemMatcherCountsBulkComponentsAndClampsWithoutChangingStoredItems(GameTestHelper h){
        var p=actor(h,"BeltCount");var b=belt();p.setItemInHand(InteractionHand.OFF_HAND,b);
        var named=new ItemStack(Items.COPPER_INGOT);named.set(DataComponents.CUSTOM_NAME,Component.literal("Assayed copper"));
        stock(p,b,named.copyWithCount(130));stock(p,b,new ItemStack(Items.COPPER_INGOT,7));p.getInventory().items.set(9,named.copyWithCount(3));
        var exact=detached(named.copy(),200);configure(p,exact,data->data.putString("match_components","strict"));
        var capped=detached(new ItemStack(Items.COPPER_INGOT),100);var before=b.copy();
        submit(p,exact,ItemStack.EMPTY);submit(p,capped,ItemStack.EMPTY);
        h.assertTrue(team(p).getProgress(exact)==133&&team(p).getProgress(capped)==100&&ItemStack.matches(before,b)
                &&p.getInventory().countItem(Items.COPPER_INGOT)==3,"FTB matcher lost counted units/components, exceeded task cap or consumed ownership evidence");h.succeed();
    }

    @GameTest(template="test_room")
    public static void consumingCraftingOnlyAndTaskScreenTasksKeepTheirNativeRules(GameTestHelper h){
        var p=actor(h,"BeltGates");var b=belt();p.setItemInHand(InteractionHand.OFF_HAND,b);stock(p,b,new ItemStack(Items.WHEAT,130));var before=b.copy();
        var handIn=detached(new ItemStack(Items.WHEAT),8);handIn.setConsumeItems(Tristate.TRUE);
        p.getInventory().items.set(9,new ItemStack(Items.WHEAT,4));submit(p,handIn,ItemStack.EMPTY);submit(p,handIn,ItemStack.EMPTY);
        h.assertTrue(team(p).getProgress(handIn)==4&&p.getInventory().countItem(Items.WHEAT)==0&&ItemStack.matches(before,b),
                "consuming task used virtual belt units or failed to debit its real inventory payment");
        p.getInventory().items.set(9,new ItemStack(Items.WHEAT,4));submit(p,handIn,ItemStack.EMPTY);
        var crafting=detached(new ItemStack(Items.WHEAT),8);configure(p,crafting,data->data.putBoolean("only_from_crafting",true));
        submit(p,crafting,ItemStack.EMPTY);h.assertTrue(team(p).getProgress(crafting)==0,"crafting-only task counted stored belt ownership");
        submit(p,crafting,new ItemStack(Items.WHEAT,3));
        var screen=detached(new ItemStack(Items.WHEAT),8);configure(p,screen,data->data.putBoolean("task_screen_only",true));submit(p,screen,ItemStack.EMPTY);
        h.assertTrue(team(p).getProgress(handIn)==8&&team(p).getProgress(crafting)==3&&team(p).getProgress(screen)==0
                &&p.getInventory().countItem(Items.WHEAT)==0&&ItemStack.matches(before,b),"belt detection changed native hand-in, crafting-only or task-screen gates");h.succeed();
    }
}
