package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real Equipment progression, treatments, tiered/effect cartridges, belt cycling, Solar Focus and background auto-loading. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FlintlockTiersAndUpgradesGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static Item item(String namespace, String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static ServerPlayer actor(GameTestHelper h, String prefix) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(),
            prefix + UUID.randomUUID().toString().substring(0, 5)));
        var connection = player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, connection, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setShiftKeyDown(false);
        player.setNoGravity(true);
        player.setGameMode(GameType.SURVIVAL);
        player.setYRot(0);
        player.setXRot(0);
        return player;
    }

    private static ItemStack pistolWithHits(int hits) {
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        PistolProgression.refresh(pistol);
        for (int i = 0; i < hits; i++) PistolProgression.onConfirmedHit(pistol, 1);
        return pistol;
    }

    private static ToolmakingMenu benchMenu(ProjectTableGameTests.Bench bench, boolean withModule) {
        if (withModule) bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var menu = new ToolmakingMenu(29, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        return menu;
    }

    private static ItemStack takeResult(GameTestHelper h, ToolmakingMenu menu, ServerPlayer p) {
        menu.broadcastChanges();
        h.assertTrue(!menu.preview().isEmpty(), "expected bench preview, got status " + menu.status());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        var taken = menu.getCarried().copy();
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(!taken.isEmpty(), "taking bench result produced empty stack");
        return taken;
    }

    private static ItemStack equipBelt(GameTestHelper h, ServerPlayer player, ItemStack... contents) {
        var belt = new ItemStack(BeltContent.BELT.get());
        var data = BeltContent.read(belt);
        data.putInt("Pages", 2);
        data.putInt("FilterMode", 1);
        var stock = BeltContent.storage(data, player.registryAccess());
        for (var stack : contents) h.assertTrue(BeltContent.insert(stock, stack).isEmpty(), "belt rejected fixture item " + stack);
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        if (ModList.get().isLoaded("curios")) {
            top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        } else {
            player.setItemInHand(InteractionHand.OFF_HAND, belt);
        }
        h.assertTrue(BeltContent.equipped(player) == belt, "belt fixture is not equipped");
        return belt;
    }

    /** What FlintlockShot.arc can strike from {@code first}: live hostiles in range, other than the first and the shooter. */
    private static java.util.List<LivingEntity> arcCandidates(GameTestHelper h, LivingEntity first, net.minecraft.world.entity.player.Player shooter) {
        return h.getLevel().getEntitiesOfClass(LivingEntity.class, first.getBoundingBox().inflate(FlintlockShot.ARC_RANGE),
            e -> e != first && e != shooter && e.isAlive() && e instanceof net.minecraft.world.entity.monster.Enemy);
    }

    private static String describe(LivingEntity e, LivingEntity from) {
        return e.getType().toShortString() + " " + e.getUUID().toString().substring(0, 8) + " at "
            + String.format(java.util.Locale.ROOT, "%.2f", Math.sqrt(e.distanceToSqr(from))) + " blocks, "
            + e.getHealth() + " hp, noAi " + (e instanceof net.minecraft.world.entity.Mob mob && mob.isNoAi());
    }

    private static Zombie zombie(GameTestHelper h, BlockPos local, float health) {
        var zombie = EntityType.ZOMBIE.create(h.getLevel());
        var at = h.absolutePos(local);
        zombie.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        zombie.setPersistenceRequired();
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        zombie.setHealth(health);
        h.assertTrue(h.getLevel().addFreshEntity(zombie), "zombie fixture did not enter level");
        return zombie;
    }

    private static void reloadAndFire(GameTestHelper h, ServerPlayer player, ItemStack pistol) {
        player.setItemInHand(MAIN, pistol);
        for (int tick = 0; tick < FlintlockPistol.SHOT_ANIMATION_TICKS; tick++) player.getCooldowns().tick();
        if (!FlintlockPistol.loaded(pistol)) {
            var use = player.gameMode.useItem(player, player.level(), pistol, MAIN);
            h.assertTrue(use.consumesAction() && player.isUsingItem(), "manual reload did not start");
            int duration = FlintlockPistol.reloadTicks(pistol);
            for (int tick = 0; tick < duration; tick++) player.doTick();
            player.releaseUsingItem();
            h.assertTrue(FlintlockPistol.loaded(pistol), "manual reload did not seat a round");
        }
        var fired = player.gameMode.useItem(player, player.level(), pistol, MAIN);
        h.assertTrue(fired.consumesAction(), "firing loaded pistol failed");
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void metalCoreTiersUpgradeStatsAppearancesAndCoreRepair(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var bronze = item("coppermine", "bronze_ingot");
        var steel = item("coppermine", "steel_ingot");

        // Investing a new metal core requires the Toolmaking Module.
        var pistol = pistolWithHits(0);
        var plainMenu = benchMenu(bench, false);
        plainMenu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        plainMenu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT, 4));
        plainMenu.broadcastChanges();
        h.assertTrue(plainMenu.status() == ToolmakingMenu.NEEDS_MODULE && plainMenu.preview().isEmpty(),
            "metal core investment bypassed the Toolmaking Module gate");

        // Install module: invest 4 iron units before rank 2 -> paid, waits for rank 2 to reforge (Iron comes before Bronze!).
        var menu = benchMenu(bench, true);
        for (int unit = 1; unit <= 4; unit++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT, 1 + unit / 2));
            menu.broadcastChanges();
            int expectedStatus = unit < 4 ? ToolmakingMenu.PISTOL_CORE_INVEST : ToolmakingMenu.PISTOL_CORE_RANK;
            h.assertTrue(menu.status() == expectedStatus && (unit < 4 || menu.detail() == 2),
                "expected status " + expectedStatus + ", got " + menu.status() + " detail=" + menu.detail());
            pistol = takeResult(h, menu, bench.p);
        }
        h.assertTrue(PistolProgression.tier(pistol) == 0 && PistolProgression.metal(pistol, Items.IRON_INGOT) == 4,
            "core promoted before earning iron rank 2");
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT, 1));
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.NEEDS_MORE && menu.detail() == 3 && menu.preview().isEmpty(),
            "fifth iron unit lost its separate stat price");

        // Earning rank 2 via hits promotes automatically to Iron (tier 1, 13 base damage, 676 base durability).
        for (int i = 0; i < 16; i++) PistolProgression.onConfirmedHit(pistol, 1);
        h.assertTrue(PistolProgression.rank(pistol) == 2 && PistolProgression.tier(pistol) == 1
                && PistolProgression.coreItem(pistol) == Items.IRON_INGOT && PistolProgression.coreDamage(pistol) == 13
                && PistolProgression.reloadTicks(pistol) == 43 && PistolProgression.treatmentCapacity(pistol) == 4
                && PistolProgression.capacity(pistol) == 2 && pistol.getMaxDamage() == 765,
            "iron promotion stats mismatch: dmg=" + PistolProgression.coreDamage(pistol)
                + ", reload=" + PistolProgression.reloadTicks(pistol) + ", maxDmg=" + pistol.getMaxDamage());

        // Bronze comes after Iron at rank 3 (14 base damage).
        while (PistolProgression.rank(pistol) < 3) PistolProgression.onConfirmedHit(pistol, 1);
        for (int i = 0; i < 4; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(bronze, 3));
            pistol = takeResult(h, menu, bench.p);
        }
        h.assertTrue(PistolProgression.coreItem(pistol) == bronze && PistolProgression.coreDamage(pistol) == 14,
            "bronze promotion after iron failed");

        // Advance to rank 7 and promote Steel -> Diamond -> Netherite.
        while (PistolProgression.rank(pistol) < 7) PistolProgression.onConfirmedHit(pistol, 1);
        for (int i = 0; i < 4; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(steel, 3));
            pistol = takeResult(h, menu, bench.p);
        }
        h.assertTrue(PistolProgression.coreItem(pistol) == steel && PistolProgression.tier(pistol) == 1
                && PistolProgression.coreDamage(pistol) == 15,
            "steel promotion within tier 1 failed");

        // A lower metal can improve stats but cannot downgrade the core.
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(bronze, 3));
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.INVEST && PistolProgression.coreItem(menu.preview()) == steel,
            "steel pistol lost its core: got " + menu.status());

        for (int i = 0; i < 3; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.DIAMOND, 2));
            pistol = takeResult(h, menu, bench.p);
        }
        h.assertTrue(PistolProgression.coreItem(pistol) == Items.DIAMOND && PistolProgression.tier(pistol) == 2
                && PistolProgression.coreDamage(pistol) == 16 && PistolProgression.treatmentCapacity(pistol) == 6
                && FlintlockAppearance.of(pistol, false, 0, -1, 0).parts().contains("core_diamond"),
            "diamond promotion stats or appearance failed");

        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.NETHERITE_INGOT, 1));
        pistol = takeResult(h, menu, bench.p);
        h.assertTrue(PistolProgression.coreItem(pistol) == Items.NETHERITE_INGOT && PistolProgression.tier(pistol) == 3
                && PistolProgression.coreDamage(pistol) == 18 && PistolProgression.reloadTicks(pistol) == 28
                && PistolProgression.treatmentCapacity(pistol) == 8 && pistol.getMaxDamage() == 3004,
            "netherite promotion stats mismatch: dmg=" + PistolProgression.coreDamage(pistol)
                + ", reload=" + PistolProgression.reloadTicks(pistol) + ", maxDmg=" + pistol.getMaxDamage());

        // Core metal repairs in bench, anvil validation, and crafting-grid PistolRepairRecipe.
        pistol.setDamageValue(600);
        h.assertTrue(pistol.getItem().isValidRepairItem(pistol, new ItemStack(Items.NETHERITE_INGOT))
            && !pistol.getItem().isValidRepairItem(pistol, new ItemStack(Items.COPPER_INGOT)),
            "isValidRepairItem did not switch to netherite");
        var level = h.getLevel();
        var badGrid = CraftingInput.of(2, 1, List.of(pistol, new ItemStack(Items.COPPER_INGOT)));
        h.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, badGrid, level).isEmpty(),
            "netherite pistol still accepted copper in crafting grid repair");
        var goodGrid = CraftingInput.of(2, 1, List.of(pistol, new ItemStack(Items.NETHERITE_INGOT)));
        var repairRecipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, goodGrid, level).orElseThrow();
        var repaired = repairRecipe.value().assemble(goodGrid, level.registryAccess());
        h.assertTrue(repaired.getDamageValue() == 600 - 512,
            "netherite grid repair did not mend 512 wear: got " + repaired.getDamageValue());
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void hasteReinforcedAndHonedTreatmentsRespectCapacityAndFloors(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = benchMenu(bench, false); // Treatments do not require a Toolmaking Module.
        var pistol = pistolWithHits(0);

        // Copper pistol allows 2 treatment levels total. Apply Haste x2 via Redstone Blocks (2 per level).
        for (int i = 0; i < 2; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.REDSTONE_BLOCK, 2));
            menu.broadcastChanges();
            h.assertTrue(menu.status() == ToolmakingMenu.TREAT, "haste treatment refused on plain Equipment bench");
            pistol = takeResult(h, menu, bench.p);
        }
        h.assertTrue(PistolProgression.treatment(pistol, OmniTreatment.Treatment.HASTE) == 2
                && PistolProgression.reloadTicks(pistol) == Math.round(50 * 0.84f),
            "haste x2 did not shorten reload ticks from 50 to 42: got " + PistolProgression.reloadTicks(pistol));

        // 3rd treatment exceeds copper capacity (2).
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.REDSTONE_BLOCK, 2));
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.PISTOL_TREATED && menu.preview().isEmpty(),
            "copper pistol exceeded its 2-slot treatment cap");

        // Upgrade to Netherite (rank 10) for 8 treatment slots; stack Haste to max 5, Honed x2, Reinforced x1, plus Action.
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        while (PistolProgression.rank(pistol) < 10) PistolProgression.onConfirmedHit(pistol, 1);
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.NETHERITE_INGOT, 1));
        pistol = takeResult(h, menu, bench.p);
        h.assertTrue(PistolProgression.tier(pistol) == 3 && PistolProgression.treatmentCapacity(pistol) == 8,
            "netherite treatment capacity was not 8");

        for (int i = 2; i < 5; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.REDSTONE, 16));
            pistol = takeResult(h, menu, bench.p);
        }
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.REDSTONE_BLOCK, 2));
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.AT_MAX && menu.preview().isEmpty(),
            "Haste bypassed its maxLevel 5 cap");

        // Add Honed (rose quartz) x2 and Reinforced (powdered obsidian) x1.
        for (int i = 0; i < 2; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(AllItems.POLISHED_ROSE_QUARTZ.get(), 2));
            pistol = takeResult(h, menu, bench.p);
        }
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(AllItems.POWDERED_OBSIDIAN.get(), 4));
        pistol = takeResult(h, menu, bench.p);
        // Base reload without Action: (50 - 15 - 10) * 0.60 = 15 ticks; with Action: (50 - 15 - 10 - 8) * 0.60 = 10.2 -> 10 ticks.
        h.assertTrue(PistolProgression.reloadTicks(pistol) == 15
                && Math.abs(PistolProgression.damage(pistol) - 21.5f) < .001f
                && Math.abs(PistolProgression.wearSkip(pistol) - .10f) < .001f,
            "treatment stats mismatch: reload=" + PistolProgression.reloadTicks(pistol)
                + ", dmg=" + PistolProgression.damage(pistol) + ", skip=" + PistolProgression.wearSkip(pistol));

        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.ACTION.get(), 1));
        pistol = takeResult(h, menu, bench.p);
        h.assertTrue(FlintlockPistol.reloadTicks(pistol) == PistolProgression.MIN_RELOAD,
            "haste + action + netherite did not hit MIN_RELOAD floor 10: got " + FlintlockPistol.reloadTicks(pistol));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void tieredAndSpecialCartridgesPlusFittingsCraftAndGateByBarrelTier(GameTestHelper h) {
        var level = h.getLevel();
        var registries = level.registryAccess();

        // Check crafting of tiered cartridges (copper, bronze, steel, diamond, netherite).
        var copperCraft = CraftingInput.of(2, 1, List.of(new ItemStack(AllItems.COPPER_NUGGET.get()), new ItemStack(Items.GUNPOWDER)));
        var bronzeCraft = CraftingInput.of(2, 1, List.of(new ItemStack(item("coppermine", "bronze_nugget")), new ItemStack(Items.GUNPOWDER)));
        var steelCraft = CraftingInput.of(2, 1, List.of(new ItemStack(item("coppermine", "steel_nugget")), new ItemStack(Items.GUNPOWDER)));
        var diamondCraft = CraftingInput.of(3, 2, List.of(
            new ItemStack(Items.DIAMOND), new ItemStack(Items.GUNPOWDER), new ItemStack(Items.GUNPOWDER),
            new ItemStack(Items.IRON_NUGGET), new ItemStack(Items.IRON_NUGGET), ItemStack.EMPTY));
        var netheriteCraft = CraftingInput.of(3, 2, List.of(
            new ItemStack(Items.NETHERITE_SCRAP), new ItemStack(Items.GUNPOWDER), new ItemStack(Items.GUNPOWDER),
            new ItemStack(Items.IRON_NUGGET), new ItemStack(Items.IRON_NUGGET), ItemStack.EMPTY));
        for (var check : List.of(
            java.util.Map.entry(copperCraft, FlintlockRound.COPPER.item()),
            java.util.Map.entry(bronzeCraft, FlintlockRound.BRONZE.item()),
            java.util.Map.entry(steelCraft, FlintlockRound.STEEL.item()),
            java.util.Map.entry(diamondCraft, FlintlockRound.DIAMOND.item()),
            java.util.Map.entry(netheriteCraft, FlintlockRound.NETHERITE.item())
        )) {
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, check.getKey(), level).orElseThrow();
            h.assertTrue(recipe.value().assemble(check.getKey(), registries).is(check.getValue()),
                "recipe did not produce " + check.getValue());
        }

        // Check crafting of a special round (incendiary) and all 4 new fittings.
        var incendiaryCraft = CraftingInput.of(3, 2, List.of(
            FlintlockRound.IRON.stack(), FlintlockRound.IRON.stack(), FlintlockRound.IRON.stack(),
            FlintlockRound.IRON.stack(), new ItemStack(Items.BLAZE_POWDER), ItemStack.EMPTY));
        h.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, incendiaryCraft, level)
            .orElseThrow().value().assemble(incendiaryCraft, registries).is(FlintlockRound.INCENDIARY.item()),
            "incendiary cartridge recipe failed");

        var repairKitCraft = CraftingInput.of(3, 2, List.of(
            new ItemStack(Items.LEATHER), new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.LEATHER),
            new ItemStack(Items.IRON_INGOT), new ItemStack(AllItems.ANDESITE_ALLOY.get()), new ItemStack(Items.IRON_INGOT)));
        var loaderCraft = CraftingInput.of(3, 2, List.of(
            new ItemStack(AllItems.BRASS_SHEET.get()), new ItemStack(AllItems.PRECISION_MECHANISM.get()), new ItemStack(AllItems.BRASS_SHEET.get()),
            ItemStack.EMPTY, new ItemStack(Items.HOPPER), ItemStack.EMPTY));
        var magCraft = CraftingInput.of(3, 2, List.of(
            new ItemStack(item("coppermine", "steel_sheet")), new ItemStack(AllBlocks.COGWHEEL.asItem()), new ItemStack(item("coppermine", "steel_sheet")),
            new ItemStack(item("coppermine", "steel_sheet")), new ItemStack(item("coppermine", "bronze_ingot")), new ItemStack(item("coppermine", "steel_sheet"))));
        var focusCraft = CraftingInput.of(3, 3, List.of(
            new ItemStack(Items.DIAMOND), new ItemStack(SolarThermalContent.CONCENTRATED_PANEL.get()), new ItemStack(Items.DIAMOND),
            ItemStack.EMPTY, new ItemStack(item("coppermine", "glowstone_core")), ItemStack.EMPTY,
            ItemStack.EMPTY, new ItemStack(item("coppermine", "steel_sheet")), ItemStack.EMPTY));
        for (var check : List.of(
            java.util.Map.entry(repairKitCraft, FlintlockContent.REPAIR_KIT.get()),
            java.util.Map.entry(loaderCraft, FlintlockContent.LOADER.get()),
            java.util.Map.entry(magCraft, FlintlockContent.MAGAZINE.get()),
            java.util.Map.entry(focusCraft, FlintlockContent.FOCUS.get())
        )) {
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, check.getKey(), level).orElseThrow();
            h.assertTrue(recipe.value().assemble(check.getKey(), registries).is(check.getValue()),
                "fitting recipe did not produce " + check.getValue());
        }

        // Verify barrel tier gating and damage scaling across core tiers.
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = benchMenu(bench, true);
        var player = actor(h, "AmmoTier");
        var copperPistol = pistolWithHits(400); // Rank 10 copper (base 12 + rank 2 = 14).
        h.assertTrue(PistolProgression.canFire(copperPistol, FlintlockRound.COPPER)
            && PistolProgression.canFire(copperPistol, FlintlockRound.IRON)
            && !PistolProgression.canFire(copperPistol, FlintlockRound.BRONZE)
            && !PistolProgression.canFire(copperPistol, FlintlockRound.DIAMOND),
            "copper barrel gating incorrect");
        h.assertTrue(new FlintlockShot(level, player, copperPistol, FlintlockRound.COPPER).damage() == 14,
            "a copper round should add nothing to rank 10 copper's 14");

        menu.getSlot(ToolmakingMenu.TOOL).set(copperPistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.DIAMOND, 3));
        var diamondPistol = takeResult(h, menu, bench.p);
        // Invest remaining 2 diamonds if plan takes 1 at a time:
        for (int i = 0; i < 2; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(diamondPistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.DIAMOND, 2));
            diamondPistol = takeResult(h, menu, bench.p);
        }
        h.assertTrue(PistolProgression.tier(diamondPistol) == 2
                && PistolProgression.canFire(diamondPistol, FlintlockRound.DIAMOND)
                && !PistolProgression.canFire(diamondPistol, FlintlockRound.NETHERITE),
            "diamond barrel gating incorrect");
        h.assertTrue(Math.abs(new FlintlockShot(level, player, diamondPistol, FlintlockRound.DIAMOND).damage() - 23.976f) < .001f,
            "diamond round damage mismatch: expected 23.976, got "
                + new FlintlockShot(level, player, diamondPistol, FlintlockRound.DIAMOND).damage());

        menu.getSlot(ToolmakingMenu.TOOL).set(diamondPistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.NETHERITE_INGOT, 1));
        var netheritePistol = takeResult(h, menu, bench.p);
        h.assertTrue(PistolProgression.canFire(netheritePistol, FlintlockRound.NETHERITE)
                && Math.abs(new FlintlockShot(level, player, netheritePistol, FlintlockRound.NETHERITE).damage() - 28.476f) < .001f,
            "netherite round damage mismatch: expected 28.476");
        h.succeed();
    }

    /**
     * #275: the shock arc once found no candidates at all, so its area query couldn't see the room's zombies yet. Hold
     * the room's chunks and start only once their entities have loaded, so every area query below sees its fixtures.
     */
    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void shiftWheelBeltSelectionAndAllSpecialRoundEffectsWorkInRealCombat(GameTestHelper h) {
        var level = h.getLevel();
        var box = h.getBounds();
        var chunks = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for (int x = (int) Math.floor(box.minX) >> 4; x <= (int) Math.floor(box.maxX) >> 4; x++)
            for (int z = (int) Math.floor(box.minZ) >> 4; z <= (int) Math.floor(box.maxZ) >> 4; z++)
                chunks.add(new net.minecraft.world.level.ChunkPos(x, z));
        for (var chunk : chunks) TestChunkHolds.hold(level, chunk.x, chunk.z);
        h.testInfo.addListener(new net.minecraft.gametest.framework.GameTestListener() {
            private boolean released;
            private void release() {
                if (released) return;
                released = true;
                for (var chunk : chunks) TestChunkHolds.release(level, chunk.x, chunk.z);
            }
            @Override public void testStructureLoaded(net.minecraft.gametest.framework.GameTestInfo info) {}
            @Override public void testPassed(net.minecraft.gametest.framework.GameTestInfo info, net.minecraft.gametest.framework.GameTestRunner runner) { release(); }
            @Override public void testFailed(net.minecraft.gametest.framework.GameTestInfo info, net.minecraft.gametest.framework.GameTestRunner runner) { release(); }
            @Override public void testAddedForRerun(net.minecraft.gametest.framework.GameTestInfo previous,
                    net.minecraft.gametest.framework.GameTestInfo next, net.minecraft.gametest.framework.GameTestRunner runner) { release(); }
        });
        TestChunkHolds.prepareEntityTerrain(level, chunks);
        h.startSequence()
            .thenWaitUntil(() -> { for (var chunk : chunks) TestChunkHolds.assertEntitiesReady(h, level, chunk); })
            .thenExecute(() -> roundEffects(h))
            .thenSucceed();
    }

    private static void roundEffects(GameTestHelper h) {
        var player = actor(h, "Effects");
        var pistol = pistolWithHits(0);
        player.setItemInHand(MAIN, pistol);
        equipBelt(h, player,
            FlintlockRound.INCENDIARY.stack(),
            FlintlockRound.FROST.stack(),
            FlintlockRound.VENOM.stack(),
            FlintlockRound.TRACER.stack(),
            FlintlockRound.BLAST.stack(),
            FlintlockRound.PIERCING.stack(),
            FlintlockRound.SHOCK.stack());

        // Cycle forward via Shift+wheel payload handler until TRACER is selected, verify belt-only selection.
        FlintlockContent.SelectRound.TYPE.id();
        FlintlockPistol.cycleRound(player, 1);
        h.assertTrue(PistolProgression.selected(pistol) == FlintlockRound.INCENDIARY,
            "first cycle did not pick INCENDIARY from belt, got " + PistolProgression.selected(pistol));
        FlintlockPistol.cycleRound(player, -1);
        h.assertTrue(PistolProgression.selected(pistol) == FlintlockRound.SHOCK,
            "reverse cycle did not wrap to SHOCK, got " + PistolProgression.selected(pistol));
        FlintlockPistol.cycleRound(player, 1);
        h.assertTrue(PistolProgression.selected(pistol) == FlintlockRound.INCENDIARY,
            "forward wrap back to INCENDIARY failed");

        // Load selected INCENDIARY from belt and fire at a zombie -> fire effect.
        var target = zombie(h, new BlockPos(3, 4, 7), 80);
        reloadAndFire(h, player, pistol);
        var shot = h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(20), s -> s.getOwner() == player).getFirst();
        h.assertTrue(shot.round() == FlintlockRound.INCENDIARY, "selected belt round was not chambered");
        shot.onHit(new EntityHitResult(target));
        h.assertTrue(target.getRemainingFireTicks() > 0, "incendiary round did not ignite zombie");
        target.clearFire();

        // FROST: slowness + freeze ticks.
        target.invulnerableTime = 0;
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.FROST).onHit(new EntityHitResult(target));
        h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.getTicksFrozen() > 0,
            "frost round did not apply slowness and chill");

        // VENOM: wither on undead zombie, poison on non-undead creeper.
        target.invulnerableTime = 0;
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.VENOM).onHit(new EntityHitResult(target));
        h.assertTrue(target.hasEffect(MobEffects.WITHER), "venom round did not wither undead");
        var creeper = EntityType.CREEPER.create(h.getLevel());
        var cpos = h.absolutePos(new BlockPos(1, 4, 7));
        creeper.setPos(cpos.getX() + .5, cpos.getY(), cpos.getZ() + .5);
        creeper.setNoAi(true); creeper.setNoGravity(true); creeper.setHealth(20);
        h.getLevel().addFreshEntity(creeper);
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.VENOM).onHit(new EntityHitResult(creeper));
        h.assertTrue(creeper.hasEffect(MobEffects.POISON), "venom round did not poison non-undead");
        creeper.discard();

        // TRACER: glowing.
        target.invulnerableTime = 0;
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.TRACER).onHit(new EntityHitResult(target));
        h.assertTrue(target.hasEffect(MobEffects.GLOWING), "tracer round did not apply glowing");

        // BLAST: explodes without breaking nearby stone.
        var blastWall = h.absolutePos(new BlockPos(3, 4, 8));
        h.getLevel().setBlockAndUpdate(blastWall, Blocks.STONE.defaultBlockState());
        target.invulnerableTime = 0;
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.BLAST).onHit(new EntityHitResult(target));
        h.assertTrue(h.getLevel().getBlockState(blastWall).is(Blocks.STONE), "blast round broke surrounding stone");
        h.getLevel().setBlockAndUpdate(blastWall, Blocks.AIR.defaultBlockState());
        target.discard();

        // PIERCING: passes through 3 closely spaced targets in a row and stops on the 3rd with 1 training grant.
        var p1 = zombie(h, new BlockPos(3, 4, 5), 40);
        var p2 = zombie(h, new BlockPos(3, 4, 6), 40);
        var p3 = zombie(h, new BlockPos(3, 4, 7), 40);
        var p4 = zombie(h, new BlockPos(3, 4, 9), 40);
        long xpBefore = PistolProgression.experience(pistol);
        var pierceShot = new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.PIERCING);
        pierceShot.setPos(player.getEyePosition());
        pierceShot.setNoGravity(true);
        pierceShot.setDeltaMovement(new Vec3(0, 0, FlintlockShot.SPEED));
        for (int tick = 0; tick < 8 && !pierceShot.isRemoved(); tick++) pierceShot.tick();
        h.assertTrue(p1.getHealth() < 40 && p2.getHealth() < 40 && p3.getHealth() < 40 && p4.getHealth() == 40
                && PistolProgression.experience(pistol) == xpBefore + 4,
            "piercing round did not hit 3 targets and stop on the 3rd with 1 training grant");
        p1.discard(); p2.discard(); p3.discard(); p4.discard();

        // SHOCK: arcs to 2 nearest hostiles within 5 blocks, spares a 4th further away.
        var primary = zombie(h, new BlockPos(3, 4, 7), 40);
        var near1 = zombie(h, new BlockPos(4, 4, 8), 40);
        var near2 = zombie(h, new BlockPos(2, 4, 8), 40);
        var far = zombie(h, new BlockPos(10, 4, 7), 40);
        // The arc picks the two nearest hostiles in range (#275). Only this scenario's zombies may be candidates: a stray
        // from elsewhere is removed and logged, and a failure reports exactly what the arc's own query could see.
        var fixtures = java.util.Set.<LivingEntity>of(primary, near1, near2, far);
        for (var stray : arcCandidates(h, primary, player))
            if (!fixtures.contains(stray)) {
                System.out.println("[#275] shock fixture removed a stray " + describe(stray, primary));
                stray.discard();
            }
        var seen = arcCandidates(h, primary, player).stream().map(e -> describe(e, primary)
            + (e == near1 ? " (n1)" : e == near2 ? " (n2)" : "")).toList();
        float shockDmg = PistolProgression.damage(pistol) + FlintlockRound.SHOCK.bonus;
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.SHOCK).onHit(new EntityHitResult(primary));
        h.assertTrue(Math.abs(primary.getHealth() - (40 - shockDmg)) < .05f
                && Math.abs(near1.getHealth() - (40 - shockDmg * .5f)) < .05f
                && Math.abs(near2.getHealth() - (40 - shockDmg * .5f)) < .05f
                && far.getHealth() == 40,
            "shock arc damage mismatch: expected=" + shockDmg + ", primary=" + primary.getHealth() + ", n1=" + near1.getHealth()
                + ", n2=" + near2.getHealth() + ", far=" + far.getHealth() + "; arc candidates before the shot " + seen
                + ", difficulty " + h.getLevel().getDifficulty());
        primary.discard(); near1.discard(); near2.discard(); far.discard();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void diamondSolarFocusChargesFiresBeamsAndKeepsCartridgeSelection(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = benchMenu(bench, true);
        var player = actor(h, "Solar");

        // Copper pistol at rank 6 refuses Solar Focus (requires tier >= 2).
        var copper = pistolWithHits(160);
        menu.getSlot(ToolmakingMenu.TOOL).set(copper);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.FOCUS.get()));
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.PISTOL_CORE && menu.preview().isEmpty(),
            "copper pistol accepted Solar Focus");

        // Upgrade to Diamond core (3 units at rank 6) -> accepts Solar Focus.
        var diamond = copper;
        for (int i = 0; i < 3; i++) {
            menu.getSlot(ToolmakingMenu.TOOL).set(diamond);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.DIAMOND, 2));
            diamond = takeResult(h, menu, bench.p);
        }
        menu.getSlot(ToolmakingMenu.TOOL).set(diamond);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.FOCUS.get()));
        diamond = takeResult(h, menu, bench.p);
        h.assertTrue(PistolProgression.laser(diamond) && PistolProgression.charge(diamond) == 0,
            "diamond pistol failed to install Solar Focus");

        // Passive core charging (+1 kW / +5 kW in daylight) and sneak-use on a ThermalStore.
        FlintlockPistol.solarCharge(player, diamond);
        h.assertTrue(PistolProgression.charge(diamond) >= PistolProgression.CORE_WATTS,
            "solarCharge did not trickle charge from glowstone core");

        var cellPos = h.absolutePos(new BlockPos(2, 4, 4));
        h.getLevel().setBlockAndUpdate(cellPos, SolarThermalContent.THERMAL_CELL.get().defaultBlockState());
        var cell = (ThermalStore) h.getLevel().getBlockEntity(cellPos);
        cell.insertJoules(100_000);
        player.setItemInHand(MAIN, diamond);
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(cellPos), Direction.UP, cellPos, false);
        var drew = diamond.useOn(new UseOnContext(player, MAIN, hit));
        h.assertTrue(drew.consumesAction() && PistolProgression.charge(diamond) >= 100_000,
            "sneak-using pistol on thermal cell did not draw heat");
        player.setShiftKeyDown(false);

        // Equipped belt holds Steel cartridges AND Solar Focus is fitted -> can cycle between SOLAR and STEEL.
        equipBelt(h, player, FlintlockRound.STEEL.stack());
        var choices = FlintlockPistol.choices(player, diamond);
        h.assertTrue(choices.contains(FlintlockRound.STEEL) && choices.contains(FlintlockRound.SOLAR),
            "choices missing steel or solar: " + choices);
        PistolProgression.select(diamond, FlintlockRound.SOLAR);

        // The reload's player ticks all fall in one game tick, and on every twentieth one each of them trickles solar
        // charge before the round is seated and paid for. A full focus can't take more, so fill it first and the reload
        // leaves exactly the beam's cost to measure (#275).
        long full = PistolProgression.CHARGE_CAPACITY;
        PistolProgression.addCharge(diamond, full);
        reloadAndFire(h, player, diamond);
        var beam = h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(20), s -> s.getOwner() == player).getFirst();
        long afterBeam = PistolProgression.charge(diamond);
        h.assertTrue(beam.round() == FlintlockRound.SOLAR && beam.getGravity() == 0
                && afterBeam == full - PistolProgression.BEAM_COST,
            "solar beam did not fire as a zero-gravity beam or did not spend BEAM_COST: fired " + beam.round()
                + " with gravity " + beam.getGravity() + ", charge " + full + " -> " + afterBeam);
        beam.discard();

        // Switching back to STEEL fires a physical cartridge without spending more heat.
        FlintlockPistol.cycleRound(player, -1);
        h.assertTrue(PistolProgression.selected(diamond) == FlintlockRound.STEEL,
            "cycling back from SOLAR did not pick STEEL");
        PistolProgression.addCharge(diamond, full);
        reloadAndFire(h, player, diamond);
        var physical = h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(20), s -> s.getOwner() == player).getFirst();
        long afterSteel = PistolProgression.charge(diamond);
        h.assertTrue(physical.round() == FlintlockRound.STEEL && afterSteel == full,
            "steel shot failed after solar beam or drained solar charge: fired " + physical.round()
                + ", charge " + full + " -> " + afterSteel);
        physical.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 320)
    public static void fieldRepairMagazineAndBackgroundAutoLoaderRunWhileUnselected(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = benchMenu(bench, true);
        var basePistol = pistolWithHits(400); // Rank 10 -> 4 copper slots.

        // Fit Repair Kit, Auto-Loader, and Clockwork Magazine.
        for (var fitting : List.of(FlintlockContent.REPAIR_KIT, FlintlockContent.LOADER, FlintlockContent.MAGAZINE)) {
            menu.getSlot(ToolmakingMenu.TOOL).set(basePistol);
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(fitting.get()));
            basePistol = takeResult(h, menu, bench.p);
        }
        final var pistol = basePistol;
        h.assertTrue(PistolProgression.chamberSize(pistol) == 3 && FlintlockPistol.autoLoading(pistol)
            && PistolProgression.fitting(pistol, PistolProgression.Fitting.REPAIR) == 1,
            "fittings did not apply cleanly");

        var player = actor(h, "AutoLoad");
        var belt = equipBelt(h, player, new ItemStack(Items.COPPER_INGOT, 2));

        // Park pistol in unselected hotbar slot 8 while holding a stick in slot 0.
        pistol.setDamageValue(200);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(Items.STICK));
        player.getInventory().setItem(8, pistol);

        int reload = FlintlockPistol.reloadTicks(pistol); // 50 - 10 = 40 ticks
        h.assertTrue(reload == 40, "expected rank-10 reload 40, got " + reload);
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = ++tick[0];
            player.doTick();
            if (t == 40) {
                h.assertTrue(pistol.getDamageValue() == 72 && FlintlockPistol.dry(pistol) && !FlintlockPistol.loaded(pistol),
                    "field repair or dry flag failed while unselected: wear=" + pistol.getDamageValue() + ", dry=" + FlintlockPistol.dry(pistol));
                var beltData = BeltContent.read(belt);
                var stock = BeltContent.storage(beltData, player.registryAccess());
                h.assertTrue(BeltContent.insert(stock, new ItemStack(FlintlockContent.CARTRIDGE.get(), 4)).isEmpty(), "belt rejected cartridges");
                BeltContent.saveStorage(belt, beltData, stock, player.registryAccess());
            } else if (t == 60) {
                player.getInventory().selected = 8;
                h.assertTrue(!FlintlockPistol.loaded(pistol)
                        && FlintlockPistol.loadingProgress(pistol, player.level().getGameTime()) > 0
                        && FlintlockPistol.loadingProgress(pistol, player.level().getGameTime()) < 1,
                    "unselected pistol was not mid-reload when reselected");
                player.getInventory().selected = 0;
            } else if (t == 95) {
                player.getInventory().selected = 8;
                h.assertTrue(FlintlockPistol.loaded(pistol) && FlintlockPistol.rounds(pistol) >= 1,
                    "auto-loader did not finish round 1 after reload time while unselected");
                player.getInventory().selected = 0;
            } else if (t == 180) {
                player.getInventory().selected = 8;
                h.assertTrue(FlintlockPistol.rounds(pistol) == 3 && FlintlockPistol.full(pistol),
                    "auto-loader did not fill 3-round magazine while unselected: rounds=" + FlintlockPistol.rounds(pistol));
                for (int shotIndex = 0; shotIndex < 3; shotIndex++) {
                    for (int c = 0; c < FlintlockPistol.SHOT_ANIMATION_TICKS; c++) player.getCooldowns().tick();
                    h.assertTrue(player.gameMode.useItem(player, player.level(), pistol, MAIN).consumesAction(),
                        "firing magazine round " + shotIndex + " failed");
                }
                for (var s : h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(20), s -> s.getOwner() == player)) {
                    s.discard();
                }
                player.getInventory().selected = 0;
            } else if (t == 222) {
                player.getInventory().selected = 8;
                h.assertTrue(FlintlockPistol.rounds(pistol) == 1, "4th round did not auto-load while unselected");
                for (int c = 0; c < FlintlockPistol.SHOT_ANIMATION_TICKS; c++) player.getCooldowns().tick();
                h.assertTrue(player.gameMode.useItem(player, player.level(), pistol, MAIN).consumesAction(), "firing 4th round failed");
                for (var s : h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(20), s -> s.getOwner() == player)) {
                    s.discard();
                }
                player.getInventory().selected = 0;
            } else if (t == 237) {
                player.getInventory().selected = 8;
                h.assertTrue(!FlintlockPistol.loaded(pistol) && FlintlockPistol.dry(pistol)
                        && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get()) == 0,
                    "empty auto-loader did not report dry/out-of-ammo state when reselected");
                h.succeed();
            }
        });
    }
}
