package com.legacyheroes.hero;

import com.legacyheroes.entity.IronLegionEntity;
import com.legacyheroes.entity.MissileEntity;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.BodyPart;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitParts;
import com.legacyheroes.suit.SuitPieces;
import com.legacyheroes.util.BeamTrace;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;

/** Le abilità citate per nome in marks.json. I danni sono moltiplicati per il campo "power" della Mark. */
public final class IronManAbilities {
    private static final Map<String, Ability> BY_ID = new HashMap<>();
    private static final Map<String, Attack> ATTACKS = new HashMap<>();
    /** Le sezioni che servono a ogni potere: finché non arrivano, l'icona non c'è. */
    private static final Map<String, Predicate<Set<BodyPart>>> NEEDS = new HashMap<>();
    private static final Predicate<Set<BodyPart>> ANY_ARM = parts -> parts.contains(BodyPart.LEFT_ARM) || parts.contains(BodyPart.RIGHT_ARM);
    private static final Predicate<Set<BodyPart>> TORSO = parts -> parts.contains(BodyPart.TORSO);
    private static final Predicate<Set<BodyPart>> HELMET = parts -> parts.contains(BodyPart.HELMET);
    private static final Predicate<Set<BodyPart>> BOOTS = parts -> parts.contains(BodyPart.LEFT_BOOT) && parts.contains(BodyPart.RIGHT_BOOT);
    static final String SHIELD_UNTIL = "legacyheroes_shield_until";
    private static final int SHIELD_TICKS = 200;
    private static final int MISSILE_COUNT = 6;
    private static final int MAX_DRONES = 6;

    static {
        // id, ricarica in tick, energia, azione
        attack("repulsor", 8, 4_000, 30, IronManAbilities::repulsor);
        attack("heavy_repulsor", 34, 16_000, 50, IronManAbilities::heavyRepulsor);
        attack("flamethrower", 3, 400, 0, (player, charge) -> flamethrower(player));
        attack("rocket", 60, 20_000, 40, IronManAbilities::rocket);
        attack("power_punch", 26, 9_000, 40, IronManAbilities::powerPunch);
        add("unibeam", 140, 60_000, player -> chestBeam(player, 26.0F, 0.8, BeamStyle.UNIBEAM));
        add("mega_beam", 200, 120_000, player -> chestBeam(player, 40.0F, 1.6, BeamStyle.MEGA_BEAM));
        add("flamethrower", 3, 400, IronManAbilities::flamethrower);
        add("jet_jump", 60, 15_000, IronManAbilities::jetJump);
        add("missiles", 120, 30_000, IronManAbilities::missiles);
        add("smart_guns", 80, 20_000, IronManAbilities::smartGuns);
        add("laser", 300, 90_000, IronManAbilities::laser);
        add("flares", 160, 5_000, IronManAbilities::flares);
        add("cloak", 20, 5_000, IronManAbilities::cloak);
        add("blades", 20, 3_000, player -> slash(player, 16.0F));
        add("nano_blade", 16, 5_000, player -> slash(player, 20.0F));
        add("jackhammer", 12, 6_000, IronManAbilities::jackhammer);
        add("rapid_punch", 8, 6_000, IronManAbilities::rapidPunch);
        add("claw", 40, 5_000, IronManAbilities::claw);
        add("energy_shield", 400, 40_000, IronManAbilities::shield);
        add("nano_shield", 300, 40_000, IronManAbilities::shield);
        add("emp", 300, 50_000, IronManAbilities::emp);
        add("sonic", 80, 25_000, IronManAbilities::sonicDash);
        add("sonar", 200, 8_000, IronManAbilities::sonar);
        add("ground_slam", 120, 40_000, IronManAbilities::groundSlam);
        add("house_party", 2_400, 100_000, IronManAbilities::houseParty);
        add("sentry", 1_800, 60_000, IronManAbilities::sentry);
        add("rescue_field", 400, 60_000, IronManAbilities::rescueField);
        add("nano_lightning", 300, 150_000, IronManAbilities::nanoLightning);
        add("visor", 15, 0, IronManAbilities::toggleVisor);
        add("suit", 0, 0, SuitCommands::onSuitKey);
        add("eject", 20, 0, SuitCommands::eject);

        need(ANY_ARM, "repulsor", "heavy_repulsor", "flamethrower", "rocket", "power_punch", "laser", "blades", "nano_blade",
                "jackhammer", "rapid_punch", "claw", "energy_shield", "nano_shield", "ground_slam");
        need(TORSO, "unibeam", "mega_beam", "missiles", "smart_guns", "flares", "cloak", "emp", "rescue_field", "nano_lightning");
        need(HELMET, "visor", "sonar", "house_party", "sentry");
        need(BOOTS, "sonic", "jet_jump");
        need(parts -> parts.size() == BodyPart.values().length, "eject");
    }

