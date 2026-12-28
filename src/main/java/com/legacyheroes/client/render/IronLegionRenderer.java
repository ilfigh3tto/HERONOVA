package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.entity.IronLegionEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Armatura vuota: il corpo ha una texture trasparente, si vedono solo i pezzi indossati. */
public class IronLegionRenderer extends HumanoidMobRenderer<IronLegionEntity, HumanoidModel<IronLegionEntity>> {
    private static final ResourceLocation EMPTY = LegacyHeroes.id("textures/entity/empty.png");

    public IronLegionRenderer(EntityRendererProvider.Context context) {
        super(context, new HoverModel(context.bakeLayer(ModelLayers.PLAYER)), 0.4F);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(IronLegionEntity entity) {
        return EMPTY;
    }

    /** Sospesa sui propulsori: gambe raccolte e palmi verso il basso. */
    private static class HoverModel extends HumanoidModel<IronLegionEntity> {
        HoverModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(IronLegionEntity entity, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
            super.setupAnim(entity, 0.0F, 0.0F, age, headYaw, headPitch);
            float sway = Mth.sin(age * 0.09F + entity.getId()) * 0.05F;
            rightArm.setRotation(0.12F + sway, 0.0F, 0.42F);
            leftArm.setRotation(0.12F - sway, 0.0F, -0.42F);
            rightLeg.setRotation(-0.28F + sway, 0.0F, 0.06F);
            leftLeg.setRotation(0.1F - sway, 0.0F, -0.06F);
        }
    }
}
