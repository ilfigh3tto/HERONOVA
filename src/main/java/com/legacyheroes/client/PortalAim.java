package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.render.EffectRenderer;
import com.legacyheroes.client.render.EffectTypes;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.network.PortalThrowPacket;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Tenendo premuto Maiusc, Doctor Strange sceglie contro chi scagliare il portale: la rotella cambia bersaglio. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class PortalAim {
    private static final double RANGE = 48.0;
    private static final Ability THROW = new Ability("portal_throw", 80, 0, player -> false);
    private static List<LivingEntity> candidates = List.of();
    private static int target;
    private static float shown;

    private PortalAim() {
    }

    static void tick(LocalPlayer player, Hero hero) {
        boolean aiming = hero == Heroes.DOCTOR_STRANGE && player.isShiftKeyDown() && Minecraft.getInstance().screen == null && !SpellCombo.isActive();
        candidates = aiming ? around(player) : List.of();
        if (candidates.isEmpty()) {
            target = 0;
            shown = 0.0F;
        } else {
            if (candidates.stream().noneMatch(entity -> entity.getId() == target)) {
                target = candidates.get(0).getId();
            }
            shown = Math.min(1.0F, shown + 0.25F);
        }
    }

    /** Chi si vede davanti a sé, dal più vicino al mirino. */
    private static List<LivingEntity> around(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RANGE), entity -> entity != player && entity.isAlive()
                        && !entity.isInvisible() && !(entity instanceof ArmorStand) && !entity.isSpectator()
                        && entity.getBoundingBox().getCenter().subtract(eye).normalize().dot(look) > 0.35 && player.hasLineOfSight(entity))
                .stream().sorted(Comparator.comparingDouble(entity -> -entity.getBoundingBox().getCenter().subtract(eye).normalize().dot(look))).toList();
    }

    public static LivingEntity target() {
        return candidates.stream().filter(entity -> entity.getId() == target).findFirst().orElse(null);
    }

    /** Maiusc + V: true se il tasto è servito a scagliare il portale. */
    static boolean launch() {
        LivingEntity entity = target();
        if (entity == null) {
            return false;
        }
        if (ClientState.cooldownTicksLeft(THROW) <= 0.0F) {
            ModNetwork.CHANNEL.sendToServer(new PortalThrowPacket(entity.getId()));
        }
        return true;
    }

    /** I bersagli si scorrono da sinistra a destra, com'è naturale guardandoli. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (candidates.isEmpty() || player == null || event.getScrollDelta() == 0.0) {
            return;
        }
        List<LivingEntity> ordered = candidates.stream().sorted(Comparator.comparingDouble(entity -> bearing(player, entity))).toList();
        int index = 0;
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId() == target) {
                index = i;
            }
        }
        target = ordered.get(Math.floorMod(index + (event.getScrollDelta() > 0.0 ? 1 : -1), ordered.size())).getId();
        player.playSound(SoundEvents.AMETHYST_BLOCK_HIT, 0.5F, 1.6F);
        event.setCanceled(true);
    }

    private static float bearing(LocalPlayer player, LivingEntity entity) {
        Vec3 offset = entity.position().subtract(player.position());
        return Mth.wrapDegrees((float) (Mth.atan2(-offset.x, offset.z) * Mth.RAD_TO_DEG) - player.getYRot());
    }

    /** Il cerchio attorno a chi sta per essere spedito via. */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        LivingEntity entity = target();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || entity == null) {
            return;
        }
        EffectRenderer.reticle(event, EffectTypes.BUFFERS, entity, shown);
    }

    /** Il nome del bersaglio e i tasti, sotto il mirino. */
    public static void draw(GuiGraphics graphics, Font font, int centerX, int y) {
        LivingEntity entity = target();
        if (entity == null) {
            return;
        }
        Component name = Component.translatable("hud.legacyheroes.portal_target", entity.getDisplayName());
        int width = font.width(name) + 14;
        graphics.fill(centerX - width / 2, y, centerX + width / 2, y + 13, 0xC0140A06);
        graphics.fill(centerX - width / 2, y + 12, centerX - width / 2 + Math.round(width * entity.getHealth() / Math.max(1.0F, entity.getMaxHealth())), y + 13, 0xFFFF9A2E);
        graphics.drawCenteredString(font, name, centerX, y + 2, 0xFFFFD9A0);
        graphics.drawCenteredString(font, Component.translatable("hud.legacyheroes.portal_keys", Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage(),
                ModKeys.ABILITIES.get(AbilityKey.V).getTranslatedKeyMessage()), centerX, y + 16, 0xFFB8A890);
    }
}
