package com.legacyheroes.client.render;

import com.legacyheroes.entity.BoulderEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.data.ModelData;

/** Un ammasso di blocchi strappati dal terreno, che rotola nell'aria. */
public class BoulderRenderer extends EntityRenderer<BoulderEntity> {
    private static final float[][] PIECES = {
            {0.0F, 0.0F, 0.0F, 1.1F}, {0.45F, 0.2F, 0.1F, 0.7F}, {-0.4F, -0.15F, 0.25F, 0.75F}, {0.1F, 0.45F, -0.2F, 0.7F},
            {-0.1F, -0.4F, -0.3F, 0.65F}, {0.2F, -0.2F, 0.45F, 0.6F}, {-0.35F, 0.3F, -0.25F, 0.6F}};

    public BoulderRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.7F;
    }

    @Override
    public void render(BoulderEntity boulder, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float time = boulder.tickCount + partialTick;
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.7F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(time * 17.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(time * 6.0F));
        for (int i = 0; i < PIECES.length; i++) {
            float[] piece = PIECES[i];
            poseStack.pushPose();
            poseStack.translate(piece[0], piece[1], piece[2]);
            poseStack.mulPose(Axis.YP.rotationDegrees(i * 37.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(i * 23.0F));
            poseStack.scale(piece[3], piece[3], piece[3]);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(boulder.block(), poseStack, buffers, packedLight,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();
        }
        poseStack.popPose();
        super.render(boulder, yaw, partialTick, poseStack, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(BoulderEntity boulder) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
