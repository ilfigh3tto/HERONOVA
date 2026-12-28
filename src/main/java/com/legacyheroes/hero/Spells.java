package com.legacyheroes.hero;

import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.util.BeamTrace;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Che cosa fanno gli incantesimi della ruota. Il client manda la sequenza; qui si controlla che sia giusta. */
public final class Spells {
    public static final int MIRROR_TICKS = 200;
    public static final int WHIP_TICKS = 80;
    public static final int MIST_TICKS = 240;
    public static final int WIND_TICKS = 70;
    public static final double WHIP_RADIUS = 6.5;
    public static final float FALTINE_HEIGHT = 16.0F;
    private static final int RAIN_TICKS = 64;
    private static final double RAIN_RADIUS = 6.0;
    private static final double WIND_SPEED = 0.42;
    private static final double WIND_RADIUS = 4.0;
    private static final double STEP_RANGE = 48.0;
    private static final float MAX_REFLECTED = 24.0F;
    private static final Map<UUID, List<Running>> RUNNING = new HashMap<>();

    /** Un incantesimo che dura nel tempo. */
    private static final class Running {
        private final Spell spell;
        private final Vec3 origin;
        private final Vec3 direction;
        private int age;

        private Running(Spell spell, Vec3 origin, Vec3 direction) {
            this.spell = spell;
            this.origin = origin;
            this.direction = direction;
        }
    }

    private Spells() {
    }

    public static boolean cast(ServerPlayer player, Spell spell, String combination) {
        if (!spell.combination().equals(combination) || !Heroes.DOCTOR_STRANGE.isWornBy(player) || player.isSpectator() || !player.isAlive()
                || !AbilityCooldowns.isReady(player, spell.ability())) {
            return false;
        }
        boolean done = switch (spell) {
            case BALTHAKK -> balthakk(player);
            case FLAME_WHIPS -> flameWhips(player);
            case BUTTERFLIES -> butterflies(player);
            case WATOOMB -> watoomb(player);
            case FALTINE -> faltine(player);
            case MIRROR -> mirror(player);
            case ASTRAL_STEP -> astralStep(player);
            case MUNNOPOR -> munnopor(player);
        };
        if (done) {
            AbilityCooldowns.start(player, spell.ability());
            Costumes.animate(player, spell.pose());
            sound(player, ModSounds.MAGIC.get(), 1.4F, 0.85F);
        }
        return done;
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        return target.hurt(ModDamageTypes.source(player.level(), ModDamageTypes.ENERGY_BEAM, player, player), damage);
    }

    private static void start(ServerPlayer player, Spell spell, Vec3 origin, Vec3 direction) {
        RUNNING.computeIfAbsent(player.getUUID(), id -> new ArrayList<>()).add(new Running(spell, origin, direction));
    }

    private static Running running(Player player, Spell spell) {
        return RUNNING.getOrDefault(player.getUUID(), List.of()).stream().filter(item -> item.spell == spell).findFirst().orElse(null);
    }

    static void forget(ServerPlayer player) {
        RUNNING.remove(player.getUUID());
    }

    // ------------------------------------------------------------ Gli incantesimi

    private static boolean balthakk(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        BeamTrace trace = BeamTrace.cast(player, 64.0, 1.2, true);
        for (Vec3 from : Illusions.sources(player)) {
            Vec3 origin = from.add(look.scale(1.2)).add(0.0, -0.2, 0.0);
            EffectKind.MANDALA.send(level, 0, origin, look, 1.5F, 26, Spell.BALTHAKK.color());
            BeamStyle.BALTHAKK.send(level, origin, trace.end());
            for (int i = 0; i < 4; i++) {
                BeamStyle.BALTHAKK_ARC.send(level, origin, trace.end());
            }
        }
        for (LivingEntity target : trace.targets()) {
            if (hurt(player, target, 32.0F)) {
                target.knockback(1.6, -look.x, -look.z);
            }
        }
        EffectKind.SHOCK_RINGS.send(level, 0, trace.end(), look.scale(-1.0), 4.0F, 18, Spell.BALTHAKK.color());
        BeamTrace.livingAround(player, trace.end(), 3.5).stream().filter(target -> !trace.targets().contains(target)).forEach(target -> hurt(player, target, 14.0F));
        sound(player, SoundEvents.TRIDENT_THUNDER, 1.2F, 1.4F);
        return true;
    }

