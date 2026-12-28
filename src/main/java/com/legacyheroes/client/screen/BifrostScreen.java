package com.legacyheroes.client.screen;

import com.legacyheroes.hero.BifrostPlace;
import com.legacyheroes.hero.BifrostTravel;
import com.legacyheroes.network.BifrostPlacePacket;
import com.legacyheroes.network.BifrostScreenPacket;
import com.legacyheroes.network.BifrostTravelPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** La rotta del Bifrost: a sinistra i mondi, al centro le mete note, a destra le coordinate esatte. */
public class BifrostScreen extends Screen {
    private static final int WIDTH = 360;
    private static final int HEIGHT = 216;
    private static final int ROW = 16;
    private static final int LIST_Y = 38;
    private static final int VISIBLE_ROWS = 10;
    private static final int WORLDS_X = 10;
    private static final int WORLDS_WIDTH = 108;
    private static final int PLACES_X = 126;
    private static final int PLACES_WIDTH = 116;
    private static final int FORM_X = 250;
    private static final int FORM_WIDTH = 100;
    private static final int GOLD = 0xFFFFD75E;
    private static final int MUTED = 0xFF8FA0B8;
    private static final int TEXT = 0xFFE6ECF5;

    private BifrostScreenPacket data;
    private ResourceLocation dimension;
    private boolean surface = true;
    private final EditBox[] coordinates = new EditBox[3];
    private EditBox placeName;
    private Button travelButton;
    private Button heightButton;
    private int left;
    private int top;
    private int worldScroll;
    private int placeScroll;

    private BifrostScreen(BifrostScreenPacket data) {
        super(Component.translatable("screen.legacyheroes.bifrost"));
        this.data = data;
    }

