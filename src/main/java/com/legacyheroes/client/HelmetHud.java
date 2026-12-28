package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.BodyPart;
import com.legacyheroes.suit.SuitParts;
import com.legacyheroes.suit.SuitPieces;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** L'interfaccia che si vede da dentro il casco. Con la visiera aperta o in terza persona resta solo il riquadro dell'energia. */
public class HelmetHud implements IGuiOverlay {
    private static final ResourceLocation OUTER_RING = LegacyHeroes.id("textures/gui/hud/ring_outer.png");
    private static final ResourceLocation INNER_RING = LegacyHeroes.id("textures/gui/hud/ring_inner.png");
    private static final ResourceLocation FRAME = LegacyHeroes.id("textures/gui/hud/frame.png");
    private static final ResourceLocation EYE_SLIT = LegacyHeroes.id("textures/gui/hud/eye_slit.png");
    private static final int RING_SIZE = 128;
    private static final int TEXT = 0xFFDDF4FF;
    private static final int WARNING = 0xFFFF5A4A;
    private static final int PANEL = 0x90071019;
    private static final int SHADOW = 0x04121C;
    private static final int GAUGE_SEGMENTS = 30;
    private static final float LOW_ENERGY = 0.15F;
    private static final double SCAN_RANGE = 32.0;
    private static final String[] COMPASS = {"south", "west", "north", "east"};