    private static boolean flameWhips(ServerPlayer player) {
        start(player, Spell.FLAME_WHIPS, player.position(), Vec3.ZERO);
        EffectKind.FLAME_WHIPS.on(player, (float) WHIP_RADIUS, WHIP_TICKS, Spell.FLAME_WHIPS.color());
        sound(player, SoundEvents.BLAZE_SHOOT, 1.2F, 0.7F);
        return true;
    }

    /** Frecce, palle di fuoco e proiettili nemici diventano farfalle, e chi li tirava se le trova negli occhi. */
    private static boolean butterflies(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, player.getBoundingBox().inflate(26.0), shot -> shot.getOwner() != player)) {
            EffectKind.BUTTERFLIES.send(level, 0, projectile.position(), projectile.getDeltaMovement(), 1.2F, 110, Spell.BUTTERFLIES.color());
            projectile.discard();
        }
        EffectKind.BUTTERFLIES.send(level, 0, player.getEyePosition().add(player.getLookAngle().scale(1.5)), player.getLookAngle(), 5.0F, 150, Spell.BUTTERFLIES.color());
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 18.0)) {
            if (target instanceof Enemy || target instanceof Player) {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 2, false, false));
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0, false, false));
                if (target instanceof Mob mob) {
                    mob.setTarget(null);
                    mob.getNavigation().stop();
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 3, false, false));
                }
                EffectKind.BUTTERFLIES.send(level, 0, target.getEyePosition(), Vec3.ZERO, 1.4F, 120, Spell.BUTTERFLIES.color());
            }
        }
        sound(player, SoundEvents.ILLUSIONER_CAST_SPELL, 1.2F, 1.4F);
        return true;
    }

    private static boolean watoomb(ServerPlayer player) {
        Vec3 direction = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 origin = player.position().add(direction.scale(3.0));
        start(player, Spell.WATOOMB, origin, direction);
        EffectKind.WHIRLWIND.send(player.serverLevel(), 0, origin, direction, (float) WIND_RADIUS, WIND_TICKS, Spell.WATOOMB.color());
        sound(player, SoundEvents.ELYTRA_FLYING, 0.8F, 0.8F);
        return true;
    }

    private static boolean faltine(ServerPlayer player) {
        Vec3 target = BeamTrace.cast(player, 56.0, 0.6, false).end();
        start(player, Spell.FALTINE, target, Vec3.ZERO);
        Vec3 sky = target.add(0.0, FALTINE_HEIGHT, 0.0);
        EffectKind.MANDALA.send(player.serverLevel(), 0, sky, new Vec3(0.0, -1.0, 0.0), 7.5F, RAIN_TICKS + 14, Spell.FALTINE.color());
        EffectKind.MANDALA.send(player.serverLevel(), 0, sky.add(0.0, 1.5, 0.0), new Vec3(0.0, -1.0, 0.0), 4.5F, RAIN_TICKS + 14, 0xFFC050);
        EffectKind.MANDALA.send(player.serverLevel(), 0, target.add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 5.5F, RAIN_TICKS, 0xFF6A2A);
        return true;
    }

    private static boolean mirror(ServerPlayer player) {
        start(player, Spell.MIRROR, player.position(), Vec3.ZERO);
        EffectKind.MIRROR.on(player, 1.9F, MIRROR_TICKS, Spell.MIRROR.color());
        sound(player, SoundEvents.AMETHYST_BLOCK_CHIME, 1.6F, 0.7F);
        sound(player, SoundEvents.GLASS_PLACE, 1.0F, 1.5F);
        return true;
    }

    private static boolean astralStep(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(STEP_RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 aim = hit.getType() == HitResult.Type.MISS ? hit.getLocation() : hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.6));
        Vec3 landing = BifrostTravel.freeSpot(player, level, aim.x, hit.getDirection() == Direction.DOWN ? aim.y - 1.6 : aim.y, aim.z);
        if (landing == null || landing.distanceTo(player.position()) > STEP_RANGE + 8.0) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.bifrost_blocked"), true);
            return false;
        }
        Vec3 from = player.position();
        EffectKind.MANDALA.send(level, 0, from.add(0.0, 1.0, 0.0), look, 1.5F, 20, Spell.ASTRAL_STEP.color());
        player.teleportTo(landing.x, landing.y, landing.z);
        player.resetFallDistance();
        EffectKind.MANDALA.send(level, 0, landing.add(0.0, 1.0, 0.0), look, 1.5F, 20, Spell.ASTRAL_STEP.color());
        level.sendParticles(ParticleTypes.FLAME, from.x, from.y + 1.0, from.z, 40, 0.3, 0.6, 0.3, 0.05);
        level.sendParticles(ParticleTypes.FLAME, landing.x, landing.y + 1.0, landing.z, 40, 0.3, 0.6, 0.3, 0.05);
        level.playSound(null, BlockPos.containing(landing), ModSounds.PORTAL.get(), SoundSource.PLAYERS, 1.0F, 1.6F);
        return true;
    }

    private static boolean munnopor(ServerPlayer player) {
        start(player, Spell.MUNNOPOR, player.position(), Vec3.ZERO);
        SuitData.setCloaked(player.getItemBySlot(EquipmentSlot.CHEST), true);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MIST_TICKS, 0, false, false, true));
        player.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getY() + 0.8, player.getZ(), 46, 1.4, 0.7, 1.4, 0.012);
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40.0), mob -> mob.getTarget() == player)) {
            mob.setTarget(null);
        }
        sound(player, SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, 1.0F, 1.1F);
        return true;
    }

    // ------------------------------------------------------------ Finché durano

    static void tick(ServerPlayer player) {
        List<Running> list = RUNNING.get(player.getUUID());
        if (list == null) {
            return;
        }
        list.removeIf(running -> !advance(player, running));
        if (list.isEmpty()) {
            RUNNING.remove(player.getUUID());
        }
    }

    /** Il costume è stato tolto: tutto si spegne. */
    static void stop(ServerPlayer player) {
        if (RUNNING.remove(player.getUUID()) != null) {
            unveil(player);
        }
    }

    private static void unveil(ServerPlayer player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.getItem() instanceof HeroSuitItem suit && suit.getHero() == Heroes.DOCTOR_STRANGE && SuitData.isCloaked(stack)) {
                SuitData.setCloaked(stack, false);
                player.removeEffect(MobEffects.INVISIBILITY);
            }
        }
    }

    private static boolean advance(ServerPlayer player, Running running) {
        int age = ++running.age;
        switch (running.spell) {
            case FLAME_WHIPS -> {
                if (age % 5 == 0) {
                    whip(player);
                }
                return age < WHIP_TICKS;
            }
            case WATOOMB -> {
                blow(player, running);
                return age < WIND_TICKS;
            }
            case FALTINE -> {
                if (age > 10 && age % 3 == 0) {
                    burn(player, running.origin);
                }
                return age < RAIN_TICKS;
            }
            case MUNNOPOR -> {
                if (age >= MIST_TICKS) {
                    unveil(player);
                }
                return age < MIST_TICKS;
            }
            default -> {
                return age < MIRROR_TICKS;
            }
        }
    }

    private static void whip(ServerPlayer player) {
        for (LivingEntity target : BeamTrace.livingAround(player, player.position().add(0.0, 1.0, 0.0), WHIP_RADIUS)) {
            if (hurt(player, target, 5.0F)) {
                target.setSecondsOnFire(5);
                Vec3 away = target.position().subtract(player.position());
                target.knockback(0.5, -away.x, -away.z);
            }
        }
        if (player.tickCount % 10 < 5) {
            sound(player, SoundEvents.FIRECHARGE_USE, 0.5F, 1.5F);
        }
    }

    /** Dove si trova la tromba d'aria dopo un certo tempo; vale anche per chi la disegna. */
    public static Vec3 windAt(Level level, Vec3 origin, Vec3 direction, float age) {
        Vec3 spot = origin.add(direction.scale(age * WIND_SPEED));
        BlockHitResult ground = level.clip(new ClipContext(spot.add(0.0, 4.0, 0.0), spot.add(0.0, -8.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, null));
        return new Vec3(spot.x, ground.getType() == HitResult.Type.MISS ? spot.y : ground.getLocation().y, spot.z);
    }

    private static void blow(ServerPlayer player, Running running) {
        Vec3 center = windAt(player.level(), running.origin, running.direction, running.age);
        for (LivingEntity target : BeamTrace.livingAround(player, center.add(0.0, 2.0, 0.0), WIND_RADIUS)) {
            Vec3 arm = target.position().subtract(center);
            Vec3 spin = new Vec3(-arm.z, 0.0, arm.x).normalize().scale(0.42);
            Vec3 pull = new Vec3(-arm.x, 0.0, -arm.z).scale(0.08);
            double lift = target.getY() - center.y > 6.0 ? 0.02 : 0.3;
            target.setDeltaMovement(spin.add(pull).add(running.direction.scale(WIND_SPEED * 0.8)).add(0.0, lift, 0.0));
            target.hurtMarked = true;
            target.resetFallDistance();
            if (running.age % 10 == 0) {
                hurt(player, target, 4.0F);
            }
            if (running.age >= WIND_TICKS - 1) {
                // Alla fine li lascia andare verso l'alto
                target.setDeltaMovement(running.direction.scale(1.1).add(0.0, 1.0, 0.0));
            }
        }
        if (running.age % 12 == 0) {
            player.level().playSound(null, BlockPos.containing(center), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.4F, 0.6F);
        }
    }

    private static void burn(ServerPlayer player, Vec3 center) {
        ServerLevel level = player.serverLevel();
        double angle = level.random.nextDouble() * Math.PI * 2.0;
        double distance = Math.sqrt(level.random.nextDouble()) * RAIN_RADIUS;
        Vec3 ground = center.add(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
        BlockHitResult hit = level.clip(new ClipContext(ground.add(0.0, 4.0, 0.0), ground.add(0.0, -6.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        Vec3 spot = hit.getLocation();
        Vec3 sky = center.add(Math.cos(angle) * distance * 0.8, FALTINE_HEIGHT, Math.sin(angle) * distance * 0.8);
        BeamStyle.FALTINE.send(level, sky, spot);
        level.sendParticles(ParticleTypes.FLAME, spot.x, spot.y + 0.2, spot.z, 18, 0.5, 0.3, 0.5, 0.09);
        level.sendParticles(ParticleTypes.LAVA, spot.x, spot.y + 0.2, spot.z, 5, 0.4, 0.1, 0.4, 0.0);
        EffectKind.SHOCK_RINGS.send(level, 0, spot.add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 2.2F, 12, Spell.FALTINE.color());
        level.playSound(null, BlockPos.containing(spot), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5F, 1.6F);
        for (LivingEntity target : BeamTrace.livingAround(player, spot, 2.4)) {
            if (hurt(player, target, 9.0F)) {
                target.setSecondsOnFire(6);
            }
        }
    }

    // ------------------------------------------------------------ Difese

    /** Lo specchio rimanda il colpo a chi l'ha dato; true se il giocatore non deve sentirlo. */
    public static boolean reflects(ServerPlayer player, DamageSource source, float amount) {
        if (running(player, Spell.MIRROR) == null || !(source.getEntity() instanceof LivingEntity attacker) || attacker == player || source.is(DamageTypes.THORNS)) {
            return false;
        }
        Vec3 toward = attacker.getBoundingBox().getCenter();
        Vec3 from = player.getEyePosition().add(toward.subtract(player.getEyePosition()).normalize().scale(1.6));
        BeamStyle.MIRROR.send(player.serverLevel(), from, toward);
        attacker.invulnerableTime = 0;
        attacker.hurt(player.damageSources().thorns(player), Math.min(MAX_REFLECTED, amount));
        sound(player, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2F, 1.4F);
        return true;
    }
}
