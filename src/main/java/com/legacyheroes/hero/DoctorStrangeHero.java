package com.legacyheroes.hero;

import com.legacyheroes.entity.PortalEntity;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.util.BeamTrace;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Le arti mistiche: mandala, scudi, portali, illusioni e la Gemma del Tempo. */
public class DoctorStrangeHero extends Hero {
    private static final int ORANGE = 0xFF9A2E;
    private static final int GREEN = 0x45FF7A;
    private static final int CRIMSON = 0xE01828;
    private static final String SHIELD_UNTIL = "legacyheroes_seraphim_until";
    private static final double THROW_RANGE = 56.0;
    private static final int TIME_TICKS = 170;
    private static final double TIME_RADIUS = 20.0;

    /** La ruota degli incantesimi, su un tasto suo. */
    public static final Ability WHEEL = new Ability("spell_wheel", 0, 0, player -> false);

    private final Ability portal = new Ability("portal", 0, 0, this::portal);
    /** L'attesa fra un portale e l'altro: non vale per chiuderlo. */
    private final Ability portalOpening = new Ability("portal_opening", 40, 0, player -> false);
    private final Ability portalThrow = new Ability("portal_throw", 80, 0, player -> false);
    private final Map<AbilityKey, Ability> abilities = new EnumMap<>(AbilityKey.class);
    private final Attack light = new Attack("eldritch_bolt", 7, 0, 25, this::bolt);
    private final Attack heavy = new Attack("eldritch_blast", 40, 0, 50, this::blast);

    public DoctorStrangeHero() {
        super("doctor_strange");
        abilities.put(AbilityKey.Z, new Ability("seraphim_shield", 320, 0, this::shield));
        abilities.put(AbilityKey.X, new Ability("cyttorak", 160, 0, this::cyttorak));
        abilities.put(AbilityKey.C, new Ability("ikonn", 600, 0, this::ikonn));
        abilities.put(AbilityKey.V, portal);
        abilities.put(AbilityKey.K, IronManAbilities.get("suit"));
        abilities.put(AbilityKey.N, new Ability("time_stone", 1_200, 0, this::stopTime));
    }

    @Override
    public Map<AbilityKey, Ability> abilities(LivingEntity wearer) {
        return Collections.unmodifiableMap(abilities);
    }

    @Override
    public Attack attack(LivingEntity wearer, boolean heavyAttack) {
        return heavyAttack ? heavy : light;
    }

    @Override
    public Ability wheelAbility() {
        return WHEEL;
    }

    @Override
    public int hudColor(LivingEntity wearer) {
        return ORANGE;
    }

    private static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        return target.hurt(ModDamageTypes.source(player.level(), ModDamageTypes.ENERGY_BEAM, player, player), damage);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void mandala(ServerPlayer player, Vec3 position, Vec3 direction, float size, int duration, int color) {
        EffectKind.MANDALA.send(player.serverLevel(), 0, position, direction, size, duration, color);
    }

    // ------------------------------------------------------------ Attacchi

    private boolean bolt(ServerPlayer player, float charge) {
        Vec3 look = player.getLookAngle();
        int side = player.tickCount / 4 % 2 == 0 ? 1 : -1;
        Vec3 hand = player.getEyePosition().add(look.scale(1.0))
                .add(Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(0.4 * side)).add(0.0, -0.25, 0.0);
        BeamTrace trace = BeamTrace.cast(player, 44.0, 0.4, false);
        mandala(player, trace.end().subtract(look.scale(0.1)), look, 0.7F + 0.8F * charge, 14, ORANGE);
        for (Vec3 eyes : Illusions.sources(player)) {
            Vec3 palm = hand.add(eyes.subtract(player.getEyePosition()));
            mandala(player, palm, look, 0.45F + 0.4F * charge, 9, ORANGE);
            BeamStyle.ELDRITCH.send(player.serverLevel(), palm, trace.end());
        }
        for (LivingEntity target : trace.targets()) {
            if (hurt(player, target, 8.0F * Attack.power(charge) * Illusions.power(player))) {
                target.knockback(0.6, -look.x, -look.z);
            }
        }
        sound(player, ModSounds.MAGIC.get(), 0.8F, 1.3F - 0.3F * charge);
        return true;
    }

