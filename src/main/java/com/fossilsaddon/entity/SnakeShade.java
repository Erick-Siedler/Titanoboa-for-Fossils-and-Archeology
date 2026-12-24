package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

class SnakeShade extends Goal {
    private static final int RANGE = 24, SAMPLES = 120, PATHS = 4;

    private final Titanoboa snake;
    private int wait;
    private Path path;

    private record Spot(BlockPos pos, double score) {
    }

    SnakeShade(Titanoboa snake) {
        this.snake = snake;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    static boolean avoidsSun(Titanoboa snake) {
        return snake.isAlbino() && snake.level().isDay() && !snake.level().isRaining();
    }

    static boolean isSunny(Level level, BlockPos pos) {
        return level.canSeeSky(pos.above()) && !level.getFluidState(pos).is(FluidTags.WATER);
    }

    static boolean isInSun(Titanoboa snake) {
        return avoidsSun(snake) && !snake.isInWater() && isSunny(snake.level(), snake.blockPosition());
    }

    private boolean isFree() {
        return snake.getCurrentOrder() == OrderType.WANDER && snake.getTarget() == null && avoidsSun(snake);
    }

    @Override
    public boolean canUse() {
        if (--wait > 0) return false;
        wait = reducedTickDelay(40);
        if (snake.travelling || !isFree() || !isInSun(snake)) return false;
        // At nap time, shade on land comes first; if there is none, water will do
        path = snake.sleep().isBedtime() ? findShelter(false) : null;
        if (path == null) path = findShelter(true);
        if (path == null) wait = reducedTickDelay(200); // nothing nearby: wanders and looks again later
        return path != null;
    }

    @Override
    public boolean canContinueToUse() {
        return isFree() && !snake.getNavigation().isDone();
    }

    @Override
    public void start() {
        snake.getNavigation().moveTo(path, 1.2);
    }

    @Override
    public void stop() {
        snake.getNavigation().stop();
        path = null;
    }

    private Path findShelter(boolean water) {
        List<Spot> spots = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++) {
            int dx = snake.getRandom().nextInt(RANGE * 2 + 1) - RANGE, dz = snake.getRandom().nextInt(RANGE * 2 + 1) - RANGE;
            Spot spot = look(snake.blockPosition().offset(dx, 4, dz), water);
            if (spot != null) spots.add(spot);
        }
        spots.sort(Comparator.comparingDouble(Spot::score));
        for (int i = 0; i < Math.min(PATHS, spots.size()); i++) {
            Path found = snake.getNavigation().createPath(spots.get(i).pos, 1);
            if (found != null && found.canReach()) return found;
        }
        return null;
    }

    private Spot look(BlockPos from, boolean water) {
        Level level = snake.level();
        if (!level.isLoaded(from)) return null;
        BlockPos.MutableBlockPos pos = from.mutable();
        for (int i = 0; i < 11; i++, pos.move(0, -1, 0)) {
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) continue;
            double distance = Math.sqrt(pos.distSqr(snake.blockPosition()));
            if (level.getFluidState(pos).is(FluidTags.WATER)) {
                BlockPos below = pos.below();
                return water && level.getFluidState(below).is(FluidTags.WATER) ? new Spot(below, distance - 6) : null; // too shallow
            }
            if (level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) continue;
            if (!level.getFluidState(pos.below()).isEmpty() || isSunny(level, pos)) return null;
            int open = 0;
            for (int side = 0; side < 4; side++) {
                BlockPos near = pos.offset(side == 0 ? 2 : side == 1 ? -2 : 0, 0, side == 2 ? 2 : side == 3 ? -2 : 0);
                if (isSunny(level, near)) open++;
            }
            return new Spot(pos.immutable(), distance + open * 3);
        }
        return null;
    }
}
