package com.legacyheroes.network;

import com.legacyheroes.client.anim.AssemblyAnimations;
import com.legacyheroes.mark.Mark;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Annuncia a chi guarda che un'armatura sta arrivando (o se ne va): i client disegnano i pezzi. */
public record AssemblyPacket(int entityId, int mark, Mark.Assembly method, boolean leaving,
                             Optional<BlockPos> platform, Optional<Vec3> origin, float yaw, long seed) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeVarInt(mark);
        buffer.writeEnum(method);
        buffer.writeBoolean(leaving);
        buffer.writeOptional(platform, FriendlyByteBuf::writeBlockPos);
        buffer.writeOptional(origin, BeamPacket::writeVector);
        buffer.writeFloat(yaw);
        buffer.writeLong(seed);
    }

    public static AssemblyPacket read(FriendlyByteBuf buffer) {
        return new AssemblyPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readEnum(Mark.Assembly.class),
                buffer.readBoolean(), buffer.readOptional(FriendlyByteBuf::readBlockPos), buffer.readOptional(BeamPacket::readVector),
                buffer.readFloat(), buffer.readLong());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AssemblyAnimations.start(this));
    }
}
