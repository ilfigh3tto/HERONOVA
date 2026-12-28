package com.legacyheroes.client.screen;

import com.legacyheroes.client.ClientState;
import com.legacyheroes.client.GuiShapes;
import com.legacyheroes.client.ModKeys;
import com.legacyheroes.client.SpellCombo;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.DoctorStrangeHero;
import com.legacyheroes.hero.Spell;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** La ruota degli incantesimi: resta aperta finché si tiene premuto il tasto; lasciandolo si prende quello indicato dal mouse. */
public class SpellWheelScreen extends Screen {
    private static final float INNER = 44.0F;
    private static final float OUTER = 92.0F;
    private static final float ICON_RADIUS = 68.0F;
    private static final float GAP = 0.025F;
    private int hovered = -1;
    private int openTicks;

    public SpellWheelScreen() {
        super(Component.translatable(DoctorStrangeHero.WHEEL.translationKey()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        openTicks++;
        if (!isKeyHeld()) {
            choose();
        }
    }

    /** Con una schermata aperta Minecraft non aggiorna più i suoi tasti: si guarda la tastiera vera. */
    protected boolean isKeyHeld() {
        long window = minecraft.getWindow().getWindow();
        InputConstants.Key key = ModKeys.WHEEL.getKey();
        return key.getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS
                : InputConstants.isKeyDown(window, key.getValue());
    }

    private void choose() {
        onClose();
        if (hovered >= 0 && isReady(Spell.values()[hovered])) {
            SpellCombo.begin(Spell.values()[hovered]);
        }
    }

    private static boolean isReady(Spell spell) {
        return ClientState.cooldownTicksLeft(spell.ability()) <= 0.0F;
    }

    /** Il primo in alto, poi in senso orario. */
    private static float middle(int index) {
        return Mth.TWO_PI * index / Spell.values().length - Mth.HALF_PI;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float centerX = width / 2.0F;
        float centerY = height / 2.0F;
        float dx = mouseX - centerX;
        float dy = mouseY - centerY;
        int count = Spell.values().length;
        float sector = Mth.TWO_PI / count;
        hovered = dx * dx + dy * dy < 18.0F * 18.0F ? -1 : Math.floorMod(Math.round(((float) Mth.atan2(dy, dx) + Mth.HALF_PI) / sector), count);
        float time = ClientState.ticks() + partialTick;
        float open = HeroMotion.smooth(Math.min(1.0F, (openTicks + partialTick) / 4.0F));
        GuiShapes.disc(graphics, centerX, centerY, OUTER * 1.5F * open, 0xD0080403, 0x00080403);
        GuiShapes.mandala(graphics, centerX, centerY, OUTER * 1.34F * open, time, 0xFF9A2E, 0.55F);
        for (int i = 0; i < count; i++) {
            Spell spell = Spell.values()[i];
            boolean selected = i == hovered;
            boolean ready = isReady(spell);
            float from = middle(i) - sector / 2.0F + GAP;
            float to = middle(i) + sector / 2.0F - GAP;
            float reach = (selected ? OUTER + 5.0F : OUTER) * open;
            int tint = ready ? spell.color() : 0x5A5048;
            GuiShapes.arc(graphics, centerX, centerY, INNER * open, reach, from, to, 0xC8140A06, (selected ? 0xD0000000 : 0x90000000) | shade(tint, selected ? 0.55F : 0.22F));
            GuiShapes.arc(graphics, centerX, centerY, reach, reach + (selected ? 2.5F : 1.2F), from, to, 0xFF000000 | tint, 0xFF000000 | tint);
            GuiShapes.arc(graphics, centerX, centerY, INNER * open - 1.0F, INNER * open, from, to, 0xA0FF9A2E, 0xA0FF9A2E);
            int x = Math.round(centerX + Mth.cos(middle(i)) * ICON_RADIUS * open);
            int y = Math.round(centerY + Mth.sin(middle(i)) * ICON_RADIUS * open);
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, ready ? 1.0F : 0.35F);
            graphics.blit(spell.ability().icon(), x - 10, y - 10, 0.0F, 0.0F, 20, 20, 20, 20);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            if (!ready) {
                graphics.drawCenteredString(font, Integer.toString(Mth.ceil(ClientState.cooldownTicksLeft(spell.ability()) / 20.0F)), x, y - 4, 0xFFFFFFFF);
            }
        }
        if (hovered < 0) {
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 4, 0xFFFFC870);
            return;
        }
        Spell spell = Spell.values()[hovered];
        List<FormattedCharSequence> name = font.split(Component.translatable(spell.ability().translationKey()), 74);
        int y = height / 2 - 8 - name.size() * 5;
        for (FormattedCharSequence line : name) {
            graphics.drawCenteredString(font, line, width / 2, y, 0xFF000000 | spell.color());
            y += 10;
        }
        int step = 11;
        int x = width / 2 - spell.combination().length() * step / 2;
        for (char letter : spell.combination().toCharArray()) {
            graphics.fill(x, y + 3, x + step - 1, y + 14, 0xE0281810);
            graphics.drawCenteredString(font, SpellCombo.keyName(letter), x + step / 2, y + 5, 0xFFFFE6B8);
            x += step;
        }
        graphics.drawCenteredString(font, Component.translatable(spell.ability().translationKey() + ".hint"), width / 2, Math.round(height / 2.0F + OUTER * 1.18F), 0xFFE8D8C0);
    }

    private static int shade(int color, float amount) {
        int red = Math.round((color >> 16 & 0xFF) * amount);
        int green = Math.round((color >> 8 & 0xFF) * amount);
        int blue = Math.round((color & 0xFF) * amount);
        return red << 16 | green << 8 | blue;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        choose();
        return true;
    }
}
