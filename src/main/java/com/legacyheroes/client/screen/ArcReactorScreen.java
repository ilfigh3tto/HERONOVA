package com.legacyheroes.client.screen;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.ArcReactorBlockEntity;
import com.legacyheroes.block.ArcReactorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class ArcReactorScreen extends AbstractContainerScreen<ArcReactorMenu> {
    private static final ResourceLocation TEXTURE = LegacyHeroes.id("textures/gui/arc_reactor.png");
    private static final int CORE_SIZE = 48;
    private static final int CORE_X = 64;
    private static final int CORE_Y = 20;
    private static final int BAR_X = 146;
    private static final int BAR_Y = 18;
    private static final int BAR_WIDTH = 14;
    private static final int BAR_HEIGHT = 52;
    private static final int FUEL_X = 26;
    private static final int FUEL_Y = 56;
    private static final int FUEL_WIDTH = 16;

    public ArcReactorScreen(ArcReactorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (menu.getBurnTime() > 0) {
            // Nucleo acceso, disegnato a destra della finestra nella texture
            graphics.blit(TEXTURE, leftPos + CORE_X, topPos + CORE_Y, 176, 0, CORE_SIZE, CORE_SIZE);
            int fuelWidth = Math.max(1, FUEL_WIDTH * menu.getBurnTime() / ArcReactorBlockEntity.TICKS_PER_INGOT);
            graphics.fill(leftPos + FUEL_X, topPos + FUEL_Y,
                    leftPos + FUEL_X + fuelWidth, topPos + FUEL_Y + 2, 0xFFFFB13B);
        }
        int filled = (int) ((long) BAR_HEIGHT * menu.getEnergy() / ArcReactorBlockEntity.CAPACITY);
        graphics.blit(TEXTURE, leftPos + BAR_X, topPos + BAR_Y + BAR_HEIGHT - filled,
                176, 48 + BAR_HEIGHT - filled, BAR_WIDTH, filled);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFBFEFFF, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF9FB2C2, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("tooltip.legacyheroes.energy",
                    String.format("%,d", menu.getEnergy()),
                    String.format("%,d", ArcReactorBlockEntity.CAPACITY)), mouseX, mouseY);
        }
    }
}
