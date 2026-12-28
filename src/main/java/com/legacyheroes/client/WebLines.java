package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.render.BeamRenderer;
import com.legacyheroes.client.render.EffectTypes;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.network.WebLinePacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Il filo di Spider-Man: dondolio, arrampicata sui muri e disegno della corda. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class WebLines {
    private static final double RANGE = 64.0;
    /** L'aria frena il giocatore a ogni tick: qui si restituisce quasi tutta la velocità, come a un pendolo vero. */
    private static final double DRAG_COMPENSATION = 1.088;
    private static final double MAX_SPEED = 2.1;
    private static final Map<Integer, Vec3> ANCHORS = new HashMap<>();
    private static Vec3 anchor;
    private static double length;

    private WebLines() {
    }

    public static void set(int entityId, Vec3 point) {
        if (point == null) {
            ANCHORS.remove(entityId);
        } else {
            ANCHORS.put(entityId, point);
        }
    }

    public static boolean isSwinging(Entity entity) {
        return ANCHORS.containsKey(entity.getId()) && !entity.onGround();
    }

    /** Il filo parte con il tasto destro, se non serve a usare l'oggetto in mano o il blocco che si ha davanti. */
    static boolean wantsToSwing(LocalPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.options.keyUse.isDown() || minecraft.screen != null) {
            return false;
        }
        if (anchor != null) {
            return true;
        }
        boolean busy = player.isUsingItem() || player.getMainHandItem().getUseAnimation() != UseAnim.NONE;
        boolean aimsAtSomething = minecraft.hitResult != null && minecraft.hitResult.getType() != HitResult.Type.MISS;
        return !busy && !aimsAtSomething;
    }

    static boolean isAttached() {
        return anchor != null;
    }

    /** Vale per tutti i giocatori: chi è a mezz'aria, attaccato a una parete e non precipita. */
    public static boolean isClimbing(Player player) {
        if (player.onGround() || player.getAbilities().flying || isSwinging(player) || player.isInWater()
                || Math.abs(player.getY() - player.yo) > 0.45) {
            return false;
        }
        return wallBeside(player) != null;
    }

    /** La direzione della parete più vicina, oppure null. */
    public static Direction wallBeside(Player player) {
        Direction best = null;
        double bestMatch = -2.0;
        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
        AABB body = player.getBoundingBox().deflate(0.02, 0.3, 0.02);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            Vec3 step = Vec3.atLowerCornerOf(direction.getNormal());
            double match = look.dot(step);
            if (match > bestMatch && player.level().getBlockCollisions(player, body.move(step.scale(0.12))).iterator().hasNext()) {
                best = direction;
                bestMatch = match;
            }
        }
        return best;
    }

    // ------------------------------------------------------------ Movimento, deciso dal client di chi gioca

    static void tick(LocalPlayer player, boolean holding) {
        if (!holding || player.isPassenger() || player.getAbilities().flying) {
            release(player, holding);
            return;
        }
        if (anchor == null) {
            anchor = findAnchor(player);
            if (anchor == null) {
                return;
            }
            length = Math.max(4.0, anchor.distanceTo(player.getEyePosition()) * 0.92);
            ANCHORS.put(player.getId(), anchor);
            ModNetwork.CHANNEL.sendToServer(new WebLinePacket(player.getId(), Optional.of(anchor)));
            if (player.onGround()) {
                player.setDeltaMovement(player.getDeltaMovement().add(0.0, 0.55, 0.0));
            }
        }
        Vec3 velocity = player.getDeltaMovement().multiply(DRAG_COMPENSATION, 1.0, DRAG_COMPENSATION);
        Vec3 push = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
        velocity = velocity.add(push.scale(player.input.forwardImpulse > 0.0F ? 0.045 : 0.015));
        Vec3 rope = player.getEyePosition().add(velocity).subtract(anchor);
        if (rope.length() > length) {
            Vec3 outward = rope.normalize();
            double escaping = velocity.dot(outward);
            if (escaping > 0.0) {
                velocity = velocity.subtract(outward.scale(escaping));
            }
            velocity = velocity.subtract(outward.scale(Math.min(0.35, (rope.length() - length) * 0.22)));
        }
        // Accorciando un po' il filo si guadagna quota a ogni oscillazione
        length = Math.max(4.0, length - 0.03);
        if (velocity.length() > MAX_SPEED) {
            velocity = velocity.normalize().scale(MAX_SPEED);
        }
        player.setDeltaMovement(velocity);
        player.resetFallDistance();
    }

    /** Il punto guardato, oppure il primo appiglio in alto davanti a sé. */
    private static Vec3 findAnchor(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        for (float pitch : new float[]{player.getXRot(), -48.0F, -34.0F, -62.0F, -22.0F}) {
            for (float turn : new float[]{0.0F, 18.0F, -18.0F, 36.0F, -36.0F}) {
                Vec3 direction = Vec3.directionFromRotation(pitch, player.getYRot() + turn);
                BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(direction.scale(RANGE)),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().y > eye.y + 1.5) {
                    return hit.getLocation();
                }
            }
        }
        return null;
    }

    private static void release(LocalPlayer player, boolean interrupted) {
        if (anchor == null) {
            return;
        }
        anchor = null;
        ANCHORS.remove(player.getId());
        ModNetwork.CHANNEL.sendToServer(new WebLinePacket(player.getId(), Optional.empty()));
        if (!interrupted && !player.onGround()) {
            // Il lancio alla fine dell'oscillazione
            player.setDeltaMovement(player.getDeltaMovement().add(player.getLookAngle().scale(0.35)).add(0.0, 0.28, 0.0));
        }
    }

    /** Mani e piedi aderiscono ai muri: in avanti si sale, accovacciati si resta appesi. */
    static void climb(LocalPlayer player) {
        if (!player.horizontalCollision || player.onGround() || player.getAbilities().flying || anchor != null || player.isInWater()) {
            return;
        }
        Vec3 velocity = player.getDeltaMovement();
        if (player.isShiftKeyDown()) {
            player.setDeltaMovement(velocity.x * 0.5, 0.0, velocity.z * 0.5);
        } else if (player.input.forwardImpulse > 0.0F) {
            player.setDeltaMovement(velocity.x, Math.max(velocity.y, 0.26), velocity.z);
        }
        player.resetFallDistance();
    }

    // ------------------------------------------------------------ Disegno

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ANCHORS.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(EffectTypes.VEIL);
        Vec3 camera = event.getCamera().getPosition();
        ANCHORS.keySet().removeIf(id -> minecraft.level.getEntity(id) == null);
        ANCHORS.forEach((id, point) -> {
            Entity entity = minecraft.level.getEntity(id);
            boolean ownEyes = entity == event.getCamera().getEntity() && !event.getCamera().isDetached();
            Vec3 side = Vec3.directionFromRotation(0.0F, entity.getViewYRot(event.getPartialTick()) + 90.0F).scale(0.3);
            Vec3 hand = entity.getPosition(event.getPartialTick()).add(side)
                    .add(0.0, ownEyes ? 1.35 : entity.getBbHeight() * 1.12, 0.0)
                    .add(ownEyes ? entity.getViewVector(event.getPartialTick()).scale(0.4) : Vec3.ZERO);
            Vec3 previous = hand.subtract(camera);
            for (int i = 1; i <= 12; i++) {
                float along = i / 12.0F;
                double sag = Mth.sin(along * Mth.PI) * 0.05 * Mth.sin((entity.tickCount + event.getPartialTick()) * 0.5F + i);
                Vec3 next = hand.lerp(point, along).add(0.0, sag, 0.0).subtract(camera);
                BeamRenderer.glowStrip(consumer, event.getPoseStack().last().pose(), previous, next, 0.03F, 0xF4F7FA, 1.0F);
                previous = next;
            }
        });
        buffers.endBatch(EffectTypes.VEIL);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ANCHORS.clear();
        anchor = null;
    }
}
