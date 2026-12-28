package com.legacyheroes.client;

import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.IronManAbilities;
import com.legacyheroes.item.SuitCapsuleItem;
import com.legacyheroes.suit.SuitCommands;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** Icone dei poteri in basso a destra, ognuna con sotto la lettera del tasto. Vale per tutti gli eroi. */
public class AbilityBar implements IGuiOverlay {
    private static final int ICON = 20;
    private static final int FRAME = ICON + 4;
    private static final int CELL = FRAME + 3;
    private static final int MARGIN = 6;
    private static final int HOTBAR_HALF_WIDTH = 91;
    private static final int HOTBAR_HEIGHT = 24;
    private static final int BACKGROUND = 0xB0070C14;
    private static final int UNAVAILABLE = 0x90501010;
    private static final int COOLDOWN = 0xB0000000;
    /** Per quanto si vedono i nomi dei poteri dopo aver indossato un costume; con Alt si rivedono quando si vuole. */
    private static final float LEGEND_TICKS = 160.0F;
    private static final int GANTRY_CHECK_TICKS = 10;

    private Map<AbilityKey, Ability> lastAbilities = Map.of();
    private long shownSince;
    private long gantryChecked = -GANTRY_CHECK_TICKS;
    private boolean nearGantry;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || player.isSpectator()) {
            return;
        }
        Hero hero = Heroes.wornBy(player);
        Map<AbilityKey, Ability> abilities = hero != null ? hero.abilities(player) : suitCall(player);
        if (abilities.isEmpty()) {
            return;
        }
        int accent = 0xFF000000 | (hero != null ? hero.hudColor(player) : 0x5FE3FF);
        int width = abilities.size() * CELL;
        int x = screenWidth - MARGIN - width + (CELL - FRAME);
        int y = screenHeight - MARGIN - FRAME - 10;
        if (screenWidth / 2 - HOTBAR_HALF_WIDTH < width + MARGIN * 2) {
            // Schermo stretto: le icone salgono sopra la barra degli oggetti
            y -= HOTBAR_HEIGHT;
        }
        drawLegend(graphics, minecraft.font, abilities, screenWidth - MARGIN, y - 6, accent);
        for (Map.Entry<AbilityKey, Ability> entry : abilities.entrySet()) {
            boolean affordable = hero == null || hero.hasEnergy(player, entry.getValue().energyCost());
            drawAbility(graphics, minecraft.font, x, y, entry.getKey(), entry.getValue(), affordable, accent);
            x += CELL;
        }
    }

    /** Senza armatura addosso resta visibile il richiamo, se il giocatore ha di che usarlo. */
    private Map<AbilityKey, Ability> suitCall(LocalPlayer player) {
        if (ClientState.ticks() - gantryChecked >= GANTRY_CHECK_TICKS) {
            gantryChecked = ClientState.ticks();
            nearGantry = SuitCommands.isNearGantry(player);
        }
        boolean available = nearGantry || player.isCreative() || ClientState.hasImplants()
                || player.getInventory().items.stream().anyMatch(stack -> stack.getItem() instanceof SuitCapsuleItem);
        return available ? Map.of(AbilityKey.B, IronManAbilities.get("suit")) : Map.of();
    }

    /** L'elenco "tasto - potere" sopra le icone. */
    private void drawLegend(GuiGraphics graphics, Font font, Map<AbilityKey, Ability> abilities, int right, int bottom, int accent) {
        if (!abilities.equals(lastAbilities)) {
            lastAbilities = abilities;
            shownSince = ClientState.ticks();
        }
        float left = LEGEND_TICKS - (ClientState.ticks() - shownSince) - Minecraft.getInstance().getFrameTime();
        float opacity = Screen.hasAltDown() ? 1.0F : Mth.clamp(left / 20.0F, 0.0F, 1.0F);
        int alpha = Mth.floor(opacity * 255.0F) << 24;
        if (opacity <= 0.05F) {
            return;
        }
        int y = bottom - abilities.size() * 12;
        for (Map.Entry<AbilityKey, Ability> entry : abilities.entrySet()) {
            Component name = Component.translatable(entry.getValue().translationKey());
            Component key = ModKeys.ABILITIES.get(entry.getKey()).getTranslatedKeyMessage();
            int width = font.width(name) + 22;
            graphics.fill(right - width, y, right, y + 11, Mth.floor(opacity * 150.0F) << 24 | 0x070C14);
            graphics.drawString(font, name, right - width + 4, y + 2, alpha | 0xE6F2FA, false);
            graphics.drawCenteredString(font, key, right - 8, y + 2, alpha | accent & 0xFFFFFF);
            y += 12;
        }
    }

    private static void drawAbility(GuiGraphics graphics, Font font, int x, int y, AbilityKey key, Ability ability,
                                    boolean affordable, int accent) {
        float cooldown = ClientState.cooldownFraction(ability);
        boolean ready = cooldown <= 0.0F && affordable;
        int border = ready ? accent : 0xFF4A5560;
        graphics.fill(x, y, x + FRAME, y + FRAME, border);
        graphics.fill(x + 1, y + 1, x + FRAME - 1, y + FRAME - 1, BACKGROUND | 0xFF000000);
        graphics.blit(ability.icon(), x + 2, y + 2, 0.0F, 0.0F, ICON, ICON, ICON, ICON);
        if (!affordable) {
            graphics.fill(x + 2, y + 2, x + 2 + ICON, y + 2 + ICON, UNAVAILABLE);
        }
        if (cooldown > 0.0F) {
            int covered = Mth.ceil(ICON * cooldown);
            graphics.fill(x + 2, y + 2, x + 2 + ICON, y + 2 + covered, COOLDOWN);
            int seconds = Mth.ceil(ClientState.cooldownTicksLeft(ability) / 20.0F);
            graphics.drawCenteredString(font, Integer.toString(seconds), x + FRAME / 2, y + 8, 0xFFFFFFFF);
        }
        graphics.drawCenteredString(font, ModKeys.ABILITIES.get(key).getTranslatedKeyMessage(),
                x + FRAME / 2, y + FRAME + 2, ready ? 0xFFFFFFFF : 0xFF8A96A2);
    }
}
