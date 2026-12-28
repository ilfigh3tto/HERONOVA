package com.legacyheroes.hero;

import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.item.MjolnirItem;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.util.BeamTrace;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ThorHero extends Hero {
    private static final String GOD_MODE_UNTIL = "legacyheroes_god_of_thunder_until";
    private static final float STRIKE_DAMAGE = 16.0F;
    private static final float SLAM_DAMAGE = 12.0F;
    private static final float CHAIN_DAMAGE = 6.0F;
    private static final double STRIKE_RADIUS = 3.0;
    private static final double SLAM_RADIUS = 9.0;
    private static final double BIFROST_RANGE = 200.0;
    private static final int STORM_DURATION = 6_000;
    private static final int GOD_MODE_DURATION = 500;

    private final Map<AbilityKey, Ability> abilities = new EnumMap<>(AbilityKey.class);

    public ThorHero() {
        super("thor");
        abilities.put(AbilityKey.Z, new Ability("lightning_strike", 40, 0, this::strike));
        abilities.put(AbilityKey.X, new Ability("thunder_clap", 160, 0, this::thunderClap));
        abilities.put(AbilityKey.C, new Ability("hammer", 10, 0, this::throwOrRecall));
        abilities.put(AbilityKey.V, new Ability("bifrost", 300, 0, this::bifrost));
        abilities.put(AbilityKey.B, new Ability("storm", 200, 0, this::toggleStorm));
        abilities.put(AbilityKey.N, new Ability("god_of_thunder", 1_800, 0, this::godOfThunder));
    }

    @Override
    public Map<AbilityKey, Ability> abilities(LivingEntity wearer) {
        return Collections.unmodifiableMap(abilities);
    }

    @Override
    public int hudColor(LivingEntity wearer) {
        return 0xFFD75E;
    }

    private boolean strike(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 impact = BeamTrace.cast(player, 64.0, 0.5, false).end();
        for (LivingEntity target : BeamTrace.livingAround(player, impact, STRIKE_RADIUS)) {
            hurt(player, target, STRIKE_DAMAGE);
        }
        visualLightning(level, impact);
        BeamStyle.LIGHTNING.send(level, player.getEyePosition().add(player.getLookAngle()).add(0, -0.3, 0), impact);
        return true;
    }

    /** Colpo a terra: onda di fulmini tutt'intorno. */
    private boolean thunderClap(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position().add(0.0, 1.0, 0.0);
        for (LivingEntity target : BeamTrace.livingAround(player, center, SLAM_RADIUS)) {
            if (hurt(player, target, SLAM_DAMAGE)) {
                Vec3 away = target.position().subtract(player.position());
                target.knockback(1.6, -away.x, -away.z);
            }
            BeamStyle.LIGHTNING.send(level, center, target.getBoundingBox().getCenter());
        }
        // Scariche a raggiera, visibili anche senza bersagli
        for (int i = 0; i < 8; i++) {
            Vec3 direction = Vec3.directionFromRotation(0.0F, i * 45.0F);
            BeamStyle.LIGHTNING.send(level, center, player.position().add(direction.scale(SLAM_RADIUS * 0.7)));
        }
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 2.0F, 1.2F);
        return true;
    }

    /** Lancia l'arma che si ha in mano; se è in volo la richiama; se è nello zaino la fa arrivare in mano. */
    private boolean throwOrRecall(ServerPlayer player) {
        if (MjolnirEntity.callBack(player)) {
            player.playNotifySound(SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1.0F, 1.0F);
            return true;
        }
        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof MjolnirItem) {
            held.use(player.level(), player, InteractionHand.MAIN_HAND);
            return true;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof MjolnirItem) {
                ItemStack weapon = inventory.getItem(i);
                inventory.setItem(i, held);
                player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
                player.playNotifySound(SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1.0F, 1.2F);
                return true;
            }
        }
        player.displayClientMessage(Component.translatable("message.legacyheroes.no_hammer"), true);
        return false;
    }

    /** Solo la Stormbreaker apre il Bifrost: verso il punto guardato, o verso casa se accovacciati. */
    private boolean bifrost(ServerPlayer player) {
        if (!player.isCreative() && !player.getInventory().contains(new ItemStack(ModItems.STORMBREAKER.get()))) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.needs_stormbreaker"), true);
            return false;
        }
        ServerLevel level = player.serverLevel();
        Vec3 destination = player.isShiftKeyDown() ? home(player) : lookedAt(player);
        if (destination == null) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_destination"), true);
            return false;
        }
        Vec3 departure = player.position();
        BeamStyle.BIFROST.send(level, departure.add(0.0, 90.0, 0.0), departure);
        player.teleportTo(destination.x, destination.y, destination.z);
        player.resetFallDistance();
        BeamStyle.BIFROST.send(level, destination.add(0.0, 90.0, 0.0), destination);
        level.playSound(null, BlockPos.containing(destination), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0F, 1.4F);
        level.playSound(null, BlockPos.containing(departure), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 2.0F, 1.4F);
        return true;
    }

    private static Vec3 lookedAt(ServerPlayer player) {
        HitResult hit = player.pick(BIFROST_RANGE, 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos().relative(((BlockHitResult) hit).getDirection());
        Vec3 feet = Vec3.atBottomCenterOf(pos);
        boolean free = player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(feet));
        return free ? feet : null;
    }

    private static Vec3 home(ServerPlayer player) {
        BlockPos respawn = player.getRespawnPosition();
        boolean sameWorld = player.getRespawnDimension() == player.level().dimension();
        BlockPos home = respawn != null && sameWorld ? respawn : player.serverLevel().getSharedSpawnPos();
        return Vec3.atBottomCenterOf(player.level().getHeightmapPos(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home));
    }

    private boolean toggleStorm(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!level.dimensionType().hasSkyLight()) {
            return false;
        }
        boolean start = !level.isThundering();
        level.setWeatherParameters(start ? 0 : STORM_DURATION, start ? STORM_DURATION : 0, start, start);
        level.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 4.0F, 0.8F);
        return true;
    }

    /** Il risveglio di Ragnarok. Con entrambe le armi a portata di mano il potere raddoppia, come la forza di Odino. */
    private boolean godOfThunder(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        boolean bothWeapons = inventory.contains(new ItemStack(ModItems.MJOLNIR.get()))
                && inventory.contains(new ItemStack(ModItems.STORMBREAKER.get()));
        int level = bothWeapons ? 2 : 1;
        player.getPersistentData().putLong(GOD_MODE_UNTIL, player.level().getGameTime() + GOD_MODE_DURATION);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, GOD_MODE_DURATION, level));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, GOD_MODE_DURATION, level));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, GOD_MODE_DURATION, level - 1));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, GOD_MODE_DURATION, level - 1));
        visualLightning(player.serverLevel(), player.position());
        return true;
    }

    private static boolean isGodOfThunder(LivingEntity entity) {
        return entity.level().getGameTime() < entity.getPersistentData().getLong(GOD_MODE_UNTIL);
    }

    @Override
    public void serverTick(ServerPlayer player) {
        if (isGodOfThunder(player) && player.tickCount % 3 == 0) {
            player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    player.getX(), player.getEyeY(), player.getZ(), 5, 0.35, 0.3, 0.35, 0.15);
        }
    }

    /** Durante il risveglio ogni colpo in mischia fa saltare il fulmine sui nemici vicini. */
    void onMeleeHit(ServerPlayer player, LivingEntity victim) {
        if (!isGodOfThunder(player)) {
            return;
        }
        Vec3 from = victim.getBoundingBox().getCenter();
        List<LivingEntity> nearby = BeamTrace.livingAround(player, from, 6.0).stream()
                .filter(target -> target != victim).limit(4).toList();
        for (LivingEntity target : nearby) {
            hurt(player, target, CHAIN_DAMAGE);
            BeamStyle.LIGHTNING.send(player.serverLevel(), from, target.getBoundingBox().getCenter());
        }
    }

    /** Fulmine solo visivo: niente incendi e niente danni a chi lo lancia. */
    public static void visualLightning(ServerLevel level, Vec3 position) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(position);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    private static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        return target.hurt(ModDamageTypes.source(
                player.serverLevel(), ModDamageTypes.DIVINE_LIGHTNING, player, player), damage);
    }

    @Override
    public float modifyDamage(Player player, DamageSource source, float amount) {
        boolean immune = source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypeTags.IS_FALL);
        return immune ? 0.0F : amount;
    }

    @Override
    public boolean canFly(Player player) {
        return true;
    }

    @Override
    public double boostSpeed(LivingEntity wearer) {
        return 1.2;
    }
}
