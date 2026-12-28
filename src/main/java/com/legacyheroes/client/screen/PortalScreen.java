package com.legacyheroes.client.screen;

import com.legacyheroes.client.ClientState;
import com.legacyheroes.client.GuiShapes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.BifrostPlace;
import com.legacyheroes.hero.BifrostTravel;
import com.legacyheroes.network.BifrostPlacePacket;
import com.legacyheroes.network.BifrostScreenPacket;
import com.legacyheroes.network.BifrostTravelPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Dove aprire il portale: un quadrante magico. Le mete stanno sul bordo e girano con la rotella, al centro si vede il mondo scelto;
 * a sinistra i mondi, a destra le coordinate esatte.
 */
public class PortalScreen extends Screen {
    private static final int ORANGE = 0xFF9A2E;
    private static final int GOLD = 0xFFFFD79A;
    private static final int TEXT = 0xFFF2E4D0;
    private static final int MUTED = 0xFFB09878;
    private static final float DIAL = 88.0F;
    private static final float WINDOW = 46.0F;
    private static final int SEATS = 12;
    private static final int SIDE_WIDTH = 96;
    private static final int WORLD_ROW = 18;
    private static final int VISIBLE_WORLDS = 9;

    private BifrostScreenPacket data;
    private ResourceLocation dimension;
    private boolean surface = true;
    private int selected = -1;
    private int scroll;
    private int worldScroll;
    private float turn;
    private final EditBox[] coordinates = new EditBox[3];
    private EditBox placeName;
    private Rune heightButton;
    private int centerX;
    private int centerY;
    private int openTicks;

    private PortalScreen(BifrostScreenPacket data) {
        super(Component.translatable("screen.legacyheroes.portal"));
        this.data = data;
    }

