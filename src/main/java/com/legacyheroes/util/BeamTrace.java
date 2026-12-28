package com.legacyheroes.util;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Raggio istantaneo dallo sguardo del giocatore: punto d'arrivo ed entità colpite, dalla più vicina. */
public record BeamTrace(Vec3 end, List<LivingEntity> targets) {

    public static BeamTrace cast(ServerPlayer player, double range, double radius, boolean piercing) {
        Vec3 start = player.getEyePosition();
        Vec3 maximum = start.add(player.getLookAngle().scale(range));
        Vec3 end = player.level().clip(new ClipContext(
                start, maximum, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();

        List<LivingEntity> hit = player.level()
                .getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(radius + 1.0),
                        entity -> canHit(player, entity) && entryPoint(entity, start, end, radius).isPresent())
                .stream()
                .sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(start)))
                .toList();

        if (piercing || hit.isEmpty()) {
            return new BeamTrace(end, hit);
        }
        LivingEntity first = hit.get(0);
        return new BeamTrace(entryPoint(first, start, end, radius).orElse(end), List.of(first));
    }

    public static List<LivingEntity> livingAround(ServerPlayer player, Vec3 center, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(center, radius * 2.0, radius * 2.0, radius * 2.0),
                entity -> canHit(player, entity) && entity.getBoundingBox().getCenter().distanceTo(center) <= radius + 1.0);
    }

    private static Optional<Vec3> entryPoint(LivingEntity entity, Vec3 start, Vec3 end, double radius) {
        AABB box = entity.getBoundingBox().inflate(radius);
        return box.contains(start) ? Optional.of(start) : box.clip(start, end);
    }

    public static boolean canHit(ServerPlayer player, LivingEntity entity) {
        boolean ownPet = entity instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID());
        return entity != player && entity.isAlive() && entity.isPickable() && !entity.isSpectator() && !ownPet
                && !player.isAlliedTo(entity) && (!(entity instanceof ServerPlayer other) || player.canHarmPlayer(other));
    }
}
