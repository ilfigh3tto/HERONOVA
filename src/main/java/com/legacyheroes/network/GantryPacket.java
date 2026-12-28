package com.legacyheroes.network;

import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.client.screen.GantryScreen;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Contenuto della schermata della piattaforma: le armature impilate, quelle nella sala e la scelta automatica. */
public record GantryPacket(BlockPos pos, int units, List<Integer> suits, SuitGantryBlockEntity.AutoMode mode, Map<Integer, Integer> stored) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeBlockPos(pos);
        buffer.writeVarInt(units);
        buffer.writeCollection(suits, FriendlyByteBuf::writeVarInt);
        buffer.writeEnum(mode);
        buffer.writeMap(stored, FriendlyByteBuf::writeVarInt, FriendlyByteBuf::writeVarInt);
    }

    public static GantryPacket read(FriendlyByteBuf buffer) {
        return new GantryPacket(buffer.readBlockPos(), buffer.readVarInt(), buffer.readList(FriendlyByteBuf::readVarInt),
                buffer.readEnum(SuitGantryBlockEntity.AutoMode.class),
                buffer.readMap(FriendlyByteBuf::readVarInt, FriendlyByteBuf::readVarInt));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GantryScreen.show(this));
    }
}
