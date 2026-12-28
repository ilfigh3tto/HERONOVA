package com.legacyheroes.entity;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.suit.SuitAssembly;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** Un pezzo di armatura che vola verso il corpo o torna all'hangar. È solo scena: l'oggetto vero è altrove. */
public class SuitPieceEntity extends Entity {
    private static final EntityDataAccessor<ItemStack> PIECE =
            SynchedEntityData.defineId(SuitPieceEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final int LEAVING_TICKS = 45;
    private static final int MAX_AGE = 100;

    private ServerPlayer target;
    private EquipmentSlot slot = EquipmentSlot.CHEST;
    private boolean leaving;

    public SuitPieceEntity(EntityType<? extends SuitPieceEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    private static SuitPieceEntity create(ServerPlayer player, ItemStack stack, EquipmentSlot slot, Vec3 position) {
        SuitPieceEntity piece = new SuitPieceEntity(ModEntities.SUIT_PIECE.get(), player.level());
        piece.entityData.set(PIECE, stack.copy());
        piece.target = player;
        piece.slot = slot;
        piece.setPos(position);
        player.level().addFreshEntity(piece);
        return piece;
    }

    public static void launchTowards(ServerPlayer player, ItemStack stack, EquipmentSlot slot, Mark.Assembly method) {
        Vec3 origin = switch (method) {
            // Veronica sgancia i moduli dall'alto
            case DROP -> player.position().add(0.0, 45.0, 0.0);
            // La capsula arriva tutta dalla stessa direzione, alle spalle
            case BRACELETS -> player.position().add(horizontal(player.getYRot() + 180.0F).scale(24.0)).add(0.0, 8.0, 0.0);
            default -> player.position()
                    .add(horizontal(player.getRandom().nextFloat() * 360.0F).scale(18.0))
                    .add(0.0, 5.0 + player.getRandom().nextDouble() * 8.0, 0.0);
        };
        create(player, stack, slot, origin);
    }

    public static void launchAway(ServerPlayer player, ItemStack stack, EquipmentSlot slot) {
        SuitPieceEntity piece = create(player, stack, slot,
                player.position().add(0.0, SuitAssembly.heightOf(slot), 0.0));
        piece.leaving = true;
        piece.setDeltaMovement(horizontal(player.getRandom().nextFloat() * 360.0F).scale(0.25).add(0.0, 0.15, 0.0));
    }

    private static Vec3 horizontal(float yaw) {
        return Vec3.directionFromRotation(0.0F, yaw);
    }

    public ItemStack getPiece() {
        return entityData.get(PIECE);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(PIECE, ItemStack.EMPTY);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            level().addParticle(ParticleTypes.SMALL_FLAME, getX(), getY(), getZ(), 0.0, -0.05, 0.0);
            return;
        }
        if (leaving) {
            setDeltaMovement(getDeltaMovement().add(0.0, 0.06, 0.0));
            moveAlong();
            if (tickCount > LEAVING_TICKS) {
                discard();
            }
            return;
        }
        if (target == null || !target.isAlive() || target.level() != level() || tickCount > MAX_AGE) {
            discard();
            return;
        }
        Vec3 toBody = target.position()
                .add(0.0, SuitAssembly.heightOf(slot) * target.getBbHeight() / 1.8, 0.0)
                .subtract(position());
        double speed = 0.5 + tickCount * 0.07;
        if (toBody.length() <= Math.max(0.6, speed)) {
            SuitAssembly.onPieceArrived(target, slot);
            discard();
            return;
        }
        setDeltaMovement(toBody.normalize().scale(speed));
        moveAlong();
    }

    private void moveAlong() {
        Vec3 motion = getDeltaMovement();
        setYRot((float) (Mth.atan2(motion.x, motion.z) * Mth.RAD_TO_DEG));
        setPos(position().add(motion));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
