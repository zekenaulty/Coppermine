package dev.mycraft.copperline;

import com.simibubi.create.AllItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A snapshot for one bonus draw. Ordinary ore samples and paid mesh recipes never use this table. */
record MiningPockets(ProgressionConfig.Mining rules, int rank, boolean worker, boolean recoveredGold, boolean advanced) {
    static MiningPockets personal(ServerPlayer player, int rank) {
        var rules = ProgressionConfig.mining(player.server);
        boolean check = !rules.classic() && rules.requireProof();
        return new MiningPockets(rules, rank, false, !check || MiningProof.gold(player), !check || MiningProof.diamond(player));
    }

    static MiningPockets worker(ServerPlayer operator, GolemSkills skills) {
        var rules = ProgressionConfig.mining(operator.server);
        int worker = MiningSkill.rank(skills.experience(GolemSkills.Discipline.MINING));
        int effective = rules.effectiveRank(worker, MiningSkill.rank(operator));
        return new MiningPockets(rules, effective, true,
                !rules.classic() && rules.gold(effective) && MiningProof.gold(operator),
                !rules.classic() && rules.diamond(effective) && MiningProof.carbon(operator));
    }

    private static Item material(String id) { return BuiltInRegistries.ITEM.get(Copperline.id(id)); }

    /** Rare odds are per eligible pocket. Never multiply a scarce item through yield talents. */
    ItemStack roll(RandomSource random, boolean pan, double yieldBonus) {
        int manual = TradeRanks.manual(rank);
        if (rules.classic()) {
            var gift = pan ? MiningSkill.panningPocket(random, manual) : MiningSkill.supply(random, manual);
            return PassiveSkillEffects.richer(random, gift, yieldBonus);
        }
        double gold = rules.gold(rank) && recoveredGold ? 1.0 / rules.goldOneIn() : 0;
        double last = !pan && rules.diamond(rank) && advanced
                ? 1.0 / (worker ? rules.dustOneIn() : rules.diamondOneIn()) : 0;
        if (gold + last > 0) {
            double draw = random.nextDouble();
            if (draw < gold) return new ItemStack(worker ? material("gold_fines") : Items.GOLD_NUGGET);
            if (draw < gold + last) return new ItemStack(worker ? material("coal_dust") : Items.DIAMOND);
        }

        // Keep base supplies available even when an operator disables an intermediate tier.
        int base = pan ? 4 : 8;
        int raw = rules.raw(rank) ? (pan ? 2 : 3) : 0;
        int minerals = rules.minerals(rank) ? (pan ? 1 : 3) : 0;
        int slot = random.nextInt(base + raw + minerals);
        ItemStack gift;
        if (slot < base + raw) gift = pan ? MiningSkill.panSlot(slot, manual) : MiningSkill.supplySlot(slot, manual);
        else if (pan) gift = MiningSkill.panSlot(7, manual);
        else if (slot == base + raw + 2) gift = new ItemStack(Items.QUARTZ, 1 + (manual / 3 + 1) / 2);
        else gift = MiningSkill.supplySlot(11 + slot - base - raw, manual);
        return PassiveSkillEffects.richer(random, gift, yieldBonus);
    }

    /** A held, unpaid stroke can outlive its profile or operator. Never improve or reroll it on retry. */
    boolean allows(ItemStack gift) {
        if (gift.isEmpty()) return true;
        if (gift.is(Items.RAW_IRON) || gift.is(Items.RAW_COPPER) || gift.is(AllItems.RAW_ZINC.get()))
            return rules.classic() ? rank >= 3 : rules.raw(rank);
        if (gift.is(Items.REDSTONE) || gift.is(Items.LAPIS_LAZULI) || gift.is(Items.QUARTZ))
            return rules.classic() ? rank >= 6 : rules.minerals(rank);
        if (gift.is(Items.GOLD_NUGGET)) return rules.classic() && rank >= 6;
        if (gift.is(Items.DIAMOND)) return rules.classic() && rank >= 9;
        if (gift.is(material("gold_fines"))) return !rules.classic() && rules.gold(rank) && recoveredGold && gift.getCount() == 1;
        if (gift.is(material("coal_dust"))) return !rules.classic() && rules.diamond(rank) && advanced && gift.getCount() == 1;
        return gift.is(Items.COAL) || gift.is(Items.ANDESITE) || gift.is(Items.FLINT) || gift.is(Items.IRON_NUGGET)
                || gift.is(AllItems.COPPER_NUGGET.get()) || gift.is(AllItems.ZINC_NUGGET.get());
    }

    String next() {
        if (rules.classic()) return rank < 3 ? "3 · Raw metals" : rank < 6 ? "6 · Gold and minerals"
                : rank < 9 ? "9 · Diamonds" : "All classic finds unlocked";
        int next = Integer.MAX_VALUE;
        String name = "";
        if (rank < rules.rawRank()) { next = rules.rawRank(); name = "Raw metals"; }
        if (rank < rules.mineralRank() && rules.mineralRank() < next) { next = rules.mineralRank(); name = "Minerals"; }
        if (rank < rules.goldRank() && rules.goldRank() < next) { next = rules.goldRank(); name = worker ? "Gold fines" : "Gold nuggets"; }
        if (rank < rules.diamondRank() && rules.diamondRank() < next) { next = rules.diamondRank(); name = worker ? "Coal dust" : "Diamonds"; }
        if (rules.gold(rank) && !recoveredGold) return "Recover gold from ore or sift gold fines with a Copper Mesh";
        if (rules.diamond(rank) && !advanced) return worker ? "Witness a carbon firing with paper" : "Mine a diamond or witness heated diamond pressing with paper";
        if (next != Integer.MAX_VALUE) return "Next " + next + " · " + name;
        return "All available finds unlocked" + (rules.diamondRank() == 0 ? " · Process rare materials" : "");
    }
}
