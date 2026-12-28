package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Distende il corpo durante lo scatto in volo, lo inclina in virata e ingrandisce chi pilota una Hulkbuster. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class PlayerPoseRenderer {
    /** Chi ha una trasformazione da annullare a fine disegno. */
    private static final Set<Integer> MODIFIED = new HashSet<>();

    private PlayerPoseRenderer() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeRender(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        float scale = Heroes.scaleOf(player);
        HeroMotion motion = HeroMotion.of(player);
        float boost = motion.boost(event.getPartialTick());
        float hover = motion.hover(event.getPartialTick());
        boolean flying = HeroFlight.isFlying(player) || boost > 0.01F;
        float climb = motion.climb(event.getPartialTick());
        if (scale == 1.0F && !flying && climb <= 0.01F || !MODIFIED.add(player.getId())) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        if (flying) {
            // Da fermi si galleggia piano su e giù
            float time = player.tickCount + event.getPartialTick();
            poseStack.translate(0.0F, 0.06F * hover * Mth.sin(time * 0.09F), 0.0F);
            float roll = motion.roll(event.getPartialTick());
            if (HeroFlight.isUnstable(player)) {
                // Senza le mani il corpo sbanda da una parte all'altra e non si distende mai del tutto
                float half = player.getBbHeight() / 2.0F;
                poseStack.translate(0.0F, half, 0.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(11.0F * Mth.sin(time * 0.23F)));
                poseStack.mulPose(Axis.XP.rotationDegrees(9.0F * Mth.sin(time * 0.31F + 1.0F)));
                poseStack.translate(0.0F, -half, 0.0F);
                boost *= 0.45F;
            }
            layFlat(player, poseStack, event.getPartialTick(), boost, roll);
        }
        if (climb > 0.01F && motion.wall() != null) {
            // Il corpo si gira verso la parete e ci si stende sopra
            float bodyYaw = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
            float turn = Mth.wrapDegrees(motion.wall().toYRot() - bodyYaw) * climb;
            Vec3 towards = Vec3.atLowerCornerOf(motion.wall().getNormal());
            poseStack.translate(towards.x * 0.12 * climb, 0.0, towards.z * 0.12 * climb);
            poseStack.mulPose(Axis.YP.rotationDegrees(-turn));
        }
        poseStack.scale(scale, scale, scale);
    }

    private static void layFlat(Player player, PoseStack poseStack, float partialTick, float weight, float roll) {
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float pitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
        float halfHeight = player.getBbHeight() / 2.0F;
        poseStack.translate(0.0F, halfHeight, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees((90.0F + pitch) * weight));
        poseStack.mulPose(Axis.YP.rotationDegrees(-roll * weight));
        poseStack.mulPose(Axis.YP.rotationDegrees(bodyYaw));
        poseStack.translate(0.0F, -halfHeight, 0.0F);
        if (weight > 0.5F) {
            // Gambe ferme invece dell'animazione di corsa
            player.walkAnimation.setSpeed(0.0F);
        }
    }

    @SubscribeEvent
    public static void afterRender(RenderPlayerEvent.Post event) {
        if (MODIFIED.remove(event.getEntity().getId())) {
            event.getPoseStack().popPose();
        }
    }
}
