package dev.zythis.coppermine;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static dev.zythis.coppermine.ToolmakingMenu.*;

/** Test-only overlay. One marked server, physical table, native server actions, explicitly supplied stock. */
@EventBusSubscriber(modid = "coppermine")
public final class ChangeTrial {
    static final Path LOG = Path.of("change-740");
    static final BlockPos TABLE = new BlockPos(807,102,325);
    static final AABB AREA = new AABB(800,99,320,816,106,336);
    static final List<String> STEPS = List.of("setup","zero","two","merge","late","cursor","worn","one","reload");
    static final int LAST = STEPS.indexOf("one");

    static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }
    static void write(String key, Object value) throws Exception {
        Files.writeString(LOG.resolve(key), value.toString(), StandardOpenOption.CREATE_NEW);
    }
    static UUID id(String name) throws Exception { return UUID.fromString(Files.readString(LOG.resolve(name))); }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("change740").requires(c -> c.hasPermission(4) && c.getEntity() == null);
        for (var step : STEPS) root.then(Commands.literal(step).executes(ctx -> {
            var source = ctx.getSource();
            try {
                var server = source.getServer();
                int i = STEPS.indexOf(step);

                var p = server.getPlayerList().getPlayerByName("QA_Change");
                var level = server.overworld();
                require(server.isDedicatedServer() && level.getSeed() == 740723 && server.getPlayerCount() == 1
                        && Files.isRegularFile(Path.of(".mcbotty-disposable")) && Files.isDirectory(LOG)
                        && !Files.isSymbolicLink(LOG) && Files.isRegularFile(LOG.resolve("permission")), "fixture");
                require(p != null && p.serverLevel() == level && p.isAlive() && p.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.SURVIVAL
                        && !p.hasPermissions(2) && level.hasChunkAt(TABLE) && p.containerMenu == p.inventoryMenu
                        && p.inventoryMenu.getCarried().isEmpty() && BeltContent.worn(p).isEmpty(), "actor");
                var team = FTBTeamsAPI.api().getManager().getTeamForPlayer(p).orElseThrow().getId();
                require(team.equals(p.getUUID()), "expected personal team");
                if (i == 0) write("actor", team);
                require(team.equals(id("actor")), "actor changed");
                if (i > 0) require(Files.isRegularFile(LOG.resolve(STEPS.get(i-1) + ".ok")), "previous step");
                write(step + ".started", level.getGameTime());
                String facts = i == 0 ? setup(p) : i > LAST ? reload(p) : trial(p, i, step);
                require(p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty(), "cursor");
                String row = "C740 " + step + " " + level.getGameTime() + " " + facts;
                write(step + ".ok", row);
                source.sendSuccess(() -> Component.literal(row), false);
                return 1;
            } catch (Exception failure) {
                source.sendFailure(Component.literal("C740 refused " + step + " " + failure.getClass().getSimpleName()
                        + " " + failure.getMessage()));
                return 0;
            }
        }));
        event.getDispatcher().register(root);
    }


    static String history(ItemStack gear) {
        var lines = new ArrayList<Component>();
        EquipmentGuide.history(gear,lines);
        return lines.stream().map(Component::getString).filter(s -> s.contains(" armor ") && s.contains("toughness"))
                .findFirst().orElseThrow().split(" ")[0];
    }

    // Quote copies only. Record both displayed totals and the independent marginal comparison.
    static String marginal() {
        var piece = new ItemStack(EquipmentContent.CHEST.get());
        EquipmentProgress.experience(piece,"Travel",2304);
        int paid = 0;
        String result = "";
        var material = new ItemStack(Items.IRON_INGOT,64);
        for (int i = 1; i <= 32; i++) {
            var quote = Metalwork.invest(piece,material);
            var after = quote.result();
            require(!after.isEmpty() && Metalwork.paid(after,Items.IRON_INGOT) == i
                    && quote.materialUse() == 1+i/2 && EquipmentProgress.rank(after)==12, "iron " + i);
            paid += quote.materialUse();
            if (i >= 31) {
                String label = EquipmentGuide.comparison(piece,after,material,false).stream().map(Component::getString)
                        .filter(s -> s.startsWith("Armor ")).findFirst().orElseThrow().replace(" ","");
                require(piece.getMaxDamage()==after.getMaxDamage() && piece.getEnchantmentValue()==after.getEnchantmentValue()
                        && EquipmentProgress.toughnessBonus(piece)==EquipmentProgress.toughnessBonus(after)
                        && Metalwork.core(piece)==Metalwork.core(after) && Metalwork.core(piece)==Items.IRON_INGOT, "other change");
                result += " iron" + i + "=" + quote.materialUse() + "/" + paid + " raw=" + EquipmentProgress.armorBonus(piece)
                        + "/" + EquipmentProgress.armorBonus(after) + " totals=" + history(piece) + "/" + history(after)
                        + " " + label + " max=" + after.getMaxDamage();
            }
            piece = after;
        }
        var limit = Metalwork.invest(piece,material);
        require(limit.status()==AT_MAX && limit.materialUse()==0 && limit.result().isEmpty(), "limit");
        return result + " next=refused";
    }

    static Container barrel(ServerLevel level,int i) {
        return (Container) level.getBlockEntity(new BlockPos(802+i,102,321));
    }

    static List<ItemEntity> drops(ServerLevel level) {
        return level.getEntitiesOfClass(ItemEntity.class,AREA,ItemEntity::isAlive);
    }

    static String setup(ServerPlayer p) throws Exception {
        var level = p.serverLevel();
        String quote = marginal();
        require(level.isEmptyBlock(TABLE) && drops(level).isEmpty(), "area");
        require(level.setBlockAndUpdate(TABLE,ProjectTableContent.BLOCK.get().defaultBlockState()), "table");
        for (int i=0; i<=LAST; i++) {
            var pos = new BlockPos(802+i,102,321);
            require(level.isEmptyBlock(pos) && level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState())
                    && barrel(level,i).isEmpty(), "barrel");
        }
        var inv = p.getInventory();
        int starter = 0;
        for (int i=0; i<inv.getContainerSize(); i++) {
            var item = inv.getItem(i);
            if (item.isEmpty()) continue;
            require(starter<27, "starter size");
            write("starter"+starter,item.save(level.registryAccess()));
            barrel(level,0).setItem(starter++,inv.removeItemNoUpdate(i));
        }
        write("starters",starter);
        require(inv.isEmpty(),"empty start");
        return "starter=" + starter + quote;
    }

    static boolean plain(ItemStack stack,net.minecraft.world.item.Item item,int count) {
        return ItemStack.matches(stack,new ItemStack(item,count));
    }

    static void checkPiece(ItemStack piece,int units) {
        var data = EquipmentProgress.data(piece);
        require(piece.is(EquipmentContent.CHEST.get()) && piece.getCount()==1 && data.hasUUID("Id")
                && EquipmentProgress.units(piece)==units && Metalwork.paid(piece,Items.COPPER_INGOT)==units
                && data.getCompound("MetalBonuses").getInt("minecraft:copper_ingot")==units
                && Metalwork.bonus(piece).legacy()==0 && piece.getMaxDamage()==(units==4 ? 391 : units==1 ? 344 : 320)
                && EquipmentProgress.rank(piece)==0 && !piece.isDamaged(), "piece " + units);
    }

    static void same(ServerLevel level,ItemStack item,String key) throws Exception {
        var expected = TagParser.parseTag(Files.readString(LOG.resolve(key)));
        require(!item.isEmpty() && item.save(level.registryAccess()).equals(expected), "changed " + key);
    }

    // Only physical addresses count. Target, result and batch mirrors are never escrowed.
    static String census(ServerPlayer p,ToolmakingMenu menu,String step,ItemStack expected,int wanted,int dirt,int bag,
                         int loose,boolean stow,int index) throws Exception {
        var level = p.serverLevel();
        var inv = p.getInventory();
        var store = barrel(level,index);
        boolean refusal = wanted==0;
        int found=0, fill=0, copper=0;
        String location = "none";
        for (int slot=0; slot<inv.getContainerSize(); slot++) {
            var s = inv.getItem(slot);
            if (s.isEmpty()) continue;
            if (slot<36 && plain(s,Items.DIRT,64)) {
                fill++;
                if (stow) inv.removeItemNoUpdate(slot);
            } else if (slot<36 && plain(s,Items.COPPER_INGOT,bag)) {
                copper+=s.getCount();
                if (stow) store.setItem(1,inv.removeItemNoUpdate(slot));
            } else {
                require(ItemStack.matches(s,expected) && (slot<36 || slot==38), "unexpected slot " + slot);
                found++;
                location = "slot"+slot;
                if (stow) store.setItem(0,inv.removeItemNoUpdate(slot));
            }
        }
        if (menu!=null) {
            var work = menu.getSlot(TOOL);
            var pay = menu.getSlot(MATERIAL);
            require(p.inventoryMenu.getCarried().isEmpty() && menu.stillValid(p), "other cursor or table");
            if (refusal) {
                require(ItemStack.matches(work.getItem(),expected) && plain(pay.getItem(),Items.COPPER_BLOCK,1), "inputs");
                found++;
                location="tool";
                if (stow) {
                    store.setItem(0,work.remove(1));
                    store.setItem(1,pay.remove(1));
                }
            } else require(!work.hasItem() && !pay.hasItem(), "retained inputs");
            if (!menu.getCarried().isEmpty()) {
                require(ItemStack.matches(menu.getCarried(),expected), "cursor");
                found++;
                location="cursor";
                if (stow) {
                    var item = menu.getCarried();
                    menu.setCarried(ItemStack.EMPTY);
                    store.setItem(0,item);
                }
            }
        }
        require(found==1 && fill==dirt && copper==bag, "physical count " + found+" "+fill+" "+copper);
        require(location.equals(refusal?"tool":step.equals("cursor")?"cursor":step.equals("worn")?"slot38":"slot8"),
                "wrong destination " + location);
        var drops = drops(level);
        require(drops.size()==loose, "loose count " + drops.size());
        if (loose>0) {
            var entity = drops.getFirst();
            require(plain(entity.getItem(),Items.COPPER_INGOT,1), "loose value");
            if (!Files.exists(LOG.resolve("drop"))) write("drop",entity.getUUID());
            require(entity.getUUID().equals(id("drop")), "changed loose identity");
        }
        return "where="+location+" dirt="+fill+" ingots="+copper+" loose="+loose+" block="+(refusal?1:0);
    }

    static String trial(ServerPlayer p,int i,String step) throws Exception {
        var level = p.serverLevel();
        var inv = p.getInventory();
        require(inv.isEmpty() && drops(level).isEmpty() && barrel(level,i).isEmpty(),"unclean start");
        boolean worn = step.equals("worn"), bulk = !step.equals("cursor"), merge = step.equals("merge");
        boolean zero = step.equals("zero"), late = step.equals("late"), one = step.equals("one");
        int free = zero?0:step.equals("two")?2:1;
        for (int s=0; s<36; s++) {
            if ((s==8 && free>0) || (s==7 && free>1)) continue;
            inv.setItem(s, s==11 && merge ? new ItemStack(Items.COPPER_INGOT,56) : new ItemStack(Items.DIRT,64));
        }
        var chest = new ItemStack(EquipmentContent.CHEST.get());
        var uid = EquipmentProgress.identity(chest);
        write(step+".id",uid);
        var original = chest.copy();
        if (worn) p.setItemSlot(EquipmentSlot.CHEST,chest);
        ToolmakingContent.open(p,(ProjectTableEntity)level.getBlockEntity(TABLE));
        var menu = (ToolmakingMenu)p.containerMenu;
        require(menu.stillValid(p) && !menu.playerInventory().showingBelt(), "not ordinary");
        if (worn) require(menu.clickMenuButton(p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select");
        else menu.getSlot(TOOL).set(chest);
        menu.getSlot(MATERIAL).set(new ItemStack(Items.COPPER_BLOCK));
        menu.broadcastChanges();
        int action = menu.action(bulk), rev = menu.quoteRevision(), status = menu.status(), cost = menu.cost(bulk);
        long change = menu.change(bulk);
        var preview = menu.preview(bulk);
        require(rev>0 && menu.changeNuggets(bulk)==0 && ItemStack.matches(original,menu.workpiece()), "source");
        if (zero) require(status==CHANGE_NEEDS_ROOM && preview.isEmpty() && cost==0 && change==0, "zero quote");
        else {
            require(status==INVEST && cost==1 && change==(bulk?1:8), "wrong quote " + status+" "+cost+" "+change);
            checkPiece(preview,bulk ? 4 : 1);
        }
        if (late) inv.setItem(8,new ItemStack(Items.DIRT,64));
        boolean took = menu.clickMenuButton(p,action);
        int after = menu.quoteRevision(), resultingStatus = menu.status();
        require(took==(!zero && !late) && (!took || after!=rev), "settlement " + took);
        int wanted = !took ? 0 : bulk ? 4 : 1;
        var expected = took ? preview : original;
        checkPiece(expected,wanted);
        require(EquipmentProgress.data(expected).getUUID("Id").equals(uid), "identity");
        int dirt = 36-free-(merge?1:0)+(late?1:0);
        int bag = !took || one ? 0 : (merge?56:0)+(bulk?1:8);
        int loose = one?1:0;
        String receipt = census(p,menu,step,expected,wanted,dirt,bag,loose,false,i);
        var snapshot = inv.save(new net.minecraft.nbt.ListTag());
        require(!menu.clickMenuButton(p,action) && menu.quoteRevision()==after && menu.status()==resultingStatus
                && snapshot.equals(inv.save(new net.minecraft.nbt.ListTag())), "replay");
        require(receipt.equals(census(p,menu,step,expected,wanted,dirt,bag,loose,!one,i)), "replay settlement");
        write(step+".stack",expected.save(level.registryAccess()));
        p.closeContainer();
        if (!one) {
            require(inv.isEmpty() && drops(level).isEmpty(), "not stowed");
            same(level,barrel(level,i).getItem(0),step+".stack");
        } else require(receipt.equals(census(p,null,step,expected,wanted,dirt,bag,loose,false,i)), "after close");
        return "free="+free+" rev="+rev+"/"+after+" status="+status+"/"+resultingStatus+" quote="+cost+"/"+change
                +" took="+took+" replay=false units="+wanted+" max="+expected.getMaxDamage()+" "+receipt;
    }

    static String reload(ServerPlayer p) throws Exception {
        var level = p.serverLevel();
        int starter = Integer.parseInt(Files.readString(LOG.resolve("starters")));
        for (int s=0; s<27; s++) {
            var stack = barrel(level,0).getItem(s);
            if (s<starter) same(level,stack,"starter"+s);
            else require(stack.isEmpty(),"unexpected starter");
        }
        var seen = new java.util.HashSet<UUID>();
        for (int i=1; i<=LAST; i++) {
            var step = STEPS.get(i);
            var store = barrel(level,i);
            var piece = i==LAST ? p.getInventory().getItem(8) : store.getItem(0);
            same(level,piece,step+".stack");
            var uid = EquipmentProgress.data(piece).getUUID("Id");
            require(uid.equals(id(step+".id")) && seen.add(uid), "wrong id");
            boolean refused = step.equals("zero") || step.equals("late");
            checkPiece(piece, refused ? 0 : step.equals("cursor") ? 1 : 4);
            if (i==LAST) {
                require(store.isEmpty(),"extra stock");
                continue;
            }
            var payment = store.getItem(1);
            require(refused ? plain(payment,Items.COPPER_BLOCK,1)
                    : plain(payment,Items.COPPER_INGOT,step.equals("merge")?57:step.equals("cursor")?8:1), "payment");
            for (int s=2; s<27; s++) require(store.getItem(s).isEmpty(),"extra");
        }
        return "unique="+seen.size()+" starter="+starter+" "
                +census(p,null,"one",p.getInventory().getItem(8),4,35,0,1,false,LAST);
    }
}
