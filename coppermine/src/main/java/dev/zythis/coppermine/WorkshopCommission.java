package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** A plan is a revocable pointer into a project or building, never a second source of settings. */
public final class WorkshopCommission {
    private WorkshopCommission() {}
    private static final String GUIDE = "WorkshopGuide";
    private static final String EDITION = "PlanEdition";
    private static final String RETIRED = "RetiredWorkshopPlans";
    static final String SERIAL = "PlanSerial";

    private static CompoundTag tag(ItemStack stack) {
        return stack.is(VillageBoardContent.BLUEPRINT.get())
            ? stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag() : new CompoundTag();
    }

    public static CompoundTag guide(ItemStack stack) { return tag(stack).getCompound(GUIDE); }

    static boolean current(ServerPlayer player, ItemStack stack, WorkshopSetup.Site site) {
        var tag = tag(stack);
        var state = site.state();
        return site.id().equals(CompletedBuilding.idOf(tag)) && tag.hasUUID("Owner")
            && player.getUUID().equals(tag.getUUID("Owner")) && state.hasUUID(SERIAL)
            && tag.hasUUID(SERIAL) && state.getUUID(SERIAL).equals(tag.getUUID(SERIAL))
            && !retired(player, site.id(), tag)
            && tag.getCompound(GUIDE).getString("Dimension").equals(player.level().dimension().location().toString());
    }

