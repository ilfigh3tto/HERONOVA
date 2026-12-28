package com.legacyheroes.item;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

/** Oggetto con una batteria FE salvata nei propri dati, ricaricabile anche dalle macchine di altre mod. */
public interface PoweredItem {
    int MAX_RECEIVE = 50_000;

    /** Zero se questo oggetto non ha batteria. */
    int energyCapacity();

    final class Battery implements ICapabilityProvider, IEnergyStorage {
        private final ItemStack stack;
        private final LazyOptional<IEnergyStorage> capability = LazyOptional.of(() -> this);

        public Battery(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> requested, Direction side) {
            return ForgeCapabilities.ENERGY.orEmpty(requested, capability);
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int room = getMaxEnergyStored() - getEnergyStored();
            int accepted = Math.max(0, Math.min(Math.min(amount, MAX_RECEIVE), room));
            if (!simulate) {
                SuitData.setEnergy(stack, getEnergyStored() + accepted);
            }
            return accepted;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return SuitData.getEnergy(stack);
        }

        @Override
        public int getMaxEnergyStored() {
            return SuitData.getCapacity(stack);
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
