package com.legacyheroes.network;

import com.legacyheroes.client.screen.ArmoryScreen;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Contenuto della sala delle armature.
 *
 * @param built  Mark già costruite almeno una volta
 * @param stored Mark presenti adesso nell'hangar, con la loro energia
 * @param open   false = aggiorna la schermata solo se è già aperta
 */
public record ArmoryPacket(Mode mode, BlockPos pos, int fabricatorEnergy, int selected,
                           Set<Integer> built, Map<Integer, Integer> stored, boolean open) {
    public enum Mode {
        HANGAR, FABRICATOR, CASE
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(mode);
        buffer.writeBlockPos(pos);
        buffer.writeVarInt(fabricatorEnergy);
        buffer.writeVarInt(selected);
        buffer.writeCollection(built, FriendlyByteBuf::writeVarInt);
        buffer.writeMap(stored, FriendlyByteBuf::writeVarInt, FriendlyByteBuf::writeVarInt);
        buffer.writeBoolean(open);
    }

    public static ArmoryPacket read(FriendlyByteBuf buffer) {
        return new ArmoryPacket(buffer.readEnum(Mode.class), buffer.readBlockPos(), buffer.readVarInt(),
                buffer.readVarInt(), Set.copyOf(buffer.readList(FriendlyByteBuf::readVarInt)),
                buffer.readMap(FriendlyByteBuf::readVarInt, FriendlyByteBuf::readVarInt), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ArmoryScreen.receive(this));
    }
}
