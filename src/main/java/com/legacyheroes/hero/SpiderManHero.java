package com.legacyheroes.hero;

import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.util.BeamTrace;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/** Agilità, ragnatele e senso di ragno. Il dondolio lo calcola il client (vedi client/WebLines). */
public class SpiderManHero extends Hero {
    private static final int WEB = 0xF2F6FA;
    private static final String SENSE_UNTIL = "legacyheroes_spider_sense_until";
    private static final int SENSE_TICKS = 200;
    private static final Ability SWING = new Ability("web_swing", 0, 0, player -> false);
    private static final double WEB_RANGE = 40.0;

    private final Map<AbilityKey, Ability> abilities = new EnumMap<>(AbilityKey.class);
    private final Attack light = new Attack("web_shot", 8, 0, 20, this::webShot);
    private final Attack heavy = new Attack("web_yank", 26, 0, 30, this::webYank);

    public SpiderManHero() {
        super("spider_man");
        abilities.put(AbilityKey.Z, new Ability("web_zip", 24, 0, this::zip));
        abilities.put(AbilityKey.X, new Ability("web_bomb", 200, 0, this::webBomb));
        abilities.put(AbilityKey.C, new Ability("taser_web", 140, 0, this::taserWeb));
        abilities.put(AbilityKey.V, new Ability("spider_sense", 400, 0, this::spiderSense));
        abilities.put(AbilityKey.K, IronManAbilities.get("suit"));
        abilities.put(AbilityKey.N, new Ability("web_combo", 500, 0, this::combo));
    }

    @Override
    public Map<AbilityKey, Ability> abilities(LivingEntity wearer) {
        return Collections.unmodifiableMap(abilities);
    }

    @Override
    public Attack attack(LivingEntity wearer, boolean heavyAttack) {
        return heavyAttack ? heavy : light;
    }

    /** Il dondolio è sul tasto destro, senza guardia: al server arriva solo il filo. */
    @Override
    public Ability mouseAbility() {
        return SWING;
    }

    @Override
    public int hudColor(LivingEntity wearer) {
        return 0xFF4A55;
    }

    private static Vec3 wrist(ServerPlayer player, int side) {
        return player.getEyePosition().add(player.getLookAngle().scale(0.6))
                .add(Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(0.35 * side)).add(0.0, -0.3, 0.0);
    }

