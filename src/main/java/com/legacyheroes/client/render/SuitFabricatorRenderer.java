package com.legacyheroes.client.render;

import com.legacyheroes.block.SuitFabricatorBlockEntity;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.BodyPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;

/** Sopra il fabbricatore gira l'ologramma dell'ultima armatura; quando se ne costruisce una, i laser la stampano dal basso. */
public class SuitFabricatorRenderer implements BlockEntityRenderer<SuitFabricatorBlockEntity> {
    private static final int HOLOGRAM = 0x4FCBFF;
    private static final int LASER = 0xFFB040;
    private static final int DEFAULT_MARK = 3;
    private static final float SCALE = 0.56F;
    private static final float FEET = 1.12F;
    private final HumanoidModel<LivingEntity> pose;

    public SuitFabricatorRenderer(BlockEntityRendererProvider.Context context) {
        pose = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER));
        pose.young = false;
        pose.rightArm.zRot = 0.2F;
        pose.leftArm.zRot = -0.2F;
    }

    @Override
    public void render(SuitFabricatorBlockEntity fabricator, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        LocalPlayer viewer = Minecraft.getInstance().player;
        Mark mark = Marks.get(fabricator.displayedMark() == 0 ? DEFAULT_MARK : fabricator.displayedMark());
        if (viewer == null || mark == null) {
            return;
        }
        float time = fabricator.getLevel().getGameTime() % 24_000L + partialTick;
        float progress = fabricator.buildProgress(partialTick);
        float height = SCALE / Math.max(1.0F, mark.scale() * 0.75F);

        poseStack.pushPose();
        poseStack.translate(0.5F, FEET, 0.5F);
        VertexConsumer glow = buffers.getBuffer(EffectTypes.GLOW);
        Matrix4f floor = poseStack.last().pose();
        EffectTypes.disc(glow, floor, -0.1F, 0.5F, HOLOGRAM, 0.35F);
        EffectTypes.ring(glow, floor, -0.09F, 0.42F, 0.03F, HOLOGRAM, 0.7F);
        projector(glow, floor, time);
        if (progress > 0.0F && progress < 1.0F) {
            lasers(glow, floor, time, progress);
        }

        poseStack.mulPose(Axis.YP.rotation(time * (progress > 0.0F && progress < 1.0F ? 0.09F : 0.03F)));
        poseStack.scale(-height, -height, height);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        for (BodyPart part : BodyPart.values()) {
            ItemStack stack = new ItemStack(ModItems.markPiece(mark, typeOf(part.slot)));
            if (IClientItemExtensions.of(stack).getHumanoidArmorModel(viewer, stack, part.slot, pose) instanceof HeroSuitRenderer renderer) {
                renderer.renderHologram(poseStack, part, viewer, stack, pose, progress, HOLOGRAM);
            }
        }
        poseStack.popPose();
    }

    private static ArmorItem.Type typeOf(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> ArmorItem.Type.HELMET;
            case CHEST -> ArmorItem.Type.CHESTPLATE;
            case LEGS -> ArmorItem.Type.LEGGINGS;
            default -> ArmorItem.Type.BOOTS;
        };
    }

    /** Il cono di luce da cui nasce l'ologramma. */
    private static void projector(VertexConsumer consumer, Matrix4f matrix, float time) {
        float flicker = 0.12F + 0.03F * Mth.sin(time * 1.3F);
        for (int i = 0; i < 16; i++) {
            float from = Mth.TWO_PI * i / 16.0F;
            float to = Mth.TWO_PI * (i + 1) / 16.0F;
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * 0.12F, -0.1F, Mth.sin(from) * 0.12F, HOLOGRAM, flicker * 2.5F);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * 0.12F, -0.1F, Mth.sin(to) * 0.12F, HOLOGRAM, flicker * 2.5F);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * 0.5F, 1.1F, Mth.sin(to) * 0.5F, HOLOGRAM, 0.0F);
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * 0.5F, 1.1F, Mth.sin(from) * 0.5F, HOLOGRAM, 0.0F);
        }
    }

    /** Quattro laser che convergono sullo strato in costruzione. */
    private static void lasers(VertexConsumer consumer, Matrix4f matrix, float time, float progress) {
        float layer = progress * 2.1F * SCALE;
        EffectTypes.ring(consumer, matrix, layer, 0.3F, 0.02F, LASER, 0.9F);
        for (int i = 0; i < 4; i++) {
            float corner = Mth.HALF_PI * i + Mth.PI / 4.0F;
            float target = time * 0.6F + i * 1.7F;
            float x = Mth.cos(target) * 0.16F;
            float z = Mth.sin(target * 1.3F) * 0.12F;
            float startX = Mth.cos(corner) * 0.62F;
            float startZ = Mth.sin(corner) * 0.62F;
            float width = 0.012F;
            for (int turn = 0; turn < 2; turn++) {
                float dx = turn == 0 ? width : 0.0F;
                float dy = turn == 0 ? 0.0F : width;
                EffectTypes.vertex(consumer, matrix, startX - dx, -0.1F - dy, startZ - dx, LASER, 0.2F);
                EffectTypes.vertex(consumer, matrix, startX + dx, -0.1F + dy, startZ + dx, LASER, 0.2F);
                EffectTypes.vertex(consumer, matrix, x + dx, layer + dy, z + dx, LASER, 1.0F);
                EffectTypes.vertex(consumer, matrix, x - dx, layer - dy, z - dx, LASER, 1.0F);
            }
            EffectTypes.disc(consumer, new Matrix4f(matrix).translate(x, layer, z), 0.0F, 0.08F, 0xFFF2D0, 0.9F);
        }
    }
}
