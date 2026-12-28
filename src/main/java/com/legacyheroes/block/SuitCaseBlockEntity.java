package com.legacyheroes.block;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.registry.ModBlockEntities;
import com.legacyheroes.suit.Hangar;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Sa di chi è la teca e quale armatura vi abita; i pezzi veri restano nella sala del proprietario. */
public class SuitCaseBlockEntity extends BlockEntity {
    public static final int OPEN_EVENT = 1;
    private static final int OPEN_TICKS = 44;
    private static final int CHECK_INTERVAL = 5;

    private UUID owner;
    private int mark;
    /** true se l'armatura è dentro; falso mentre è in giro. */
    private boolean present;
    public float door;
    public float doorOld;
    private int openTicks;

    public SuitCaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_CASE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SuitCaseBlockEntity suitCase) {
        if (level.isClientSide) {
            suitCase.openTicks--;
            suitCase.doorOld = suitCase.door;
            suitCase.door = Mth.clamp(suitCase.door + (suitCase.openTicks > 0 ? 0.12F : -0.08F), 0.0F, 1.0F);
        } else if (level.getGameTime() % CHECK_INTERVAL == 0) {
            suitCase.refresh((ServerLevel) level);
        }
    }

    private GlobalPos address() {
        return GlobalPos.of(level.dimension(), getBlockPos());
    }

    private void refresh(ServerLevel level) {
        boolean inside = false;
        if (owner != null) {
            Hangar.Bay bay = Hangar.get(level.getServer()).bay(owner);
            if (!address().equals(bay.home(mark))) {
                owner = null;
                mark = 0;
            } else {
                inside = bay.hasSuit(mark);
            }
        }
        if (inside != present || owner == null && mark != 0) {
            present = inside;
            sync();
        }
    }

    public void assign(ServerPlayer player, Mark suit) {
        release();
        owner = player.getUUID();
        mark = suit.number();
        Hangar.of(player).setHome(mark, address());
        present = Hangar.of(player).hasSuit(mark);
        sync();
    }

    public void release() {
        if (owner != null && level instanceof ServerLevel server) {
            Hangar.get(server.getServer()).bay(owner).removeHome(address());
        }
        owner = null;
        mark = 0;
        present = false;
    }

    private void sync() {
        setChanged();
        level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public boolean isOwnedBy(Player player) {
        return player.getUUID().equals(owner);
    }

    public boolean isAssigned() {
        return owner != null;
    }

    public int mark() {
        return mark;
    }

    public boolean isPresent() {
        return present;
    }

    @Override
    public boolean triggerEvent(int id, int value) {
        if (id == OPEN_EVENT) {
            openTicks = OPEN_TICKS;
            return true;
        }
        return super.triggerEvent(id, value);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putInt("Mark", mark);
        tag.putBoolean("Present", present);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        mark = tag.getInt("Mark");
        present = tag.getBoolean("Present");
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).expandTowards(0.0, 1.0, 0.0).inflate(0.5);
    }
}
