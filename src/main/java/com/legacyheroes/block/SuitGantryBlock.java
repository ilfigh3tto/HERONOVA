package com.legacyheroes.block;

import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.suit.SuitCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Piattaforma di vestizione: ci si sale sopra e i bracci robotici montano l'armatura un pezzo alla volta. */
public class SuitGantryBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 3, 16);

    public SuitGantryBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            SuitCommands.storeLooseSuits(serverPlayer);
            SuitCommands.sendArmory(serverPlayer, ArmoryPacket.Mode.HANGAR, pos, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
