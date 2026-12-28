package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.item.HeroSuitItem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/** Somma la glowmask al modello a piena luminosità, come gli occhi dell'Enderman. */
public class GlowLayer extends GeoRenderLayer<HeroSuitItem> {
    private final RenderType renderType;

    public GlowLayer(GeoRenderer<HeroSuitItem> renderer, ResourceLocation glowmask) {
        super(renderer);
        renderType = GlowType.create(glowmask);
    }

    @Override
    public void render(PoseStack poseStack, HeroSuitItem animatable, BakedGeoModel model, RenderType baseType,
                       MultiBufferSource buffers, VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        if (((HeroSuitRenderer) getRenderer()).isForming()) {
            return;
        }
        getRenderer().reRender(model, poseStack, buffers, animatable, renderType, buffers.getBuffer(renderType),
                partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Come RenderType.eyes, ma con lo scostamento di profondità delle armature: senza, resterebbe nascosto sotto. */
    private static final class GlowType extends RenderStateShard {
        private GlowType() {
            super("", () -> { }, () -> { });
        }

        private static RenderType create(ResourceLocation glowmask) {
            return RenderType.create(LegacyHeroes.MOD_ID + ":glow", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 256, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new TextureStateShard(glowmask, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }
}
