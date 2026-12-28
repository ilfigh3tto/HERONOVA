package com.legacyheroes.block;

import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.suit.GantryControl;
import com.legacyheroes.suit.SuitCommands;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
        registerDefaultState(stateDefinition.any().setValue(PART, CENTER)
                .setValue(BlockStateProperties.NORTH, false).setValue(BlockStateProperties.EAST, false)
                .setValue(BlockStateProperties.SOUTH, false).setValue(BlockStateProperties.WEST, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        // I quattro lati dicono dove il modulo continua in quello accanto: lì il disegno prosegue senza bordo
        builder.add(PART, BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST);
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
        if (level.isClientSide) {
            return;
        }
        for (int part = 0; part <= 8; part++) {
            if (part != CENTER) {
                level.setBlockAndUpdate(partPosition(pos, part), state.setValue(PART, part));
            }
        }
        joinNeighbours(level, pos);
    }

    /** Il nuovo modulo si fonde con la fila accanto, purché resti dritta e non superi i quattro moduli. */
    private void joinNeighbours(Level level, BlockPos center) {
        List<Direction> best = List.of();
        int longest = 1;
        for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
            List<Direction> sides = new ArrayList<>();
            int length = 1;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = center.relative(direction, GantryControl.UNIT_SIZE);
                if (direction.getAxis() == axis && isPart(level, next, CENTER) && isStraight(level.getBlockState(next), axis)) {
                    int added = GantryControl.units(level, next).size();
                    if (length + added <= GantryControl.MAX_UNITS) {
                        sides.add(direction);
                        length += added;
                    }
                }
            }
            if (length > longest) {
                longest = length;
                best = sides;
            }
        }
        for (Direction direction : best) {
            BlockPos next = center.relative(direction, GantryControl.UNIT_SIZE);
            setLink(level, center, direction, true);
            setLink(level, next, direction.getOpposite(), true);
        }
        if (!best.isEmpty()) {
            SuitGantryBlockEntity.share(level, GantryControl.units(level, center));
        }
    }

    private static boolean isStraight(BlockState state, Direction.Axis axis) {
        return Direction.Plane.HORIZONTAL.stream().noneMatch(direction -> direction.getAxis() != axis
                && state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction)));
    }

    /** true se il modulo con quel centro continua nella direzione indicata. */
    public static boolean isLinked(Level level, BlockPos center, Direction direction) {
        if (!level.isLoaded(center) || !level.isLoaded(center.relative(direction, GantryControl.UNIT_SIZE))) {
            return false;
        }
        BlockState state = level.getBlockState(center);
        BlockState next = level.getBlockState(center.relative(direction, GantryControl.UNIT_SIZE));
        return state.is(ModBlocks.SUIT_GANTRY.get()) && state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction))
                && next.is(state.getBlock()) && next.getValue(PART) == CENTER
                && next.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction.getOpposite()));
    }

    private void setLink(Level level, BlockPos center, Direction direction, boolean linked) {
        for (int part = 0; part <= 8; part++) {
            BlockPos pos = partPosition(center, part);
            if (isPart(level, pos, part)) {
                level.setBlock(pos, level.getBlockState(pos).setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), linked), Block.UPDATE_CLIENTS);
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
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction))) {
                setLink(level, center.relative(direction, GantryControl.UNIT_SIZE), direction.getOpposite(), false);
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
            GantryControl.openScreen(serverPlayer, centerOf(pos, state));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
