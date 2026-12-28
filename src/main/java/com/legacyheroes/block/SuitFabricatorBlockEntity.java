package com.legacyheroes.block;

import com.legacyheroes.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

public class SuitFabricatorBlockEntity extends BlockEntity {
    public static final int CAPACITY = 1_000_000;

    private final Buffer energy = new Buffer();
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

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", getEnergy());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy.set(tag.getInt("Energy"));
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
