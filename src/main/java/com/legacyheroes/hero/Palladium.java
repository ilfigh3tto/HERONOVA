package com.legacyheroes.hero;

import com.legacyheroes.suit.SuitPieces;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Il palladio che tiene in vita Tony lo sta anche avvelenando. Solo il nuovo elemento lo guarisce. */
public final class Palladium {
    private static final int INTERVAL = 40;
    private static final float WEARING_MULTIPLIER = 2.0F;
    private static final float SICK = 40.0F;
    private static final float ILL = 70.0F;
    private static final float DYING = 95.0F;

    private Palladium() {
    }

    public static void tick(ServerPlayer player) {
        if (player.tickCount % INTERVAL != 0 || player.isSpectator()) {
            return;
        }
        Profile profile = Profile.of(player);
        float rate = profile.reactor().toxicityPerMinute;
        if (rate == 0.0F || rate < 0.0F && profile.toxicity() <= 0.0F || rate > 0.0F && player.isCreative()) {
            return;
        }
        if (rate > 0.0F && SuitPieces.wornMark(player) != null) {
            rate *= WEARING_MULTIPLIER;
        }
        float before = profile.toxicity();
        profile.setToxicity(before + rate * INTERVAL / 1_200.0F);
        if ((int) before != (int) profile.toxicity()) {
            Profile.broadcast(player);
        }
        warn(player, before, profile.toxicity());
        if (rate > 0.0F) {
            suffer(player, profile.toxicity());
        }
    }

    private static void warn(ServerPlayer player, float before, float now) {
        for (float threshold : new float[]{SICK, ILL, DYING}) {
            if (before < threshold && now >= threshold) {
                player.displayClientMessage(Component.translatable("message.legacyheroes.toxicity", (int) now).withStyle(ChatFormatting.RED), false);
            }
        }
        if (before > 0.0F && now <= 0.0F) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.toxicity_cured").withStyle(ChatFormatting.AQUA), false);
        }
    }

    private static void suffer(ServerPlayer player, float toxicity) {
        if (toxicity >= SICK && player.tickCount % 1_200 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 0, false, false));
        }
        if (toxicity >= ILL) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, false));
        }
        if (toxicity >= DYING && player.tickCount % 200 == 0 && player.getHealth() > 2.0F) {
            // Toglie le forze ma non dà il colpo di grazia
            player.hurt(player.damageSources().wither(), 1.0F);
        }
    }
}
