package com.legacyheroes.network;

import com.legacyheroes.client.render.PortalViews;
import com.legacyheroes.entity.PortalEntity;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Chi si muove oltre il portale: mob e giocatori, abbastanza spesso da vederli camminare. */
public record PortalEntitiesPacket(int portalId, List<Seen> entities) {
    private static final int LIMIT = 24;
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    /** @param equipment vuoto se non è cambiato nulla da mostrare; @param name solo per i giocatori */
    public record Seen(int id, EntityType<?> type, Vec3 position, float yaw, float headYaw, float pitch, Optional<UUID> profile, String name,
                       List<ItemStack> equipment) {
    }

    public static PortalEntitiesPacket capture(int portalId, ServerLevel level, Vec3 exit, boolean full) {
        AABB region = AABB.ofSize(exit.add(0.0, 3.0, 0.0), PortalViewPacket.WIDTH, PortalViewPacket.HEIGHT, PortalViewPacket.WIDTH);
        List<Seen> seen = level.getEntities((Entity) null, region, entity -> entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator() && !entity.isInvisible())
                .stream().sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(exit))).limit(LIMIT).map(entity -> {
                    List<ItemStack> equipment = full && entity instanceof LivingEntity living
                            ? Arrays.stream(SLOTS).map(living::getItemBySlot).toList() : List.of();
                    Optional<UUID> profile = entity instanceof Player ? Optional.of(entity.getUUID()) : Optional.empty();
                    String name = entity instanceof Player player ? player.getGameProfile().getName() : "";
                    return new Seen(entity.getId(), entity.getType(), entity.position(), entity.getYRot(), entity.getYHeadRot(), entity.getXRot(), profile, name, equipment);
                }).toList();
        return new PortalEntitiesPacket(portalId, seen);
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(portalId);
        buffer.writeCollection(entities, (target, seen) -> {
            target.writeVarInt(seen.id());
            target.writeId(BuiltInRegistries.ENTITY_TYPE, seen.type());
            target.writeDouble(seen.position().x).writeDouble(seen.position().y).writeDouble(seen.position().z);
            target.writeFloat(seen.yaw()).writeFloat(seen.headYaw()).writeFloat(seen.pitch());
            target.writeOptional(seen.profile(), FriendlyByteBuf::writeUUID);
            target.writeUtf(seen.name());
            target.writeCollection(seen.equipment(), FriendlyByteBuf::writeItem);
        });
    }

    public static PortalEntitiesPacket read(FriendlyByteBuf buffer) {
        return new PortalEntitiesPacket(buffer.readVarInt(), buffer.readList(source -> new Seen(source.readVarInt(),
                source.readById(BuiltInRegistries.ENTITY_TYPE), new Vec3(source.readDouble(), source.readDouble(), source.readDouble()),
                source.readFloat(), source.readFloat(), source.readFloat(), source.readOptional(FriendlyByteBuf::readUUID), source.readUtf(),
                source.readList(FriendlyByteBuf::readItem))));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> PortalViews.receive(this));
    }
}
