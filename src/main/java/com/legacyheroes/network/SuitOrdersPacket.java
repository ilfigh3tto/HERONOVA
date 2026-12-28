package com.legacyheroes.network;

import com.legacyheroes.client.screen.SuitOrdersScreen;
import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.suit.SuitCommands;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Apre la schermata degli ordini di un'armatura autonoma; al ritorno porta l'ordine scelto. */
public record SuitOrdersPacket(int entityId, SuitEntity.Order order) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeEnum(order);
    }

    public static SuitOrdersPacket read(FriendlyByteBuf buffer) {
        return new SuitOrdersPacket(buffer.readVarInt(), buffer.readEnum(SuitEntity.Order.class));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SuitOrdersScreen.show(entityId, order));
        } else if (sender.level().getEntity(entityId) instanceof SuitEntity suit) {
            SuitCommands.onOrder(sender, suit, order);
        }
    }
}
