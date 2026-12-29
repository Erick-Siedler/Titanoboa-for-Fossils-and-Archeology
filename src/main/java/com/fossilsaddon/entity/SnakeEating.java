package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.block.entity.FeederBlockEntity;
import com.github.teamfossilsarcheology.fossil.entity.ai.EatFromFeederGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.EatItemEntityGoal;
import com.github.teamfossilsarcheology.fossil.food.FoodMappings;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;

final class SnakeEating {
    /** After 30 seconds in a row without reaching food, resume hunting for one minute. */
    private static final int PATIENCE = 600, GIVE_UP = 1200, KEEP_EATING = 200;

    private final Titanoboa snake;
    private int eatUntil, nextLook, waiting, ignoreUntil, lastHunger;
    private boolean near;

    SnakeEating(Titanoboa snake) {
        this.snake = snake;
    }

    void keepEating() {
        eatUntil = snake.tickCount + KEEP_EATING;
    }

    boolean isFilling() {
        return snake.tickCount < eatUntil && snake.getHunger() < snake.getMaxHunger();
    }

    void tick() {
        if (snake.getHunger() > lastHunger || !snake.isHungry()) waiting = 0;
        lastHunger = snake.getHunger();
        if (--nextLook > 0) return;
        nextLook = 20;
        near = snake.isHungry() && snake.tickCount >= ignoreUntil && findFood();
        if (!near) {
            waiting = 0;
            return;
        }
        waiting += 20;
        if (waiting >= PATIENCE) {
            waiting = 0;
            ignoreUntil = snake.tickCount + GIVE_UP;
        }
    }

    boolean hasFoodNear() {
        return near;
    }

    private boolean findFood() {
        var diet = snake.data().diet();
        if (!snake.level().getEntitiesOfClass(ItemEntity.class, snake.getBoundingBox().inflate(16),
                item -> FoodMappings.getFoodAmount(item.getItem().getItem(), diet) > 0).isEmpty()) return true;
        return ChunkPos.rangeClosed(new ChunkPos(snake.blockPosition()), 2)
                .filter(chunk -> snake.level().hasChunk(chunk.x, chunk.z))
                .flatMap(chunk -> snake.level().getChunk(chunk.x, chunk.z).getBlockEntities().values().stream())
                .anyMatch(block -> block instanceof FeederBlockEntity feeder && !feeder.isEmpty(diet)
                        && block.getBlockPos().closerToCenterThan(snake.position(), 32));
    }

    static class Drops extends EatItemEntityGoal {
        private final Titanoboa snake;

        Drops(Titanoboa snake) {
            super(snake);
            this.snake = snake;
        }

        @Override
        public void tick() {
            snake.eating.keepEating();
            super.tick();
        }
    }

    static class Feeder extends EatFromFeederGoal {
        private final Titanoboa snake;

        Feeder(Titanoboa snake) {
            super(snake);
            this.snake = snake;
        }

        @Override
        public void tick() {
            snake.eating.keepEating();
            snake.atFeeder = true; // raise head while chewing
            super.tick();
            snake.atFeeder = false;
            if (isReachedTarget()) snake.getLookControl().setLookAt(getMoveToTarget().getX() + 0.5, snake.getEyeY(), getMoveToTarget().getZ() + 0.5);
        }
    }
}
