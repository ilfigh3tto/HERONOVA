package com.legacyheroes.client.screen;

import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.IronManAbilities;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.ArmoryActionPacket;
import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.SuitCommands;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/** Sala delle armature: griglia di tutte le Mark, anteprima 3D, poteri, materiali e pulsante per costruire o indossare. */
public class ArmoryScreen extends Screen {
    private static final int WIDTH = 392;
    private static final int HEIGHT = 222;
    private static final int COLUMNS = 9;
    private static final int CELL_WIDTH = 22;
    private static final int CELL_HEIGHT = 26;
    private static final int GRID_X = 10;
    private static final int GRID_Y = 24;
    private static final int DETAIL_X = 218;
    private static final int ACCENT = 0xFF5FE3FF;
    private static final int MUTED = 0xFF8FA3B3;
    private static final int GOOD = 0xFF7CE38B;
    private static final int BAD = 0xFFFF6A5A;

    private ArmoryPacket data;
    private final List<Mark> marks = List.copyOf(Marks.all());
    private Mark selected;
    private ArmorStand mannequin;
    private Button actionButton;
    private int left;
    private int top;

    private ArmoryScreen(ArmoryPacket data) {
        super(Component.translatable("screen.legacyheroes." + data.mode().name().toLowerCase(Locale.ROOT)));
        this.data = data;
        Mark last = Marks.get(data.selected());
        selected = last != null ? last : nextToBuild(data);
    }

    private Mark nextToBuild(ArmoryPacket packet) {
        return marks.stream().filter(mark -> !packet.built().contains(mark.number())).findFirst().orElse(marks.get(0));
    }

    public static void receive(ArmoryPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ArmoryScreen screen) {
            screen.data = packet;
            screen.updateButton();
        } else if (packet.open()) {
            minecraft.setScreen(new ArmoryScreen(packet));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        actionButton = addRenderableWidget(Button.builder(Component.empty(), button -> act())
                .bounds(left + DETAIL_X, top + HEIGHT - 26, WIDTH - DETAIL_X - 10, 18).build());
        select(selected);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Sceglie la Mark mostrata a destra. */
    public void select(Mark mark) {
        selected = mark;
        mannequin = new ArmorStand(minecraft.level, 0.0, 0.0, 0.0);
        mannequin.setInvisible(true);
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            mannequin.setItemSlot(type.getSlot(), new ItemStack(ModItems.markPiece(mark, type)));
        }
        updateButton();
    }

    private void act() {
        boolean build = data.mode() == ArmoryPacket.Mode.FABRICATOR;
        ArmoryActionPacket.Action action = build ? ArmoryActionPacket.Action.BUILD
                : data.mode() == ArmoryPacket.Mode.CASE ? ArmoryActionPacket.Action.ASSIGN : ArmoryActionPacket.Action.WEAR;
        ModNetwork.CHANNEL.sendToServer(new ArmoryActionPacket(action, selected.number(), data.pos()));
        if (!build) {
            onClose();
        }
    }

    // ------------------------------------------------------------ Condizioni, solo per l'aspetto: decide il server

    private boolean isUnlocked() {
        return selected.requires() == 0 || data.built().contains(selected.requires());
    }

    private boolean canBuild() {
        LocalPlayer player = minecraft.player;
        if (selected.assembly() == Mark.Assembly.MANUAL || data.stored().containsKey(selected.number())) {
            return false;
        }
        return player.isCreative() || isUnlocked()
                && data.fabricatorEnergy() >= Marks.tier(selected).energy()
                && Marks.tier(selected).costs().stream().allMatch(cost -> owned(cost) >= cost.count());
    }

    private int owned(Mark.Cost cost) {
        return minecraft.player.getInventory().countItem(SuitCommands.itemOf(cost));
    }

