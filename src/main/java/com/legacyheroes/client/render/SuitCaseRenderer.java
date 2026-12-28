package com.legacyheroes.client.render;

import com.legacyheroes.block.SuitCaseBlock;
import com.legacyheroes.block.SuitCaseBlockEntity;
import com.legacyheroes.client.anim.AssemblyAnimations;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.BodyPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;

/** Dentro la teca: l'armatura illuminata dal basso e lo sportello di vetro che scorre quando esce o rientra. */
public class SuitCaseRenderer implements BlockEntityRenderer<SuitCaseBlockEntity> {
    private static final int LIGHT = 0x8FE6FF;
    private final HumanoidModel<LivingEntity> pose;

    public SuitCaseRenderer(BlockEntityRendererProvider.Context context) {
        pose = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER));
        pose.young = false;
        pose.rightArm.zRot = 0.1F;
        pose.leftArm.zRot = -0.1F;
    }

    @Override
    public void render(SuitCaseBlockEntity suitCase, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        BlockState state = suitCase.getBlockState();
        if (!state.is(ModBlocks.SUIT_CASE.get())) {
            return;
        }
        float time = suitCase.getLevel().getGameTime() % 24_000L + partialTick;
        float door = HeroMotion.smooth(Mth.lerp(partialTick, suitCase.doorOld, suitCase.door));
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.getValue(SuitCaseBlock.FACING).toYRot()));
        Matrix4f matrix = poseStack.last().pose();

        // Fari alla base e in cima, e un alone sul fondo
        VertexConsumer glow = EffectTypes.glow(buffers);
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.07F);
        EffectTypes.ring(glow, matrix, 0.195F, 0.3F, 0.05F, LIGHT, 0.75F * pulse);
        EffectTypes.disc(glow, matrix, 0.19F, 0.42F, LIGHT, 0.35F * pulse);
        EffectTypes.disc(glow, matrix, 1.83F, 0.4F, 0xFFFFFF, 0.5F * pulse);
        cone(glow, matrix, pulse);

        Mark mark = suitCase.isPresent() && !AssemblyAnimations.isExpectedAt(suitCase.getBlockPos()) ? Marks.get(suitCase.mark()) : null;
        LocalPlayer viewer = Minecraft.getInstance().player;
        if (mark != null && viewer != null) {
            float scale = 0.79F / mark.scale();
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.19F, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.scale(-scale, -scale, scale);
            poseStack.translate(0.0F, -1.501F, 0.0F);
            for (BodyPart part : BodyPart.values()) {
                ItemStack stack = new ItemStack(ModItems.markPiece(mark, SuitFabricatorRenderer.typeOf(part.slot)));
                if (IClientItemExtensions.of(stack).getHumanoidArmorModel(viewer, stack, part.slot, pose) instanceof HeroSuitRenderer renderer) {
                    renderer.renderPart(poseStack, buffers, LightTexture.pack(14, 14), part, viewer, stack, pose);
                }
            }
            poseStack.popPose();
        }

        // Il vetro davanti: sale nel tettuccio quando si apre
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        float bottom = 0.18F + 1.6F * door;
        float front = 0.455F;
        glass(veil, matrix, -0.42F, 0.42F, bottom, 1.83F, front, 0xBFE8F5, 0.16F);
        glass(veil, matrix, -0.36F, -0.2F, bottom, 1.83F, front + 0.002F, 0xFFFFFF, 0.13F);
        glass(veil, matrix, -0.15F, -0.1F, bottom, 1.83F, front + 0.002F, 0xFFFFFF, 0.13F);
        if (door > 0.0F && door < 1.0F) {
            glass(glow, matrix, -0.42F, 0.42F, bottom, bottom + 0.03F, front + 0.004F, LIGHT, 0.9F);
        }
        poseStack.popPose();
    }

    private static void cone(VertexConsumer consumer, Matrix4f matrix, float pulse) {
        for (int i = 0; i < 12; i++) {
            float from = Mth.TWO_PI * i / 12.0F;
            float to = Mth.TWO_PI * (i + 1) / 12.0F;
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * 0.14F, 1.82F, Mth.sin(from) * 0.14F, 0xDFF6FF, 0.28F * pulse);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * 0.14F, 1.82F, Mth.sin(to) * 0.14F, 0xDFF6FF, 0.28F * pulse);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * 0.4F, 0.3F, Mth.sin(to) * 0.4F, 0xDFF6FF, 0.0F);
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * 0.4F, 0.3F, Mth.sin(from) * 0.4F, 0xDFF6FF, 0.0F);
        }
    }

    private static void glass(VertexConsumer consumer, Matrix4f matrix, float left, float right, float bottom, float top, float z, int color, float alpha) {
        EffectTypes.vertex(consumer, matrix, left, bottom, z, color, alpha);
        EffectTypes.vertex(consumer, matrix, right, bottom, z, color, alpha);
        EffectTypes.vertex(consumer, matrix, right, top, z, color, alpha * 1.5F);
        EffectTypes.vertex(consumer, matrix, left, top, z, color, alpha * 1.5F);
    }
}
