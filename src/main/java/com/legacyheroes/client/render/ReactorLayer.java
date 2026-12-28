package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.ClientState;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.network.ProfilePacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;

/** Il reattore Arc nel petto di chi se l'è impiantato, visibile quando non indossa una corazza. */
public class ReactorLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final Map<Reactor, RenderType> TYPES = new EnumMap<>(Reactor.class);

    static {
        for (Reactor reactor : Reactor.values()) {
            TYPES.put(reactor, RenderType.entityTranslucentEmissive(LegacyHeroes.id("textures/entity/chest_" + reactor.name().toLowerCase(Locale.ROOT) + ".png")));
        }
    }

    public ReactorLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, AbstractClientPlayer player, float limbSwing, float limbAmount,
                       float partialTick, float age, float headYaw, float headPitch) {
        ProfilePacket profile = ClientState.profile(player);
        if (!profile.reactor().isInstalled() || player.isInvisible() || player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem) {
            return;
        }
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(0.0F, 0.2F, -0.1445F);
        // Con l'avvelenamento la luce comincia a mancare
        float failing = profile.toxicity() / 100.0F;
        float flicker = 1.0F - 0.5F * failing * (0.5F + 0.5F * Mth.sin(age * 0.9F) * Mth.sin(age * 0.37F));
        int bright = Math.round(255.0F * flicker);
        float half = 0.105F;
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer consumer = buffers.getBuffer(TYPES.get(profile.reactor()));
        corner(consumer, pose, -half, -half, 0.0F, 0.0F, bright);
        corner(consumer, pose, half, -half, 1.0F, 0.0F, bright);
        corner(consumer, pose, half, half, 1.0F, 1.0F, bright);
        corner(consumer, pose, -half, half, 0.0F, 1.0F, bright);
        poseStack.popPose();
    }

    private static void corner(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int bright) {
        consumer.vertex(pose.pose(), x, y, 0.0F).color(bright, bright, bright, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(pose.normal(), 0.0F, 0.0F, -1.0F).endVertex();
    }
}
