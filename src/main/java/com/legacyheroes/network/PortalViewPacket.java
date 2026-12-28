package com.legacyheroes.network;

import com.legacyheroes.client.render.PortalViews;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Il pezzo di mondo oltre il portale: blocchi e luce, compressi. Si rimanda solo quando cambia. */
public final class PortalViewPacket {
    public static final int REACH = 15;
    public static final int DOWN = 5;
    public static final int UP = 11;
    public static final int WIDTH = REACH * 2 + 1;
    public static final int HEIGHT = DOWN + UP + 1;

    private final int portalId;
    private final Vec3 exit;
    private final ResourceLocation biome;
    private final byte[] data;

    private PortalViewPacket(int portalId, Vec3 exit, ResourceLocation biome, byte[] data) {
        this.portalId = portalId;
        this.exit = exit;
        this.biome = biome;
        this.data = data;
    }

    public static PortalViewPacket capture(int portalId, ServerLevel level, Vec3 exit) {
        FriendlyByteBuf plain = new FriendlyByteBuf(Unpooled.buffer());
        BlockPos center = BlockPos.containing(exit);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int run = 0;
        int previous = -1;
        for (int y = -DOWN; y <= UP; y++) {
            for (int z = -REACH; z <= REACH; z++) {
                for (int x = -REACH; x <= REACH; x++) {
                    pos.setWithOffset(center, x, y, z);
                    boolean loaded = level.isLoaded(pos);
                    int state = loaded ? Block.getId(level.getBlockState(pos)) : 0;
                    int light = loaded ? level.getBrightness(LightLayer.SKY, pos) << 4 | level.getBrightness(LightLayer.BLOCK, pos) : 0xF0;
                    int value = state << 8 | light;
                    if (value == previous) {
                        run++;
                        continue;
                    }
                    if (run > 0) {
                        plain.writeVarInt(run).writeVarInt(previous);
                    }
                    previous = value;
                    run = 1;
                }
            }
        }
        plain.writeVarInt(run).writeVarInt(previous);
        byte[] bytes = new byte[plain.readableBytes()];
        plain.readBytes(bytes);
        plain.release();
        ResourceLocation biome = level.getBiome(center).unwrapKey().map(ResourceKey::location).orElse(new ResourceLocation("plains"));
        return new PortalViewPacket(portalId, exit, biome, bytes);
    }

    /** Un intero per blocco: stato nei bit alti, luce del cielo e dei blocchi nell'ultimo byte. */
    public int[] unpack() {
        FriendlyByteBuf plain = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        int[] values = new int[WIDTH * WIDTH * HEIGHT];
        int index = 0;
        while (index < values.length && plain.isReadable()) {
            int run = plain.readVarInt();
            int value = plain.readVarInt();
            Arrays.fill(values, index, Math.min(values.length, index + run), value);
            index += run;
        }
        plain.release();
        return values;
    }

    public int portalId() {
        return portalId;
    }

    public Vec3 exit() {
        return exit;
    }

    public ResourceLocation biome() {
        return biome;
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(data) | 1;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PortalViewPacket packet && Arrays.equals(data, packet.data);
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(portalId);
        buffer.writeDouble(exit.x).writeDouble(exit.y).writeDouble(exit.z);
        buffer.writeResourceLocation(biome);
        buffer.writeByteArray(data);
    }

    public static PortalViewPacket read(FriendlyByteBuf buffer) {
        return new PortalViewPacket(buffer.readVarInt(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readResourceLocation(), buffer.readByteArray(1_000_000));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> PortalViews.receive(this));
    }
}