    private static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        return target.hurt(ModDamageTypes.source(player.level(), ModDamageTypes.ENERGY_BEAM, player, player), damage);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Avvolge il bersaglio: non cammina, non salta e colpisce più piano. */
    private static void cocoon(LivingEntity target, int ticks) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 8, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, 200, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 2, false, false));
        EffectKind.WEB_COCOON.on(target, 1.0F, ticks, WEB);
    }

    private boolean webShot(ServerPlayer player, float charge) {
        BeamTrace trace = BeamTrace.cast(player, WEB_RANGE, 0.45, false);
        BeamStyle.WEB.send(player.serverLevel(), wrist(player, 1), trace.end());
        for (LivingEntity target : trace.targets()) {
            hurt(player, target, 6.0F * Attack.power(charge));
            cocoon(target, 30 + Math.round(50 * charge));
        }
        sound(player, ModSounds.WEB.get(), 0.9F, 1.1F + 0.2F * player.getRandom().nextFloat());
        return true;
    }

    /** Se aggancia un nemico lo strattona addosso a sé; se aggancia un muro ci si lancia contro. */
    private boolean webYank(ServerPlayer player, float charge) {
        BeamTrace trace = BeamTrace.cast(player, WEB_RANGE, 0.8, false);
        for (int side = -1; side <= 1; side += 2) {
            BeamStyle.WEB.send(player.serverLevel(), wrist(player, side), trace.end());
        }
        if (trace.targets().isEmpty()) {
            return zip(player);
        }
        LivingEntity target = trace.targets().get(0);
        hurt(player, target, 11.0F * Attack.power(charge));
        Vec3 pull = player.position().subtract(target.position());
        target.setDeltaMovement(pull.normalize().scale(Math.min(2.6, 0.6 + pull.length() * 0.2)).add(0.0, 0.35, 0.0));
        target.hurtMarked = true;
        cocoon(target, 40);
        sound(player, ModSounds.WEB.get(), 1.2F, 0.8F);
        return true;
    }

    private boolean zip(ServerPlayer player) {
        HitResult hit = player.pick(WEB_RANGE * 1.4, 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        Vec3 pull = hit.getLocation().subtract(player.position());
        player.setDeltaMovement(pull.normalize().scale(Math.min(2.8, 0.7 + pull.length() * 0.11)).add(0.0, 0.25, 0.0));
        player.hurtMarked = true;
        player.resetFallDistance();
        BeamStyle.WEB.send(player.serverLevel(), wrist(player, 1), hit.getLocation());
        sound(player, ModSounds.WEB.get(), 1.0F, 1.3F);
        return true;
    }

    /** La ragnatela elettrica: la scossa corre lungo il filo e salta sui nemici vicini. */
    private boolean taserWeb(ServerPlayer player) {
        BeamTrace trace = BeamTrace.cast(player, WEB_RANGE, 0.9, false);
        if (trace.targets().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_targets"), true);
            return false;
        }
        Vec3 from = wrist(player, 1);
        List<LivingEntity> victims = new ArrayList<>(trace.targets());
        BeamTrace.livingAround(player, trace.end(), 7.0).stream().filter(target -> !victims.contains(target)).limit(4).forEach(victims::add);
        for (LivingEntity target : victims) {
            Vec3 to = target.getBoundingBox().getCenter();
            BeamStyle.WEB.send(player.serverLevel(), from, to);
            BeamStyle.LIGHTNING.send(player.serverLevel(), from, to);
            hurt(player, target, 13.0F);
            cocoon(target, 90);
            player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 24, 0.4, 0.6, 0.4, 0.4);
            from = to;
        }
        sound(player, ModSounds.WEB.get(), 1.0F, 0.9F);
        sound(player, SoundEvents.TRIDENT_THUNDER, 0.5F, 2.0F);
        return true;
    }

    private boolean webBomb(ServerPlayer player) {
        Vec3 center = BeamTrace.cast(player, 24.0, 0.6, false).end();
        BeamStyle.WEB.send(player.serverLevel(), wrist(player, 1), center);
        EffectKind.WEB_NET.send(player.serverLevel(), 0, center, Vec3.ZERO, 7.0F, 34, WEB);
        for (LivingEntity target : BeamTrace.livingAround(player, center, 7.0)) {
            hurt(player, target, 6.0F);
            cocoon(target, 120);
            BeamStyle.WEB.send(player.serverLevel(), center, target.getBoundingBox().getCenter());
        }
        player.serverLevel().sendParticles(ParticleTypes.POOF, center.x, center.y, center.z, 20, 0.6, 0.4, 0.6, 0.15);
        sound(player, ModSounds.WEB.get(), 1.6F, 0.6F);
        return true;
    }

    /** I pericoli attorno si illuminano e per dieci secondi le frecce mancano il bersaglio. */
    private boolean spiderSense(ServerPlayer player) {
        player.getPersistentData().putLong(SENSE_UNTIL, player.level().getGameTime() + SENSE_TICKS);
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 36.0)) {
            if (target instanceof Enemy) {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, SENSE_TICKS, 0, false, false));
            }
        }
        EffectKind.SPIDER_SENSE.on(player, 1.0F, 30, 0xFF4A55);
        sound(player, SoundEvents.WARDEN_TENDRIL_CLICKS, 1.0F, 1.6F);
        return true;
    }

    /** Un istante, sei colpi: rimbalza da un nemico all'altro lungo i fili. */
    private boolean combo(ServerPlayer player) {
        List<LivingEntity> targets = BeamTrace.livingAround(player, player.position(), 16.0).stream()
                .filter(target -> target instanceof Enemy && player.hasLineOfSight(target))
                .sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(6).toList();
        if (targets.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_targets"), true);
            return false;
        }
        Vec3 from = player.getBoundingBox().getCenter();
        for (LivingEntity target : targets) {
            Vec3 to = target.getBoundingBox().getCenter();
            BeamStyle.WEB.send(player.serverLevel(), from, to);
            hurt(player, target, 15.0F);
            target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.55, 0.0));
            target.hurtMarked = true;
            player.serverLevel().sendParticles(ParticleTypes.CRIT, to.x, to.y, to.z, 14, 0.3, 0.3, 0.3, 0.5);
            from = to;
        }
        LivingEntity last = targets.get(targets.size() - 1);
        Vec3 behind = last.position().subtract(last.getLookAngle().multiply(1.6, 0.0, 1.6));
        if (player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(behind))) {
            player.teleportTo(behind.x, last.getY() + 0.2, behind.z);
        }
        sound(player, SoundEvents.PLAYER_ATTACK_CRIT, 1.4F, 1.1F);
        sound(player, ModSounds.WEB.get(), 1.2F, 1.4F);
        return true;
    }

    @Override
    public void serverTick(ServerPlayer player) {
        if (player.tickCount % 20 == 0) {
            keep(player, MobEffects.JUMP, 2);
            keep(player, MobEffects.MOVEMENT_SPEED, 1);
            Hangar.of(player).rememberHero(this);
        }
    }

    static void keep(ServerPlayer player, MobEffect effect, int amplifier) {
        player.addEffect(new MobEffectInstance(effect, 45, amplifier, false, false, false));
    }

    @Override
    public void onMeleeHit(ServerPlayer player, LivingHurtEvent event) {
        event.setAmount(event.getAmount() + 5.0F);
    }

    @Override
    public float modifyDamage(Player player, DamageSource source, float amount) {
        boolean sensing = player.level().getGameTime() < player.getPersistentData().getLong(SENSE_UNTIL);
        if (source.is(DamageTypeTags.IS_FALL) || sensing && source.is(DamageTypeTags.IS_PROJECTILE)) {
            return 0.0F;
        }
        return amount * 0.8F;
    }

    @Override
    public boolean canFly(Player player) {
        return false;
    }

    @Override
    public double boostSpeed(LivingEntity wearer) {
        return 0.0;
    }
}
