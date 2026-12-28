package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.IronManHero;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Distende il corpo durante lo scatto in volo e ingrandisce chi pilota una Hulkbuster. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class PlayerPoseRenderer {
    private static final float HEAD_PITCH = -55.0F;
    /** Inclinazioni originali della testa {xRot, xRotO}, da ripristinare a fine disegno. */
    private static final Map<Integer, float[]> MODIFIED = new HashMap<>();

    private PlayerPoseRenderer() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeRender(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        float scale = IronManHero.scaleOf(player);
        boolean boosting = HeroFlight.isBoosting(player);
        if (scale == 1.0F && !boosting || MODIFIED.containsKey(player.getId())) {
            return;
        }
        MODIFIED.put(player.getId(), new float[]{player.getXRot(), player.xRotO});
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        if (boosting) {
            layFlat(player, poseStack, event.getPartialTick());
        }
        poseStack.scale(scale, scale, scale);
    }

    private static void layFlat(Player player, PoseStack poseStack, float partialTick) {
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float pitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
        float halfHeight = player.getBbHeight() / 2.0F;
        poseStack.translate(0.0F, halfHeight, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F + pitch));
        poseStack.mulPose(Axis.YP.rotationDegrees(bodyYaw));
        poseStack.translate(0.0F, -halfHeight, 0.0F);
        player.setXRot(HEAD_PITCH);
        player.xRotO = HEAD_PITCH;
        // Gambe ferme invece dell'animazione di corsa
        player.walkAnimation.setSpeed(0.0F);
    }

    @SubscribeEvent
    public static void afterRender(RenderPlayerEvent.Post event) {
        float[] saved = MODIFIED.remove(event.getEntity().getId());
        if (saved != null) {
            event.getEntity().setXRot(saved[0]);
            event.getEntity().xRotO = saved[1];
            event.getPoseStack().popPose();
        }
    }
}
