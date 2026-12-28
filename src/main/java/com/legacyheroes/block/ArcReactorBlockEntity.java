package com.legacyheroes.block;

import com.legacyheroes.item.SuitData;
import com.legacyheroes.registry.ModBlockEntities;
import com.legacyheroes.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/** Consuma palladio, produce FE, alimenta i blocchi vicini e ricarica senza fili i costumi. */
public class ArcReactorBlockEntity extends BlockEntity implements MenuProvider {
    public static final int CAPACITY = 2_000_000;
    public static final int GENERATION_PER_TICK = 400;
    public static final int TICKS_PER_INGOT = 1200;
    public static final int MAX_OUTPUT_PER_TICK = 5_000;
    public static final double CHARGE_RADIUS = 8.0;
    private static final int CHARGE_INTERVAL = 10;
    private static final int CHARGE_PER_INTERVAL = 20_000;

    private final ReactorEnergy energy = new ReactorEnergy();
    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModItems.PALLADIUM_INGOT.get());
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private LazyOptional<IEnergyStorage> energyCapability = LazyOptional.of(() -> energy);
    private LazyOptional<IItemHandler> fuelCapability = LazyOptional.of(() -> fuel);
    private int burnTime;

    /** I valori viaggiano come short: l'energia è divisa in due metà da 16 bit. */
    private final ContainerData syncedData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> energy.getEnergyStored() & 0xFFFF;
                case 1 -> energy.getEnergyStored() >>> 16;
                case 2 -> burnTime;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Il client usa la propria copia (SimpleContainerData)
        }

        @Override
        public int getCount() {
            return ArcReactorMenu.DATA_COUNT;
        }
    };

    public ArcReactorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARC_REACTOR.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ArcReactorBlockEntity reactor) {
        reactor.generate();
        reactor.pushToNeighbours(level, pos);
        if (level.getGameTime() % CHARGE_INTERVAL == 0) {
            reactor.chargeSuits(level, pos);
        }

        boolean running = reactor.burnTime > 0;
        if (state.getValue(ArcReactorBlock.LIT) != running) {
            level.setBlockAndUpdate(pos, state.setValue(ArcReactorBlock.LIT, running));
        }
    }

    private void generate() {
        // Con la batteria piena il reattore si mette in pausa e non spreca palladio
        if (energy.getEnergyStored() >= CAPACITY) {
            return;
        }
        if (burnTime <= 0 && !fuel.extractItem(0, 1, false).isEmpty()) {
            burnTime = TICKS_PER_INGOT;
        }
        if (burnTime > 0) {
            burnTime--;
            energy.change(GENERATION_PER_TICK);
            setChanged();
        }
    }

    private void pushToNeighbours(Level level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            int available = Math.min(MAX_OUTPUT_PER_TICK, energy.getEnergyStored());
            if (available <= 0) {
                return;
            }
            BlockEntity neighbour = level.getBlockEntity(pos.relative(direction));
            if (neighbour == null || neighbour instanceof ArcReactorBlockEntity) {
                continue;
            }
            neighbour.getCapability(ForgeCapabilities.ENERGY, direction.getOpposite()).ifPresent(target -> {
                int accepted = target.receiveEnergy(available, false);
                if (accepted > 0) {
                    energy.change(-accepted);
                    setChanged();
                }
            });
        }
    }

    private void chargeSuits(Level level, BlockPos pos) {
        for (Player player : level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(CHARGE_RADIUS))) {
            ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
            if (SuitData.getCapacity(chestplate) > 0) {
                chargeStack(chestplate);
            }
            player.getInventory().items.stream()
                    .filter(stack -> SuitData.getCapacity(stack) > 0)
                    .forEach(this::chargeStack);
        }
    }

    /** Trasferisce energia a un oggetto e restituisce la quantità trasferita. */
    public int chargeStack(ItemStack stack) {
        int available = Math.min(CHARGE_PER_INTERVAL, energy.getEnergyStored());
        int accepted = stack.getCapability(ForgeCapabilities.ENERGY)
                .map(target -> target.receiveEnergy(available, false))
                .orElse(0);
        if (accepted > 0) {
            energy.change(-accepted);
            setChanged();
        }
        return accepted;
    }

    public void dropContents(Level level, BlockPos pos) {
        Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), fuel.getStackInSlot(0));
    }

    public ItemStackHandler getFuel() {
        return fuel;
    }

    public int getEnergy() {
        return energy.getEnergyStored();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.legacyheroes.arc_reactor");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ArcReactorMenu(containerId, inventory, this, syncedData);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).expandTowards(0.0, 1.0, 0.0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putInt("BurnTime", burnTime);
        tag.put("Fuel", fuel.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy.set(tag.getInt("Energy"));
        burnTime = tag.getInt("BurnTime");
        fuel.deserializeNBT(tag.getCompound("Fuel"));
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == ForgeCapabilities.ENERGY) {
            return energyCapability.cast();
        }
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            return fuelCapability.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCapability.invalidate();
        fuelCapability.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCapability = LazyOptional.of(() -> energy);
        fuelCapability = LazyOptional.of(() -> fuel);
    }

    /** Dall'esterno si può solo prelevare: l'energia entra solo bruciando palladio. */
    private static class ReactorEnergy extends EnergyStorage {
        ReactorEnergy() {
            super(CAPACITY, 0, MAX_OUTPUT_PER_TICK);
        }

        void change(int amount) {
            set(energy + amount);
        }

        void set(int amount) {
            energy = Math.max(0, Math.min(CAPACITY, amount));
        }
    }
}
