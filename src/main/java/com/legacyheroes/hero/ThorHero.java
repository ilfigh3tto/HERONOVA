package com.legacyheroes.hero;

import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.item.MjolnirItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.HeroAnimationPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.util.BeamTrace;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public class ThorHero extends Hero {
    private static final String CHARGE_START = "legacyheroes_overcharge_start";
    private static final String OVERCHARGE_UNTIL = "legacyheroes_overcharge_until";
    /** Durata della carica con l'arma verso il cielo. */
    public static final int CHARGE_TICKS = 76;
    private static final int GOLDEN_AFTER = 34;
    private static final int OVERCHARGE_DURATION = 700;
    private static final float OVERCHARGE_POWER = 1.6F;
    private static final double BURST_RADIUS = 11.0;
    private static final float BURST_DAMAGE = 22.0F;
    private static final double SKY_HEIGHT = 42.0;
    private static final float BOLT_DAMAGE = 8.0F;
    private static final float STRIKE_DAMAGE = 16.0F;
    private static final float SLAM_DAMAGE = 12.0F;
    private static final float CHAIN_DAMAGE = 6.0F;
    private static final double STRIKE_RADIUS = 3.0;
    private static final double SLAM_RADIUS = 9.0;
    private static final double BIFROST_RANGE = 200.0;
    private static final int STORM_DURATION = 6_000;

    private final Ability bifrost = new Ability("bifrost", 200, 0, this::bifrost);
    private final Map<AbilityKey, Ability> abilities = new EnumMap<>(AbilityKey.class);
    private final Attack light = new Attack("lightning_bolt", 12, 0, 30, this::bolt);
    private final Attack heavy = new Attack("lightning_strike", 45, 0, 50, this::strike);

    public ThorHero() {
        super("thor");
        abilities.put(AbilityKey.Z, new Ability("thunder_clap", 160, 0, this::thunderClap));
        abilities.put(AbilityKey.X, new Ability("hammer", 10, 0, this::throwOrRecall));
        abilities.put(AbilityKey.C, new Ability("storm", 200, 0, this::toggleStorm));
        abilities.put(AbilityKey.V, bifrost);
        abilities.put(AbilityKey.B, IronManAbilities.get("suit"));
        abilities.put(AbilityKey.N, new Ability("overcharge", 1_600, 0, this::overcharge));
    }

    @Override
    public Map<AbilityKey, Ability> abilities(LivingEntity wearer) {
        return Collections.unmodifiableMap(abilities);
    }

    @Override
    public int hudColor(LivingEntity wearer) {
        return 0xFFD75E;
    }

    @Override
    public Attack attack(LivingEntity wearer, boolean heavyAttack) {
        return heavyAttack ? heavy : light;
    }

    /** Il fulmine parte dalla mano, o dall'arma, e salta su un secondo nemico. */
    private boolean bolt(ServerPlayer player, float charge) {
        ServerLevel level = player.serverLevel();
        BeamStyle style = isOvercharged(player) ? BeamStyle.GOLD_LIGHTNING : BeamStyle.LIGHTNING;
        BeamTrace trace = BeamTrace.cast(player, 40.0, 0.5, false);
        Vec3 hand = player.getEyePosition().add(player.getLookAngle().scale(0.8))
                .add(Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(0.35)).add(0.0, -0.25, 0.0);
        style.send(level, hand, trace.end());
        for (LivingEntity target : trace.targets()) {
            target.invulnerableTime = 0;
            hurt(player, target, BOLT_DAMAGE * Attack.power(charge));
            BeamTrace.livingAround(player, trace.end(), 5.0).stream().filter(other -> other != target).limit(charge > 0.6F ? 3 : 1)
                    .forEach(other -> {
                        hurt(player, other, BOLT_DAMAGE * 0.6F);
                        style.send(level, trace.end(), other.getBoundingBox().getCenter());
                    });
        }
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 1.0F, 1.7F - 0.4F * charge);
        return true;
    }

    /** Il fulmine dal cielo: più è caricato, più è largo. */
    private boolean strike(ServerPlayer player, float charge) {
        ServerLevel level = player.serverLevel();
        Vec3 impact = BeamTrace.cast(player, 64.0, 0.5, false).end();
        boolean golden = isOvercharged(player);
        for (LivingEntity target : BeamTrace.livingAround(player, impact, (golden ? STRIKE_RADIUS * 1.8 : STRIKE_RADIUS) + charge * 1.5)) {
            target.invulnerableTime = 0;
            hurt(player, target, STRIKE_DAMAGE * Attack.power(charge));
        }
        skyLightning(level, impact, golden);
        for (int i = 0; golden && i < 4; i++) {
            Vec3 around = Vec3.directionFromRotation(0.0F, i * 90.0F + player.getRandom().nextInt(60)).scale(3.5);
            skyLightning(level, impact.add(around), true);
        }
        Vec3 hand = player.getEyePosition().add(player.getLookAngle()).add(0, -0.3, 0);
        (golden ? BeamStyle.GOLD_LIGHTNING : BeamStyle.LIGHTNING).send(level, hand, impact);
        return true;
    }

    /** Colpo a terra: onda di fulmini tutt'intorno. */
    private boolean thunderClap(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BeamStyle style = isOvercharged(player) ? BeamStyle.GOLD_LIGHTNING : BeamStyle.LIGHTNING;
        Vec3 center = player.position().add(0.0, 1.0, 0.0);
        for (LivingEntity target : BeamTrace.livingAround(player, center, SLAM_RADIUS)) {
            if (hurt(player, target, SLAM_DAMAGE)) {
                Vec3 away = target.position().subtract(player.position());
                target.knockback(1.6, -away.x, -away.z);
            }
            style.send(level, center, target.getBoundingBox().getCenter());
        }
        // Scariche a raggiera, visibili anche senza bersagli
        for (int i = 0; i < 14; i++) {
            Vec3 direction = Vec3.directionFromRotation(0.0F, i * 360.0F / 14.0F + player.getRandom().nextInt(14));
            style.send(level, center, player.position().add(direction.scale(SLAM_RADIUS * (0.6 + 0.4 * player.getRandom().nextDouble()))));
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 60, 1.5, 0.4, 1.5, 0.6);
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
        if (drawWeapon(player)) {
            return true;
        }
        player.displayClientMessage(Component.translatable("message.legacyheroes.no_hammer"), true);
        return false;
    }

    /** Prende in mano la prima arma uru dello zaino; false se non ce n'è. */
    private static boolean drawWeapon(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof MjolnirItem) {
            return true;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof MjolnirItem) {
                ItemStack weapon = inventory.getItem(i);
                inventory.setItem(i, player.getMainHandItem());
                player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
                player.playNotifySound(SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1.0F, 1.2F);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ Bifrost

    /** Apre la scelta della meta. Accovacciati si parte subito verso il punto guardato. */
    private boolean bifrost(ServerPlayer player) {
        if (!hasStormbreaker(player)) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.needs_stormbreaker"), true);
            return false;
        }
        if (BifrostTravel.isTravelling(player)) {
            return false;
        }
        if (!player.isShiftKeyDown()) {
            // La ricarica parte solo con il viaggio vero e proprio
            BifrostTravel.openScreen(player);
            return false;
        }
        Vec3 destination = lookedAt(player);
        if (destination == null) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_destination"), true);
            return false;
        }
        BifrostTravel.start(player, player.serverLevel(), destination);
        return true;
    }

    private static boolean hasStormbreaker(ServerPlayer player) {
        return player.isCreative() || player.getInventory().contains(new ItemStack(ModItems.STORMBREAKER.get()));
    }

    /** Ricontrollato quando arriva la richiesta della schermata. */
    boolean canOpenBifrost(ServerPlayer player) {
        return isWornBy(player) && hasStormbreaker(player) && !BifrostTravel.isTravelling(player)
                && AbilityCooldowns.isReady(player, bifrost);
    }

    void startBifrostCooldown(ServerPlayer player) {
        AbilityCooldowns.start(player, bifrost);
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

    // ------------------------------------------------------------ La forza di Odino

    /** L'arma verso il cielo richiama i fulmini, sempre più fitti e dorati, finché Thor non ne è saturo. */
    private boolean overcharge(ServerPlayer player) {
        if (isCharging(player)) {
            return false;
        }
        drawWeapon(player);
        player.getPersistentData().putLong(CHARGE_START, player.level().getGameTime());
        player.level().playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3, SoundSource.PLAYERS, 1.5F, 0.6F);
        return true;
    }

    private static void animate(ServerPlayer player, String animation) {
        ModNetwork.sendToTracking(player, new HeroAnimationPacket(player.getId(), animation));
    }

    private static int chargeAge(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        return data.contains(CHARGE_START) ? (int) (player.level().getGameTime() - data.getLong(CHARGE_START)) : -1;
    }

    public static boolean isCharging(ServerPlayer player) {
        int age = chargeAge(player);
        return age >= 0 && age <= CHARGE_TICKS;
    }

    public static boolean isOvercharged(LivingEntity entity) {
        return SuitData.isOvercharged(entity.getItemBySlot(EquipmentSlot.CHEST));
    }

    private void tickCharge(ServerPlayer player, int age) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        boolean golden = age >= GOLDEN_AFTER;
        player.setDeltaMovement(player.getDeltaMovement().multiply(0.6, 0.5, 0.6));
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 6, false, false, false));

        // Verso l'arma: uno ogni pochi tick, sempre più spesso
        if (age % Math.max(2, 7 - age / 14) == 0) {
            Vec3 tip = weaponTip(player);
            Vec3 sky = tip.add(random.nextGaussian() * 7.0, SKY_HEIGHT, random.nextGaussian() * 7.0);
            (golden ? BeamStyle.GOLD_BOLT : BeamStyle.SKY_BOLT).send(level, sky, tip);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 14, 0.15, 0.15, 0.15, 0.5);
            level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS,
                    1.2F, 1.5F - age * 0.008F);
        }
        // Tutt'attorno: colpiscono anche i nemici
        if (age % Math.max(3, 10 - age / 10) == 0) {
            Vec3 around = Vec3.directionFromRotation(0.0F, random.nextFloat() * 360.0F).scale(3.0 + random.nextDouble() * 8.0);
            Vec3 column = player.position().add(around);
            Vec3 ground = new Vec3(column.x, groundHeight(level, column), column.z);
            skyLightning(level, ground, golden && random.nextBoolean());
            for (LivingEntity target : BeamTrace.livingAround(player, ground, 2.5)) {
                hurt(player, target, CHAIN_DAMAGE);
            }
        }
    }

    private static double groundHeight(ServerLevel level, Vec3 position) {
        BlockHitResult hit = level.clip(new ClipContext(position.add(0.0, 6.0, 0.0), position.add(0.0, -24.0, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, null));
        return hit.getLocation().y;
    }

    /** La punta dell'arma tenuta alta sopra la testa. */
    public static Vec3 weaponTip(LivingEntity thor) {
        Vec3 side = Vec3.directionFromRotation(0.0F, thor.yBodyRot + 90.0F).scale(0.32);
        return thor.position().add(side).add(0.0, thor.getBbHeight() * 1.55, 0.0);
    }

    /** La scarica finale. Con entrambe le armi nello zaino il potere raddoppia. */
    private void release(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position().add(0.0, 1.0, 0.0);
        for (LivingEntity target : BeamTrace.livingAround(player, center, BURST_RADIUS)) {
            if (hurt(player, target, BURST_DAMAGE)) {
                Vec3 away = target.position().subtract(player.position());
                target.knockback(2.0, -away.x, -away.z);
            }
            BeamStyle.GOLD_LIGHTNING.send(level, center, target.getBoundingBox().getCenter());
        }
        for (int i = 0; i < 12; i++) {
            Vec3 direction = Vec3.directionFromRotation(0.0F, i * 30.0F);
            Vec3 column = player.position().add(direction.scale(i % 2 == 0 ? 4.0 : BURST_RADIUS * 0.8));
            Vec3 ground = new Vec3(column.x, groundHeight(level, column), column.z);
            BeamStyle.GOLD_LIGHTNING.send(level, center, ground.add(0.0, 0.2, 0.0));
            if (i % 2 == 0) {
                BeamStyle.GOLD_BOLT.send(level, ground.add(direction.scale(5.0)).add(0.0, SKY_HEIGHT, 0.0), ground);
            }
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 120, 0.6, 0.6, 0.6, 1.2);
        level.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 5.0F, 0.7F);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5F, 1.3F);

        Inventory inventory = player.getInventory();
        boolean bothWeapons = inventory.contains(new ItemStack(ModItems.MJOLNIR.get()))
                && inventory.contains(new ItemStack(ModItems.STORMBREAKER.get()));
        int strength = bothWeapons ? 2 : 1;
        player.getPersistentData().putLong(OVERCHARGE_UNTIL, level.getGameTime() + OVERCHARGE_DURATION);
        SuitData.setOvercharged(player.getItemBySlot(EquipmentSlot.CHEST), true);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, OVERCHARGE_DURATION, strength, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, OVERCHARGE_DURATION, strength, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, OVERCHARGE_DURATION, strength - 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, OVERCHARGE_DURATION, strength - 1, false, false, true));
        animate(player, "overcharge_release");
    }

    @Override
    public void serverTick(ServerPlayer player) {
        BifrostTravel.tick(player);
        int age = chargeAge(player);
        if (age >= CHARGE_TICKS) {
            player.getPersistentData().remove(CHARGE_START);
            if (age <= CHARGE_TICKS + 20) {
                release(player);
            }
        } else if (age > 0) {
            tickCharge(player, age);
        }
        if (isOvercharged(player) && player.level().getGameTime() >= player.getPersistentData().getLong(OVERCHARGE_UNTIL)) {
            SuitData.setOvercharged(player.getItemBySlot(EquipmentSlot.CHEST), false);
        }
        if (player.tickCount % 20 == 0) {
            Hangar.of(player).rememberHero(this);
        }
    }

    @Override
    public boolean dressUp(ServerPlayer player) {
        if (!super.dressUp(player)) {
            return false;
        }
        skyLightning(player.serverLevel(), player.position(), false);
        animate(player, "thor_dress");
        return true;
    }

    /** Durante il sovraccarico ogni colpo in mischia fa saltare il fulmine sui nemici vicini. */
    @Override
    public void onMeleeHit(ServerPlayer player, LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (!isOvercharged(player)) {
            return;
        }
        Vec3 from = victim.getBoundingBox().getCenter();
        List<LivingEntity> nearby = BeamTrace.livingAround(player, from, 6.0).stream()
                .filter(target -> target != victim).limit(4).toList();
        for (LivingEntity target : nearby) {
            hurt(player, target, CHAIN_DAMAGE);
            BeamStyle.GOLD_LIGHTNING.send(player.serverLevel(), from, target.getBoundingBox().getCenter());
        }
    }

    /** Fulmine solo visivo: niente incendi e niente danni. */
    public static void skyLightning(ServerLevel level, Vec3 ground, boolean golden) {
        RandomSource random = level.getRandom();
        Vec3 sky = ground.add(random.nextGaussian() * 6.0, SKY_HEIGHT, random.nextGaussian() * 6.0);
        (golden ? BeamStyle.GOLD_BOLT : BeamStyle.SKY_BOLT).send(level, sky, ground);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, ground.x, ground.y + 0.2, ground.z, 24, 0.4, 0.2, 0.4, 0.6);
        level.playSound(null, BlockPos.containing(ground), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.4F, 0.9F);
        level.playSound(null, BlockPos.containing(ground), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 2.0F, 1.0F);
    }

    private static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        return target.hurt(ModDamageTypes.source(
                player.serverLevel(), ModDamageTypes.DIVINE_LIGHTNING, player, player),
                isOvercharged(player) ? damage * OVERCHARGE_POWER : damage);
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
