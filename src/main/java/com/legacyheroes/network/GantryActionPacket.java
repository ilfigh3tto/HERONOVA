package com.legacyheroes.network;

import com.legacyheroes.suit.GantryControl;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Pulsante premuto nella schermata della piattaforma. {@code value} è il numero della Mark, o la scelta automatica. */
public record GantryActionPacket(BlockPos pos, Action action, int value) {
    public enum Action { ADD, REMOVE, UP, DOWN, MODE, WEAR }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeBlockPos(pos);
        buffer.writeEnum(action);
        buffer.writeVarInt(value);
    }

    public static GantryActionPacket read(FriendlyByteBuf buffer) {
        return new GantryActionPacket(buffer.readBlockPos(), buffer.readEnum(Action.class), buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null && player.isAlive() && !player.isSpectator()) {
            GantryControl.onAction(player, this);
        }
    }
}
