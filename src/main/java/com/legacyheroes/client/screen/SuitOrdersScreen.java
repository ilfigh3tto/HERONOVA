package com.legacyheroes.client.screen;

import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.network.SuitOrdersPacket;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/** Gli ordini a un'armatura lasciata in piedi: pochi pulsanti a raggiera attorno al suo nome. */
public class SuitOrdersScreen extends Screen {
    private static final int BUTTON_WIDTH = 112;
    private final int entityId;
    private final SuitEntity.Order current;

    private SuitOrdersScreen(int entityId, SuitEntity.Order current) {
        super(Component.translatable("screen.legacyheroes.orders"));
        this.entityId = entityId;
        this.current = current;
    }

    public static void show(int entityId, SuitEntity.Order current) {
        Minecraft.getInstance().setScreen(new SuitOrdersScreen(entityId, current));
    }

    @Override
    protected void init() {
        SuitEntity.Order[] orders = {SuitEntity.Order.COME, SuitEntity.Order.STAY, SuitEntity.Order.FOLLOW, SuitEntity.Order.DEFEND, SuitEntity.Order.HOME};
        int[][] places = {{0, -40}, {-62, -14}, {62, -14}, {-62, 12}, {62, 12}};
        for (int i = 0; i < orders.length; i++) {
            SuitEntity.Order order = orders[i];
            Button button = addRenderableWidget(Button.builder(Component.translatable("screen.legacyheroes.orders." + order.name().toLowerCase(Locale.ROOT)),
                            pressed -> {
                                ModNetwork.CHANNEL.sendToServer(new SuitOrdersPacket(entityId, order));
                                onClose();
                            }).bounds(width / 2 + places[i][0] - BUTTON_WIDTH / 2, height / 2 + places[i][1] - 10, BUTTON_WIDTH, 20).build());
            button.active = order != current;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Entity suit = minecraft.level.getEntity(entityId);
        if (suit == null) {
            onClose();
            return;
        }
        graphics.fill(width / 2 - 126, height / 2 - 74, width / 2 + 126, height / 2 + 32, 0xD0101822);
        graphics.fill(width / 2 - 126, height / 2 - 74, width / 2 + 126, height / 2 - 73, 0xFF5FE3FF);
        graphics.drawCenteredString(font, suit.getDisplayName(), width / 2, height / 2 - 66, 0xFF5FE3FF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
