package dev.mycraft.copperline;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.mycraft.copperline.AdvancedWorksGameTests.item;

/** Native damage, item wear, recipes and paid bench transactions for persistent Clockwork armor. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class ArmorProgressionGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"ArmorTester"));
        var wire=p.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        p.setGameMode(GameType.SURVIVAL);p.setShiftKeyDown(false);p.setNoGravity(true);
        var at=h.absolutePos(new BlockPos(3,4,3));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);p.setHealth(100);
        // Let Minecraft's real spawn immunity elapse; no reflective state edits or synthetic damage events.
        for(int i=0;i<61;i++)p.tick();
        return p;
    }
    private static Zombie enemy(GameTestHelper h) {
        var mob=EntityType.ZOMBIE.create(h.getLevel());var at=h.absolutePos(new BlockPos(4,4,3));
        mob.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);mob.setNoAi(true);mob.setNoGravity(true);
        return mob;
    }
    private static ItemStack roundTrip(GameTestHelper h,ItemStack stack) {
        return ItemStack.parse(h.getLevel().registryAccess(),stack.save(h.getLevel().registryAccess())).orElseThrow();
    }
    private static double attribute(ItemStack stack,Holder<Attribute> attribute) {
        double[] value={0};
        stack.forEachModifier(((EquipmentContent.Armor)stack.getItem()).getEquipmentSlot(),(key,modifier)->{
            if(key.equals(attribute))value[0]+=modifier.amount();
        });
        return value[0];
    }
    private static void close(GameTestHelper h,double actual,double expected,String message) {
        h.assertTrue(Math.abs(actual-expected)<.00001,message+": expected "+expected+", got "+actual);
    }
    private static ItemStack fit(GameTestHelper h,ItemStack gear,java.util.function.Supplier<net.minecraft.world.item.Item> fitting) {
        var plan=EquipmentProgress.plan(gear,new ItemStack(fitting.get()),false);
        h.assertTrue(!plan.result().isEmpty()&&plan.materialUse()==1,"fitting fixture was rejected");return plan.result();
    }

    @GameTest(template="test_room")
    public static void nativeHostileDamageTrainsThePlayerOnceAndOnlyTheArmorActuallyWorn(GameTestHelper h) {
        var p=actor(h);var mob=enemy(h);var helmet=new ItemStack(EquipmentContent.HELMET.get());
        var chest=new ItemStack(EquipmentContent.CHEST.get());var legs=new ItemStack(EquipmentContent.LEGS.get());
        var worn=new ItemStack(EquipmentContent.BOOTS.get());worn.setDamageValue(worn.getMaxDamage()-1);
        var stored=new ItemStack(EquipmentContent.HELMET.get());var held=new ItemStack(EquipmentContent.CHEST.get());
        p.setItemSlot(EquipmentSlot.HEAD,helmet);p.setItemSlot(EquipmentSlot.CHEST,chest);p.setItemSlot(EquipmentSlot.LEGS,legs);
        p.setItemSlot(EquipmentSlot.FEET,worn);p.getInventory().setItem(8,stored);p.setItemSlot(EquipmentSlot.OFFHAND,held);
        p.doTick();float before=p.getHealth();var source=h.getLevel().damageSources().mobAttack(mob);
        h.assertTrue(p.hurt(source,8)&&p.getHealth()<before,"native hostile damage did not reach the player");
        int earned=Math.min(8,(int)Math.ceil(before-p.getHealth()));
        h.assertTrue(DefenseSkill.marks(p)==earned,"player Defense was multiplied by the number of worn pieces");
        for(var stack:List.of(helmet,chest,legs))h.assertTrue(EquipmentProgress.defenseExperience(stack)==earned,"equipped armor missed the confirmed hit");
        for(var stack:List.of(worn,stored,held))h.assertTrue(EquipmentProgress.defenseExperience(stack)==0,"unusable or unequipped armor gained Defense XP");
        p.hurt(source,8);
        h.assertTrue(DefenseSkill.marks(p)==earned&&EquipmentProgress.defenseExperience(chest)==earned,"native invulnerability multiplied practice");
        p.invulnerableTime=0;p.hurt(source,8);
        h.assertTrue(DefenseSkill.marks(p)==earned&&EquipmentProgress.defenseExperience(chest)==earned,"several hits in one tick bypassed the practice bound");
        var saved=p.saveWithoutId(new net.minecraft.nbt.CompoundTag());var loaded=actor(h);loaded.load(saved);
        h.assertTrue(DefenseSkill.marks(loaded)==earned,"Defense ledger did not survive a native player save");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void canceledAbsorbedAlliedCreativeAndEnvironmentalDamageDoNotTrainDefense(GameTestHelper h) {
        var p=actor(h);var chest=new ItemStack(EquipmentContent.CHEST.get());p.setItemSlot(EquipmentSlot.CHEST,chest);p.doTick();
        var mob=enemy(h);var source=h.getLevel().damageSources().mobAttack(mob);float before=p.getHealth();
        Consumer<LivingIncomingDamageEvent> cancel=event->{if(event.getEntity()==p)event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,cancel);
        try{p.hurt(source,4);}finally{NeoForge.EVENT_BUS.unregister(cancel);}
        h.assertTrue(p.getHealth()==before&&DefenseSkill.marks(p)==0&&EquipmentProgress.defenseExperience(chest)==0,"canceled damage trained Defense");
        p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);p.setAbsorptionAmount(20);
        h.assertTrue(p.getAbsorptionAmount()==20,"absorption fixture did not receive its native extra-heart capacity");
        p.invulnerableTime=0;p.hurt(source,4);
        h.assertTrue(p.getHealth()==before&&p.getAbsorptionAmount()<20&&DefenseSkill.marks(p)==0&&EquipmentProgress.defenseExperience(chest)==0,"fully absorbed damage trained Defense");
        p.setAbsorptionAmount(0);p.invulnerableTime=0;p.hurt(h.getLevel().damageSources().fall(),4);
        h.assertTrue(p.getHealth()<before&&DefenseSkill.marks(p)==0,"environmental damage trained combat Defense");
        var team=h.getLevel().getScoreboard().addPlayerTeam("armor_"+UUID.randomUUID().toString().substring(0,8));
        try {
            h.getLevel().getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
            h.getLevel().getScoreboard().addPlayerToTeam(mob.getScoreboardName(),team);
            p.invulnerableTime=0;p.hurt(source,4);
        } finally {h.getLevel().getScoreboard().removePlayerTeam(team);}
        h.assertTrue(DefenseSkill.marks(p)==0&&EquipmentProgress.defenseExperience(chest)==0,"an allied monster trained Defense");
        p.setGameMode(GameType.CREATIVE);p.invulnerableTime=0;p.hurt(source,4);
        h.assertTrue(DefenseSkill.marks(p)==0&&EquipmentProgress.defenseExperience(chest)==0,"creative damage trained Defense");
        p.setGameMode(GameType.SURVIVAL);p.invulnerableTime=0;p.hurt(source,4);
        h.assertTrue(DefenseSkill.marks(p)>0&&EquipmentProgress.defenseExperience(chest)>0,"rejected hits poisoned a later valid hit");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void theLastUsableHitTrainsArmorWithoutRepairingOrDestroyingIt(GameTestHelper h) {
        var p=actor(h);var chest=new ItemStack(EquipmentContent.CHEST.get());var id=EquipmentProgress.identity(chest);
        EquipmentProgress.experience(chest,"Protection",15);chest.setDamageValue(chest.getMaxDamage()-2);
        p.setItemSlot(EquipmentSlot.CHEST,chest);p.doTick();
        h.assertTrue(p.hurt(h.getLevel().damageSources().mobAttack(enemy(h)),8),"final useful hit did not land");
        h.assertTrue(EquipmentProgress.defenseExperience(chest)>15&&EquipmentProgress.rank(chest)==1,"the hit that exhausted the armor lost its practice");
        h.assertTrue(!chest.isEmpty()&&EquipmentProgress.worn(chest)&&chest.getMaxDamage()==332
                &&EquipmentProgress.identity(chest).equals(id),"leveling repaired, replaced or destroyed exhausted armor");
        close(h,attribute(chest,Attributes.ARMOR),0,"worn armor retained protection");
        EquipmentProgress.experience(chest,"Travel",128);
        h.assertTrue(EquipmentProgress.worn(chest)&&EquipmentProgress.identity(chest).equals(id),"exploration repaired exhausted armor");
        var repair=EquipmentProgress.plan(chest,new ItemStack(Items.COPPER_INGOT,16),false);
        h.assertTrue(!repair.result().isEmpty()&&!EquipmentProgress.worn(repair.result())
                &&EquipmentProgress.identity(repair.result()).equals(id)
                &&EquipmentProgress.defenseExperience(repair.result())==EquipmentProgress.defenseExperience(chest),"ordinary copper repair lost the developed armor");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void fiveStagesGrowProtectionDurabilityAndSlotsWhileKeepingSavedHistory(GameTestHelper h) {
        var gear=new ItemStack(EquipmentContent.CHEST.get());var id=EquipmentProgress.identity(gear);
        gear.set(DataComponents.CUSTOM_NAME,Component.literal("Foundry heart"));
        gear.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING),2);
        var enchantments=gear.get(DataComponents.ENCHANTMENTS);
        CustomData.update(DataComponents.CUSTOM_DATA,gear,t->t.putString("OtherMod","retained"));
        gear.setDamageValue(37);EquipmentProgress.experience(gear,"Protection",16);
        h.assertTrue(EquipmentProgress.rank(gear)==1&&EquipmentProgress.experienceToNextRank(gear)==48&&gear.getMaxDamage()==332
                &&gear.getDamageValue()==37,"first armor rank did not grow capacity without losing wear");
        close(h,attribute(gear,Attributes.ARMOR),5.05,"native armor attribute ignored training");
        for(int stage=1;stage<=4;stage++) {
            int rank=stage*3;EquipmentProgress.experience(gear,"Protection",(int)(EquipmentProgress.experienceForRank(rank)-EquipmentProgress.totalExperience(gear)));
            h.assertTrue(EquipmentProgress.visualTier(gear)==stage&&EquipmentProgress.slots(gear)==stage+1&&gear.getMaxDamage()==320+rank*12,
                    "armor stage did not align its rank, slots and durability");
        }
        h.assertTrue(EquipmentProgress.rank(gear)==12&&EquipmentProgress.experienceToNextRank(gear)==0,"maximum stage was not bounded");
        var restored=roundTrip(h,gear);
        h.assertTrue(ItemStack.matches(gear,restored)&&EquipmentProgress.identity(restored).equals(id)
                &&Objects.equals(enchantments,restored.get(DataComponents.ENCHANTMENTS))
                &&restored.getHoverName().getString().equals("Foundry heart")&&DriveBattery.data(restored).getString("OtherMod").equals("retained"),
                "native save lost armor identity, enchantments or foreign components");
        var data=EquipmentProgress.data(restored);data.putLong("Protection",Long.MAX_VALUE);EquipmentProgress.write(restored,data);
        EquipmentProgress.experience(restored,"Protection",8);
        h.assertTrue(EquipmentProgress.rank(restored)==12&&EquipmentProgress.defenseExperience(restored)==1000000,"large saved practice overflowed or removed armor ranks");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void fittingCompatibilityAndCapsMatchTheirActualNativeEffects(GameTestHelper h) {
        var armor=new ItemStack(EquipmentContent.CHEST.get());EquipmentProgress.experience(armor,"Protection",2304);
        for(int i=0;i<3;i++)armor=fit(h,armor,EquipmentContent.DAMPER);
        close(h,attribute(armor,Attributes.KNOCKBACK_RESISTANCE),.12,"three dampers did not supply bounded native resistance");
        var fourth=EquipmentProgress.plan(armor,new ItemStack(EquipmentContent.DAMPER.get()),false);
        h.assertTrue(fourth.result().isEmpty()&&fourth.status()==ToolmakingMenu.AT_MAX,"a fourth damper exceeded its cap despite spare slots");
        armor=fit(h,armor,EquipmentContent.PLATE);
        close(h,attribute(armor,Attributes.ARMOR),5.85,"laminate and training did not share the bounded armor improvement");
        armor.setDamageValue(armor.getMaxDamage()-1);
        close(h,attribute(armor,Attributes.KNOCKBACK_RESISTANCE),0,"worn dampers still resisted knockback");
        for(var item:List.of(EquipmentContent.LENS.get(),EquipmentContent.ANKLET.get(),EquipmentContent.HARNESS.get())) {
            var charm=new ItemStack(item);var fitted=fit(h,charm,EquipmentContent.LINING);
            h.assertTrue(EquipmentProgress.fitted(fitted,"lining")==1&&!EquipmentProgress.fittingHint(charm).getString().isBlank(),"charm's fitting slot has no explained useful part");
            h.assertTrue(EquipmentProgress.plan(charm,new ItemStack(EquipmentContent.DAMPER.get()),false).result().isEmpty()
                    &&EquipmentProgress.plan(charm,new ItemStack(EquipmentContent.PLATE.get()),false).result().isEmpty(),"armor-only fittings were accepted by a charm");
        }
        h.assertTrue(EquipmentProgress.plan(new ItemStack(EquipmentContent.LENS.get()),new ItemStack(EquipmentContent.GOVERNOR.get()),false).result().isEmpty(),
                "the Survey Lens accepted a harness-only governor");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void liningBenefitsRealCharmTravelWithoutMultiplyingPlayerRewardsOrRevisits(GameTestHelper h) {
        var p=actor(h);var lens=fit(h,new ItemStack(EquipmentContent.LENS.get()),EquipmentContent.LINING);
        var id=EquipmentProgress.identity(lens);p.setItemSlot(EquipmentSlot.OFFHAND,lens);
        long charted=ExplorationSkill.atlas(p).getLong("Charted");int playerXp=p.totalExperience;
        for(int i=0;i<3;i++)ExplorationSkill.travel(p,73000+i,-81000);
        lens=roundTrip(h,lens);p.setItemSlot(EquipmentSlot.OFFHAND,lens);
        for(int i=3;i<16;i++)ExplorationSkill.travel(p,73000+i,-81000);
        h.assertTrue(EquipmentProgress.explorationExperience(lens)==20&&EquipmentProgress.identity(lens).equals(id),"lining lost fractional exploration growth across a native save");
        h.assertTrue(ExplorationSkill.atlas(p).getLong("Charted")==charted+16&&p.totalExperience==playerXp+2,
                "equipment lining multiplied the player's exploration ledger or vanilla XP");
        for(int i=0;i<16;i++)ExplorationSkill.travel(p,73000+i,-81000);
        h.assertTrue(EquipmentProgress.explorationExperience(lens)==20&&p.totalExperience==playerXp+2,"revisiting chunks farmed lining growth or player XP");
        lens.setDamageValue(lens.getMaxDamage()-1);
        for(int i=16;i<20;i++)ExplorationSkill.travel(p,73000+i,-81000);
        h.assertTrue(EquipmentProgress.explorationExperience(lens)==24&&EquipmentProgress.worn(lens),"worn lining still multiplied practice or repaired the charm");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void liningSavesFractionalNativeWearAcrossManyHitsAndSaveLoad(GameTestHelper h) {
        var p=actor(h);var initial=fit(h,new ItemStack(EquipmentContent.CHEST.get()),EquipmentContent.LINING);
        var small=initial.copy();var bulk=initial.copy();
        for(int i=0;i<5;i++)small.hurtAndBreak(1,p,EquipmentSlot.CHEST);
        small=roundTrip(h,small);
        for(int i=0;i<5;i++)small.hurtAndBreak(1,p,EquipmentSlot.CHEST);
        bulk.hurtAndBreak(10,p,EquipmentSlot.CHEST);
        h.assertTrue(small.getDamageValue()==9&&bulk.getDamageValue()==9&&EquipmentProgress.identity(small).equals(EquipmentProgress.identity(initial)),
                "lining's fractional wear savings depended on batching or vanished on save");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void newFittingsHaveRealRecipesAndTheBenchChargesOnlyACompletedFitting(GameTestHelper h) {
        var wool=new ItemStack(Items.WHITE_WOOL);var string=new ItemStack(Items.STRING);
        var liningGrid=CraftingInput.of(3,3,List.of(wool,string,wool.copy(),string.copy(),new ItemStack(Items.COPPER_INGOT),string.copy(),wool.copy(),string.copy(),wool.copy()));
        var lining=(CraftingRecipe)h.getLevel().getRecipeManager().byKey(Copperline.id("service_lining")).orElseThrow().value();
        h.assertTrue(lining.matches(liningGrid,h.getLevel())&&lining.assemble(liningGrid,h.getLevel().registryAccess()).is(EquipmentContent.LINING.get()),"service lining has no working native recipe");
        var bronze=new ItemStack(item("mycraft:bronze_ingot"));
        var damperGrid=CraftingInput.of(3,3,List.of(ItemStack.EMPTY,new ItemStack(Items.IRON_INGOT),ItemStack.EMPTY,bronze,new ItemStack(item("create:cogwheel")),bronze.copy(),ItemStack.EMPTY,new ItemStack(item("create:shaft")),ItemStack.EMPTY));
        var damper=(CraftingRecipe)h.getLevel().getRecipeManager().byKey(Copperline.id("impact_damper")).orElseThrow().value();
        h.assertTrue(damper.matches(damperGrid,h.getLevel())&&damper.assemble(damperGrid,h.getLevel().registryAccess()).is(EquipmentContent.DAMPER.get()),"impact damper has no working native recipe");
        var bench=new ProjectTableGameTests.Bench(h);var menu=new ToolmakingMenu(18,bench.p.getInventory(),bench.table);bench.p.containerMenu=menu;
        var gear=new ItemStack(EquipmentContent.BOOTS.get());EquipmentProgress.experience(gear,"Travel",144);var id=EquipmentProgress.identity(gear);
        gear.set(DataComponents.CUSTOM_NAME,Component.literal("Long road"));var original=gear.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(gear);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(EquipmentContent.LINING.get(),2));
        for(int i=0;i<3;i++)menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.TREAT&&EquipmentProgress.fitted(menu.preview(),"lining")==1
                &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,
                "plain Equipment bench blocked lining or charged for an unpaid preview");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);var fitted=menu.getCarried();
        h.assertTrue(EquipmentProgress.fitted(fitted,"lining")==1&&EquipmentProgress.identity(fitted).equals(id)
                &&fitted.getHoverName().getString().equals("Long road")&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,
                "taking lining failed to preserve identity or pay exactly one fitting");
        menu.setCarried(ItemStack.EMPTY);menu.getSlot(ToolmakingMenu.TOOL).set(fitted);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(EquipmentContent.DAMPER.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"precision damper bypassed the Toolmaking Module");
        h.assertTrue(bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module installation failed");menu.broadcastChanges();
        h.assertTrue(EquipmentProgress.fitted(menu.preview(),"damper")==1,"module did not unlock the compatible damper");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(EquipmentProgress.fitted(menu.getCarried(),"damper")==1&&EquipmentProgress.fitted(menu.getCarried(),"lining")==1
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"precision fitting consumed the wrong inputs");
        h.succeed();
    }
}
