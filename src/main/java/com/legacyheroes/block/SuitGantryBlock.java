package com.legacyheroes.block;

import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.suit.SuitCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.property.Properties;

/**
 * Piattaforma di vestizione da 3x3 blocchi: ci si sale sopra e dalle botole escono i bracci robotici.
 * PART numera le nove caselle da nord-ovest a sud-est; il centro (4) contiene il blocco-entità e il bottino.
 */
public class SuitGantryBlock extends Block implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
    public static final int CENTER = 4;
    public static final double HEIGHT = 0.25;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16 * HEIGHT, 16);
    private static final int UPDATE_WITHOUT_DROPS = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;

    public SuitGantryBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, CENTER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    public static BlockPos centerOf(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        return pos.offset(1 - part % 3, 0, 1 - part / 3);
    }

    private static BlockPos partPosition(BlockPos center, int part) {
        return center.offset(part % 3 - 1, 0, part / 3 - 1);
    }

    /** Il punto in cui si trovano i piedi di chi viene vestito. */
    public static Vec3 standingPoint(BlockPos center) {
        return new Vec3(center.getX() + 0.5, center.getY() + HEIGHT, center.getZ() + 0.5);
    }

    // ------------------------------------------------------------ Posa e rottura

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos center = context.getClickedPos();
        for (int part = 0; part <= 8; part++) {
            BlockPos pos = partPosition(center, part);
            if (!context.getLevel().getBlockState(pos).canBeReplaced() || !context.getLevel().getWorldBorder().isWithinBounds(pos)) {
                if (context.getPlayer() != null && context.getLevel().isClientSide) {
                    context.getPlayer().displayClientMessage(Component.translatable("message.legacyheroes.gantry_space"), true);
                }
                return null;
            }
        }
        return defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide) {
            for (int part = 0; part <= 8; part++) {
                if (part != CENTER) {
                    level.setBlockAndUpdate(partPosition(pos, part), state.setValue(PART, part));
                }
            }
        }
    }

    /** In creativa il centro sparisce senza lasciare nulla, qualunque casella si colpisca. */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos center = centerOf(pos, state);
        if (!level.isClientSide && player.isCreative() && !center.equals(pos) && level.getBlockState(center).is(this)) {
            level.setBlock(center, Blocks.AIR.defaultBlockState(), UPDATE_WITHOUT_DROPS);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    /** Rotta una casella, cadono tutte: il bottino viene sempre e solo dal centro. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (state.is(newState.getBlock()) || level.isClientSide) {
            return;
        }
        BlockPos center = centerOf(pos, state);
        if (!center.equals(pos)) {
            if (isPart(level, center, CENTER)) {
                level.destroyBlock(center, true);
            }
            return;
        }
        for (int part = 0; part <= 8; part++) {
            if (isPart(level, partPosition(center, part), part)) {
                level.setBlock(partPosition(center, part), Blocks.AIR.defaultBlockState(), UPDATE_WITHOUT_DROPS);
            }
        }
    }

    private boolean isPart(Level level, BlockPos pos, int part) {
        BlockState state = level.getBlockState(pos);
        return state.is(this) && state.getValue(PART) == part;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == CENTER ? new SuitGantryBlockEntity(pos, state) : null;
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