    private static void need(Predicate<Set<BodyPart>> condition, String... abilities) {
        for (String ability : abilities) {
            NEEDS.put(ability, condition);
        }
    }

    private static void attack(String id, int cooldown, int energy, int maxCharge, Attack.Action action) {
        ATTACKS.put(id, new Attack(id, cooldown, energy, maxCharge, action));
    }

    public static Attack getAttack(String id) {
        Attack attack = ATTACKS.get(id);
        if (attack == null) {
            throw new IllegalArgumentException("Attacco sconosciuto in marks.json: " + id);
        }
        return attack;
    }

    static boolean isAvailable(String id, Set<BodyPart> parts) {
        return NEEDS.getOrDefault(id, any -> true).test(parts);
    }

    private IronManAbilities() {
    }

    private static void add(String id, int cooldown, int energy, Predicate<ServerPlayer> action) {
        BY_ID.put(id, new Ability(id, cooldown, energy, action));
    }

    public static Ability get(String id) {
        Ability ability = BY_ID.get(id);
        if (ability == null) {
            throw new IllegalArgumentException("Abilità sconosciuta in marks.json: " + id);
        }
        return ability;
    }

    // ------------------------------------------------------------ Strumenti comuni

    private static Mark mark(ServerPlayer player) {
        return SuitPieces.wornMark(player);
    }

