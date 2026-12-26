package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A paid handful uses the same loaded feed-and-weave recipe as the powered screens. */
final class HandSifting {
    static final int HANDFUL=4, COOLDOWN=40;
    private static final List<Item> FEEDS=List.of(Items.COBBLESTONE,Items.SAND,Items.GRAVEL);
    private HandSifting(){}
    // Minecraft may try the second hand after a missed item use or during the mesh cooldown.
    // Reserve all assay feed on both sides so prediction cannot place a block in the stream.
    static void guardOffhandPlacement(PlayerInteractEvent.RightClickBlock event){
        if(event.getHand()!=InteractionHand.OFF_HAND || event.getEntity().isSpectator()
                || !isFeed(event.getItemStack())
                || RefineryMesh.of(event.getEntity().getMainHandItem())==RefineryMesh.NONE)return;
        event.setCancellationResult(InteractionResult.FAIL);
        event.setCanceled(true);
    }
    static InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var tool=player.getItemInHand(hand);
        if(hand!=InteractionHand.MAIN_HAND||player.isSpectator()
                ||RefineryMesh.of(tool)==RefineryMesh.NONE
                ||!isFeed(player.getOffhandItem())&&BeltContent.equipped(player).isEmpty())
            return InteractionResultHolder.pass(tool);
        var eye=player.getEyePosition();var end=eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit=level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player));
        var pos=hit.getBlockPos();var water=level.getFluidState(pos);
        if(hit.getType()!=HitResult.Type.BLOCK||!water.is(FluidTags.WATER)||water.isSource()||water.getFlow(level,pos).horizontalDistanceSqr()<0.01){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.coppermine.sifting.running_water"),true);
            return InteractionResultHolder.fail(tool);
        }
        Item material=selectedFeed(player);
        if(material==Items.AIR||!hasHandful(player,material)){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.coppermine.sifting.four_feed"),true);
            return InteractionResultHolder.fail(tool);
        }
        var recipe=SiftingRecipe.find(level,new ItemStack(material),tool);
        if(recipe.isEmpty()){
            if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.coppermine.sifting.no_recipe",new ItemStack(material).getHoverName()),true);
            return InteractionResultHolder.fail(tool);
        }
        if(!level.isClientSide){
            if(!(player instanceof ServerPlayer sp)||!sp.isAlive()
                    ||!IntegrationContent.mayModify(sp,pos,hand)||player.getCooldowns().isOnCooldown(tool.getItem()))
                return InteractionResultHolder.fail(tool);
            boolean grain=!(sp instanceof FakePlayer)&&!sp.isCreative()&&!ProvingGround.inside(sp)&&!MonsterArena.inside(sp)
                    &&(!FoldstoneContent.discovered(sp)||material==Items.COBBLESTONE&&sp.isShiftKeyDown());
            if(!pay(sp,material,grain))return InteractionResultHolder.fail(tool);
            var receipt = new Receipt(material, tool.getItem(), grain);
            double bonus=PassiveSkillEffects.handSiftingYield(sp,false);
            for(var earned:recipe.get().value().roll(level.random)){
                RewardDelivery.give(sp,PassiveSkillEffects.richer(sp,earned,bonus));
                receipt.product(earned);
                MiningProof.sifted(sp,earned);
            }
            // Switching to another material's mesh cannot skip the shared two-second rinse.
            for(var kind:RefineryMesh.values())if(kind!=RefineryMesh.NONE)
                sp.getCooldowns().addCooldown(kind.sample().getItem(),COOLDOWN);
            boolean firstSift=!Copperline.has(sp,"quarry/first_hand_sift");
            if(firstSift)Copperline.record(sp,"quarry/first_hand_sift");
            MiningSkill.onHandSift(sp,pos,receipt);
            boolean firstGrain=grain&&!FoldstoneContent.discovered(sp);
            if(grain)FoldstoneContent.delivered(sp);
            receipt.show(sp,firstSift||firstGrain);
        }
        return InteractionResultHolder.sidedSuccess(tool,level.isClientSide);
    }

    /** Only the latest paid handful. Keep server item translation keys and counts, never the tool's custom text. */
    static final class Receipt {
        private static final String LAST = "LastSift";
        private final CompoundTag data = new CompoundTag();
        private final CompoundTag products = new CompoundTag();

        Receipt(Item feed, Item mesh, boolean grain) {
            data.putString("Feed", feed.getDescriptionId());
            data.putString("Mesh", mesh.getDescriptionId());
            data.putBoolean("Grain", grain);
            data.put("Products", products);
        }

        void product(ItemStack stack) {
            // Higher meshes can roll the same product twice. Each stack already had its own yield roll.
            String key = stack.getItem().getDescriptionId();
            products.putInt(key, products.getInt(key) + stack.getCount());
        }

        void find(ItemStack stack, boolean pocket) {
            data.putString("Find", stack.getItem().getDescriptionId());
            data.putInt("Count", stack.getCount());
            data.putBoolean("Pocket", pocket);
        }

        void specimen(ItemStack stack) {
            data.putString("Specimen", stack.getItem().getDescriptionId());
            data.putInt("SpecimenCount", stack.getCount());
        }

        void xp(int amount) { data.putInt("Xp", amount); }

        void show(ServerPlayer player, boolean tutorial) {
            Copperline.child(Copperline.data(player), "Mining").put(LAST, data);
            // Ada's introduction covers the action bar on small screens. Put the full receipt after it.
            if (tutorial) {
                player.sendSystemMessage(message(data, false));
                return;
            }
            // Reserve room for the grain, pocket and specimen on a 640-wide HUD.
            int extras = (data.getBoolean("Grain") ? 1 : 0) + (data.contains("Find") ? 1 : 0)
                    + (data.contains("Specimen") ? 1 : 0);
            player.displayClientMessage(message(data, products.size() > 3 || products.size() + extras > 4), true);
        }

        static void recall(ServerPlayer player) {
            var saved = Copperline.data(player).getCompound("Mining").getCompound(LAST);
            if (!saved.isEmpty()) player.sendSystemMessage(message(saved, false));
        }

        private static MutableComponent quantity(int count, String key) {
            return Component.literal(count + " ").append(Component.translatable(key));
        }

        private static Component message(CompoundTag data, boolean brief) {
            var line = Component.translatable("message.coppermine.sifting.hand_yield", HANDFUL,
                    Component.translatable(data.getString("Feed")), Component.translatable(data.getString("Mesh")));
            var products = data.getCompound("Products");
            var keys = products.getAllKeys().stream().limit(SiftingRecipe.MAX_RESULTS).sorted().toList();
            if (brief || keys.isEmpty()) {
                int total = keys.stream().mapToInt(products::getInt).sum();
                line.append(" · ").append(Component.translatable("message.coppermine.sifting.total", total));
            } else {
                for (String key : keys) line.append(" · ").append(quantity(products.getInt(key), key));
            }
            if (data.getBoolean("Grain")) line.append(" · ").append(quantity(1, FoldstoneContent.GRAIN.get().getDescriptionId()));
            if (brief && data.contains("Specimen")) {
                line.append(" · ").append(Component.translatable("message.coppermine.sifting.pocket_specimen",
                        data.getInt("Count"), data.getInt("SpecimenCount")).withStyle(ChatFormatting.GOLD));
            } else if (data.contains("Find")) {
                var label = data.getBoolean("Pocket") ? "message.coppermine.sifting.pocket" : "message.coppermine.sifting.fleck";
                var find = Component.translatable(label, quantity(data.getInt("Count"), data.getString("Find")));
                if (data.contains("Specimen")) find.append(" + ").append(quantity(data.getInt("SpecimenCount"), data.getString("Specimen")));
                line.append(" · ").append(find.withStyle(ChatFormatting.GOLD));
            }
            if (data.contains("Xp")) line.append(" · ").append(Component.translatable("message.coppermine.sifting.xp", data.getInt("Xp")));
            if (brief) line.append(" · ").append(Component.literal("/coppermine mining").withStyle(ChatFormatting.AQUA));
            return line;
        }
    }

    private static boolean isFeed(ItemStack stack){return FEEDS.contains(stack.getItem());}

    /** The offhand selects one material. With an empty/non-feed offhand, prefer cobble, then sand, then gravel. */
    private static Item selectedFeed(Player player){
        var offhand=player.getOffhandItem();
        if(isFeed(offhand))return offhand.getItem();
        var belt=BeltContent.equipped(player);
        if(!belt.isEmpty()){
            var stock=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
            for(var material:FEEDS)if(stock.typeCount(material)>=HANDFUL)return material;
        }
        return Items.AIR;
    }

    private static int fromHand(Player player,Item material){
        var offhand=player.getOffhandItem();
        return offhand.is(material)?Math.min(HANDFUL,offhand.getCount()):0;
    }

    private static boolean hasHandful(Player player,Item material){
        int needed=HANDFUL-fromHand(player,material);
        if(needed==0)return true;
        var belt=BeltContent.equipped(player);
        return !belt.isEmpty()&&BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(material)>=needed;
    }

    /** Plan the feed and the one guaranteed grain in the same detached drawer. Paying can free its last cell. */
    private static boolean pay(ServerPlayer player,Item material,boolean grain){
        int fromHand=fromHand(player,material);
        int needed=HANDFUL-fromHand;
        if(needed>0||grain){
            var belt=BeltContent.equipped(player);
            var data=BeltContent.read(belt);
            var stock=BeltContent.storage(data,player.registryAccess());
            boolean changed=needed>0;
            // Named or single-item groups pay only their actual withdrawn counts.
            for(int i=0;i<stock.size()&&needed>0;i++){
                while(needed>0&&stock.preview(i).is(material)){
                    var paid=stock.withdraw(i,needed,false);
                    if(paid.isEmpty())return false;
                    needed-=paid.getCount();
                }
            }
            if(needed!=0)return false;
            if(grain){
                var find=new ItemStack(FoldstoneContent.GRAIN.get());
                if(BeltContent.insert(stock,find).isEmpty())changed=true;
                else if(!BuilderSkill.giveToBackpack(player,find)){
                    // No fallback drop for a discovery. Discard the plan and keep the whole handful.
                    player.displayClientMessage(Component.translatable("message.coppermine.foldstone.no_room"),true);
                    return false;
                }
            }
            if(changed)BeltContent.saveStorage(belt,data,stock,player.registryAccess());
        }
        player.getOffhandItem().shrink(fromHand);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if(player.containerMenu!=player.inventoryMenu)player.containerMenu.broadcastChanges();
        return true;
    }
}