    private static ItemStack carried(ServerPlayer player, WorkshopSetup.Site site) {
        var inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++)
            if (current(player, inv.getItem(slot), site)) return inv.getItem(slot);
        return ItemStack.EMPTY;
    }

    // One receipt per site in the owner's persisted ledger, even after many losses. Only
    // replacement, filing and cancellation retire an edition. A failed site lookup proves nothing.
    private static void retire(ServerPlayer player, UUID id, CompoundTag state) {
        long edition = state.getLong(EDITION);
        if (edition > 0) {
            var receipts = Copperline.child(VillageCommissions.ledger(player), RETIRED);
            String key = id.toString();
            receipts.putLong(key, Math.max(edition, receipts.getLong(key)));
        }
        state.remove(EDITION);
        state.remove(SERIAL);
    }

    private static boolean retired(ServerPlayer player, UUID id, CompoundTag data) {
        long edition = data.getLong(EDITION);
        return edition > 0 && edition <= VillageCommissions.ledger(player).getCompound(RETIRED).getLong(id.toString());
    }

    static void returned(ServerPlayer player, ItemStack stack) {
        // Read only. The guide can contain many targets, so avoid copying it on each inventory tick.
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        if (!data.contains(GUIDE) || !data.hasUUID(SERIAL) || !data.hasUUID("Owner")
                || !player.getUUID().equals(data.getUUID("Owner"))) return;
        var id = CompletedBuilding.idOf(data);
        if (id == null || !retired(player, id, data)) return;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == stack) {
            inv.setItem(i, ItemStack.EMPTY);
            Copperline.say(player, "Old commissioning plan removed. If setup is unfinished, use your current plan. "
                + "Lost it? Choose Reissue plan at the plaque or use an empty hand at the original corner.");
            return;
        }
    }

    static void discard(ServerPlayer player, UUID id, CompoundTag state) {
        if (!state.hasUUID(SERIAL)) return;
        var inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            var data = tag(inv.getItem(slot));
            if (data.contains(GUIDE) && id.equals(CompletedBuilding.idOf(data)) && data.hasUUID(SERIAL)
                    && state.getUUID(SERIAL).equals(data.getUUID(SERIAL)) && data.hasUUID("Owner")
                    && player.getUUID().equals(data.getUUID("Owner"))) inv.setItem(slot, ItemStack.EMPTY);
        }
        retire(player, id, state);
    }

    static String supply(ServerPlayer player, WorkshopSetup setup, boolean replace) {
        return supply(player, setup, replace, false);
    }

    static String supply(ServerPlayer player, WorkshopSetup setup, boolean replace, boolean keepHand) {
        var site = setup.site;
        var state = setup.state;
        var stack = carried(player, site);
        if (stack.isEmpty()) {
            if (!replace && state.hasUUID(SERIAL))
                return "Recover plans at the plaque or use the original ground corner with an empty hand.";
            var inventory = player.getInventory();
            int slot = inventory.getFreeSlot();
            if (player.getMainHandItem().isEmpty()) {
                slot = inventory.selected;
                // A plaque session requires an empty main hand until the user closes the view.
                if (keepHand || site.installed()) for (int i = 0; i < inventory.items.size(); i++)
                    if (i != slot && inventory.getItem(i).isEmpty()) { slot = i; break; }
            }
            if (slot < 0) return "Make one free slot for the commissioning plan.";
            stack = new ItemStack(VillageBoardContent.BLUEPRINT.get());
            player.getInventory().setItem(slot, stack);
            replace = true;
        }
        if (replace) {
            if (state.hasUUID(SERIAL)) retire(player, site.id(), state);
            long last = VillageCommissions.ledger(player).getCompound(RETIRED).getLong(site.id().toString());
            state.putLong(EDITION, last + 1);
            state.putUUID(SERIAL, UUID.randomUUID());
        }
        if (!state.equals(site.state())) setup.remember();
        var id = new CompoundTag();
        id.putUUID("Owner", player.getUUID());
        id.putUUID("BuildingId", site.id());
        id.putUUID(SERIAL, state.getUUID(SERIAL));
        id.putLong(EDITION, state.getLong(EDITION));
        id.put(GUIDE, WorkshopService.view(setup));
        if (tag(stack).equals(id)) return "";
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(id));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Commissioning · " + site.plan().plan().title()));
        return "";
    }

    static void use(ServerPlayer player, InteractionHand hand, BlockPos at) {
        var stack = player.getItemInHand(hand);
        var id = CompletedBuilding.idOf(tag(stack));
        var site = id == null ? null : WorkshopSetup.Site.resolve(player, id);
        if (site == null || !current(player, stack, site) || !near(player, site)) {
            Copperline.say(player, "Return to your workshop with its current plan.");
            return;
        }
        var setup = WorkshopSetup.read(player.serverLevel(), site, null);
        if (setup == null) return;
        if (at != null) {
            if (!player.canInteractWithBlock(at, 1)) return;
            for (int i = 0; i < setup.line.nodes.size(); i++)
                if (setup.line.nodes.get(i).target().pos().equals(at)) {
                    WorkshopService.paste(player, setup, hand, i);
                    return;
                }
            Copperline.say(player, "That is not a marked conduit for this shop. Use the plan in air for covered connections.");
            return;
        }
        WorkshopService.open(player, setup, null, 0, hand);
    }

    static boolean near(ServerPlayer player, WorkshopSetup.Site site) {
        return player.blockPosition().closerThan(site.lot().ground(), 20);
    }

    static boolean recover(ServerPlayer player, BlockPos at) {
        if (!player.canInteractWithBlock(at, 1)) return false;
        for (var entry : VillageProjects.all(VillageCommissions.ledger(player)).toList()) {
            var data = entry.data();
            if (!data.contains(WorkshopSetup.KEY) || !at.equals(Blueprints.ground(data))) continue;
            var id = CompletedBuilding.idOf(entry.upgrade() ? data : data.getCompound(Blueprints.PAPER));
            var site = id == null ? null : WorkshopSetup.Site.resolve(player, id);
            if (site == null || site.record() != data) continue;
            var setup = WorkshopSetup.read(player.serverLevel(), site, null);
            if (setup == null || setup.trained()) return false;
            var issue = supply(player, setup, true);
            Copperline.say(player, issue.isEmpty() ? "Use the commissioning plan in air to continue." : issue);
            return true;
        }
        return false;
    }

    static void cancel(ServerPlayer player, CompoundTag project) {
        var id = CompletedBuilding.idOf(project.contains(Blueprints.PAPER) ? project.getCompound(Blueprints.PAPER) : project);
        if (id != null) discard(player, id, project.getCompound(WorkshopSetup.KEY));
    }

    static void file(CompoundTag project, CompoundTag record) {
        if (project.contains(WorkshopSetup.KEY)) record.put(WorkshopSetup.KEY, project.getCompound(WorkshopSetup.KEY).copy());
    }

    /** Caller has checked the drawing, builder, loaded lot and competing claims. */
    static String check(ServerPlayer player, WorkshopLot lot, WorkshopPlan plan, CompoundTag project) {
        var level = player.serverLevel();
        if (plan.routes() == null) return WorkshopTrial.check(level, lot, plan, false);
        var structure = plan.issue(level, lot);
        if (!structure.isEmpty()) return structure;
        var ticket = project.contains(Blueprints.PAPER) ? project.getCompound(Blueprints.PAPER) : project;
        var id = CompletedBuilding.idOf(ticket);
        if (id == null || !ticket.hasUUID("Copy")) return "Check the original workshop guide.";
        if (ticket == project) inherit(player, project, id);
        var site = new WorkshopSetup.Site(id, lot, plan, project, ticket.getUUID("Copy"));
        var setup = WorkshopSetup.read(level, site, null);
        if (setup == null) return "Check installed workshop jobs.";
        // Filing an issued copy retires its edition and takes the physical plan back.
        if (player instanceof GolemOperator && (!setup.ready() || setup.state.hasUUID(SERIAL)))
            return "Return to the workshop for your commissioning plan.";
        if (setup.ready()) {
            setup.finish(player);
            return setup.power;
        }
        String issue = supply(player, setup, false);
        if (!issue.isEmpty()) return issue;
        return setup.unsafe().isEmpty() ? "Use the commissioning plan in air or on each marked conduit." : setup.unsafe();
    }

    static void inherit(ServerPlayer player, CompoundTag project, UUID id) {
        if (project.contains(WorkshopSetup.KEY)) return;
        var prior = VillageCommissions.Villages.in(player.serverLevel()).workshop(id);
        var inherited = prior.getCompound(WorkshopSetup.KEY).copy();
        discard(player, id, inherited);
        project.put(WorkshopSetup.KEY, inherited);
    }

    static void upgradeTick(ServerPlayer player, CompoundTag project) {
        if (!project.getBoolean(MillUpgrade.KEY) || !project.hasUUID("BuildingId")
                || !Blueprints.sameWorld(player, project) || project.contains(WorkshopSetup.KEY)
                || !player.blockPosition().closerThan(Blueprints.ground(project), 20)) return;
        var plan = WorkshopPlan.read(project);
        if (plan == null || plan.routes() == null) return;
        var site = WorkshopSetup.Site.resolve(player, project.getUUID("BuildingId"));
        if (site != null && site.record() == project) {
            var issue = check(player, site.lot(), plan, project);
            if (!issue.isEmpty()) Copperline.say(player, issue);
        }
    }
}