    private static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        return target.hurt(ModDamageTypes.source(player.level(), ModDamageTypes.ENERGY_BEAM, player, player),
                damage * mark(player).power());
    }

    private static void push(LivingEntity target, Vec3 direction, double strength) {
        target.knockback(strength, -direction.x, -direction.z);
    }

    private static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void particles(ServerPlayer player, ParticleOptions type, int count, double spread, double speed) {
        player.serverLevel().sendParticles(type, player.getX(), player.getY(0.5), player.getZ(),
                count, spread, spread * 0.6, spread, speed);
    }

    private static Vec3 sideways(ServerPlayer player, double offset) {
        return Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(offset * mark(player).scale());
    }

    private static Vec3 hand(ServerPlayer player) {
        return player.getEyePosition().add(player.getLookAngle().scale(0.7)).add(sideways(player, 0.38)).add(0.0, -0.3, 0.0);
    }

    private static Vec3 chest(ServerPlayer player) {
        return player.getEyePosition().add(0.0, -0.5, 0.0).add(player.getLookAngle().scale(0.4));
    }

    /** Il server muove il giocatore: il client riceve la nuova velocità. */
    private static void launch(ServerPlayer player, Vec3 velocity) {
        player.setDeltaMovement(velocity);
        player.hurtMarked = true;
    }

    private static List<LivingEntity> enemiesAround(ServerPlayer player, double radius) {
        return BeamTrace.livingAround(player, player.getBoundingBox().getCenter(), radius).stream()
                .filter(entity -> entity instanceof Enemy || entity instanceof Mob mob && mob.getTarget() == player)
                .toList();
    }

    private static boolean isInFront(ServerPlayer player, LivingEntity target, double minimumCosine) {
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize();
        return toTarget.dot(player.getLookAngle()) >= minimumCosine;
    }

    // ------------------------------------------------------------ Armi a energia

    private static boolean repulsor(ServerPlayer player, float charge) {
        BeamTrace trace = BeamTrace.cast(player, 48.0, 0.3 + 0.3 * charge, false);
        for (LivingEntity target : trace.targets()) {
            target.invulnerableTime = 0;
            if (hurt(player, target, 9.0F * Attack.power(charge))) {
                push(target, player.getLookAngle(), 1.1 + charge);
            }
        }
        // Se è arrivato solo il braccio sinistro, si spara con quello
        Vec3 from = SuitParts.has(player, BodyPart.RIGHT_ARM) ? hand(player) : hand(player).subtract(sideways(player, 0.76));
        (charge > 0.6F ? BeamStyle.CHARGED_REPULSOR : BeamStyle.REPULSOR).send(player.serverLevel(), from, trace.end());
        play(player, ModSounds.REPULSOR.get(), 1.0F, 1.25F - 0.3F * charge);
        return true;
    }

    /** Le due mani insieme: un raggio largo che trapassa e scaraventa via. */
    private static boolean heavyRepulsor(ServerPlayer player, float charge) {
        int arms = Math.max(1, SuitParts.arms(player));
        BeamTrace trace = BeamTrace.cast(player, 56.0, 0.7 + 0.5 * charge, true);
        for (LivingEntity target : trace.targets()) {
            if (hurt(player, target, 9.0F * arms * Attack.power(charge))) {
                push(target, player.getLookAngle(), 2.2 + charge);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            BodyPart arm = side > 0 ? BodyPart.RIGHT_ARM : BodyPart.LEFT_ARM;
            if (SuitParts.has(player, arm)) {
                Vec3 palm = player.getEyePosition().add(player.getLookAngle().scale(0.7)).add(sideways(player, 0.34 * side)).add(0.0, -0.3, 0.0);
                BeamStyle.CHARGED_REPULSOR.send(player.serverLevel(), palm, trace.end());
            }
        }
        launch(player, player.getDeltaMovement().subtract(player.getLookAngle().scale(player.onGround() ? 0.15 : 0.45)));
        play(player, ModSounds.REPULSOR.get(), 1.6F, 0.75F);
        return true;
    }

    /** Il pugno pesante delle armature da sfondamento. */
    private static boolean powerPunch(ServerPlayer player, float charge) {
        double reach = 4.5 * mark(player).scale();
        for (LivingEntity target : BeamTrace.cast(player, reach, 1.0, true).targets()) {
            target.invulnerableTime = 0;
            hurt(player, target, 20.0F * Attack.power(charge));
            push(target, player.getLookAngle(), 2.5 + 1.5 * charge);
            target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.45, 0.0));
        }
        Vec3 look = player.getLookAngle();
        launch(player, player.getDeltaMovement().add(look.x * 0.7, 0.05, look.z * 0.7));
        Vec3 impact = player.getEyePosition().add(look.scale(2.2));
        player.serverLevel().sendParticles(ParticleTypes.EXPLOSION, impact.x, impact.y, impact.z, 1, 0.0, 0.0, 0.0, 0.0);
        play(player, SoundEvents.PISTON_EXTEND, 1.4F, 0.6F);
        play(player, SoundEvents.GENERIC_EXPLODE, 0.6F, 1.4F);
        return true;
    }

    private static boolean chestBeam(ServerPlayer player, float damage, double radius, BeamStyle style) {
        BeamTrace trace = BeamTrace.cast(player, 64.0, radius, true);
        for (LivingEntity target : trace.targets()) {
            if (hurt(player, target, damage)) {
                push(target, player.getLookAngle(), 2.0);
            }
        }
        style.send(player.serverLevel(), chest(player), trace.end());
        play(player, SoundEvents.WARDEN_SONIC_BOOM, 0.8F, style == BeamStyle.MEGA_BEAM ? 1.2F : 1.6F);
        return true;
    }

    private static boolean smartGuns(ServerPlayer player) {
        List<LivingEntity> targets = enemiesAround(player, 32.0).stream()
                .filter(target -> isInFront(player, target, 0.4) && player.hasLineOfSight(target))
                .limit(6).toList();
        if (targets.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_targets"), true);
            return false;
        }
        int side = 1;
        for (LivingEntity target : targets) {
            hurt(player, target, 14.0F);
            Vec3 shoulder = player.getEyePosition().add(sideways(player, 0.4 * side));
            BeamStyle.TRACER.send(player.serverLevel(), shoulder, target.getBoundingBox().getCenter());
            side = -side;
        }
        play(player, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F, 1.8F);
        return true;
    }

    /** Il giro di laser dell'Expo: taglia tutto ciò che sta attorno, alla stessa altezza. */
    private static boolean laser(ServerPlayer player) {
        double range = 14.0;
        Vec3 origin = chest(player);
        for (LivingEntity target : BeamTrace.livingAround(player, origin, range)) {
            boolean sameHeight = target.getY() <= origin.y + 0.5 && target.getY(1.0) >= origin.y - 0.8;
            if (sameHeight && player.hasLineOfSight(target)) {
                hurt(player, target, 24.0F);
            }
        }
        for (int i = 0; i < 24; i++) {
            Vec3 direction = Vec3.directionFromRotation(0.0F, i * 15.0F);
            BeamStyle.LASER.send(player.serverLevel(), origin, origin.add(direction.scale(range)));
        }
        play(player, SoundEvents.BEACON_DEACTIVATE, 1.0F, 1.9F);
        return true;
    }

    private static boolean flamethrower(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        for (LivingEntity target : BeamTrace.livingAround(player, player.getEyePosition(), 7.0)) {
            if (isInFront(player, target, 0.75) && player.hasLineOfSight(target)) {
                target.setSecondsOnFire(5);
                hurt(player, target, 3.0F);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            Vec3 nozzle = player.getEyePosition().add(look.scale(0.8)).add(sideways(player, 0.4 * side)).add(0.0, -0.4, 0.0);
            for (int i = 0; i < 6; i++) {
                // Con conteggio zero gli ultimi valori sono la direzione della fiamma
                player.serverLevel().sendParticles(ParticleTypes.FLAME, nozzle.x, nozzle.y, nozzle.z, 0,
                        look.x + player.getRandom().nextGaussian() * 0.12,
                        look.y + player.getRandom().nextGaussian() * 0.12,
                        look.z + player.getRandom().nextGaussian() * 0.12, 0.45);
            }
        }
        play(player, SoundEvents.BLAZE_SHOOT, 0.4F, 0.8F);
        return true;
    }

    private static boolean nanoLightning(ServerPlayer player) {
        List<LivingEntity> targets = enemiesAround(player, 20.0).stream().limit(8).toList();
        if (targets.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_targets"), true);
            return false;
        }
        // Come in Endgame: con Thor vicino il rifocalizzatore si carica del suo fulmine
        boolean thorNearby = player.level().players().stream()
                .anyMatch(other -> other != player && other.distanceTo(player) < 24.0F && Heroes.THOR.isWornBy(other));
        for (LivingEntity target : targets) {
            hurt(player, target, thorNearby ? 40.0F : 26.0F);
            BeamStyle.LIGHTNING.send(player.serverLevel(), chest(player).add(0.0, 0.8, 0.0), target.getBoundingBox().getCenter());
        }
        play(player, SoundEvents.TRIDENT_THUNDER, 1.5F, 1.5F);
        return true;
    }

    // ------------------------------------------------------------ Missili

    private static boolean rocket(ServerPlayer player, float charge) {
        LivingEntity target = BeamTrace.cast(player, 48.0, 1.5, false).targets().stream().findFirst().orElse(null);
        MissileEntity.launch(player, hand(player), player.getLookAngle().scale(1.1), target, 18.0F * mark(player).power() * Attack.power(charge), 4.0);
        play(player, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2F, 0.7F);
        return true;
    }

    private static boolean missiles(ServerPlayer player) {
        List<LivingEntity> targets = enemiesAround(player, 40.0).stream()
                .filter(target -> isInFront(player, target, 0.3) && player.hasLineOfSight(target)).toList();
        for (int i = 0; i < MISSILE_COUNT; i++) {
            double side = i % 2 == 0 ? 1.0 : -1.0;
            Vec3 shoulder = player.getEyePosition().add(sideways(player, 0.5 * side));
            Vec3 velocity = player.getLookAngle().scale(0.7)
                    .add(sideways(player, side * (0.1 + 0.1 * (i / 2))))
                    .add(0.0, 0.25, 0.0);
            LivingEntity target = targets.isEmpty() ? null : targets.get(i % targets.size());
            MissileEntity.launch(player, shoulder, velocity, target, 7.0F * mark(player).power(), 2.0);
        }
        play(player, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2F, 1.3F);
        return true;
    }

    // ------------------------------------------------------------ Corpo a corpo

    private static boolean slash(ServerPlayer player, float damage) {
        Vec3 look = player.getLookAngle();
        for (LivingEntity target : BeamTrace.livingAround(player, player.getEyePosition().add(look.scale(2.0)), 3.0)) {
            if (isInFront(player, target, 0.2)) {
                hurt(player, target, damage);
            }
        }
        launch(player, player.getDeltaMovement().add(look.x * 0.9, 0.1, look.z * 0.9));
        Vec3 sweep = player.getEyePosition().add(look.scale(1.8));
        player.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, sweep.x, sweep.y - 0.3, sweep.z, 3, 0.5, 0.2, 0.5, 0.0);
        play(player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.4F);
        return true;
    }

    private static boolean rapidPunch(ServerPlayer player) {
        for (LivingEntity target : BeamTrace.cast(player, 6.0, 0.8, false).targets()) {
            target.invulnerableTime = 0;
            hurt(player, target, 8.0F);
            push(target, player.getLookAngle(), 0.8);
        }
        particles(player, ParticleTypes.CRIT, 12, 0.8, 0.4);
        play(player, SoundEvents.PISTON_EXTEND, 1.0F, 0.8F);
        return true;
    }

    /** Il martello pneumatico ferisce e scava un tunnel 3x3, rispettando le protezioni del mondo. */
    private static boolean jackhammer(ServerPlayer player) {
        for (LivingEntity target : BeamTrace.cast(player, 5.0, 0.6, true).targets()) {
            hurt(player, target, 14.0F);
            push(target, player.getLookAngle(), 1.5);
        }
        HitResult hit = player.pick(6.0, 1.0F, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && player.mayBuild()) {
            Direction.Axis axis = blockHit.getDirection().getAxis();
            int dx = axis == Direction.Axis.X ? 0 : 1;
            int dy = axis == Direction.Axis.Y ? 0 : 1;
            int dz = axis == Direction.Axis.Z ? 0 : 1;
            BlockPos center = blockHit.getBlockPos();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-dx, -dy, -dz), center.offset(dx, dy, dz))) {
                breakBlock(player, pos.immutable());
            }
        }
        play(player, SoundEvents.ANVIL_LAND, 0.5F, 0.7F);
        return true;
    }

    private static void breakBlock(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        float hardness = state.getDestroySpeed(level, pos);
        boolean breakable = !state.isAir() && hardness >= 0.0F && hardness <= 30.0F && !state.hasBlockEntity();
        if (breakable && ForgeHooks.onBlockBreakEvent(level, player.gameMode.getGameModeForPlayer(), player, pos) >= 0) {
            level.destroyBlock(pos, !player.isCreative(), player);
        }
    }

    private static boolean claw(ServerPlayer player) {
        BeamTrace trace = BeamTrace.cast(player, 20.0, 0.6, false);
        if (trace.targets().isEmpty()) {
            return false;
        }
        LivingEntity target = trace.targets().get(0);
        hurt(player, target, 6.0F);
        Vec3 pull = player.position().subtract(target.position());
        target.setDeltaMovement(pull.normalize().scale(Math.min(2.2, pull.length() * 0.22)).add(0.0, 0.3, 0.0));
        target.hurtMarked = true;
        BeamStyle.TRACER.send(player.serverLevel(), hand(player), trace.end());
        play(player, SoundEvents.CHAIN_PLACE, 1.2F, 0.8F);
        return true;
    }

    private static boolean groundSlam(ServerPlayer player) {
        double radius = 7.0 * mark(player).scale();
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), radius)) {
            if (hurt(player, target, 15.0F)) {
                push(target, target.position().subtract(player.position()), 1.2);
                target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.7, 0.0));
            }
        }
        player.serverLevel().sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY(), player.getZ(),
                14, radius * 0.4, 0.2, radius * 0.4, 0.0);
        play(player, SoundEvents.GENERIC_EXPLODE, 1.2F, 0.6F);
        return true;
    }

    // ------------------------------------------------------------ Difesa e supporto

    private static boolean shield(ServerPlayer player) {
        player.getPersistentData().putLong(SHIELD_UNTIL, player.level().getGameTime() + SHIELD_TICKS);
        SuitData.setShielded(player.getItemBySlot(EquipmentSlot.CHEST), true);
        play(player, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.7F);
        return true;
    }

    private static boolean flares(ServerPlayer player) {
        player.level().getEntitiesOfClass(Projectile.class, player.getBoundingBox().inflate(14.0),
                projectile -> projectile.getOwner() != player).forEach(net.minecraft.world.entity.Entity::discard);
        for (LivingEntity enemy : BeamTrace.livingAround(player, player.position(), 18.0)) {
            if (enemy instanceof Mob mob && mob.getTarget() == player) {
                mob.setTarget(null);
                mob.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
            }
        }
        particles(player, ParticleTypes.FIREWORK, 80, 0.6, 0.35);
        play(player, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.2F, 1.2F);
        return true;
    }

    private static boolean cloak(ServerPlayer player) {
        ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean cloaked = !SuitData.isCloaked(chestplate);
        SuitData.setCloaked(chestplate, cloaked);
        if (!cloaked) {
            player.removeEffect(MobEffects.INVISIBILITY);
        }
        play(player, cloaked ? SoundEvents.ILLUSIONER_MIRROR_MOVE : SoundEvents.ILLUSIONER_PREPARE_MIRROR, 0.6F, 1.5F);
        return true;
    }

    private static boolean emp(ServerPlayer player) {
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 16.0)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 140, 6));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 140, 4));
            if (target instanceof Mob mob) {
                mob.setTarget(null);
            }
        }
        particles(player, ParticleTypes.ELECTRIC_SPARK, 150, 5.0, 0.4);
        play(player, SoundEvents.BEACON_DEACTIVATE, 1.4F, 0.6F);
        return true;
    }

    private static boolean sonar(ServerPlayer player) {
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 48.0)) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 300, 0, false, false));
        }
        play(player, SoundEvents.NOTE_BLOCK_BELL.value(), 1.5F, 0.6F);
        return true;
    }

    private static boolean rescueField(ServerPlayer player) {
        for (LivingEntity ally : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12.0),
                entity -> entity instanceof Player || entity instanceof OwnableEntity || !(entity instanceof Enemy))) {
            ally.heal(8.0F);
            ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1));
            player.serverLevel().sendParticles(ParticleTypes.HEART, ally.getX(), ally.getY(1.0), ally.getZ(), 4, 0.4, 0.3, 0.4, 0.0);
        }
        play(player, SoundEvents.BEACON_POWER_SELECT, 1.0F, 1.4F);
        return true;
    }

    private static boolean toggleVisor(ServerPlayer player) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        boolean open = !SuitData.isVisorOpen(helmet);
        SuitData.setVisorOpen(helmet, open);
        play(player, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6F, 1.6F);
        return true;
    }

    // ------------------------------------------------------------ Movimento

    private static boolean jetJump(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        launch(player, new Vec3(look.x * 1.4, 1.5, look.z * 1.4));
        particles(player, ParticleTypes.FLAME, 40, 0.3, 0.1);
        play(player, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2F, 0.6F);
        return true;
    }

    private static boolean sonicDash(ServerPlayer player) {
        launch(player, player.getLookAngle().scale(3.6));
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 5.0)) {
            hurt(player, target, 8.0F);
            push(target, target.position().subtract(player.position()), 1.5);
        }
        particles(player, ParticleTypes.CLOUD, 60, 0.8, 0.3);
        play(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.8F, 1.9F);
        return true;
    }

    // ------------------------------------------------------------ Droni

    /** Protocollo House Party: chiama le armature della Legione che possiedi nell'hangar. */
    private static boolean houseParty(ServerPlayer player) {
        List<Mark> legion = new java.util.ArrayList<>(Hangar.of(player).storedNumbers().stream()
                .filter(number -> number >= 8 && number <= 41).map(Marks::get).toList());
        if (legion.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_legion"), true);
            return false;
        }
        Collections.shuffle(legion);
        int count = Math.min(MAX_DRONES, legion.size());
        for (int i = 0; i < count; i++) {
            IronLegionEntity.deploy(player, legion.get(i), i, count, 1_200);
        }
        play(player, SoundEvents.BEACON_ACTIVATE, 1.5F, 1.2F);
        return true;
    }

    private static boolean sentry(ServerPlayer player) {
        IronLegionEntity.deploy(player, mark(player), 0, 1, 1_400);
        play(player, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.5F);
        return true;
    }
}
