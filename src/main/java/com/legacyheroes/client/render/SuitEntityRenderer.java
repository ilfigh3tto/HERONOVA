package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.entity.SuitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** L'armatura vuota: in piedi è una statua vigile, in volo si distende come se avesse un pilota. */
public class SuitEntityRenderer extends HumanoidMobRenderer<SuitEntity, HumanoidModel<SuitEntity>> {
    private static final ResourceLocation EMPTY = LegacyHeroes.id("textures/entity/empty.png");

    public SuitEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new SentryModel(context.bakeLayer(ModelLayers.PLAYER)), 0.4F);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    @Override
    protected void scale(SuitEntity suit, PoseStack poseStack, float partialTick) {
        float scale = 0.9375F * (suit.mark() == null ? 1.0F : suit.mark().scale());
        poseStack.scale(scale, scale, scale);
    }

    @Override
    protected void setupRotations(SuitEntity suit, PoseStack poseStack, float age, float bodyYaw, float partialTick) {
        super.setupRotations(suit, poseStack, age, bodyYaw, partialTick);
        if (suit.isAirborne()) {
            // Più va veloce, più si distende
            float speed = Mth.clamp((float) suit.getDeltaMovement().horizontalDistance() * 1.6F, 0.0F, 1.0F);
            poseStack.translate(0.0F, 0.95F, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-78.0F * speed));
            poseStack.translate(0.0F, -0.95F, 0.0F);
        }
    }

    /** Il nome si vede solo guardandola da vicino. */
    @Override
    protected boolean shouldShowName(SuitEntity suit) {
        return super.shouldShowName(suit) && suit == entityRenderDispatcher.crosshairPickEntity;
    }

    @Override
    public ResourceLocation getTextureLocation(SuitEntity entity) {
        return EMPTY;
    }

    private static final class SentryModel extends HumanoidModel<SuitEntity> {
        private SentryModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(SuitEntity suit, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
            super.setupAnim(suit, 0.0F, 0.0F, age, suit.isOpen() ? 0.0F : headYaw, suit.isOpen() ? 0.0F : headPitch);
            float sway = Mth.sin(age * 0.09F + suit.getId()) * 0.04F;
            if (suit.isAirborne()) {
                float speed = Mth.clamp((float) suit.getDeltaMovement().horizontalDistance() * 1.6F, 0.0F, 1.0F);
                rightArm.setRotation(0.12F + sway, 0.0F, Mth.lerp(speed, 0.42F, 0.16F));
                leftArm.setRotation(0.12F - sway, 0.0F, -Mth.lerp(speed, 0.42F, 0.16F));
                rightLeg.setRotation(Mth.lerp(speed, -0.28F, 0.05F) + sway, 0.0F, 0.05F);
                leftLeg.setRotation(Mth.lerp(speed, 0.1F, 0.02F) - sway, 0.0F, -0.05F);
                head.xRot = Mth.lerp(speed, head.xRot, -0.9F);
                if (suit.getTarget() != null) {
                    rightArm.setRotation(-Mth.HALF_PI + head.xRot, head.yRot, 0.0F);
                }
            } else {
                rightArm.setRotation(0.0F, 0.0F, 0.09F);
                leftArm.setRotation(0.0F, 0.0F, -0.09F);
                rightLeg.setRotation(0.0F, 0.0F, 0.05F);
                leftLeg.setRotation(0.0F, 0.0F, -0.05F);
            }
        }
    }
}