    private List<Mob> threats = List.of();
    private long lastScan = -1;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || minecraft.options.renderDebug || player.isSpectator()) {
            return;
        }
        Mark mark = SuitPieces.wornMark(player);
        if (mark == null || !SuitParts.has(player, BodyPart.HELMET)) {
            // L'interfaccia vive nell'elmo: finché non arriva non si vede nulla
            return;
        }
        int accent = Heroes.IRON_MAN.hudColor(player);
        boolean insideHelmet = minecraft.options.getCameraType().isFirstPerson()
                && !SuitData.isVisorOpen(player.getItemBySlot(EquipmentSlot.HEAD));

        RenderSystem.enableBlend();
        if (insideHelmet && mark.hasHud()) {
            scan(player);
            drawTexture(graphics, FRAME, 0, 0, screenWidth, screenHeight, accent, 0.5F);
            drawRings(graphics, player, partialTick, screenWidth / 2, screenHeight / 2, accent);
            drawCompass(graphics, minecraft.font, player, partialTick, screenWidth / 2, accent);
            drawTapes(graphics, minecraft.font, player, screenWidth / 2, screenHeight / 2, accent);
            drawTarget(graphics, minecraft, screenWidth / 2, screenHeight / 2, accent);
            drawThreats(graphics, minecraft.font, player, partialTick, screenWidth, screenHeight, accent);
        } else if (insideHelmet) {
            // La Mark I non ha elettronica: si guarda da una fessura
            drawTexture(graphics, EYE_SLIT, 0, 0, screenWidth, screenHeight, 0xFFFFFF, 0.85F);
        }
        drawStatus(graphics, minecraft.font, player, mark, accent);
        drawWarnings(graphics, minecraft.font, player, screenWidth / 2, screenHeight);
        RenderSystem.disableBlend();
    }

    private static void drawTexture(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width, int height,
                                    int color, float alpha) {
        graphics.setColor(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, alpha);
        graphics.blit(texture, x, y, width, height, 0.0F, 0.0F, 256, 256, 256, 256);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------ Centro

    private static void drawRings(GuiGraphics graphics, LocalPlayer player, float partialTick, int centerX, int centerY, int accent) {
        float time = player.tickCount + partialTick;
        float speed = HeroFlight.isBoosting(player) ? 3.0F : 0.6F;
        // Un'ombra spostata di un pixel stacca gli anelli dal cielo
        drawRing(graphics, OUTER_RING, centerX + 1, centerY + 1, time * speed, SHADOW, 0.45F);
        drawRing(graphics, INNER_RING, centerX + 1, centerY + 1, -time * 1.1F, SHADOW, 0.45F);
        drawRing(graphics, OUTER_RING, centerX, centerY, time * speed, accent, 0.6F);
        drawRing(graphics, INNER_RING, centerX, centerY, -time * 1.1F, accent, 0.7F);

        // Orizzonte artificiale: scorre con l'inclinazione dello sguardo
        if (HeroFlight.isFlying(player)) {
            float pitch = player.getViewXRot(partialTick);
            for (int line = -60; line <= 60; line += 20) {
                int y = centerY + Math.round((line - pitch) * 1.2F);
                if (Math.abs(y - centerY) < 52) {
                    int half = line == 0 ? 26 : 12;
                    int color = (line == 0 ? 0xB0000000 : 0x60000000) | accent;
                    graphics.fill(centerX - 34 - half, y, centerX - 34, y + 1, color);
                    graphics.fill(centerX + 34, y, centerX + 34 + half, y + 1, color);
                }
            }
        }
    }

    private static void drawRing(GuiGraphics graphics, ResourceLocation texture, int x, int y, float degrees, int accent, float alpha) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        drawTexture(graphics, texture, -RING_SIZE / 2, -RING_SIZE / 2, RING_SIZE, RING_SIZE, accent, alpha);
        graphics.pose().popPose();
    }

    private static void drawCompass(GuiGraphics graphics, Font font, LocalPlayer player, float partialTick, int centerX, int accent) {
        float yaw = Mth.positiveModulo(player.getViewYRot(partialTick), 360.0F);
        int top = 8;
        graphics.fill(centerX - 90, top - 4, centerX + 90, top + 12, PANEL);
        graphics.fill(centerX - 16, top + 12, centerX + 16, top + 27, PANEL);
        for (int degrees = 0; degrees < 360; degrees += 15) {
            float offset = Mth.wrapDegrees(degrees - yaw);
            if (Math.abs(offset) > 60.0F) {
                continue;
            }
            int x = centerX + Math.round(offset * 1.4F);
            int alpha = (int) (255 * (1.0F - Math.abs(offset) / 70.0F)) << 24;
            if (degrees % 90 == 0) {
                String label = I18n.get("hud.legacyheroes." + COMPASS[degrees / 90]);
                graphics.drawCenteredString(font, label, x, top, alpha | 0xFFFFFF);
            } else {
                graphics.fill(x, top + 2, x + 1, top + (degrees % 45 == 0 ? 8 : 5), alpha | accent);
            }
        }
        graphics.fill(centerX - 86, top + 11, centerX + 86, top + 12, 0x70000000 | accent);
        graphics.fill(centerX - 1, top + 12, centerX + 1, top + 15, 0xFF000000 | accent);
        int heading = Math.round(Mth.positiveModulo(yaw + 180.0F, 360.0F));
        graphics.drawCenteredString(font, String.format("%03d°", heading % 360), centerX, top + 17, 0xFF000000 | accent);
    }

    /** Velocità a sinistra e quota a destra del mirino. */
    private static void drawTapes(GuiGraphics graphics, Font font, LocalPlayer player, int centerX, int centerY, int accent) {
        Vec3 motion = player.position().subtract(player.xo, player.yo, player.zo);
        int speed = (int) Math.round(motion.length() * 20.0 * 3.6);
        int color = 0xFF000000 | accent;
        String speedText = speed + " km/h";
        graphics.fill(centerX - 75 - font.width(speedText), centerY - 7, centerX - 69, centerY + 7, PANEL);
        graphics.fill(centerX + 69, centerY - 15, centerX + 118, centerY + 15, PANEL);
        graphics.drawString(font, speedText, centerX - 72 - font.width(speedText), centerY - 4, TEXT, false);
        graphics.fill(centerX - 69, centerY - 8, centerX - 68, centerY + 8, color);
        graphics.drawString(font, player.getBlockY() + " m", centerX + 73, centerY - 4, TEXT, false);
        graphics.fill(centerX + 68, centerY - 8, centerX + 69, centerY + 8, color);

        BlockPos ground = player.level().getHeightmapPos(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, player.blockPosition());
        int clearance = player.getBlockY() - ground.getY();
        if (clearance > 1) {
            small(graphics, font, I18n.get("hud.legacyheroes.ground", clearance), centerX + 73, centerY + 7, color);
        }
        int climb = (int) Math.round(motion.y * 20.0);
        if (climb != 0) {
            small(graphics, font, (climb > 0 ? "+" : "") + climb + " m/s", centerX + 73, centerY - 13, color);
        }
    }

    private static void drawTarget(GuiGraphics graphics, Minecraft minecraft, int centerX, int centerY, int accent) {
        LivingEntity target = lookedAt(minecraft);
        if (target == null) {
            return;
        }
        int color = 0xFF000000 | (target instanceof Enemy ? 0xFF5A4A : accent);
        int half = 15;
        for (int sideX = -1; sideX <= 1; sideX += 2) {
            for (int sideY = -1; sideY <= 1; sideY += 2) {
                int x = centerX + half * sideX;
                int y = centerY + half * sideY;
                graphics.fill(Math.min(x, x - 6 * sideX), y, Math.max(x, x - 6 * sideX) + 1, y + 1, color);
                graphics.fill(x, Math.min(y, y - 6 * sideY), x + 1, Math.max(y, y - 6 * sideY) + 1, color);
            }
        }
        Font font = minecraft.font;
        int left = centerX + 22;
        int top = centerY + 20;
        graphics.fill(centerX + half, centerY + half, left, top, color & 0x60FFFFFF);
        int panelWidth = Math.max(font.width(target.getDisplayName()), 92);
        graphics.fill(left - 3, top - 3, left + panelWidth + 3, top + 24, PANEL);
        graphics.drawString(font, target.getDisplayName(), left, top, TEXT, false);
        float health = Mth.clamp(target.getHealth() / target.getMaxHealth(), 0.0F, 1.0F);
        graphics.fill(left, top + 10, left + 60, top + 12, 0x80203040);
        graphics.fill(left, top + 10, left + Math.round(60 * health), top + 12, color);
        String details = I18n.get("hud.legacyheroes.target", Mth.ceil(target.getHealth()), Mth.ceil(target.getMaxHealth()),
                Math.round(target.distanceTo(minecraft.player)), target.getArmorValue());
        small(graphics, font, details, left, top + 15, 0xFF000000 | accent);
    }

    /** Il bersaglio sotto il mirino, anche ben oltre la portata della mano. */
    private static LivingEntity lookedAt(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double reach = 48.0;
        return player.level().getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().expandTowards(look.scale(reach)).inflate(2.0),
                        entity -> entity != player && entity.isAlive() && !entity.isInvisible()
                                && entity.getBoundingBox().inflate(0.4).clip(eye, eye.add(look.scale(reach))).isPresent()
                                && player.hasLineOfSight(entity))
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
    }

    // ------------------------------------------------------------ Minacce

    private void scan(LocalPlayer player) {
        if (ClientState.ticks() - lastScan < 10 && ClientState.ticks() >= lastScan) {
            return;
        }
        lastScan = ClientState.ticks();
        threats = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SCAN_RANGE),
                        mob -> mob instanceof Enemy && mob.isAlive() && !mob.isInvisible())
                .stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(12).toList();
    }

    /** Tacche rosse attorno agli anelli verso ogni nemico, ed elenco dei tre più vicini. */
    private void drawThreats(GuiGraphics graphics, Font font, LocalPlayer player, float partialTick,
                             int screenWidth, int screenHeight, int accent) {
        for (Mob threat : threats) {
            Vec3 offset = threat.position().subtract(player.position());
            float direction = (float) (Mth.atan2(-offset.x, offset.z) * Mth.RAD_TO_DEG);
            float angle = Mth.wrapDegrees(direction - player.getViewYRot(partialTick)) * Mth.DEG_TO_RAD;
            int x = screenWidth / 2 + Math.round(Mth.sin(angle) * 60.0F);
            int y = screenHeight / 2 - Math.round(Mth.cos(angle) * 60.0F);
            graphics.fill(x - 1, y - 1, x + 2, y + 2, WARNING);
        }
        int right = screenWidth - 8;
        int y = screenHeight / 2 - 40;
        if (!threats.isEmpty()) {
            String title = I18n.get("hud.legacyheroes.threats", threats.size());
            int shown = Math.min(3, threats.size());
            graphics.fill(right - 92, y - 4, right + 4, y + 11 + shown * 10, PANEL);
            graphics.drawString(font, title, right - font.width(title), y, WARNING, false);
            for (Mob threat : threats.subList(0, shown)) {
                y += 10;
                String line = threat.getDisplayName().getString() + "  " + Math.round(threat.distanceTo(player)) + " m";
                small(graphics, font, line, right - Math.round(font.width(line) * 0.75F), y, 0xFF000000 | accent);
            }
        }
    }

    // ------------------------------------------------------------ Stato dell'armatura

    /** In alto a sinistra: reattore con l'energia, nome della Mark, IA di bordo e dati ambientali. */
    private static void drawStatus(GuiGraphics graphics, Font font, LocalPlayer player, Mark mark, int accent) {
        ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        float energy = chestplate.getItem() instanceof MarkArmorItem ? SuitData.getEnergyFraction(chestplate) : 1.0F;
        boolean low = energy < LOW_ENERGY;
        int centerX = 30;
        int centerY = 32;
        int color = low ? WARNING : 0xFF000000 | accent;
        int lines = mark.hasHud() ? (mark.name().isEmpty() ? 5 : 6) : 1;
        graphics.fill(4, 6, mark.hasHud() ? 162 : 112, Math.max(58, 17 + lines * 9), PANEL);
        graphics.fill(4, 6, 5, Math.max(58, 17 + lines * 9), color);
        for (int i = 0; i < GAUGE_SEGMENTS; i++) {
            double angle = Math.PI * 2.0 * i / GAUGE_SEGMENTS - Math.PI / 2.0;
            int x = centerX + (int) Math.round(Math.cos(angle) * 20.0);
            int y = centerY + (int) Math.round(Math.sin(angle) * 20.0);
            boolean lit = i < Math.ceil(energy * GAUGE_SEGMENTS);
            graphics.fill(x - 1, y - 1, x + 2, y + 2, lit ? color : 0x60304050);
        }
        graphics.drawCenteredString(font, Mth.ceil(energy * 100.0F) + "%", centerX, centerY - 7, low ? WARNING : 0xFFFFFFFF);
        smallCentered(graphics, font, compact(SuitData.getEnergy(chestplate)), centerX, centerY + 4, color);

        int left = 60;
        graphics.drawString(font, "MARK " + mark.roman(), left, 12, 0xFF000000 | accent, false);
        int y = 23;
        if (!mark.name().isEmpty()) {
            small(graphics, font, mark.name(), left, y, TEXT);
            y += 9;
        }
        if (!mark.hasHud()) {
            return;
        }
        String ai = mark.ai().equals("friday") ? "F.R.I.D.A.Y." : "J.A.R.V.I.S.";
        small(graphics, font, ai + "  " + I18n.get("hud.legacyheroes.online"), left, y, 0xFF000000 | accent);
        y += 9;
        BlockPos pos = player.blockPosition();
        small(graphics, font, pos.getX() + "  " + pos.getY() + "  " + pos.getZ(), left, y, TEXT);
        y += 9;
        float temperature = player.level().getBiome(pos).value().getBaseTemperature();
        long time = (player.level().getDayTime() + 6_000L) % 24_000L;
        String environment = String.format("%d °C   %02d:%02d", Math.round(temperature * 25.0F - 5.0F),
                time / 1_000L, time % 1_000L * 60L / 1_000L);
        small(graphics, font, environment, left, y, TEXT);
        y += 9;
        String vitals = I18n.get("hud.legacyheroes.vitals", Mth.ceil(player.getHealth() / player.getMaxHealth() * 100.0F),
                player.getArmorValue());
        small(graphics, font, vitals, left, y, player.getHealth() < player.getMaxHealth() * 0.3F ? WARNING : TEXT);
    }

    private static void drawWarnings(GuiGraphics graphics, Font font, LocalPlayer player, int centerX, int screenHeight) {
        ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        String warning = null;
        if (!(chestplate.getItem() instanceof MarkArmorItem)) {
            return;
        }
        if (SuitData.isFrozen(chestplate)) {
            warning = "icing";
        } else if (SuitData.getEnergy(chestplate) <= 0) {
            warning = "no_power";
        } else if (SuitData.getEnergyFraction(chestplate) < LOW_ENERGY) {
            warning = "low_power";
        }
        if (warning != null && ClientState.ticks() / 10 % 2 == 0) {
            graphics.drawCenteredString(font, I18n.get("hud.legacyheroes." + warning), centerX, screenHeight / 4, WARNING);
        }
        int active = 0xFF9FF2FF;
        if (SuitData.isShielded(chestplate)) {
            graphics.drawCenteredString(font, I18n.get("hud.legacyheroes.shield_active"), centerX, screenHeight / 4 + 11, active);
        }
        if (SuitData.isCloaked(chestplate)) {
            graphics.drawCenteredString(font, I18n.get("hud.legacyheroes.cloak_active"), centerX, screenHeight / 4 + 22, active);
        }
    }

    private static String compact(int amount) {
        return amount >= 1_000_000 ? String.format("%.1f MFE", amount / 1_000_000.0) : amount / 1_000 + " kFE";
    }

    private static void small(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(0.75F, 0.75F, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static void smallCentered(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        small(graphics, font, text, x - Math.round(font.width(text) * 0.375F), y, color);
    }
}
