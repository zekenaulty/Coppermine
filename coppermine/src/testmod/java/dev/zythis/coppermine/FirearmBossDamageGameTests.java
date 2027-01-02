package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #998: a pull deals the damage it earned, and every shot reaches a boss through the part it actually hit. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FirearmBossDamageGameTests {
    private static final String BATCH = "firearm_boss";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    // ---------------- fixtures ----------------
    static ServerPlayer shooter(GameTestHelper h) {
        var player = ClockworkShotgunGameTests.actor(h, new BlockPos(12, 2, 1));
        var connection = player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, connection, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        return player;
    }

    /** Rank 10, Reinforced Barrel, every metal finished with a netherite core, Honed V and, on a shotgun, a Double Barrel. */
    static ItemStack developed(GameTestHelper h, boolean shotgun) {
        var gun = new ItemStack(shotgun ? FlintlockContent.SHOTGUN.get() : FlintlockContent.PISTOL.get());
        PistolProgression.identify(gun);
        PistolProgression.refresh(gun);
        for (int i = 0; i < 400; i++) PistolProgression.onConfirmedHit(gun, 1);
        gun = ClockworkShotgunGameTests.fitted(h, gun, new ItemStack(FlintlockContent.BARREL.get()));
        if (shotgun) gun = ClockworkShotgunGameTests.fitted(h, gun, new ItemStack(FlintlockContent.DOUBLE_BARREL.get()));
        var metals = new ArrayList<Item>();
        BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP).keySet().stream().sorted().forEach(k -> metals.add(BuiltInRegistries.ITEM.get(k)));
        metals.remove(Items.NETHERITE_INGOT);
        metals.add(Items.NETHERITE_INGOT);
        for (var metal : metals) {
            var plan = ToolmakingMenu.quote(gun, new ItemStack(metal, ToolmakingMenu.QUOTE_UNITS), null, true, true, true);
            h.assertTrue(!plan.result().isEmpty(), metal + " was refused: " + plan.status());
            gun = plan.result();
        }
        for (int i = 0; i < 5; i++) {
            var plan = PistolProgression.plan(gun, new ItemStack(com.simibubi.create.AllItems.POLISHED_ROSE_QUARTZ.get(), 2), false);
            h.assertTrue(!plan.result().isEmpty(), "Honed " + (i + 1) + " was refused: " + plan.status());
            gun = plan.result();
        }
        h.assertTrue(PistolProgression.tier(gun) == 3 && PistolProgression.rank(gun) == 10, "the developed gun is not finished");
        return gun;
    }

    /** Everything a player can earn toward a first shot: rank 10 Marksmanship, its damage talents and some mastery. */
    private static void train(GameTestHelper h, ServerPlayer player) {
        Copperline.child(Copperline.data(player), "Marksmanship").putLong("Marks", 10_000_000);
        Copperline.child(Copperline.data(player), "Combat").putLong("Marks", 10_000_000);
        for (var skill : List.of(SkillTrees.Skill.COMBAT, SkillTrees.Skill.MARKSMANSHIP))
            for (int pass = 0; pass < 10; pass++)
                for (var node : SkillTrees.nodes(skill)) SkillTrees.purchase(player, node.id());
        for (var id : List.of("combat_slayer", "marksmanship_ballistics", "marksmanship_opening"))
            h.assertTrue(SkillTrees.rank(player, id) == SkillTrees.node(id).orElseThrow().maxRank(), id + " was not learned");
    }

    /** A real dragon with its parts placed by its own movement code, then held still. Its head faces the shooter's lane. */
    static EnderDragon dragon(GameTestHelper h) { return dragon(h, 0); }

    static EnderDragon dragon(GameTestHelper h, float yaw) {
        var dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        var at = h.absolutePos(new BlockPos(12, 8, 18));
        dragon.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, yaw, 0);
        dragon.getPhaseManager().setPhase(EnderDragonPhase.HOVERING);
        h.assertTrue(h.getLevel().addFreshEntity(dragon), "the dragon did not enter the level");
        dragon.aiStep();
        dragon.setNoAi(true);
        // In flight: a fatal hit starts its death flight. A perched or hovering dragon dies where it is.
        dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
        dragon.setHealth(dragon.getMaxHealth());
        h.assertTrue(dragon.getMaxHealth() == 200 && dragon.getHealth() == 200, "the dragon is not at its native 200 health");
        return dragon;
    }

    static void renew(EnderDragon dragon) {
        dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
        dragon.setHealth(200);
        dragon.invulnerableTime = 0;
    }

    static PartEntity<?> part(EnderDragon dragon, String name) {
        for (var part : dragon.getSubEntities()) if (part.name.equals(name)) return part;
        throw new AssertionError("no dragon part " + name);
    }

    /** Puts the shooter's eyes {@code distance} blocks in front (-Z) of a box, aimed along +Z at its center. */
    static void face(ServerPlayer player, Entity target, double distance) {
        var box = target.getBoundingBox();
        player.setPos(box.getCenter().x, box.getCenter().y - player.getEyeHeight(), box.minZ - distance);
        player.setYRot(0);
        player.setXRot(0);
    }

    private static float pull(GameTestHelper h, ServerPlayer player, ItemStack gun, LivingEntity target, FlintlockRound round, int barrels) {
        player.setItemInHand(MAIN, gun);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(round), barrels));
        player.setShiftKeyDown(barrels > 1);
        int wear = gun.getDamageValue();
        for (int i = 0; i < barrels; i++) ClockworkShotgunGameTests.load(h, player, gun);
        h.assertTrue(player.getInventory().getItem(1).isEmpty(), "loading did not spend " + barrels + " rounds");
        target.invulnerableTime = 0;
        float before = target.getHealth();
        ClockworkShotgunGameTests.fire(h, player, gun);
        for (var shot : ClockworkShotgunGameTests.shells(player)) for (int i = 0; i < 60 && !shot.isRemoved(); i++) shot.tick();
        h.assertTrue(!FlintlockPistol.loaded(gun) && gun.getDamageValue() - wear <= barrels, "the pull did not empty " + barrels + " chambers");
        player.setShiftKeyDown(false);
        return before - target.getHealth();
    }

    private static float weapon(ItemStack gun, FlintlockRound round) { return PistolProgression.damage(gun) + round.bonus; }

    private static float volley(ItemStack gun, FlintlockRound round, int pellets) {
        return weapon(gun, round) * ClockworkShotgun.PELLET_SHARE * pellets;
    }

    /** Expected comes first, so it is worked out before the pull trains the gun or its shooter. */
    private static void close(GameTestHelper h, double expected, double actual, String label) {
        System.out.printf("[#998] %s: predicted %.2f, measured %.2f%n", label, expected, actual);
        h.assertTrue(Math.abs(actual - expected) < .05, label + " dealt " + actual + " of " + expected);
    }

    /** What the dragon's own rule leaves of a hit anywhere but the head. */
    static float body(float amount) { return amount / 4 + Math.min(amount, 1); }

    // ---------------- the limit ----------------
    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void closePullsDealTheirEarnedDamageBelowAndAboveTheOldLimit(GameTestHelper h) {
        var player = shooter(h);
        var target = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 4), 1000);
        var fresh = ClockworkShotgunGameTests.shotgun(0);
        close(h, volley(fresh, FlintlockRound.IRON, 6), pull(h, player, fresh, target, FlintlockRound.IRON, 1), "fresh shotgun, one iron round");
        var gun = developed(h, true);
        for (var round : List.of(FlintlockRound.IRON, FlintlockRound.NETHERITE, FlintlockRound.INCENDIARY))
            for (int barrels = 1; barrels <= 2; barrels++) {
                target.clearFire();
                target.setHealth(1000);
                // Untrained practice grows with every hit, so divide out the rank this pull launched with.
                float skill = MarksmanshipSkill.damageMultiplier(player);
                close(h, volley(gun, round, 6 * barrels) * skill, pull(h, player, gun, target, round, barrels),
                    "developed shotgun, " + barrels + " " + round.key());
            }
        var pistol = developed(h, false);
        target.setHealth(1000);
        float skill = MarksmanshipSkill.damageMultiplier(player);
        close(h, weapon(pistol, FlintlockRound.NETHERITE) * skill, pull(h, player, pistol, target, FlintlockRound.NETHERITE, 1),
            "developed pistol, netherite");
        target.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40, batch = BATCH)
    public static void savedShotsKeepTheirDamageAndMalformedOnesStayFinite(GameTestHelper h) {
        var player = ClockworkShotgunGameTests.actor(h, new BlockPos(3, 4, 1));
        var saved = new FlintlockShot(h.getLevel(), player, ClockworkShotgunGameTests.shotgun(0)).saveWithoutId(new CompoundTag());
        for (var row : Map.of(40f, 40f, 64f, 64f, 90f, 90f, -5f, 1f, Float.NaN, 12f, Float.POSITIVE_INFINITY, 12f).entrySet()) {
            saved.putFloat("ShotDamage", row.getKey());
            var shot = FlintlockContent.SHOT.get().create(h.getLevel());
            shot.load(saved.copy());
            h.assertTrue(shot.damage() == row.getValue(), "a shot saved with " + row.getKey() + " loaded as " + shot.damage());
        }
        h.succeed();
    }

    // ---------------- the dragon ----------------
    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void aFullyDevelopedDoubleNetheritePullIntoADragonsHead(GameTestHelper h) {
        var player = shooter(h);
        var gun = developed(h, true);
        var dragon = dragon(h);
        face(player, part(dragon, "head"), 1);
        float raw = volley(gun, FlintlockRound.NETHERITE, 12);
        float untrained = pull(h, player, gun, dragon, FlintlockRound.NETHERITE, 2);
        System.out.printf("[#998] gun %.3f + round %.0f, 12 pellets x %.1f = %.2f; no skills: dragon lost %.2f of 200, phase %s%n",
            PistolProgression.damage(gun), FlintlockRound.NETHERITE.bonus, ClockworkShotgun.PELLET_SHARE, raw, untrained,
            dragon.getPhaseManager().getCurrentPhase().getPhase());
        h.assertTrue(Math.abs(untrained - Math.min(199, raw)) < .05, "an unskilled pull dealt " + untrained + " of " + raw);

        renew(dragon);
        train(h, player);
        float skill = MarksmanshipSkill.damageMultiplier(player);
        double talents = SkillTrees.value(player, "combat_slayer") + SkillTrees.value(player, "marksmanship_ballistics")
            + SkillTrees.value(player, "marksmanship_opening");
        System.out.printf("[#998] trained: %.2f x Marksmanship %.2f x (1 + learned talents %.2f) = %.2f before masteries%n", raw, skill, talents,
            raw * skill * (1 + talents));
        float trained = pull(h, player, gun, dragon, FlintlockRound.NETHERITE, 2);
        System.out.printf("[#998] with Marksmanship 10 and damage talents: dragon lost %.2f of 200, phase %s, dying %s%n", trained,
            dragon.getPhaseManager().getCurrentPhase().getPhase(),
            dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING);
        // The dragon answers a fatal hit natively: one health left and its own death flight.
        h.assertTrue(dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING && dragon.getHealth() == 1,
            "a fully developed pull did not defeat a full-health dragon: " + dragon.getHealth() + " left");
        // The kill is confirmed after the tick, once, for this gun's slaying record and the shooter's Combat.
        long combat = CombatSkills.marks(player, false);
        h.runAfterDelay(1, () -> {
            System.out.printf("[#998] dragon kills on this gun %d, Combat marks +%d%n", PistolMastery.kills(gun, EntityType.ENDER_DRAGON),
                CombatSkills.marks(player, false) - combat);
            h.assertTrue(PistolMastery.kills(gun, EntityType.ENDER_DRAGON) == 1 && CombatSkills.marks(player, false) > combat,
                "a dragon killed in flight earned no kill credit");
            long credited = CombatSkills.marks(player, false);
            pull(h, player, gun, dragon, FlintlockRound.NETHERITE, 1);
            h.runAfterDelay(1, () -> {
                h.assertTrue(PistolMastery.kills(gun, EntityType.ENDER_DRAGON) == 1 && CombatSkills.marks(player, false) == credited,
                    "a dying dragon was credited again");
                dragon.discard();
                h.succeed();
            });
        });
    }

    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void pelletsCountOnceByThePartTheyHit(GameTestHelper h) {
        var player = shooter(h);
        var gun = ClockworkShotgunGameTests.shotgun(0);
        var dragon = dragon(h);
        var head = part(dragon, "head");
        face(player, head, 1);
        close(h, volley(gun, FlintlockRound.IRON, 6), pull(h, player, gun, dragon, FlintlockRound.IRON, 1), "fresh shotgun, dragon head");

        // The body from above, clear of the neck, head and wings.
        renew(dragon);
        var trunk = part(dragon, "body").getBoundingBox();
        player.setPos(trunk.getCenter().x, trunk.maxY + 1.5 - player.getEyeHeight(), trunk.getCenter().z);
        player.setXRot(90);
        float skill = MarksmanshipSkill.damageMultiplier(player);
        close(h, body(volley(gun, FlintlockRound.IRON, 6)) * skill, pull(h, player, gun, dragon, FlintlockRound.IRON, 1), "fresh shotgun, dragon body");

        // Past the dragon nothing lands.
        renew(dragon);
        face(player, head, 1);
        player.setXRot(-90);
        h.assertTrue(pull(h, player, gun, dragon, FlintlockRound.IRON, 1) == 0, "a pull into the sky hurt the dragon");

        // A wall in front of the head stops every pellet.
        face(player, head, 2.5);
        var wall = BlockPos.containing(head.getBoundingBox().getCenter().x, player.getEyeY(), head.getBoundingBox().minZ - 1.5);
        for (var at : BlockPos.betweenClosed(wall.offset(-1, -1, 0), wall.offset(1, 1, 0)))
            h.getLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        h.assertTrue(pull(h, player, gun, dragon, FlintlockRound.IRON, 1) == 0, "pellets passed through cover");
        for (var at : BlockPos.betweenClosed(wall.offset(-1, -1, 0), wall.offset(1, 1, 0)))
            h.getLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

        // Its death flight refuses damage by its own rule.
        face(player, head, 1);
        dragon.getPhaseManager().setPhase(EnderDragonPhase.DYING);
        h.assertTrue(pull(h, player, gun, dragon, FlintlockRound.IRON, 1) == 0, "a dying dragon still took damage");
        dragon.discard();
        h.succeed();
    }

    /** The head's box lies inside the neck's from most sides, and a shooter can stand with the muzzle inside either. */
    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void aShotAimedAtTheHeadHitsItThroughTheNecksLargerBox(GameTestHelper h) {
        var player = shooter(h);
        var gun = ClockworkShotgunGameTests.shotgun(0);
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        for (float yaw : new float[] {0, 45, 200}) {
            var dragon = dragon(h, yaw);
            var head = part(dragon, "head").getBoundingBox().getCenter();
            for (double angle = 0; angle < 360; angle += 90) {
                renew(dragon);
                var eye = head.add(new Vec3(Math.sin(Math.toRadians(angle)), 0, -Math.cos(Math.toRadians(angle))).scale(2.2));
                player.setPos(eye.x, eye.y - player.getEyeHeight(), eye.z);
                player.setXRot(0);
                player.setYRot((float) angle);
                // Only a view that isn't blocked by the trunk itself counts as aiming at the head.
                if (part(dragon, "body").getBoundingBox().inflate(.3).clip(eye, head).isPresent()
                    || part(dragon, "body").getBoundingBox().inflate(.3).contains(eye)) continue;
                float skill = MarksmanshipSkill.damageMultiplier(player);
                close(h, volley(gun, FlintlockRound.IRON, 6) * skill, pull(h, player, gun, dragon, FlintlockRound.IRON, 1),
                    "shotgun at the head, dragon " + yaw + ", from " + angle);
                renew(dragon);
                skill = MarksmanshipSkill.damageMultiplier(player);
                close(h, weapon(pistol, FlintlockRound.IRON) * skill, pull(h, player, pistol, dragon, FlintlockRound.IRON, 1),
                    "pistol at the head, dragon " + yaw + ", from " + angle);
            }
            // The muzzle inside the head itself.
            renew(dragon);
            player.setPos(head.x, head.y - player.getEyeHeight(), head.z);
            float skill = MarksmanshipSkill.damageMultiplier(player);
            close(h, volley(gun, FlintlockRound.IRON, 6) * skill, pull(h, player, gun, dragon, FlintlockRound.IRON, 1), "muzzle inside the head");
            // The neck above the head is still the neck.
            renew(dragon);
            var neck = part(dragon, "neck").getBoundingBox();
            player.setPos(neck.getCenter().x, neck.maxY - .4 - player.getEyeHeight(), neck.minZ - 1);
            player.setYRot(0);
            skill = MarksmanshipSkill.damageMultiplier(player);
            close(h, body(volley(gun, FlintlockRound.IRON, 6) * skill), pull(h, player, gun, dragon, FlintlockRound.IRON, 1), "shotgun at the neck");
            dragon.discard();
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void bothBarrelsAcrossHeadAndBodyAddUpAndCreditTheDragonOnce(GameTestHelper h) {
        var player = shooter(h);
        var gun = ClockworkShotgunGameTests.shotgun(0);
        player.setItemInHand(MAIN, gun);
        var dragon = dragon(h);
        var head = part(dragon, "head");
        var trunk = part(dragon, "body");
        face(player, head, 1);
        var barrels = new ArrayList<Map.Entry<FlintlockShot, Map<Entity, Integer>>>();
        for (var hits : List.<Map<Entity, Integer>>of(Map.of(head, 4, trunk, 2), Map.of(head, 1, trunk, 3))) {
            var shell = new FlintlockShot(h.getLevel(), player, gun, FlintlockRound.IRON);
            h.assertTrue(h.getLevel().addFreshEntity(shell), "shell fixture");
            barrels.add(Map.entry(shell, new LinkedHashMap<>(hits)));
        }
        long marks = MarksmanshipSkill.marks(player);
        float expected = volley(gun, FlintlockRound.IRON, 5) + body(volley(gun, FlintlockRound.IRON, 5));
        ClockworkShotgun.settle(barrels);
        close(h, expected, 200 - dragon.getHealth(),
            "five head and five body pellets from two barrels");
        h.assertTrue(MarksmanshipSkill.marks(player) == marks + 4 && PistolProgression.experience(gun) == 4,
            "one pull credited the dragon more than once: marks " + (MarksmanshipSkill.marks(player) - marks) + ", practice " + PistolProgression.experience(gun));
        dragon.discard();
        h.succeed();
    }

    /** Protection left by somebody else's hit holds against every part of the pull, whichever part comes first. */
    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void aPullNeverErasesProtectionAnEarlierHitLeft(GameTestHelper h) {
        var player = shooter(h);
        var other = shooter(h);
        var dragon = dragon(h);
        var head = part(dragon, "head");
        var trunk = part(dragon, "body");
        var bystander = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 18), 1000);
        face(player, head, 1);
        var orders = new LinkedHashMap<String, List<Entity>>();
        orders.put("head alone", List.of(head));
        orders.put("body alone", List.of(trunk));
        orders.put("head then body", List.of(head, trunk));
        orders.put("body then head", List.of(trunk, head));
        for (float prime : new float[] {60, 10, 0})
            for (var order : orders.entrySet()) {
                var label = order.getKey() + " after a hit of " + (int) prime;
                renew(dragon);
                bystander.setHealth(1000);
                bystander.invulnerableTime = 0;
                if (prime > 0) head.hurt(h.getLevel().damageSources().playerAttack(other), prime);
                h.assertTrue(dragon.getHealth() == 200 - prime && dragon.invulnerableTime == (prime > 0 ? 20 : 0), label + ": priming fixture");
                var gun = ClockworkShotgunGameTests.shotgun(0);
                player.setItemInHand(MAIN, gun);
                var hits = new LinkedHashMap<Entity, Integer>();
                for (var part : order.getValue()) hits.put(part, 5);
                float pellets = volley(gun, FlintlockRound.SHOCK, 5), skill = MarksmanshipSkill.damageMultiplier(player), sum = 0, most = 0;
                for (var part : order.getValue()) {
                    float amount = (part == head ? pellets : body(pellets)) * skill;
                    sum += amount;
                    most = Math.max(most, amount);
                }
                h.assertTrue(sum < 60, label + ": the whole pull must stay weaker than the larger hit");
                // Unprotected, the parts add up. Protected, only what exceeds the earlier hit gets through.
                float expected = prime == 0 ? sum : Math.max(0, most - prime);
                var shell = new FlintlockShot(h.getLevel(), player, gun, FlintlockRound.SHOCK);
                h.assertTrue(h.getLevel().addFreshEntity(shell), "shell fixture");
                long marks = MarksmanshipSkill.marks(player);
                float before = dragon.getHealth();
                ClockworkShotgun.settle(List.of(Map.entry(shell, hits)));
                close(h, expected, before - dragon.getHealth(), label);
                boolean landed = expected > 0;
                h.assertTrue(dragon.invulnerableTime == 20, label + " left " + dragon.invulnerableTime + " ticks of protection");
                // Marksmanship counts the dragon and the creature its shock reached. The gun counts the pull.
                h.assertTrue(MarksmanshipSkill.marks(player) - marks == (landed ? 8 : 0) && PistolProgression.experience(gun) == (landed ? 4 : 0),
                    label + " earned the wrong practice");
                h.assertTrue(bystander.getHealth() < 1000 == landed, label + (landed ? " lost its shock" : " shocked others through a refused hit"));
            }
        // One pistol round against the same protection: no damage, no effect.
        renew(dragon);
        bystander.setHealth(1000);
        bystander.invulnerableTime = 0;
        head.hurt(h.getLevel().damageSources().playerAttack(other), 60);
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        player.setItemInHand(MAIN, pistol);
        new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.SHOCK).onHitEntity(new EntityHitResult(head));
        h.assertTrue(dragon.getHealth() == 140 && dragon.invulnerableTime == 20 && bystander.getHealth() == 1000,
            "a refused pistol round still hurt or shocked something");
        bystander.discard();
        dragon.discard();
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void pistolRoundsSlugsAndBlastsReachTheDragonOncePerShot(GameTestHelper h) {
        var player = shooter(h);
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        var dragon = dragon(h);
        face(player, part(dragon, "head"), 1);
        // A piercing round crosses head, neck and body but strikes the one creature once.
        for (var round : List.of(FlintlockRound.IRON, FlintlockRound.FROST, FlintlockRound.PIERCING, FlintlockRound.SHOCK)) {
            renew(dragon);
            float skill = MarksmanshipSkill.damageMultiplier(player);
            close(h, weapon(pistol, round) * skill, pull(h, player, pistol, dragon, round, 1), "pistol, dragon head, " + round.key());
        }
        // A piercing round still reaches a creature behind the dragon.
        renew(dragon);
        var behind = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 26), 100);
        var shot = new FlintlockShot(h.getLevel(), player, pistol, FlintlockRound.PIERCING);
        for (var part : dragon.getSubEntities()) shot.onHitEntity(new EntityHitResult(part));
        shot.onHitEntity(new EntityHitResult(behind));
        h.assertTrue(dragon.getHealth() < 200 && behind.getHealth() < 100, "the dragon's parts used up a piercing round");
        behind.discard();

        var gun = ClockworkShotgunGameTests.shotgun(0);
        renew(dragon);
        float single = pull(h, player, gun, dragon, FlintlockRound.BLAST, 1);
        System.out.printf("[#998] fresh shotgun, one blast round at the dragon's head: %.2f%n", single);
        h.assertTrue(single > 5, "a point-blank blast barely touched the dragon's head: " + single);
        dragon.discard();
        h.succeed();
    }

    /** Crystals explode when shot, so these stand well above the shared floor. Hanging decorations stay safe. */
    @GameTest(template = "works_lot", timeoutTicks = 100, batch = BATCH)
    public static void bothGunsBreakEndCrystalsButNotDecorations(GameTestHelper h) {
        var player = shooter(h);
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        var at = h.absolutePos(new BlockPos(12, 40, 10));
        for (var gun : List.of(pistol, ClockworkShotgunGameTests.shotgun(0)))
            for (var round : List.of(FlintlockRound.IRON, FlintlockRound.PIERCING, FlintlockRound.BLAST)) {
                var crystal = new net.minecraft.world.entity.boss.enderdragon.EndCrystal(h.getLevel(), at.getX() + .5, at.getY(), at.getZ() + .5);
                h.assertTrue(h.getLevel().addFreshEntity(crystal), "the crystal did not enter the level");
                face(player, crystal, 2);
                player.setItemInHand(MAIN, gun);
                player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(round), 1));
                ClockworkShotgunGameTests.load(h, player, gun);
                ClockworkShotgunGameTests.fire(h, player, gun);
                for (var shot : ClockworkShotgunGameTests.shells(player)) for (int i = 0; i < 60 && !shot.isRemoved(); i++) shot.tick();
                h.assertTrue(crystal.isRemoved() && PistolProgression.experience(gun) == 0,
                    gun.getItem() + " with a " + round.key() + " round left the crystal standing, or trained on it");
            }
        var wall = at.offset(0, 0, 1);
        h.getLevel().setBlockAndUpdate(wall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var frame = new net.minecraft.world.entity.decoration.ItemFrame(h.getLevel(), at, net.minecraft.core.Direction.NORTH);
        h.assertTrue(h.getLevel().addFreshEntity(frame), "the item frame did not enter the level");
        face(player, frame, 2);
        var gun = ClockworkShotgunGameTests.shotgun(0);
        player.setItemInHand(MAIN, gun);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(FlintlockRound.IRON), 1));
        ClockworkShotgunGameTests.load(h, player, gun);
        ClockworkShotgunGameTests.fire(h, player, gun);
        h.assertTrue(!frame.isRemoved(), "a shotgun broke an item frame");
        frame.discard();
        h.getLevel().removeBlock(wall, false);
        h.succeed();
    }

    // ---------------- the Wither ----------------
    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void theWitherTakesItsArmorsShareOfAnUncappedPull(GameTestHelper h) {
        var player = shooter(h);
        var gun = developed(h, true);
        var wither = EntityType.WITHER.create(h.getLevel());
        var at = h.absolutePos(new BlockPos(12, 6, 10));
        wither.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        wither.setNoAi(true);
        h.assertTrue(h.getLevel().addFreshEntity(wither), "the wither did not enter the level");
        wither.setHealth(wither.getMaxHealth());
        face(player, wither, 1);
        for (int barrels = 1; barrels <= 2; barrels++) {
            wither.setHealth(300);
            float raw = volley(gun, FlintlockRound.NETHERITE, 6 * barrels) * MarksmanshipSkill.damageMultiplier(player);
            double armor = wither.getAttributeValue(Attributes.ARMOR);
            double effective = Math.clamp(armor - raw / 2, armor * .2, 20);
            close(h, raw * (1 - effective / 25), pull(h, player, gun, wither, FlintlockRound.NETHERITE, barrels), "developed shotgun, Wither, " + barrels + " netherite");
        }
        wither.setInvulnerableTicks(100);
        wither.setHealth(300);
        h.assertTrue(pull(h, player, gun, wither, FlintlockRound.NETHERITE, 2) == 0, "a forming Wither took damage");
        wither.discard();
        h.succeed();
    }
}
