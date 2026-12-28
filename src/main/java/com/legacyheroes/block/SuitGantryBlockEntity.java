package com.legacyheroes.block;

import com.legacyheroes.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Non contiene dati: serve ai client per disegnare i bracci, che escono ben oltre il blocco centrale. */
public class SuitGantryBlockEntity extends BlockEntity {
    public SuitGantryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_GANTRY.get(), pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).inflate(3.0);
    }
}
