package com.legacyheroes.client.screen;

import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.GantryActionPacket;
import com.legacyheroes.network.GantryPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModItems;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/** La pila di armature della piattaforma: tre posti, uno sopra l'altro, e la scelta di cosa indossare passandoci sopra. */
public class GantryScreen extends Screen {
    private static final int WIDTH = 330;
    private static final int HEIGHT = 226;
    private static final int STACK_X = 10;
    private static final int STACK_WIDTH = 176;
    private static final int STACK_Y = 26;
    private static final int SLOT_HEIGHT = 58;
    private static final int LIST_X = 196;
    private static final int LIST_WIDTH = 124;
    private static final int ROW = 15;
    private static final int ROWS = 9;
    private static final int ACCENT = 0xFF5FE3FF;
    private static final int MUTED = 0xFF8FA3B3;
    private static final int TEXT = 0xFFE6F2FA;

    private GantryPacket data;
    private Button modeButton;
    private final Map<Integer, ArmorStand> mannequins = new HashMap<>();
    private int left;
    private int top;
    private int scroll;

    private GantryScreen(GantryPacket data) {
        super(Component.translatable("screen.legacyheroes.gantry"));
        this.data = data;
    }

    public static void show(GantryPacket data) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof GantryScreen screen) {
            screen.data = data;
            screen.updateMode();
        } else {
            minecraft.setScreen(new GantryScreen(data));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        modeButton = addRenderableWidget(Button.builder(Component.empty(), button ->
                send(GantryActionPacket.Action.MODE, (data.mode().ordinal() + 1) % 3)).bounds(left + LIST_X, top + HEIGHT - 28, LIST_WIDTH, 18).build());
        updateMode();
    }

    private void updateMode() {
        modeButton.setMessage(Component.translatable("screen.legacyheroes.gantry.mode." + data.mode().name().toLowerCase(Locale.ROOT)));
        modeButton.setTooltip(Tooltip.create(Component.translatable("screen.legacyheroes.gantry.mode_hint")));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void send(GantryActionPacket.Action action, int value) {
        ModNetwork.CHANNEL.sendToServer(new GantryActionPacket(data.pos(), action, value));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** L'ultima messa giù sta in cima alla pila. */
    private int suitAt(int slot) {
        int index = SuitGantryBlockEntity.MAX_SUITS - 1 - slot;
        return index < data.suits().size() ? data.suits().get(index) : 0;
    }

    private List<Mark> available() {
        return Marks.all().stream().filter(mark -> data.stored().containsKey(mark.number()) && !data.suits().contains(mark.number())).toList();
    }

    private ArmorStand mannequin(Mark mark) {
        return mannequins.computeIfAbsent(mark.number(), number -> {
            ArmorStand stand = new ArmorStand(minecraft.level, 0.0, 0.0, 0.0);
            stand.setInvisible(true);
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                stand.setItemSlot(type.getSlot(), new ItemStack(ModItems.markPiece(mark, type)));
            }
            return stand;
        });
    }

    // ------------------------------------------------------------ Disegno

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xF0101822);
        graphics.fill(left, top, left + WIDTH, top + 1, ACCENT);
        for (int x = 0; x < WIDTH; x += 12) {
            graphics.fill(left + x, top + HEIGHT - 3, left + x + 6, top + HEIGHT, 0xFFD6A428);
        }
        graphics.drawString(font, title.copy().append(" 3x" + data.units() * 3), left + STACK_X, top + 10, ACCENT, false);
        graphics.drawString(font, Component.translatable("screen.legacyheroes.gantry.available"), left + LIST_X, top + 10, MUTED, false);
        graphics.fill(left + LIST_X - 6, top + 8, left + LIST_X - 5, top + HEIGHT - 10, 0xFF24465A);
        for (int slot = 0; slot < SuitGantryBlockEntity.MAX_SUITS; slot++) {
            drawSlot(graphics, slot, mouseX, mouseY);
        }
        List<Mark> marks = available();
        for (int row = 0; row < ROWS && row + scroll < marks.size(); row++) {
            Mark mark = marks.get(row + scroll);
            int y = top + STACK_Y + row * ROW;
            boolean hovered = isInside(mouseX, mouseY, left + LIST_X, y, LIST_WIDTH, ROW - 1);
            graphics.fill(left + LIST_X, y, left + LIST_X + LIST_WIDTH, y + ROW - 1, hovered ? 0xFF25465A : 0xFF16212D);
            graphics.drawString(font, font.plainSubstrByWidth(mark.displayName().getString(), LIST_WIDTH - 18), left + LIST_X + 4, y + 3, TEXT, false);
            graphics.drawString(font, "+", left + LIST_X + LIST_WIDTH - 10, y + 3, ACCENT, false);
        }
        if (marks.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("screen.legacyheroes.gantry.empty"), left + LIST_X, top + STACK_Y + 4, LIST_WIDTH, MUTED);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawSlot(GuiGraphics graphics, int slot, int mouseX, int mouseY) {
        int x = left + STACK_X;
        int y = top + STACK_Y + slot * (SLOT_HEIGHT + 4);
        Mark mark = Marks.get(suitAt(slot));
        boolean present = mark != null && data.stored().containsKey(mark.number());
        boolean first = SuitGantryBlockEntity.MAX_SUITS - 1 - slot == 0;
        boolean last = SuitGantryBlockEntity.MAX_SUITS - 1 - slot == data.suits().size() - 1;
        boolean automatic = data.mode() == SuitGantryBlockEntity.AutoMode.FIRST && first || data.mode() == SuitGantryBlockEntity.AutoMode.LAST && last;
        graphics.fill(x, y, x + STACK_WIDTH, y + SLOT_HEIGHT, mark != null && automatic ? 0xFFD6A428 : mark == null ? 0xFF22303D : 0xFF2F6076);
        graphics.fill(x + 1, y + 1, x + STACK_WIDTH - 1, y + SLOT_HEIGHT - 1, 0xFF121C27);
        if (mark == null) {
            graphics.drawCenteredString(font, Component.translatable("screen.legacyheroes.gantry.free"), x + STACK_WIDTH / 2, y + SLOT_HEIGHT / 2 - 4, 0xFF50606E);
            return;
        }
        float angle = (Util.getMillis() % 9_000L) / 9_000.0F * Mth.TWO_PI;
        graphics.enableScissor(x + 1, y + 1, x + 47, y + SLOT_HEIGHT - 1);
        InventoryScreen.renderEntityInInventory(graphics, x + 24, y + SLOT_HEIGHT - 5, present ? 25 : 22,
                new Quaternionf().rotateZ(Mth.PI).rotateY(angle), null, mannequin(mark));
        graphics.disableScissor();
        graphics.drawString(font, font.plainSubstrByWidth(mark.displayName().getString(), STACK_WIDTH - 70), x + 52, y + 7, TEXT, false);
        if (present) {
            int percent = Math.round(100.0F * data.stored().get(mark.number()) / mark.capacity());
            graphics.fill(x + 52, y + 20, x + 132, y + 24, 0xFF0A1118);
            graphics.fill(x + 52, y + 20, x + 52 + Math.round(80 * percent / 100.0F), y + 24, ACCENT);
            graphics.drawString(font, percent + "%", x + 136, y + 18, MUTED, false);
            button(graphics, x + 52, y + 36, 64, "screen.legacyheroes.wear", mouseX, mouseY);
        } else {
            graphics.drawString(font, Component.translatable("screen.legacyheroes.gantry.away"), x + 52, y + 19, 0xFFE0A040, false);
        }
        icon(graphics, x + STACK_WIDTH - 15, y + 4, "x", 0xFFFF7A6A, mouseX, mouseY);
        icon(graphics, x + STACK_WIDTH - 15, y + 22, "\u25B2", TEXT, mouseX, mouseY);
        icon(graphics, x + STACK_WIDTH - 15, y + 40, "\u25BC", TEXT, mouseX, mouseY);
    }

    private void button(GuiGraphics graphics, int x, int y, int buttonWidth, String key, int mouseX, int mouseY) {
        boolean hovered = isInside(mouseX, mouseY, x, y, buttonWidth, 14);
        graphics.fill(x, y, x + buttonWidth, y + 14, hovered ? 0xFF3F8CA8 : 0xFF285A6E);
        graphics.drawCenteredString(font, Component.translatable(key), x + buttonWidth / 2, y + 3, 0xFFFFFFFF);
    }

    private void icon(GuiGraphics graphics, int x, int y, String text, int color, int mouseX, int mouseY) {
        graphics.fill(x, y, x + 12, y + 13, isInside(mouseX, mouseY, x, y, 12, 13) ? 0xFF35566A : 0xFF1C2A37);
        graphics.drawCenteredString(font, text, x + 6, y + 3, color);
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    // ------------------------------------------------------------ Mouse

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int slot = 0; slot < SuitGantryBlockEntity.MAX_SUITS; slot++) {
            int number = suitAt(slot);
            int x = left + STACK_X;
            int y = top + STACK_Y + slot * (SLOT_HEIGHT + 4);
            if (number == 0) {
                continue;
            }
            if (isInside(mouseX, mouseY, x + STACK_WIDTH - 15, y + 4, 12, 13)) {
                send(GantryActionPacket.Action.REMOVE, number);
                return true;
            }
            if (isInside(mouseX, mouseY, x + STACK_WIDTH - 15, y + 22, 12, 13)) {
                send(GantryActionPacket.Action.UP, number);
                return true;
            }
            if (isInside(mouseX, mouseY, x + STACK_WIDTH - 15, y + 40, 12, 13)) {
                send(GantryActionPacket.Action.DOWN, number);
                return true;
            }
            if (data.stored().containsKey(number) && isInside(mouseX, mouseY, x + 52, y + 36, 64, 14)) {
                send(GantryActionPacket.Action.WEAR, number);
                onClose();
                return true;
            }
        }
        List<Mark> marks = available();
        for (int row = 0; row < ROWS && row + scroll < marks.size(); row++) {
            if (isInside(mouseX, mouseY, left + LIST_X, top + STACK_Y + row * ROW, LIST_WIDTH, ROW - 1)) {
                send(GantryActionPacket.Action.ADD, marks.get(row + scroll).number());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scroll = Mth.clamp(scroll + (amount > 0.0 ? -1 : 1), 0, Math.max(0, available().size() - ROWS));
        return true;
    }
}
