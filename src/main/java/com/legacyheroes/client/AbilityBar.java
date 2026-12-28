package com.legacyheroes.client;

import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Attack;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.Costumes;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.IronManAbilities;
import com.legacyheroes.item.SuitCapsuleItem;
import com.legacyheroes.suit.GantryControl;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** Icone dei poteri in basso a destra, ognuna con sotto il suo tasto; a sinistra i due attacchi con R e il mouse. */
public class AbilityBar implements IGuiOverlay {
    private static final int ICON = 20;
    private static final int FRAME = ICON + 4;
    private static final int CELL = FRAME + 3;
    /** Lo stacco fra gli attacchi e i poteri. */
    private static final int GROUP_GAP = 5;
    private static final int MARGIN = 6;
    private static final int HOTBAR_HALF_WIDTH = 91;
    private static final int HOTBAR_HEIGHT = 24;
    private static final int BACKGROUND = 0xB0070C14;
    private static final int UNAVAILABLE = 0x90501010;
    private static final int COOLDOWN = 0xB0000000;
    /** Per quanto si vedono i nomi dei poteri dopo aver indossato un costume; con Alt si rivedono quando si vuole. */
    private static final float LEGEND_TICKS = 160.0F;
    private static final int CALL_CHECK_TICKS = 10;
    private static final double ORDER_RANGE = 48.0;
    private static final int CHARGE_DOTS = 24;
    private static final Ability ORDERS = new Ability("orders", 0, 0, player -> false);

