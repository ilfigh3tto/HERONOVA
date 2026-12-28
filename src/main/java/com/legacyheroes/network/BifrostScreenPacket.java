package com.legacyheroes.network;

import com.legacyheroes.client.screen.BifrostScreen;
import com.legacyheroes.client.screen.PortalScreen;
import com.legacyheroes.hero.BifrostPlace;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Tutto ciò che serve alla schermata del Bifrost: i mondi raggiungibili e le mete già note. */
public record BifrostScreenPacket(List<ResourceLocation> dimensions, List<BifrostPlace> places, boolean portal) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeCollection(dimensions, FriendlyByteBuf::writeResourceLocation);
        buffer.writeCollection(places, (target, place) -> place.write(target));
        buffer.writeBoolean(portal);
    }

    public static BifrostScreenPacket read(FriendlyByteBuf buffer) {
        return new BifrostScreenPacket(buffer.readList(FriendlyByteBuf::readResourceLocation), buffer.readList(BifrostPlace::read), buffer.readBoolean());
    }

    private void open() {
        if (portal) {
            PortalScreen.show(this);
        } else {
            BifrostScreen.show(this);
        }
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> open());
    }
}
