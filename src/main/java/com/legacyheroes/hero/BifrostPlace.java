package com.legacyheroes.hero;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Una meta del Bifrost. Quelle di tipo SAVED le ha scritte il giocatore, le altre le conosce il gioco. */
public record BifrostPlace(Kind kind, String name, ResourceLocation dimension, BlockPos position) {
    public enum Kind { HOME, SPAWN, LAST, SAVED }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(kind);
        buffer.writeUtf(name, BifrostTravel.MAX_NAME_LENGTH);
        buffer.writeResourceLocation(dimension);
        buffer.writeBlockPos(position);
    }

    public static BifrostPlace read(FriendlyByteBuf buffer) {
        return new BifrostPlace(buffer.readEnum(Kind.class), buffer.readUtf(BifrostTravel.MAX_NAME_LENGTH),
                buffer.readResourceLocation(), buffer.readBlockPos());
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", name);
        tag.putString("Dimension", dimension.toString());
        tag.putLong("Position", position.asLong());
        return tag;
    }

    /** Restituisce null se i dati salvati sono rovinati. */
    static BifrostPlace load(Kind kind, CompoundTag tag) {
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
        return dimension == null || !tag.contains("Position") ? null
                : new BifrostPlace(kind, tag.getString("Name"), dimension, BlockPos.of(tag.getLong("Position")));
    }
}
