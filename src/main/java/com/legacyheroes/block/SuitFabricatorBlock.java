package com.legacyheroes.block;

import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.suit.SuitCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.property.Properties;

/** Fabbricatore Stark: trasforma materiali ed energia in una nuova Mark. Si alimenta mettendogli accanto un Reattore Arc. */
public class SuitFabricatorBlock extends BaseEntityBlock {
    public SuitFabricatorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SuitFabricatorBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            SuitCommands.sendArmory(serverPlayer, ArmoryPacket.Mode.FABRICATOR, pos, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
