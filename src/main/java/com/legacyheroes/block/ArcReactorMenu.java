package com.legacyheroes.block;

import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

public class ArcReactorMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 3;
    private static final int PLAYER_SLOTS_START = 1;
    private static final int PLAYER_SLOTS_END = 37;

    private final ArcReactorBlockEntity reactor;
    private final ContainerData data;

    /** Costruttore usato dal client. */
    public ArcReactorMenu(int containerId, Inventory inventory, FriendlyByteBuf buffer) {
        this(containerId, inventory,
                (ArcReactorBlockEntity) inventory.player.level().getBlockEntity(buffer.readBlockPos()),
                new SimpleContainerData(DATA_COUNT));
    }

    public ArcReactorMenu(int containerId, Inventory inventory, ArcReactorBlockEntity reactor, ContainerData data) {
        super(ModMenus.ARC_REACTOR.get(), containerId);
        this.reactor = reactor;
        this.data = data;

        addSlot(new SlotItemHandler(reactor.getFuel(), 0, 26, 35));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }
        addDataSlots(data);
    }

    public int getEnergy() {
        return (data.get(0) & 0xFFFF) | ((data.get(1) & 0xFFFF) << 16);
    }

    public int getBurnTime() {
        return data.get(2);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < PLAYER_SLOTS_START
                ? moveItemStackTo(stack, PLAYER_SLOTS_START, PLAYER_SLOTS_END, true)
                : moveItemStackTo(stack, 0, PLAYER_SLOTS_START, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(reactor.getLevel(), reactor.getBlockPos()),
                player, ModBlocks.ARC_REACTOR.get());
    }
}