    private void updateButton() {
        if (actionButton == null) {
            return;
        }
        if (data.mode() == ArmoryPacket.Mode.FABRICATOR) {
            actionButton.setMessage(Component.translatable("screen.legacyheroes.build"));
            actionButton.active = canBuild();
        } else {
            boolean suitCase = data.mode() == ArmoryPacket.Mode.CASE;
            // Le armature rigide si indossano solo passando sulla piattaforma
            boolean callable = suitCase || selected.assembly() != Mark.Assembly.GANTRY;
            actionButton.setMessage(Component.translatable(suitCase ? "screen.legacyheroes.assign" : "screen.legacyheroes.wear"));
            actionButton.active = data.stored().containsKey(selected.number()) && callable;
        }
    }

    // ------------------------------------------------------------ Disegno

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xF0101822);
        graphics.fill(left, top, left + WIDTH, top + 1, ACCENT);
        graphics.fill(left, top + HEIGHT - 1, left + WIDTH, top + HEIGHT, 0xFF24465A);
        graphics.fill(left + DETAIL_X - 6, top + 8, left + DETAIL_X - 5, top + HEIGHT - 8, 0xFF24465A);
        graphics.drawString(font, title, left + GRID_X, top + 9, ACCENT, false);
        String count = data.stored().size() + "/" + marks.size();
        graphics.drawString(font, count, left + DETAIL_X - 14 - font.width(count), top + 9, MUTED, false);

        Mark hovered = null;
        for (int i = 0; i < marks.size(); i++) {
            if (drawCell(graphics, i, mouseX, mouseY)) {
                hovered = marks.get(i);
            }
        }
        drawDetails(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hovered != null) {
            graphics.renderTooltip(font, hovered.displayName(), mouseX, mouseY);
        }
    }

    private int cellX(int index) {
        return left + GRID_X + index % COLUMNS * CELL_WIDTH;
    }

    private int cellY(int index) {
        return top + GRID_Y + index / COLUMNS * CELL_HEIGHT;
    }

    private boolean drawCell(GuiGraphics graphics, int index, int mouseX, int mouseY) {
        Mark mark = marks.get(index);
        int x = cellX(index);
        int y = cellY(index);
        boolean stored = data.stored().containsKey(mark.number());
        boolean hovered = mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 24;
        int border = mark == selected ? 0xFFFFFFFF : stored ? ACCENT : hovered ? 0xFF5A7488 : 0xFF2A3947;
        graphics.fill(x, y, x + 20, y + 24, border);
        graphics.fill(x + 1, y + 1, x + 19, y + 23, stored ? 0xFF1B3442 : 0xFF161F2A);
        graphics.renderFakeItem(new ItemStack(ModItems.markPiece(mark, ArmorItem.Type.HELMET)), x + 2, y + 1);
        if (!data.built().contains(mark.number())) {
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 200.0F);
            graphics.fill(x + 1, y + 1, x + 19, y + 17, 0x90101822);
            graphics.pose().popPose();
        }
        drawScaled(graphics, Component.literal(Integer.toString(mark.number())), x + 10, y + 18, 0.6F, stored ? ACCENT : MUTED, true);
        return hovered;
    }

    private void drawDetails(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = left + DETAIL_X;
        int y = top + 9;
        graphics.drawString(font, selected.displayName(), x, y, 0xFFFFFFFF, false);
        drawScaled(graphics, Component.literal(selected.film()), x, y + 11, 0.7F, MUTED, false);

        // Modello in rotazione
        float angle = (Util.getMillis() % 9_000L) / 9_000.0F * Mth.TWO_PI;
        graphics.fill(x, top + 32, x + 62, top + 122, 0xFF0B1119);
        InventoryScreen.renderEntityInInventory(graphics, x + 31, top + 114, 38,
                new Quaternionf().rotateZ(Mth.PI).rotateY(angle), null, mannequin);

        int column = x + 68;
        int line = top + 33;
        Component assembly = Component.translatable("legacyheroes.assembly."
                + selected.assembly().name().toLowerCase(Locale.ROOT));
        for (var part : font.split(assembly, Math.round((WIDTH - DETAIL_X - 76) / 0.7F))) {
            graphics.pose().pushPose();
            graphics.pose().translate(column, line, 0.0F);
            graphics.pose().scale(0.7F, 0.7F, 1.0F);
            graphics.drawString(font, part, 0, 0, 0xFFD5E6F0, false);
            graphics.pose().popPose();
            line += 7;
        }
        line += 3;
        drawScaled(graphics, Component.translatable("screen.legacyheroes.speed",
                Math.round(selected.boost() * 72.0)), column, line, 0.7F, MUTED, false);
        drawScaled(graphics, Component.translatable("screen.legacyheroes.power",
                String.format("%.0f%%", selected.power() * 100.0F)), column, line + 8, 0.7F, MUTED, false);
        drawScaled(graphics, Component.translatable("screen.legacyheroes.battery",
                String.format("%.1f MFE", selected.capacity() / 1_000_000.0)), column, line + 16, 0.7F, MUTED, false);
        Integer energy = data.stored().get(selected.number());
        if (energy != null) {
            int percent = Math.round(100.0F * energy / selected.capacity());
            drawScaled(graphics, Component.translatable("screen.legacyheroes.ready", percent), column, line + 26, 0.7F, GOOD, false);
        }

        drawAbilities(graphics, x, top + 127, mouseX, mouseY);
        if (data.mode() == ArmoryPacket.Mode.FABRICATOR) {
            drawCosts(graphics, x, top + 153, mouseX, mouseY);
        } else if (energy == null) {
            Component hint = Component.translatable("screen.legacyheroes.not_built");
            graphics.drawWordWrap(font, hint, x, top + 156, WIDTH - DETAIL_X - 10, MUTED);
        }
    }

    private void drawAbilities(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        for (String id : selected.abilities().values()) {
            Ability ability = IronManAbilities.get(id);
            graphics.fill(x, y, x + 22, y + 22, 0xFF24465A);
            graphics.blit(ability.icon(), x + 1, y + 1, 0.0F, 0.0F, 20, 20, 20, 20);
            if (mouseX >= x && mouseX < x + 22 && mouseY >= y && mouseY < y + 22) {
                graphics.renderTooltip(font, Component.translatable(ability.translationKey()), mouseX, mouseY);
            }
            x += 25;
        }
    }

    private void drawCosts(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        if (selected.assembly() == Mark.Assembly.MANUAL) {
            graphics.drawWordWrap(font, Component.translatable("message.legacyheroes.build_by_hand"),
                    x, y, WIDTH - DETAIL_X - 10, MUTED);
            return;
        }
        int itemX = x;
        for (Mark.Cost cost : Marks.tier(selected).costs()) {
            ItemStack stack = new ItemStack(SuitCommands.itemOf(cost));
            boolean enough = owned(cost) >= cost.count() || minecraft.player.isCreative();
            graphics.renderFakeItem(stack, itemX, y);
            drawScaled(graphics, Component.literal("x" + cost.count()), itemX + 8, y + 17, 0.7F, enough ? GOOD : BAD, true);
            if (mouseX >= itemX && mouseX < itemX + 18 && mouseY >= y && mouseY < y + 18) {
                graphics.renderTooltip(font, stack.getHoverName(), mouseX, mouseY);
            }
            itemX += 27;
        }
        int required = Marks.tier(selected).energy();
        boolean powered = data.fabricatorEnergy() >= required || minecraft.player.isCreative();
        drawScaled(graphics, Component.translatable("screen.legacyheroes.energy_cost",
                String.format("%,d", required), String.format("%,d", data.fabricatorEnergy())),
                x, y + 26, 0.7F, powered ? GOOD : BAD, false);
        if (!isUnlocked() && !minecraft.player.isCreative()) {
            drawScaled(graphics, Component.translatable("message.legacyheroes.needs_previous",
                    Marks.get(selected.requires()).displayName()), x, y + 34, 0.7F, BAD, false);
        }
    }

    private void drawScaled(GuiGraphics graphics, Component text, int x, int y, float scale, int color, boolean centered) {
        graphics.pose().pushPose();
        // Sopra le icone degli oggetti, che sono disegnate in rilievo
        graphics.pose().translate(x, y, 250.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, centered ? -font.width(text) / 2 : 0, 0, color, false);
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = 0; i < marks.size(); i++) {
            if (mouseX >= cellX(i) && mouseX < cellX(i) + 20 && mouseY >= cellY(i) && mouseY < cellY(i) + 24) {
                select(marks.get(i));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
