package com.fossilsaddon.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

abstract class SnakeTravel extends Goal {
    private static final int SAMPLES = 200, PATHS = 4, PATIENCE = 1800;

    protected final Titanoboa snake;
    private final int range;
    private int wait, time, stalled;
    private BlockPos spot;
    private double closest;

    private record Spot(BlockPos pos, double score) {
    }

    SnakeTravel(Titanoboa snake, int range) {
        this.snake = snake;
        this.range = range;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    protected abstract boolean shouldStart();

    protected abstract boolean isWilling();

    protected abstract boolean isGoodLight(BlockPos pos);

    protected abstract void arrive();

    @Override
    public boolean canUse() {
        if (--wait > 0) return false;
        wait = reducedTickDelay(40);
        if (!isWilling() || !shouldStart()) return false;
        spot = findSpot();
        if (spot == null) wait = reducedTickDelay(300); // nothing nearby: carries on and looks again later
        return spot != null;
    }

    @Override
    public boolean canContinueToUse() {
        return spot != null && time < PATIENCE && isWilling();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        time = stalled = 0;
        closest = Double.MAX_VALUE;
        snake.travelling = true;
        snake.sitSystem.setSitting(false);
    }

    @Override
    public void stop() {
        snake.travelling = false;
        snake.getNavigation().stop();
        spot = null;
        wait = reducedTickDelay(200);
    }

    @Override
    public void tick() {
        // The game only asks canContinueToUse() every other tick, so this can still run once after the spot is gone
        if (spot == null) return;
        time++;
        double dx = spot.getX() + 0.5 - snake.getX(), dz = spot.getZ() + 0.5 - snake.getZ(), distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.8 + 0.5 * snake.getScale() && !snake.isInWater() && snake.onGround()) {
            arrive();
            spot = null;
            return;
        }
        if (!snake.getNavigation().isDone()) return;
        // A computed path has a limited range: long distances are covered in stretches
        stalled = distance < closest - 1 ? 0 : stalled + 1;
        closest = Math.min(closest, distance);
        if (stalled > 3) spot = null;
        else snake.getNavigation().moveTo(pathTo(spot), 1.2);
    }

    private Path pathTo(BlockPos pos) {
        return ((SnakeMovement.Navigation) snake.getNavigation()).createLongPath(pos, range + 8);
    }

    protected boolean settlesForLess() {
        return false;
    }

    private BlockPos findSpot() {
        int surface = snake.blockPosition().getY();
        while (surface < snake.blockPosition().getY() + 48 && isWater(new BlockPos(snake.getBlockX(), surface, snake.getBlockZ()))) surface++;
        List<Spot> spots = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++) {
            double angle = snake.getRandom().nextDouble() * Math.PI * 2, away = 2 + snake.getRandom().nextDouble() * (range - 2);
            Spot found = look(BlockPos.containing(snake.getX() + Math.cos(angle) * away, surface + 4, snake.getZ() + Math.sin(angle) * away));
            if (found != null) spots.add(found);
        }
        spots.sort(Comparator.comparingDouble(Spot::score));
        for (int i = 0; i < Math.min(PATHS, spots.size()); i++) {
            BlockPos pos = spots.get(i).pos;
            Path path = pathTo(pos);
            if (path == null) continue;
            if (path.canReach() || path.getEndNode() != null && Math.sqrt(snake.blockPosition().distSqr(pos)) - Math.sqrt(path.getEndNode().asBlockPos().distSqr(pos)) > 4) return pos;
        }
        return null;
    }

    private Spot look(BlockPos from) {
        if (!snake.level().isLoaded(from)) return null;
        for (int down = 0; down < 8; down++) {
            BlockPos pos = from.below(down);
            if (!isDryFloor(pos)) continue;
            if (!isGoodLight(pos)) return null;
            double ring = 2.6 * snake.getScale(), bad = 0;
            for (int i = 0; i < 12; i++) {
                BlockPos near = BlockPos.containing(pos.getX() + 0.5 + Math.cos(i * Math.PI / 6) * ring, pos.getY(), pos.getZ() + 0.5 + Math.sin(i * Math.PI / 6) * ring);
                if (!isDryFloor(near)) bad += isDryFloor(near.above()) || isDryFloor(near.below()) ? 0.5 : 1;
                if (!isGoodLight(near)) bad += 0.5;
            }
            if (bad > 5 && !settlesForLess()) return null;
            if (bad > 5) bad += 20;
            return new Spot(pos, Math.sqrt(Mth.square(pos.getX() + 0.5 - snake.getX()) + Mth.square(pos.getZ() + 0.5 - snake.getZ())) + bad * 3);
        }
        return null;
    }

    private boolean isDryFloor(BlockPos pos) {
        Level level = snake.level();
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty()
                && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() && level.getFluidState(pos.below()).isEmpty();
    }

    private boolean isWater(BlockPos pos) {
        return snake.level().getFluidState(pos).is(FluidTags.WATER);
    }
}
