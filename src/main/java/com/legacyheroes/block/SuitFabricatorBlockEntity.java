package com.legacyheroes.block;

import com.legacyheroes.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

public class SuitFabricatorBlockEntity extends BlockEntity {
    public static final int CAPACITY = 1_000_000;

    private static final int BUILD_TICKS = 110;

    private final Buffer energy = new Buffer();
    /** L'ultima Mark costruita qui e quando: servono solo all'ologramma. */
    private int displayedMark;
    private long buildStart = Long.MIN_VALUE / 2;
    private LazyOptional<IEnergyStorage> capability = LazyOptional.of(() -> energy);

    public SuitFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_FABRICATOR.get(), pos, state);
    }

    public int getEnergy() {
        return energy.getEnergyStored();
    }

    public void useEnergy(int amount) {
        energy.set(getEnergy() - amount);
        setChanged();
    }

    public void showConstruction(int mark) {
        displayedMark = mark;
        buildStart = level.getGameTime();
        setChanged();
        level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public int displayedMark() {
        return displayedMark;
    }

    /** Da 0 a 1 mentre l'armatura viene stampata; 0 quando c'è solo l'ologramma. */
    public float buildProgress(float partialTick) {
        float progress = (level.getGameTime() - buildStart + partialTick) / BUILD_TICKS;
        return progress < 0.0F || progress > 1.5F ? 0.0F : Math.min(1.0F, progress);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).expandTowards(0.0, 1.6, 0.0).inflate(0.5);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", getEnergy());
        tag.putInt("DisplayedMark", displayedMark);
        tag.putLong("BuildStart", buildStart);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy.set(tag.getInt("Energy"));
        displayedMark = tag.getInt("DisplayedMark");
        buildStart = tag.contains("BuildStart") ? tag.getLong("BuildStart") : Long.MIN_VALUE / 2;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> requested, Direction side) {
        return requested == ForgeCapabilities.ENERGY ? capability.cast() : super.getCapability(requested, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        capability.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        capability = LazyOptional.of(() -> energy);
    }

    /** Dall'esterno l'energia può solo entrare. */
    private class Buffer extends EnergyStorage {
        Buffer() {
            super(CAPACITY, 50_000, 0);
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int received = super.receiveEnergy(amount, simulate);
            if (received > 0 && !simulate) {
                setChanged();
            }
            return received;
        }

        void set(int amount) {
            energy = Math.max(0, Math.min(CAPACITY, amount));
        }
    }
}