    public static void show(BifrostScreenPacket data) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof PortalScreen screen) {
            screen.data = data;
            screen.selected = -1;
        } else {
            minecraft.setScreen(new PortalScreen(data));
        }
    }

    @Override
    protected void init() {
        centerX = width / 2;
        centerY = height / 2;
        BlockPos here = minecraft.player.blockPosition();
        String[] values = coordinates[0] == null
                ? new String[]{Integer.toString(here.getX()), Integer.toString(here.getY()), Integer.toString(here.getZ())}
                : new String[]{coordinates[0].getValue(), coordinates[1].getValue(), coordinates[2].getValue()};
        if (dimension == null) {
            dimension = minecraft.level.dimension().location();
        }
        int x = right();
        for (int i = 0; i < 3; i++) {
            EditBox box = new EditBox(font, x + 14, centerY - 72 + i * 19, SIDE_WIDTH - 14, 15, Component.literal("XYZ".substring(i, i + 1)));
            box.setMaxLength(12);
            box.setFilter(text -> text.matches("-?\\d*([.,]\\d*)?"));
            box.setValue(values[i]);
            coordinates[i] = addRenderableWidget(box);
        }
        heightButton = addRenderableWidget(new Rune(x, centerY - 14, SIDE_WIDTH, 15, Component.empty(), () -> {
            surface = !surface;
            update();
        }));
        addRenderableWidget(new Rune(x, centerY + 5, SIDE_WIDTH, 15, Component.translatable("screen.legacyheroes.bifrost.here"), () -> {
            selected = -1;
            fill(minecraft.level.dimension().location(), minecraft.player.blockPosition());
        }));
        placeName = new EditBox(font, x, centerY + 38, SIDE_WIDTH, 15, Component.translatable("screen.legacyheroes.bifrost.name"));
        placeName.setMaxLength(BifrostTravel.MAX_NAME_LENGTH);
        placeName.setHint(Component.translatable("screen.legacyheroes.bifrost.name").withStyle(ChatFormatting.DARK_GRAY));
        addRenderableWidget(placeName);
        addRenderableWidget(new Rune(x, centerY + 57, SIDE_WIDTH, 15, Component.translatable("screen.legacyheroes.bifrost.save"), () -> {
            if (!placeName.getValue().isBlank()) {
                ModNetwork.CHANNEL.sendToServer(new BifrostPlacePacket(placeName.getValue().strip(), false));
                placeName.setValue("");
            }
        }));
        update();
    }

    private int right() {
        return centerX + Math.round(DIAL) + 24;
    }

    private int left() {
        return centerX - Math.round(DIAL) - 24 - SIDE_WIDTH;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        openTicks++;
    }

    /** Pulsante senza spigoli: una riga luminosa che si accende quando ci si passa sopra. */
    private final class Rune extends AbstractButton {
        private final Runnable action;

        private Rune(int x, int y, int width, int height, Component message, Runnable action) {
            super(x, y, width, height, message);
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean lit = isHoveredOrFocused();
            graphics.fill(getX() + 2, getY(), getX() + width - 2, getY() + height, lit ? 0xD05A2A0C : 0xB0241208);
            graphics.fill(getX(), getY() + 2, getX() + 1, getY() + height - 2, 0xFF000000 | ORANGE);
            graphics.fill(getX() + width - 1, getY() + 2, getX() + width, getY() + height - 2, 0xFF000000 | ORANGE);
            graphics.drawCenteredString(font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, lit ? 0xFFFFFFFF : GOLD);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // ------------------------------------------------------------ Meta

    private void fill(ResourceLocation world, BlockPos position) {
        dimension = world;
        coordinates[0].setValue(Integer.toString(position.getX()));
        coordinates[1].setValue(Integer.toString(position.getY()));
        coordinates[2].setValue(Integer.toString(position.getZ()));
        update();
    }

    private void update() {
        heightButton.setMessage(Component.translatable(surface ? "screen.legacyheroes.bifrost.surface" : "screen.legacyheroes.bifrost.exact"));
        coordinates[1].setEditable(!surface);
        coordinates[1].setTextColor(surface ? 0x7A6650 : 0xE0E0E0);
    }

    private double coordinate(int index) {
        String text = coordinates[index].getValue().replace(',', '.');
        double value = Double.parseDouble(text);
        return index != 1 && !text.contains(".") ? value + 0.5 : value;
    }

    private boolean isValid() {
        for (int i = 0; i < 3; i++) {
            if ((i != 1 || !surface) && !coordinates[i].getValue().matches("-?\\d+([.,]\\d+)?")) {
                return false;
            }
        }
        return true;
    }

    private void openPortal() {
        if (isValid()) {
            ModNetwork.CHANNEL.sendToServer(new BifrostTravelPacket(dimension, coordinate(0), surface ? 0.0 : coordinate(1), coordinate(2), surface));
            onClose();
        }
    }

    // ------------------------------------------------------------ Disegno

    /** Dove sta sul bordo la meta numero {@code seat} fra quelle visibili. */
    private float seatAngle(int seat) {
        return Mth.TWO_PI * seat / Mth.clamp(data.places().size(), 1, SEATS) - Mth.HALF_PI + turn;
    }

    private int seatAt(double mouseX, double mouseY) {
        for (int seat = 0; seat < Math.min(SEATS, data.places().size()); seat++) {
            double x = centerX + Mth.cos(seatAngle(seat)) * DIAL;
            double y = centerY + Mth.sin(seatAngle(seat)) * DIAL;
            if (Math.hypot(mouseX - x, mouseY - y) < 11.0) {
                return seat;
            }
        }
        return -1;
    }

    private int placeOf(int seat) {
        return data.places().size() <= SEATS ? seat : Math.floorMod(seat + scroll, data.places().size());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float time = ClientState.ticks() + partialTick;
        float open = HeroMotion.smooth(Math.min(1.0F, (openTicks + partialTick) / 8.0F));
        turn += (0.0F - turn) * 0.25F;
        graphics.fill(0, 0, width, height, 0x90080402);
        GuiShapes.disc(graphics, centerX, centerY, DIAL * 1.7F * open, 0xE0100703, 0x00100703);
        GuiShapes.mandala(graphics, centerX, centerY, DIAL * 1.32F * open, time, ORANGE, 0.5F);
        GuiShapes.ring(graphics, centerX, centerY, DIAL * open - 0.8F, DIAL * open + 0.8F, 0xC0FFB050);

        // La finestra al centro: il cielo e la terra del mondo scelto, che ruotano piano
        int world = BifrostScreen.worldColor(dimension);
        boolean overDoor = Math.hypot(mouseX - centerX, mouseY - centerY) < WINDOW;
        for (int layer = 0; layer < 5; layer++) {
            float size = WINDOW * open * (1.0F - layer * 0.17F);
            float spin = time * 0.012F * (layer % 2 == 0 ? 1 : -1);
            for (int i = 0; i < 6; i++) {
                float from = spin + Mth.TWO_PI * i / 6.0F;
                GuiShapes.arc(graphics, centerX, centerY, 0.0F, size, from, from + 0.75F, 0x20000000 | world & 0xFFFFFF, 0x55000000 | darker(world, 0.35F + 0.13F * layer));
            }
        }
        GuiShapes.ring(graphics, centerX, centerY, WINDOW * open, WINDOW * open + (overDoor ? 4.0F : 2.5F), overDoor ? 0xFFFFE6B0 : 0xFF000000 | ORANGE);
        graphics.drawCenteredString(font, title, centerX, centerY - Math.round(DIAL) - 34, GOLD);

        int hoveredSeat = seatAt(mouseX, mouseY);
        for (int seat = 0; seat < Math.min(SEATS, data.places().size()); seat++) {
            BifrostPlace place = data.places().get(placeOf(seat));
            boolean chosen = placeOf(seat) == selected;
            float x = centerX + Mth.cos(seatAngle(seat)) * DIAL * open;
            float y = centerY + Mth.sin(seatAngle(seat)) * DIAL * open;
            float size = chosen ? 9.0F : seat == hoveredSeat ? 8.0F : 6.5F;
            int color = BifrostScreen.worldColor(place.dimension());
            GuiShapes.disc(graphics, x, y, size + 6.0F, 0x90000000 | color & 0xFFFFFF, color & 0xFFFFFF);
            GuiShapes.disc(graphics, x, y, size, 0xFFFFFFFF, color);
            GuiShapes.ring(graphics, x, y, size, size + 1.5F, chosen ? 0xFFFFFFFF : 0xFF000000 | ORANGE);
            String icon = switch (place.kind()) {
                case HOME -> "H";
                case SPAWN -> place.dimension().getNamespace().equals(com.legacyheroes.LegacyHeroes.MOD_ID)
                        ? BifrostScreen.placeName(place).getString().substring(0, 1).toUpperCase(Locale.ROOT) : "S";
                case LAST -> "<";
                case SAVED -> place.name().substring(0, 1).toUpperCase(Locale.ROOT);
            };
            graphics.drawString(font, icon, Math.round(x) - font.width(icon) / 2, Math.round(y) - 4, 0xFF201008, false);
        }

        renderWorlds(graphics, mouseX, mouseY);
        heading(graphics, "coordinates", right(), centerY - 88);
        for (int i = 0; i < 3; i++) {
            graphics.drawString(font, "XYZ".substring(i, i + 1), right() + 2, centerY - 68 + i * 19, GOLD, false);
        }
        heading(graphics, "places", right(), centerY + 26);
        super.render(graphics, mouseX, mouseY, partialTick);

        Component name = selected >= 0 && selected < data.places().size() ? BifrostScreen.placeName(data.places().get(selected)) : BifrostScreen.worldName(dimension);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(name.getString(), 78), centerX, centerY - 14, 0xFFFFFFFF);
        String position = coordinates[0].getValue() + " " + (surface ? "~" : coordinates[1].getValue()) + " " + coordinates[2].getValue();
        graphics.drawCenteredString(font, font.plainSubstrByWidth(position, 84), centerX, centerY - 2, 0xFFE8D8C0);
        graphics.drawCenteredString(font, Component.translatable("screen.legacyheroes.portal.open").withStyle(ChatFormatting.BOLD), centerX, centerY + 12, isValid() ? overDoor ? 0xFFFFFFFF : 0xFFFFC05A : 0xFF6A5A48);
        graphics.drawCenteredString(font, Component.translatable("screen.legacyheroes.portal.hint"), centerX, centerY + Math.round(DIAL) + 28, MUTED);
        if (hoveredSeat >= 0) {
            BifrostPlace place = data.places().get(placeOf(hoveredSeat));
            List<Component> lines = new ArrayList<>(List.of(BifrostScreen.placeName(place),
                    Component.literal(place.position().toShortString()).withStyle(ChatFormatting.GRAY),
                    BifrostScreen.worldName(place.dimension()).copy().withStyle(ChatFormatting.GOLD)));
            if (place.kind() == BifrostPlace.Kind.SAVED) {
                lines.add(Component.translatable("screen.legacyheroes.portal.forget").withStyle(ChatFormatting.DARK_RED));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private void heading(GuiGraphics graphics, String key, int x, int y) {
        graphics.drawString(font, Component.translatable("screen.legacyheroes.bifrost." + key), x, y, MUTED, false);
    }

    private int worldAt(double mouseX, double mouseY) {
        int row = Mth.floor((mouseY - centerY + 76) / WORLD_ROW);
        return mouseX >= left() && mouseX < left() + SIDE_WIDTH && row >= 0 && row < VISIBLE_WORLDS && row + worldScroll < data.dimensions().size() ? row + worldScroll : -1;
    }

    private void renderWorlds(GuiGraphics graphics, int mouseX, int mouseY) {
        heading(graphics, "worlds", left(), centerY - 88);
        for (int row = 0; row < VISIBLE_WORLDS && row + worldScroll < data.dimensions().size(); row++) {
            ResourceLocation id = data.dimensions().get(row + worldScroll);
            int y = centerY - 76 + row * WORLD_ROW;
            boolean chosen = id.equals(dimension);
            boolean hovered = worldAt(mouseX, mouseY) == row + worldScroll;
            int color = BifrostScreen.worldColor(id);
            if (chosen || hovered) {
                GuiShapes.disc(graphics, left() + 8, y + 8, 11.0F, 0xB0000000 | color & 0xFFFFFF, color & 0xFFFFFF);
            }
            GuiShapes.disc(graphics, left() + 8, y + 8, chosen ? 6.0F : 5.0F, 0xFFFFFFFF, color);
            GuiShapes.ring(graphics, left() + 8, y + 8, chosen ? 6.0F : 5.0F, chosen ? 7.5F : 6.0F, chosen ? 0xFFFFFFFF : 0xFF000000 | ORANGE);
            graphics.drawString(font, font.plainSubstrByWidth(BifrostScreen.worldName(id).getString(), SIDE_WIDTH - 20), left() + 20, y + 4, chosen ? GOLD : hovered ? 0xFFFFFFFF : TEXT, false);
        }
    }

    private static int darker(int color, float amount) {
        int red = Math.round((color >> 16 & 0xFF) * amount);
        int green = Math.round((color >> 8 & 0xFF) * amount);
        int blue = Math.round((color & 0xFF) * amount);
        return red << 16 | green << 8 | blue;
    }

    // ------------------------------------------------------------ Mouse e tastiera

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int seat = seatAt(mouseX, mouseY);
        if (seat >= 0) {
            BifrostPlace place = data.places().get(placeOf(seat));
            if (button == 1 && place.kind() == BifrostPlace.Kind.SAVED) {
                ModNetwork.CHANNEL.sendToServer(new BifrostPlacePacket(place.name(), true));
            } else {
                selected = placeOf(seat);
                fill(place.dimension(), place.position());
            }
            click(1.2F);
            return true;
        }
        int world = worldAt(mouseX, mouseY);
        if (world >= 0) {
            dimension = data.dimensions().get(world);
            selected = -1;
            click(1.0F);
            return true;
        }
        if (Math.hypot(mouseX - centerX, mouseY - centerY) < WINDOW) {
            openPortal();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void click(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, 0.8F));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int step = amount > 0.0 ? -1 : 1;
        if (mouseX < left() + SIDE_WIDTH + 10) {
            worldScroll = Mth.clamp(worldScroll + step, 0, Math.max(0, data.dimensions().size() - VISIBLE_WORLDS));
        } else if (data.places().size() > SEATS) {
            // Il quadrante scatta di un posto e poi ci arriva scorrendo
            scroll += step;
            turn += step * Mth.TWO_PI / SEATS;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !placeName.isFocused()) {
            openPortal();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }
}