    private List<Ability> lastShown = List.of();
    private long shownSince;
    private long callChecked = -CALL_CHECK_TICKS;
    private Map<AbilityKey, Ability> calls = Map.of();

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || player.isSpectator()) {
            return;
        }
        Hero hero = Heroes.wornBy(player);
        Map<AbilityKey, Ability> abilities = hero != null ? hero.abilities(player) : calls(player);
        Attack light = hero == null ? null : hero.attack(player, false);
        Attack heavy = hero == null ? null : hero.attack(player, true);
        List<Attack> attacks = Stream.of(light, heavy).filter(Objects::nonNull).toList();
        if (abilities.isEmpty() && attacks.isEmpty()) {
            return;
        }
        int accent = 0xFF000000 | (hero != null ? hero.hudColor(player) : 0x5FE3FF);
        int width = (abilities.size() + attacks.size()) * CELL + (attacks.isEmpty() || abilities.isEmpty() ? 0 : GROUP_GAP);
        int x = screenWidth - MARGIN - width + (CELL - FRAME);
        int y = screenHeight - MARGIN - FRAME - 10;
        if (screenWidth / 2 - HOTBAR_HALF_WIDTH < width + MARGIN * 2) {
            // Schermo stretto: le icone salgono sopra la barra degli oggetti
            y -= HOTBAR_HEIGHT;
        }
        int legendBottom = y - 6;
        if (hero != null && hero.gauge(player) >= 0.0F) {
            drawGauge(graphics, x, y - 7, width - (CELL - FRAME), hero.gauge(player), accent);
            legendBottom -= 8;
        }
        drawLegend(graphics, minecraft.font, abilities, light, heavy, screenWidth - MARGIN, legendBottom, accent);

        HeroMotion motion = HeroMotion.of(player);
        for (Attack attack : attacks) {
            boolean active = motion.phase() == (attack == heavy ? Combat.Phase.HEAVY : Combat.Phase.LIGHT);
            drawIcon(graphics, minecraft.font, x, y, attack.ability(), hero.hasEnergy(player, attack.ability().energyCost()), active ? 0xFFFFFFFF : accent);
            drawMouse(graphics, minecraft.font, x, y + FRAME + 2, attack == heavy, accent);
            x += CELL;
        }
        x += attacks.isEmpty() ? 0 : GROUP_GAP;
        for (Map.Entry<AbilityKey, Ability> entry : abilities.entrySet()) {
            boolean affordable = hero == null || hero.hasEnergy(player, entry.getValue().energyCost());
            boolean ready = drawIcon(graphics, minecraft.font, x, y, entry.getValue(), affordable, accent);
            graphics.drawCenteredString(minecraft.font, ModKeys.ABILITIES.get(entry.getKey()).getTranslatedKeyMessage(),
                    x + FRAME / 2, y + FRAME + 2, ready ? 0xFFFFFFFF : 0xFF8A96A2);
            x += CELL;
        }
        if (hero != null && motion.phase() != Combat.Phase.NONE) {
            drawCharge(graphics, hero.attack(player, motion.phase() == Combat.Phase.HEAVY), motion.chargeTicks(partialTick),
                    screenWidth / 2, screenHeight / 2, accent);
        }
    }

    /** Senza costume restano visibili il richiamo e gli ordini, se il giocatore ha di che usarli. */
    private Map<AbilityKey, Ability> calls(LocalPlayer player) {
        if (Math.abs(ClientState.ticks() - callChecked) >= CALL_CHECK_TICKS) {
            callChecked = ClientState.ticks();
            boolean carried = player.getInventory().items.stream().anyMatch(stack -> stack.getItem() instanceof SuitCapsuleItem)
                    || Costumes.carried(player) != null;
            boolean standing = !player.level().getEntitiesOfClass(SuitEntity.class, player.getBoundingBox().inflate(ORDER_RANGE),
                    suit -> player.getUUID().equals(suit.getOwnerUUID())).isEmpty();
            calls = new EnumMap<>(AbilityKey.class);
            if (carried || standing || player.isCreative() || ClientState.hasImplants() || ClientState.hasGamma()
                    || GantryControl.under(player) != null) {
                calls.put(AbilityKey.B, IronManAbilities.get("suit"));
            }
            if (standing) {
                calls.put(AbilityKey.N, ORDERS);
            }
        }
        return calls;
    }

    // ------------------------------------------------------------ Disegno

    /** L'elenco "tasto - potere" sopra le icone. */
    private void drawLegend(GuiGraphics graphics, Font font, Map<AbilityKey, Ability> abilities, Attack light, Attack heavy,
                            int right, int bottom, int accent) {
        List<Ability> shown = new ArrayList<>(abilities.values());
        Stream.of(light, heavy).filter(Objects::nonNull).map(Attack::ability).forEach(shown::add);
        if (!shown.equals(lastShown)) {
            lastShown = shown;
            shownSince = ClientState.ticks();
        }
        float left = LEGEND_TICKS - (ClientState.ticks() - shownSince) - Minecraft.getInstance().getFrameTime();
        float opacity = Screen.hasAltDown() ? 1.0F : Mth.clamp(left / 20.0F, 0.0F, 1.0F);
        if (opacity <= 0.05F) {
            return;
        }
        int y = bottom - shown.size() * 12 + 1;
        for (Attack attack : new Attack[]{light, heavy}) {
            if (attack != null) {
                drawLegendRow(graphics, font, attack.ability(), right, y, opacity, accent);
                int alpha = Mth.floor(opacity * 255.0F) << 24;
                graphics.drawString(font, ModKeys.AIM.getTranslatedKeyMessage(), right - 17, y + 2, alpha | accent & 0xFFFFFF, false);
                mouseGlyph(graphics, right - 9, y + 1, attack == heavy, alpha | accent & 0xFFFFFF, alpha | 0x8A96A2);
                y += 12;
            }
        }
        for (Map.Entry<AbilityKey, Ability> entry : abilities.entrySet()) {
            drawLegendRow(graphics, font, entry.getValue(), right, y, opacity, accent);
            graphics.drawCenteredString(font, ModKeys.ABILITIES.get(entry.getKey()).getTranslatedKeyMessage(), right - 8, y + 2,
                    Mth.floor(opacity * 255.0F) << 24 | accent & 0xFFFFFF);
            y += 12;
        }
    }

    private static void drawLegendRow(GuiGraphics graphics, Font font, Ability ability, int right, int y, float opacity, int accent) {
        Component name = Component.translatable(ability.translationKey());
        int width = font.width(name) + 26;
        graphics.fill(right - width, y, right, y + 11, Mth.floor(opacity * 150.0F) << 24 | 0x070C14);
        graphics.drawString(font, name, right - width + 4, y + 2, Mth.floor(opacity * 255.0F) << 24 | 0xE6F2FA, false);
    }

    /** @return se il potere è pronto */
    private static boolean drawIcon(GuiGraphics graphics, Font font, int x, int y, Ability ability, boolean affordable, int accent) {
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
            if (ability.cooldownTicks() > 20) {
                int seconds = Mth.ceil(ClientState.cooldownTicksLeft(ability) / 20.0F);
                graphics.drawCenteredString(font, Integer.toString(seconds), x + FRAME / 2, y + 8, 0xFFFFFFFF);
            }
        }
        return ready;
    }

    /** "R" e un piccolo mouse con il pulsante da premere acceso. */
    private static void drawMouse(GuiGraphics graphics, Font font, int x, int y, boolean right, int accent) {
        Component key = ModKeys.AIM.getTranslatedKeyMessage();
        int start = x + (FRAME - font.width(key) - 9) / 2;
        graphics.drawString(font, key, start, y, 0xFFFFFFFF);
        mouseGlyph(graphics, start + font.width(key) + 2, y - 1, right, accent, 0xFF8A96A2);
    }

    private static void mouseGlyph(GuiGraphics graphics, int x, int y, boolean right, int accent, int body) {
        graphics.fill(x, y + 1, x + 7, y + 9, body);
        graphics.fill(x + 1, y, x + 6, y + 10, body);
        graphics.fill(right ? x + 4 : x + 1, y + 1, right ? x + 6 : x + 3, y + 4, accent);
        graphics.fill(x + 3, y + 1, x + 4, y + 4, 0xFF10161E);
        graphics.fill(x + 1, y + 4, x + 6, y + 5, 0xFF10161E);
    }

    private static void drawGauge(GuiGraphics graphics, int x, int y, int width, float value, int accent) {
        graphics.fill(x, y, x + width, y + 4, 0xC0070C14);
        graphics.fill(x + 1, y + 1, x + 1 + Math.round((width - 2) * Mth.clamp(value, 0.0F, 1.0F)), y + 3, accent);
    }

    /** Attorno al mirino: quattro tacche in guardia, e un anello che si riempie finché si tiene premuto. */
    private static void drawCharge(GuiGraphics graphics, Attack attack, float ticks, int centerX, int centerY, int accent) {
        float charge = attack == null || ticks <= 0.0F ? 0.0F : attack.charge(ticks);
        boolean full = charge >= 1.0F;
        int spread = 11 - Math.round(3.0F * charge);
        for (int side = -1; side <= 1; side += 2) {
            graphics.fill(centerX + spread * side - (side < 0 ? 3 : 0), centerY, centerX + spread * side + (side < 0 ? 0 : 3), centerY + 1, accent);
            graphics.fill(centerX, centerY + spread * side - (side < 0 ? 3 : 0), centerX + 1, centerY + spread * side + (side < 0 ? 0 : 3), accent);
        }
        if (charge <= 0.0F) {
            return;
        }
        for (int i = 0; i < CHARGE_DOTS; i++) {
            double angle = Math.PI * 2.0 * i / CHARGE_DOTS - Math.PI / 2.0;
            int dotX = centerX + (int) Math.round(Math.cos(angle) * 17.0);
            int dotY = centerY + (int) Math.round(Math.sin(angle) * 17.0);
            boolean lit = i < Math.round(charge * CHARGE_DOTS);
            int color = full && ClientState.ticks() / 2 % 2 == 0 ? 0xFFFFFFFF : lit ? accent : 0x50202830;
            graphics.fill(dotX - 1, dotY - 1, dotX + 1, dotY + 1, color);
        }
    }
}