    public static void show(BifrostScreenPacket data) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof BifrostScreen screen) {
            screen.data = data;
        } else {
            minecraft.setScreen(new BifrostScreen(data));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        BlockPos here = minecraft.player.blockPosition();
        String[] values = coordinates[0] == null
                ? new String[]{Integer.toString(here.getX()), Integer.toString(here.getY()), Integer.toString(here.getZ())}
                : new String[]{coordinates[0].getValue(), coordinates[1].getValue(), coordinates[2].getValue()};
        if (dimension == null) {
            dimension = minecraft.level.dimension().location();
        }
        for (int i = 0; i < 3; i++) {
            EditBox box = new EditBox(font, left + FORM_X + 14, top + LIST_Y + i * 20, FORM_WIDTH - 14, 16,
                    Component.literal("XYZ".substring(i, i + 1)));
            box.setMaxLength(12);
            box.setFilter(text -> text.matches("-?\\d*([.,]\\d*)?"));
            box.setValue(values[i]);
            box.setResponder(text -> updateButtons());
            coordinates[i] = addRenderableWidget(box);
        }
        heightButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
            surface = !surface;
            updateButtons();
        }).bounds(left + FORM_X, top + LIST_Y + 62, FORM_WIDTH, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.legacyheroes.bifrost.here"), button -> fill(
                minecraft.level.dimension().location(), minecraft.player.blockPosition()))
                .bounds(left + FORM_X, top + LIST_Y + 82, FORM_WIDTH, 16).build());
        travelButton = addRenderableWidget(Button.builder(Component.translatable("screen.legacyheroes.bifrost.travel"),
                button -> travel()).bounds(left + FORM_X, top + LIST_Y + 104, FORM_WIDTH, 20).build());

        placeName = new EditBox(font, left + FORM_X, top + HEIGHT - 48, FORM_WIDTH, 16, Component.translatable("screen.legacyheroes.bifrost.name"));
        placeName.setMaxLength(BifrostTravel.MAX_NAME_LENGTH);
        placeName.setHint(Component.translatable("screen.legacyheroes.bifrost.name").withStyle(ChatFormatting.DARK_GRAY));
        addRenderableWidget(placeName);
        addRenderableWidget(Button.builder(Component.translatable("screen.legacyheroes.bifrost.save"), button -> {
            if (!placeName.getValue().isBlank()) {
                ModNetwork.CHANNEL.sendToServer(new BifrostPlacePacket(placeName.getValue().strip(), false));
                placeName.setValue("");
            }
        }).bounds(left + FORM_X, top + HEIGHT - 28, FORM_WIDTH, 16).build());
        updateButtons();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------ Azioni

    private void fill(ResourceLocation world, BlockPos position) {
        dimension = world;
        coordinates[0].setValue(Integer.toString(position.getX()));
        coordinates[1].setValue(Integer.toString(position.getY()));
        coordinates[2].setValue(Integer.toString(position.getZ()));
        updateButtons();
    }

    /** I numeri interi indicano il centro del blocco, quelli con la virgola il punto esatto. */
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

    private void updateButtons() {
        if (heightButton != null && travelButton != null) {
            heightButton.setMessage(Component.translatable(surface
                    ? "screen.legacyheroes.bifrost.surface" : "screen.legacyheroes.bifrost.exact"));
            coordinates[1].setEditable(!surface);
            coordinates[1].setTextColor(surface ? 0x606C7C : 0xE0E0E0);
            travelButton.active = isValid();
        }
    }

    private void travel() {
        if (isValid()) {
            ModNetwork.CHANNEL.sendToServer(new BifrostTravelPacket(dimension, coordinate(0),
                    surface ? 0.0 : coordinate(1), coordinate(2), surface));
            onClose();
        }
    }

    // ------------------------------------------------------------ Disegno

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xF00C1020);
        float time = (Util.getMillis() % 6_000L) / 6_000.0F;
        for (int x = 0; x < WIDTH; x += 2) {
            int color = 0xFF000000 | Mth.hsvToRgb(((float) x / WIDTH + time) % 1.0F, 0.7F, 1.0F);
            graphics.fill(left + x, top, left + x + 2, top + 2, color);
            graphics.fill(left + x, top + HEIGHT - 2, left + x + 2, top + HEIGHT, color);
        }
        graphics.drawString(font, title, left + WORLDS_X, top + 10, GOLD, false);
        graphics.fill(left + PLACES_X - 5, top + 24, left + PLACES_X - 4, top + HEIGHT - 10, 0xFF2B3654);
        graphics.fill(left + FORM_X - 5, top + 24, left + FORM_X - 4, top + HEIGHT - 10, 0xFF2B3654);
        header(graphics, "worlds", WORLDS_X);
        header(graphics, "places", PLACES_X);
        header(graphics, "coordinates", FORM_X);
        for (int i = 0; i < 3; i++) {
            graphics.drawString(font, "XYZ".substring(i, i + 1), left + FORM_X + 2, top + LIST_Y + 4 + i * 20, GOLD, false);
        }

        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int world = row + worldScroll;
            if (world < data.dimensions().size()) {
                ResourceLocation id = data.dimensions().get(world);
                boolean selected = id.equals(dimension);
                rowBackground(graphics, WORLDS_X, WORLDS_WIDTH, row, selected, mouseX, mouseY);
                graphics.fill(left + WORLDS_X + 3, rowY(row) + 4, left + WORLDS_X + 9, rowY(row) + 10, worldColor(id));
                drawClipped(graphics, worldName(id), WORLDS_X + 13, row, WORLDS_WIDTH - 16, selected ? GOLD : TEXT);
            }
            int index = row + placeScroll;
            if (index < data.places().size()) {
                BifrostPlace place = data.places().get(index);
                rowBackground(graphics, PLACES_X, PLACES_WIDTH, row, false, mouseX, mouseY);
                graphics.fill(left + PLACES_X + 3, rowY(row) + 4, left + PLACES_X + 9, rowY(row) + 10, worldColor(place.dimension()));
                boolean removable = place.kind() == BifrostPlace.Kind.SAVED;
                drawClipped(graphics, placeName(place), PLACES_X + 13, row, PLACES_WIDTH - (removable ? 28 : 16), TEXT);
                if (removable) {
                    graphics.drawString(font, "x", left + PLACES_X + PLACES_WIDTH - 10, rowY(row) + 3, 0xFFFF7A6A, false);
                }
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        int hovered = rowAt(mouseX, mouseY, PLACES_X, PLACES_WIDTH) + placeScroll;
        if (rowAt(mouseX, mouseY, PLACES_X, PLACES_WIDTH) >= 0 && hovered < data.places().size()) {
            BifrostPlace place = data.places().get(hovered);
            graphics.renderComponentTooltip(font, List.of(placeName(place),
                    Component.literal(place.position().toShortString()).withStyle(ChatFormatting.GRAY),
                    worldName(place.dimension()).copy().withStyle(ChatFormatting.DARK_AQUA)), mouseX, mouseY);
        }
    }

    private void header(GuiGraphics graphics, String key, int x) {
        graphics.drawString(font, Component.translatable("screen.legacyheroes.bifrost." + key), left + x, top + 26, MUTED, false);
    }

    private int rowY(int row) {
        return top + LIST_Y + row * ROW;
    }

    private int rowAt(double mouseX, double mouseY, int x, int rowWidth) {
        int row = Mth.floor((mouseY - top - LIST_Y) / ROW);
        return mouseX >= left + x && mouseX < left + x + rowWidth && row >= 0 && row < VISIBLE_ROWS ? row : -1;
    }

    private void rowBackground(GuiGraphics graphics, int x, int rowWidth, int row, boolean selected, int mouseX, int mouseY) {
        int color = selected ? 0xFF33406A : rowAt(mouseX, mouseY, x, rowWidth) == row ? 0xFF232C4A : 0xFF161C31;
        graphics.fill(left + x, rowY(row), left + x + rowWidth, rowY(row) + ROW - 2, color);
    }

    private void drawClipped(GuiGraphics graphics, Component text, int x, int row, int maxWidth, int color) {
        String shown = font.plainSubstrByWidth(text.getString(), maxWidth);
        graphics.drawString(font, shown, left + x, rowY(row) + 3, color, false);
    }

    static Component worldName(ResourceLocation id) {
        String words = id.getPath().replace('_', ' ').replace('/', ' ');
        String fallback = words.isEmpty() ? id.toString() : Character.toUpperCase(words.charAt(0)) + words.substring(1);
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath().replace('/', '.'), fallback);
    }

    static Component placeName(BifrostPlace place) {
        if (place.kind() == BifrostPlace.Kind.SPAWN && place.dimension().getNamespace().equals(com.legacyheroes.LegacyHeroes.MOD_ID)) {
            return worldName(place.dimension());
        }
        return place.kind() == BifrostPlace.Kind.SAVED ? Component.literal(place.name())
                : Component.translatable("screen.legacyheroes.bifrost.place." + place.kind().name().toLowerCase(Locale.ROOT));
    }

    static int worldColor(ResourceLocation id) {
        return 0xFF000000 | switch (id.toString()) {
            case "legacyheroes:orbita" -> 0x8CA2F4;
            case "legacyheroes:officina" -> 0xFFAE45;
            case "legacyheroes:vetria" -> 0x8CF6FF;
            case "legacyheroes:ferralto" -> 0xE78368;
            case "minecraft:overworld" -> 0x5CC46A;
            case "minecraft:the_nether" -> 0xE0503A;
            case "minecraft:the_end" -> 0xE8E39A;
            default -> Mth.hsvToRgb((id.hashCode() & 0xFF) / 255.0F, 0.6F, 0.95F);
        };
    }

    // ------------------------------------------------------------ Mouse e tastiera

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int world = rowAt(mouseX, mouseY, WORLDS_X, WORLDS_WIDTH);
        if (world >= 0 && world + worldScroll < data.dimensions().size()) {
            dimension = data.dimensions().get(world + worldScroll);
            playClick();
            return true;
        }
        int row = rowAt(mouseX, mouseY, PLACES_X, PLACES_WIDTH);
        if (row >= 0 && row + placeScroll < data.places().size()) {
            BifrostPlace place = data.places().get(row + placeScroll);
            boolean onCross = mouseX >= left + PLACES_X + PLACES_WIDTH - 14;
            if (place.kind() == BifrostPlace.Kind.SAVED && onCross) {
                ModNetwork.CHANNEL.sendToServer(new BifrostPlacePacket(place.name(), true));
            } else {
                fill(place.dimension(), place.position());
            }
            playClick();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void playClick() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int step = amount > 0.0 ? -1 : 1;
        if (mouseX < left + PLACES_X - 4) {
            worldScroll = Mth.clamp(worldScroll + step, 0, Math.max(0, data.dimensions().size() - VISIBLE_ROWS));
        } else {
            placeScroll = Mth.clamp(placeScroll + step, 0, Math.max(0, data.places().size() - VISIBLE_ROWS));
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !placeName.isFocused()) {
            travel();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }
}