    /** Una fila di cerchi sempre più grandi, attraversata da nove raggi che si intrecciano. */
    private boolean blast(ServerPlayer player, float charge) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        BeamTrace trace = BeamTrace.cast(player, 40.0, 1.3 + 0.6 * charge, true);
        Vec3 origin = player.getEyePosition().add(look.scale(1.4)).add(0.0, -0.2, 0.0);
        double length = origin.distanceTo(trace.end());
        for (int i = 0; i < 6; i++) {
            mandala(player, origin.add(look.scale(Math.min(length, i * 2.4))), look, 1.0F + i * 0.45F + charge, 18 + i * 3, i % 2 == 0 ? ORANGE : 0xFFC860);
        }
        Vec3 side = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
        Vec3 up = side.cross(look).normalize();
        BeamStyle.ELDRITCH.send(level, origin, trace.end());
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2.0 * i / 8.0;
            Vec3 rim = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            BeamStyle.ELDRITCH.send(level, origin.add(rim.scale(1.1 + charge)), trace.end().add(rim.scale(0.5)));
        }
        for (LivingEntity target : trace.targets()) {
            if (hurt(player, target, 22.0F * Attack.power(charge) * Illusions.power(player))) {
                target.knockback(2.0, -look.x, -look.z);
            }
        }
        for (Vec3 eyes : Illusions.sources(player)) {
            Vec3 palms = origin.add(eyes.subtract(player.getEyePosition()));
            if (palms.distanceToSqr(origin) > 0.1) {
                mandala(player, palms, look, 1.1F + charge, 18, ORANGE);
                mandala(player, palms.add(look.scale(1.6)), look, 1.5F + charge, 21, 0xFFC860);
                BeamStyle.ELDRITCH.send(level, palms, trace.end());
            }
        }
        EffectKind.SHOCK_RINGS.send(level, 0, trace.end(), look.scale(-1.0), 3.0F, 16, ORANGE);
        level.sendParticles(ParticleTypes.FLAME, trace.end().x, trace.end().y, trace.end().z, 40, 0.5, 0.5, 0.5, 0.12);
        sound(player, ModSounds.MAGIC.get(), 1.6F, 0.7F);
        sound(player, SoundEvents.GENERIC_EXPLODE, 0.7F, 1.5F);
        return true;
    }

    // ------------------------------------------------------------ Incantesimi

    private boolean shield(ServerPlayer player) {
        player.getPersistentData().putLong(SHIELD_UNTIL, player.level().getGameTime() + 180);
        SuitData.setShielded(player.getItemBySlot(EquipmentSlot.CHEST), true);
        sound(player, ModSounds.MAGIC.get(), 1.2F, 1.0F);
        return true;
    }

    /** Le fasce escono dai palmi, avvolgono il bersaglio e lo stringono. */
    private boolean cyttorak(ServerPlayer player) {
        BeamTrace trace = BeamTrace.cast(player, 32.0, 1.2, false);
        if (trace.targets().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_targets"), true);
            return false;
        }
        List<LivingEntity> targets = new ArrayList<>(trace.targets());
        BeamTrace.livingAround(player, trace.end(), 5.0).stream().filter(target -> !targets.contains(target)).limit(3).forEach(targets::add);
        for (LivingEntity target : targets) {
            Vec3 center = target.getBoundingBox().getCenter();
            for (int i = 0; i < 3; i++) {
                BeamStyle.CYTTORAK.send(player.serverLevel(), player.getEyePosition().add(player.getLookAngle()).add(0.0, -0.3, 0.0), center);
            }
            hurt(player, target, 12.0F);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 130, 9, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.JUMP, 130, 200, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 130, 3, false, false));
            EffectKind.CYTTORAK_BANDS.on(target, 1.0F, 130, CRIMSON);
        }
        sound(player, SoundEvents.CHAIN_PLACE, 1.4F, 0.7F);
        sound(player, ModSounds.MAGIC.get(), 1.0F, 0.6F);
        return true;
    }

    /** Il cerchio di proiezioni, con il vero Strange in un posto a caso. */
    private boolean ikonn(ServerPlayer player) {
        Illusions.cast(player);
        sound(player, ModSounds.MAGIC.get(), 1.6F, 0.9F);
        sound(player, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.2F, 0.9F);
        return true;
    }

    /** Se un portale è aperto lo richiude, altrimenti mostra dove aprirlo. */
    private boolean portal(ServerPlayer player) {
        if (PortalEntity.close(player)) {
            sound(player, ModSounds.PORTAL.get(), 0.8F, 0.7F);
        } else {
            BifrostTravel.openScreen(player);
        }
        // La ricarica parte solo quando il portale si apre davvero
        return false;
    }

    boolean canOpenPortal(ServerPlayer player) {
        return isWornBy(player) && AbilityCooldowns.isReady(player, portalOpening);
    }

    void openPortal(ServerPlayer player, ServerLevel destination, Vec3 landing) {
        PortalEntity.open(player, destination, landing);
        AbilityCooldowns.start(player, portalOpening);
        BifrostTravel.rememberPortal(player, destination, landing);
        Costumes.animate(player, "portal");
        sound(player, ModSounds.PORTAL.get(), 1.5F, 1.0F);
    }

    /** Scaglia il portale contro qualcuno; se non ce n'è uno aperto ne apre uno verso l'ultima meta. */
    public boolean throwPortal(ServerPlayer player, int targetId) {
        if (!isWornBy(player) || player.isSpectator() || !AbilityCooldowns.isReady(player, portalThrow)
                || !(player.level().getEntity(targetId) instanceof LivingEntity target) || !player.isAlive() || player.isSpectator() || !BeamTrace.canHit(player, target)
                || target.distanceTo(player) > THROW_RANGE || !player.hasLineOfSight(target)) {
            return false;
        }
        if (!PortalEntity.hasOpen(player)) {
            GlobalPos exit = BifrostTravel.lastPortal(player);
            ServerLevel destination = player.server.getLevel(exit.dimension());
            if (destination == null) {
                return false;
            }
            PortalEntity.open(player, destination, Vec3.atBottomCenterOf(exit.pos()));
        }
        if (!PortalEntity.launch(player, target)) {
            return false;
        }
        AbilityCooldowns.start(player, portalThrow);
        Costumes.animate(player, "eldritch_blast");
        return true;
    }

    /** L'Occhio di Agamotto si apre e attorno tutto si ferma. */
    private boolean stopTime(ServerPlayer player) {
        Vec3 center = player.position().add(0.0, 1.0, 0.0);
        TimeField.add(player.level(), center, TIME_RADIUS, TIME_TICKS);
        EffectKind.TIME_FIELD.send(player.serverLevel(), player.getId(), center, Vec3.ZERO, (float) TIME_RADIUS, TIME_TICKS, GREEN);
        player.heal(6.0F);
        sound(player, ModSounds.TIME.get(), 2.0F, 1.0F);
        return true;
    }

    // ------------------------------------------------------------ Ogni tick

    @Override
    public void serverTick(ServerPlayer player) {
        long now = player.level().getGameTime();
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (SuitData.isShielded(chest) && now >= player.getPersistentData().getLong(SHIELD_UNTIL)) {
            SuitData.setShielded(chest, false);
        }
        Spells.tick(player);
        if (player.tickCount % 20 == 0) {
            Hangar.of(player).rememberHero(this);
        }
    }

    @Override
    public float modifyDamage(Player player, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL)) {
            return 0.0F;
        }
        return SuitData.isShielded(player.getItemBySlot(EquipmentSlot.CHEST)) ? amount * 0.15F : amount * 0.8F;
    }

    /** Il Mantello della Levitazione. */
    @Override
    public boolean canFly(Player player) {
        return true;
    }

    @Override
    public double boostSpeed(LivingEntity wearer) {
        return 0.95;
    }
}
