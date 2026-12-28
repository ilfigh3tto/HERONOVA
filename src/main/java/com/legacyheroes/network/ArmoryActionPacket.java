package com.legacyheroes.network;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitCommands;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Pulsante premuto nella sala delle armature. Il server ricontrolla tutto. */
public record ArmoryActionPacket(Action action, int mark, BlockPos pos) {
    public enum Action {
        BUILD, WEAR, ASSIGN
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(action);
        buffer.writeVarInt(mark);
        buffer.writeBlockPos(pos);
    }

    public static ArmoryActionPacket read(FriendlyByteBuf buffer) {
        return new ArmoryActionPacket(buffer.readEnum(Action.class), buffer.readVarInt(), buffer.readBlockPos());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        Mark selected = Marks.get(mark);
        if (player == null || selected == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        if (action == Action.BUILD) {
            SuitCommands.build(player, selected, pos);
            if (SuitCommands.isFabricatorReachable(player, pos)) {
                SuitCommands.sendArmory(player, ArmoryPacket.Mode.FABRICATOR, pos, false);
            }
        } else if (action == Action.ASSIGN) {
            SuitCommands.assignCase(player, selected, pos);
        } else if (Hangar.of(player).hasImplants() || player.isCreative()) {
            SuitCommands.wear(player, selected);
        }
    }
}
