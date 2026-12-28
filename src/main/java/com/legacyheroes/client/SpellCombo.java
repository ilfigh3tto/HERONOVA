package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.Spell;
import com.legacyheroes.network.CastSpellPacket;
import com.legacyheroes.network.ModNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** L'incantesimo scelto dalla ruota: i tasti di movimento, premuti nell'ordine giusto, lo lanciano. Un errore lo spezza. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class SpellCombo {
    private static final int RESULT_TICKS = 24;
    private static final int KEY_SIZE = 18;
    private static Spell spell;
    private static int done;
    private static int age;
    private static int resultAge = RESULT_TICKS;
    private static boolean success;

    private SpellCombo() {
    }

    public static void begin(Spell chosen) {
        spell = chosen;
        done = 0;
        age = 0;
        resultAge = RESULT_TICKS;
    }

    /** Si sta componendo un incantesimo: i piedi restano fermi. */
    public static boolean isActive() {
        return spell != null && resultAge >= RESULT_TICKS;
    }

    public static void cancel() {
        spell = null;
    }

    static void tick(LocalPlayer player) {
        if (resultAge < RESULT_TICKS) {
            if (++resultAge >= RESULT_TICKS) {
                spell = null;
            }
            return;
        }
        if (spell != null && (++age > Spell.TIME_LIMIT || !Heroes.DOCTOR_STRANGE.isWornBy(player))) {
            finish(player, false);
        }
    }

    private static KeyMapping mapping(char letter) {
        Options options = Minecraft.getInstance().options;
        return switch (letter) {
            case 'W' -> options.keyUp;
            case 'A' -> options.keyLeft;
            case 'S' -> options.keyDown;
            default -> options.keyRight;
        };
    }

    /** Come si chiama davvero il tasto su questa tastiera. */
    public static Component keyName(char letter) {
        return mapping(letter).getTranslatedKeyMessage();
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isActive() || minecraft.player == null || minecraft.screen != null || event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        for (char letter : new char[]{'W', 'A', 'S', 'D'}) {
            if (mapping(letter).matches(event.getKey(), event.getScanCode())) {
                press(minecraft.player, letter);
                return;
            }
        }
        finish(minecraft.player, false);
    }

    private static void press(LocalPlayer player, char letter) {
        if (letter != spell.combination().charAt(done)) {
            finish(player, false);
            return;
        }
        done++;
        player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 0.8F + 0.18F * done);
        if (done == spell.combination().length()) {
            ModNetwork.CHANNEL.sendToServer(new CastSpellPacket(spell, spell.combination()));
            finish(player, true);
        }
    }

    private static void finish(LocalPlayer player, boolean completed) {
        success = completed;
        resultAge = 0;
        if (!completed) {
            player.playSound(SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.4F);
        }
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (isActive()) {
            Input input = event.getInput();
            input.forwardImpulse = 0.0F;
            input.leftImpulse = 0.0F;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        spell = null;
    }

    // ------------------------------------------------------------ A schermo

    /** I tasti da premere, con accesi quelli già fatti e una barra per il tempo che resta. */
    public static void draw(GuiGraphics graphics, Font font, int centerX, int y, float partialTick) {
        if (spell == null || resultAge >= RESULT_TICKS && !isActive()) {
            return;
        }
        boolean over = resultAge < RESULT_TICKS;
        float fade = over ? 1.0F - (resultAge + partialTick) / RESULT_TICKS : 1.0F;
        if (fade <= 0.05F) {
            spell = null;
            return;
        }
        int alpha = Mth.floor(fade * 255.0F) << 24;
        int color = over ? success ? 0xFFE9A0 : 0xFF4438 : spell.color();
        int length = spell.combination().length();
        int width = length * (KEY_SIZE + 4) - 4;
        int left = centerX - width / 2;
        float time = ClientState.ticks() + partialTick;
        float burst = over && success ? 1.0F + (resultAge + partialTick) * 0.06F : 1.0F;
        GuiShapes.mandala(graphics, centerX, y + 9.0F, (width / 2.0F + 34.0F) * burst, time, color, 0.35F * fade);
        Component title = Component.translatable(over && !success ? "hud.legacyheroes.spell_failed" : spell.ability().translationKey());
        graphics.drawCenteredString(font, title, centerX, y - 15, alpha | color);
        for (int i = 0; i < length; i++) {
            int x = left + i * (KEY_SIZE + 4);
            boolean lit = i < done;
            boolean next = i == done && !over;
            int border = lit ? alpha | color : next ? alpha | 0xFFFFFF : Mth.floor(fade * 150.0F) << 24 | 0x9A8A70;
            graphics.fill(x, y, x + KEY_SIZE, y + KEY_SIZE, border);
            graphics.fill(x + 1, y + 1, x + KEY_SIZE - 1, y + KEY_SIZE - 1, lit ? Mth.floor(fade * 235.0F) << 24 | darker(color) : Mth.floor(fade * 225.0F) << 24 | 0x140C08);
            graphics.drawCenteredString(font, keyName(spell.combination().charAt(i)), x + KEY_SIZE / 2, y + 5, lit ? alpha | 0xFFFFFF : next ? alpha | 0xFFFFFF : alpha | 0xA89A88);
        }
        if (!over) {
            float remaining = 1.0F - (age + partialTick) / Spell.TIME_LIMIT;
            graphics.fill(left, y + KEY_SIZE + 4, left + width, y + KEY_SIZE + 6, 0x80140C08);
            graphics.fill(left, y + KEY_SIZE + 4, left + Math.round(width * Mth.clamp(remaining, 0.0F, 1.0F)), y + KEY_SIZE + 6, 0xFF000000 | color);
        }
    }

    private static int darker(int color) {
        return (color >> 1 & 0x7F7F7F);
    }
}
