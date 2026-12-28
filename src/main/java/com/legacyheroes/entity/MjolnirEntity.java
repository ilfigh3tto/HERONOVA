package com.legacyheroes.entity;

import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.Worthiness;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.item.MjolnirItem;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Mjolnir o Stormbreaker lanciati:  colpisce o arriva a fine corsa, poi torna sempre dal proprietario. */
public class MjolnirEntity extends ThrowableItemProjectile {
    public static final float THROW_SPEED = 2.2F;
    private static final EntityDataAccessor<Boolean> RETURNING =
            SynchedEntityData.defineId(MjolnirEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int MAX_OUTBOUND_TICKS = 22;
    private static final double RETURN_SPEED = 1.9;
    private static final double CATCH_DISTANCE = 2.0;
    private static final float THOR_BONUS_DAMAGE = 8.0F;

    private static final EntityDataAccessor<Boolean> PLANTED =
            SynchedEntityData.defineId(MjolnirEntity.class, EntityDataSerializers.BOOLEAN);
    private boolean meteor;
    private int returnSlot = -1;
    private int outboundTicks;

    public MjolnirEntity(EntityType<? extends MjolnirEntity> type, Level level) {
        super(type, level);
    }

    public MjolnirEntity(Level level, LivingEntity owner, ItemStack stack, int returnSlot) {
        super(ModEntities.MJOLNIR.get(), owner, level);
        this.returnSlot = returnSlot;
        setItem(stack);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(RETURNING, false);
        entityData.define(PLANTED, false);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.MJOLNIR.get();
    }

    @Override
    protected float getGravity() {
        return 0.0F;
    }

    public boolean isReturning() {
        return entityData.get(RETURNING);
    }

    void startReturning() {
        entityData.set(RETURNING, true);
    }

    public static boolean plant(ServerLevel level, Vec3 position, ItemStack original, boolean fallingStar) {
        MjolnirEntity hammer = new MjolnirEntity(ModEntities.MJOLNIR.get(), level);
        hammer.setPos(position);
        hammer.setItem(original.copy());
        hammer.entityData.set(PLANTED, true);
        hammer.meteor = fallingStar;
        return level.addFreshEntity(hammer);
    }

    public boolean planted() {
        return entityData.get(PLANTED);
    }

    @Override
    public boolean isPickable() {
        return planted();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!planted() || isRemoved() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && onGround() && Worthiness.claim(serverPlayer, getItem())) {
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void fall() {
        baseTick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        double speed = meteor ? -1.4 : Math.max(-1.0, getDeltaMovement().y - 0.08);
        setDeltaMovement(0, speed, 0);
        move(MoverType.SELF, getDeltaMovement());
        if (meteor && onGround()) {
            meteor = false;
            Worthiness.impact(level, position());
        } else if (meteor && tickCount % 6 == 0) {
            ThorHero.skyLightning(level, position(), false);
        }
        if (onGround()) {
            setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    public void tick() {
        if (planted()) {
            fall();
            return;
        }
        if (level().isClientSide) {
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.3, getZ(), 0.0, 0.0, 0.0);
        }
        if (isReturning()) {
            returnToOwner();
            return;
        }
        super.tick();
        if (!level().isClientSide && ++outboundTicks >= MAX_OUTBOUND_TICKS) {
            startReturning();
        }
    }

    private void returnToOwner() {
        baseTick();
        Entity owner = getOwner();
        if (level() instanceof ServerLevel) {
            if (!(owner instanceof ServerPlayer player) || !player.isAlive() || player.hasDisconnected()) {
                spawnAtLocation(getItem());
                discard();
                return;
            }
            if (player.level() != level() || distanceTo(player) <= CATCH_DISTANCE) {
                giveTo(player);
                return;
            }
        }
        if (owner != null) {
            // Attraversa i blocchi: il ritorno non può essere bloccato
            Vec3 toOwner = owner.position().add(0.0, owner.getBbHeight() * 0.6, 0.0).subtract(position());
            setDeltaMovement(toOwner.normalize().scale(Math.min(RETURN_SPEED, toOwner.length())));
            setPos(position().add(getDeltaMovement()));
        }
    }

    void giveTo(ServerPlayer player) {
        ItemStack hammer = getItem().copy();
        Inventory inventory = player.getInventory();
        if (returnSlot >= 0 && inventory.getItem(returnSlot).isEmpty()) {
            inventory.setItem(returnSlot, hammer);
        } else if (!inventory.add(hammer)) {
            player.drop(hammer, false);
        }
        player.playNotifySound(SoundEvents.TRIDENT_RETURN, player.getSoundSource(), 1.0F, 0.8F);
        discard();
    }

    /** Fa tornare le armi in volo; true se ce n'era almeno una. */
    public static boolean callBack(ServerPlayer player) {
        var flying = player.serverLevel().getEntities(ModEntities.MJOLNIR.get(), hammer -> hammer.getOwner() == player);
        flying.forEach(MjolnirEntity::startReturning);
        return !flying.isEmpty();
    }

    /** Restituisce subito tutti i martelli del giocatore ancora in volo. */
    public static void recallAll(ServerPlayer player) {
        for (ServerLevel level : player.server.getAllLevels()) {
            level.getEntities(ModEntities.MJOLNIR.get(), hammer -> hammer.getOwner() == player)
                    .forEach(hammer -> hammer.giveTo(player));
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        Entity owner = getOwner();
        boolean thrownByThor = owner instanceof LivingEntity living && Heroes.THOR.isWornBy(living);
        float damage = getItem().getItem() instanceof MjolnirItem weapon ? weapon.throwDamage() : 0.0F;
        damage += thrownByThor ? THOR_BONUS_DAMAGE : 0.0F;
        result.getEntity().hurt(ModDamageTypes.source(level, ModDamageTypes.MJOLNIR, this, owner), damage);
        if (thrownByThor) {
            ThorHero.skyLightning(level, result.getLocation(), ThorHero.isOvercharged((LivingEntity) owner));
        }
        playSound(SoundEvents.ANVIL_LAND, 0.6F, 1.4F);
        startReturning();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide) {
            playSound(SoundEvents.ANVIL_LAND, 0.5F, 1.2F);
            startReturning();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Planted", planted());
        tag.putBoolean("Meteor", meteor);
        tag.putBoolean("Returning", isReturning());
        tag.putInt("ReturnSlot", returnSlot);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(PLANTED, tag.getBoolean("Planted"));
        meteor = tag.getBoolean("Meteor");
        entityData.set(RETURNING, tag.getBoolean("Returning"));
        returnSlot = tag.contains("ReturnSlot") ? tag.getInt("ReturnSlot") : -1;
    }
}
