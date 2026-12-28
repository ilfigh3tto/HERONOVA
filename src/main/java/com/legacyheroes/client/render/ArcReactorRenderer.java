package com.legacyheroes.client.render;

import com.legacyheroes.block.ArcReactorBlock;
import com.legacyheroes.block.ArcReactorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Il nucleo del reattore: quando è acceso, anelli di plasma ruotano attorno a un cuore che pulsa. */
public class ArcReactorRenderer implements BlockEntityRenderer<ArcReactorBlockEntity> {
    private static final int PLASMA = 0x4FCBFF;
    private static final int CORE = 0xE8FCFF;

    public ArcReactorRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(ArcReactorBlockEntity reactor, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        if (!reactor.getBlockState().getValue(ArcReactorBlock.LIT)) {
            return;
        }
        float time = reactor.getLevel().getGameTime() % 24_000L + partialTick;
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.18F);
        VertexConsumer consumer = buffers.getBuffer(EffectTypes.GLOW);
        Matrix4f center = new Matrix4f(poseStack.last().pose()).translate(0.5F, 1.36F + 0.03F * Mth.sin(time * 0.07F), 0.5F);

        // Anelli giroscopici: ognuno gira su un asse diverso
        for (int i = 0; i < 3; i++) {
            Matrix4f ring = new Matrix4f(center).rotateY(time * 0.05F * (i + 1)).rotateX(0.5F + i * 1.05F + time * 0.02F);
            EffectTypes.ring(consumer, ring, 0.0F, 0.34F - i * 0.07F, 0.035F, PLASMA, 0.75F);
            EffectTypes.disc(consumer, new Matrix4f(ring).translate(0.34F - i * 0.07F, 0.0F, 0.0F), 0.0F, 0.09F, CORE, 0.9F);
        }
        for (int i = 0; i < 3; i++) {
            EffectTypes.disc(consumer, new Matrix4f(center).rotateX(i * Mth.PI / 3.0F).rotateZ(i * Mth.PI / 3.0F), 0.0F,
                    0.20F + 0.05F * pulse, CORE, 0.75F);
        }
        // Il fascio che sale dal reattore e le onde che scorrono sul coperchio
        Matrix4f lid = new Matrix4f(poseStack.last().pose()).translate(0.5F, 0.945F, 0.5F);
        for (int i = 0; i < 3; i++) {
            float wave = (time * 0.025F + i / 3.0F) % 1.0F;
            EffectTypes.ring(consumer, lid, 0.004F * i, 0.08F + 0.36F * wave, 0.05F, PLASMA, 0.8F * (1.0F - wave));
        }
        for (int i = 0; i < 12; i++) {
            float from = Mth.TWO_PI * i / 12.0F + time * 0.04F;
            float to = from + Mth.TWO_PI / 12.0F;
            EffectTypes.vertex(consumer, lid, Mth.cos(from) * 0.2F, 0.0F, Mth.sin(from) * 0.2F, PLASMA, 0.45F);
            EffectTypes.vertex(consumer, lid, Mth.cos(to) * 0.2F, 0.0F, Mth.sin(to) * 0.2F, PLASMA, 0.45F);
            EffectTypes.vertex(consumer, lid, Mth.cos(to) * 0.1F, 0.55F, Mth.sin(to) * 0.1F, PLASMA, 0.0F);
            EffectTypes.vertex(consumer, lid, Mth.cos(from) * 0.1F, 0.55F, Mth.sin(from) * 0.1F, PLASMA, 0.0F);
        }
    }
}
