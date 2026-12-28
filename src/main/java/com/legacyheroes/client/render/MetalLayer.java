package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.ShaderPacks;
import com.legacyheroes.item.HeroSuitItem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/** I riflessi sulle armature: una seconda passata che somma cielo, orizzonte e sole riflessi dalle piastre. */
public class MetalLayer extends GeoRenderLayer<HeroSuitItem> {
    private static final double RANGE = 40.0;
    private static ShaderInstance shader;
    private final RenderType renderType;

    public MetalLayer(GeoRenderer<HeroSuitItem> renderer, ResourceLocation texture) {
        super(renderer);
        renderType = MetalType.create(texture);
    }

    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), LegacyHeroes.id("rendertype_metal_sheen"),
                DefaultVertexFormat.NEW_ENTITY), loaded -> shader = loaded);
    }

    @Override
    public void render(PoseStack poseStack, HeroSuitItem animatable, BakedGeoModel model, RenderType baseType,
                       MultiBufferSource buffers, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        // Gli shader pack hanno già i loro riflessi
        if (shader == null || ShaderPacks.active() || ((HeroSuitRenderer) getRenderer()).isForming()) {
            return;
        }
        Vector3f place = poseStack.last().pose().getTranslation(new Vector3f());
        if (place.lengthSquared() > RANGE * RANGE) {
            return;
        }
        getRenderer().reRender(model, poseStack, buffers, animatable, renderType, buffers.getBuffer(renderType),
                partialTick, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static final class MetalType extends RenderStateShard {
        private MetalType() {
            super("", () -> { }, () -> { });
        }

        private static RenderType create(ResourceLocation texture) {
            return RenderType.create(LegacyHeroes.MOD_ID + ":metal_sheen", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 256, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(new ShaderStateShard(() -> shader))
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }
}
