package com.fossilsaddon.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Connected tiles share a single redstone state. */
public class HeatedPlatformBlock extends Block {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final int MAX_SIZE = 256;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 4, 16);

    public HeatedPlatformBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(LIT, false);
        for (Direction side : Direction.Plane.HORIZONTAL) state = state.setValue(joined(side), false);
        registerDefaultState(state);
    }

    private static BooleanProperty joined(Direction side) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(side);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT, PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            state = state.setValue(joined(side), context.getLevel().getBlockState(context.getClickedPos().relative(side)).is(this));
        }
        return state;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return side.getAxis().isHorizontal() ? state.setValue(joined(side), other.is(this)) : state;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (!level.isClientSide) level.scheduleTick(pos, this, 1);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        List<BlockPos> all = group(level, pos);
        boolean lit = all.stream().anyMatch(level::hasNeighborSignal);
        for (BlockPos each : all) {
            BlockState current = level.getBlockState(each);
            if (current.getValue(LIT) != lit) level.setBlock(each, current.setValue(LIT, lit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    public static List<BlockPos> group(Level level, BlockPos start) {
        Set<BlockPos> seen = new LinkedHashSet<>();
        List<BlockPos> all = new ArrayList<>();
        seen.add(start.immutable());
        all.add(start.immutable());
        for (int i = 0; i < all.size() && all.size() < MAX_SIZE; i++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = all.get(i).relative(side);
                if (level.isLoaded(next) && level.getBlockState(next).getBlock() instanceof HeatedPlatformBlock && seen.add(next)) all.add(next);
            }
        }
        return all;
    }

    public static boolean isHot(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof HeatedPlatformBlock && state.getValue(LIT);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT) || random.nextInt(10) != 0) return;
        level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + random.nextDouble(), pos.getY() + 0.35, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        BlockState turned = state;
        for (Direction side : Direction.Plane.HORIZONTAL) turned = turned.setValue(joined(rotation.rotate(side)), state.getValue(joined(side)));
        return turned;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        BlockState turned = state;
        for (Direction side : Direction.Plane.HORIZONTAL) turned = turned.setValue(joined(mirror.mirror(side)), state.getValue(joined(side)));
        return turned;
    }
}
