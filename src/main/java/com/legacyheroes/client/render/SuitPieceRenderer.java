package com.legacyheroes.client.render;

import com.legacyheroes.entity.SuitPieceEntity;
import com.legacyheroes.item.HeroSuitItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Disegna il vero modello 3D del pezzo mentre vola. */
public class SuitPieceRenderer extends EntityRenderer<SuitPieceEntity> {
    private final HumanoidModel<LivingEntity> neutralPose;

    public SuitPieceRenderer(EntityRendererProvider.Context context) {
        super(context);
        neutralPose = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
    }

    @Override
    public void render(SuitPieceEntity entity, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        ItemStack stack = entity.getPiece();
        if (!(stack.getItem() instanceof HeroSuitItem item)) {
            return;
        }
        EquipmentSlot slot = item.getEquipmentSlot();
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() / 2.0F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees((entity.tickCount + partialTick) * 9.0F));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -modelCenter(slot), 0.0F);
        HumanoidModel<?> armor = IClientItemExtensions.of(stack)
                .getHumanoidArmorModel(Minecraft.getInstance().player, stack, slot, neutralPose);
        RenderType type = RenderType.armorCutoutNoCull(
                ResourceLocation.tryParse(item.getArmorTexture(stack, entity, slot, null)));
        armor.renderToBuffer(poseStack, buffers.getBuffer(type), packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(entity, yaw, partialTick, poseStack, buffers, packedLight);
    }

    /** Altezza del centro del pezzo nel modello, che ha l'asse verticale rovesciato e l'origine al collo. */
    private static float modelCenter(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> -0.25F;
            case CHEST -> 0.4F;
            case LEGS -> 1.0F;
            default -> 1.35F;
        };
    }

    @Override
    public ResourceLocation getTextureLocation(SuitPieceEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
