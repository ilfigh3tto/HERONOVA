package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.entity.PortalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Il portale: un cerchio di scintille che gira come una mola, e dentro il colore del mondo dall'altra parte. */
public class PortalRenderer extends EntityRenderer<PortalEntity> {
    private static final float RADIUS = 1.35F;
    private static final int SPARKS = 90;
    private static final RenderType RING = EffectTypes.textured(LegacyHeroes.id("textures/effect/portal_ring.png"));

    public PortalRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(PortalEntity portal, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float open = HeroMotion.smooth(portal.openness(partialTick));
        if (open <= 0.0F) {
            return;
        }
        float time = portal.tickCount + partialTick;
        float radius = RADIUS * open;
        poseStack.pushPose();
        poseStack.translate(0.0F, RADIUS, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-portal.getYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        Matrix4f plane = new Matrix4f(poseStack.last().pose());

        // L'altra parte: un vortice con i colori della destinazione, scuro al centro
        int[] colors = colors(portal.destination());
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        for (int layer = 0; layer < 6; layer++) {
            float size = radius * (0.98F - layer * 0.15F);
            Matrix4f swirl = new Matrix4f(plane).translate(0.0F, 0.002F * layer, 0.0F).rotateY(time * 0.02F * (layer % 2 == 0 ? 1 : -1.4F));
            for (int i = 0; i < 24; i++) {
                float from = Mth.TWO_PI * i / 24.0F;
                float to = Mth.TWO_PI * (i + 1) / 24.0F;
                float wave = 0.5F + 0.5F * Mth.sin(i * 1.31F + time * 0.07F + layer);
                int color = wave > 0.5F ? colors[0] : colors[1];
                EffectTypes.vertex(veil, swirl, 0.0F, 0.0F, 0.0F, colors[1], 0.55F);
                EffectTypes.vertex(veil, swirl, 0.0F, 0.0F, 0.0F, colors[1], 0.55F);
                EffectTypes.vertex(veil, swirl, Mth.cos(to) * size, 0.0F, Mth.sin(to) * size, color, 0.35F + 0.3F * wave);
                EffectTypes.vertex(veil, swirl, Mth.cos(from) * size, 0.0F, Mth.sin(from) * size, color, 0.35F + 0.3F * wave);
            }
        }

        VertexConsumer ring = buffers.getBuffer(RING);
        for (int i = 0; i < 3; i++) {
            Matrix4f turned = new Matrix4f(plane).translate(0.0F, 0.02F * (i - 1), 0.0F).rotateY(-time * (0.16F + 0.07F * i));
            float size = radius * (1.16F + 0.05F * i);
            EffectTypes.vertex(ring, turned, -size, 0.0F, -size, i == 1 ? 0xFFE6B0 : 0xFF8A20, 0.95F, 0.0F, 0.0F);
            EffectTypes.vertex(ring, turned, -size, 0.0F, size, i == 1 ? 0xFFE6B0 : 0xFF8A20, 0.95F, 0.0F, 1.0F);
            EffectTypes.vertex(ring, turned, size, 0.0F, size, i == 1 ? 0xFFE6B0 : 0xFF8A20, 0.95F, 1.0F, 1.0F);
            EffectTypes.vertex(ring, turned, size, 0.0F, -size, i == 1 ? 0xFFE6B0 : 0xFF8A20, 0.95F, 1.0F, 0.0F);
        }
        VertexConsumer glow = buffers.getBuffer(EffectTypes.GLOW);
        EffectTypes.ring(glow, plane, 0.0F, radius, 0.09F, 0xFFC060, 0.9F);
        for (int i = 0; i < SPARKS; i++) {
            // Ogni scintilla parte dal bordo e vola via lungo la tangente, cadendo un poco
            float seed = i * 2.39996F;
            float run = (time * (0.05F + 0.03F * (i % 4)) + i * 0.217F) % 1.0F;
            float angle = seed - time * 0.2F;
            float reach = radius * (1.0F + 0.35F * run * (i % 3));
            float x = Mth.cos(angle) * reach;
            float z = Mth.sin(angle) * reach;
            float length = 0.12F + 0.34F * ((i * 7) % 10) / 10.0F;
            float dx = Mth.sin(angle) * length;
            float dz = -Mth.cos(angle) * length;
            float lift = 0.35F * run * Mth.sin(seed * 3.0F);
            float width = 0.014F;
            int color = i % 5 == 0 ? 0xFFFFFF : i % 2 == 0 ? 0xFFD080 : 0xFF7A10;
            float alpha = (1.0F - run) * open;
            EffectTypes.vertex(glow, plane, x, lift - width, z, color, alpha);
            EffectTypes.vertex(glow, plane, x, lift + width, z, color, alpha);
            EffectTypes.vertex(glow, plane, x + dx, lift + width, z + dz, color, 0.0F);
            EffectTypes.vertex(glow, plane, x + dx, lift - width, z + dz, color, 0.0F);
            EffectTypes.vertex(glow, plane, x * (1.0F - width), lift, z * (1.0F - width), color, alpha);
            EffectTypes.vertex(glow, plane, x * (1.0F + width), lift, z * (1.0F + width), color, alpha);
            EffectTypes.vertex(glow, plane, x + dx, lift, z + dz, color, 0.0F);
            EffectTypes.vertex(glow, plane, x + dx, lift, z + dz, color, 0.0F);
        }
        poseStack.popPose();
        if (portal.level().random.nextInt(3) == 0) {
            double angle = portal.level().random.nextDouble() * Mth.TWO_PI;
            Vec3 side = Vec3.directionFromRotation(0.0F, portal.getYRot() + 90.0F).scale(Math.cos(angle) * radius);
            portal.level().addParticle(ParticleTypes.FLAME, portal.getX() + side.x, portal.getY() + RADIUS + Math.sin(angle) * radius,
                    portal.getZ() + side.z, side.x * 0.04, 0.02, side.z * 0.04);
        }
    }

    private static int[] colors(String destination) {
        return switch (destination) {
            case "minecraft:overworld" -> new int[]{0x8FC4FF, 0x3E7A46};
            case "minecraft:the_nether" -> new int[]{0xB03018, 0x2A0806};
            case "minecraft:the_end" -> new int[]{0xDAD79A, 0x140A22};
            default -> new int[]{0x7088D0, 0x101830};
        };
    }

    @Override
    public boolean shouldRender(PortalEntity portal, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(PortalEntity portal) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
