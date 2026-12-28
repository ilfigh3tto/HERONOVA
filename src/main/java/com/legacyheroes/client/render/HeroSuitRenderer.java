package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.item.SuitData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/**
 * Carica geo/item/armor/(modello).geo.json, textures/item/armor/(modello).png
 * e animations/item/armor/(animazione).animation.json.
 * I pixel presenti in (modello)_glowmask.png brillano al buio.
 */
public class HeroSuitRenderer extends GeoArmorRenderer<HeroSuitItem> {
    /** Diverso da null solo mentre si disegna il braccio in prima persona. */
    private HumanoidArm onlyArm;

    public HeroSuitRenderer(String modelId, String animationId) {
        super(new DefaultedItemGeoModel<HeroSuitItem>(LegacyHeroes.id("armor/" + modelId))
                .withAltAnimations(LegacyHeroes.id("armor/" + animationId)));
        addRenderLayer(new GlowLayer(this, LegacyHeroes.id("textures/item/armor/" + modelId + "_glowmask.png")));
    }

    /** Con l'occultamento attivo sparisce anche l'armatura, non solo il corpo. */
    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        boolean cloaked = currentEntity instanceof LivingEntity living && living.isInvisible()
                && SuitData.isCloaked(living.getItemBySlot(EquipmentSlot.CHEST));
        if (!cloaked) {
            super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        }
    }

    public void renderFirstPersonArm(PoseStack poseStack, MultiBufferSource buffers, int packedLight, HumanoidArm arm,
                                     LivingEntity entity, ItemStack chestplate, HumanoidModel<?> playerModel) {
        onlyArm = arm;
        try {
            prepForRender(entity, chestplate, EquipmentSlot.CHEST, playerModel);
            RenderType type = RenderType.armorCutoutNoCull(getTextureLocation(getAnimatable()));
            renderToBuffer(poseStack, buffers.getBuffer(type), packedLight, OverlayTexture.NO_OVERLAY,
                    1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            onlyArm = null;
        }
    }

    @Override
    protected void applyBoneVisibilityBySlot(EquipmentSlot slot) {
        super.applyBoneVisibilityBySlot(slot);
        if (onlyArm != null) {
            setBoneVisible(body, false);
            setBoneVisible(rightArm, onlyArm == HumanoidArm.RIGHT);
            setBoneVisible(leftArm, onlyArm == HumanoidArm.LEFT);
        }
    }
}
