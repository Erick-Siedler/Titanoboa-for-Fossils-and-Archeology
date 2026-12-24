package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import net.minecraft.core.BlockPos;

class SnakeBedtime extends SnakeTravel {
    SnakeBedtime(Titanoboa snake) {
        super(snake, 40);
    }

    @Override
    protected boolean shouldStart() {
        return snake.isInWater();
    }

    @Override
    protected boolean isWilling() {
        return snake.sleep().isBedtime() && snake.getCurrentOrder() == OrderType.WANDER && !snake.hasTarget() && !snake.isWeak()
                && !snake.eating.isFilling() && !snake.isDeadlyHungry() && snake.getLastHurtByMob() == null && !snake.warming;
    }

    @Override
    protected boolean isGoodLight(BlockPos pos) {
        return !snake.isAlbino() || !SnakeShade.isSunny(snake.level(), pos);
    }

    /** Allow uncoiled sleep if the shore is too uneven. */
    @Override
    protected boolean settlesForLess() {
        return true;
    }

    @Override
    protected void arrive() {
        snake.sleep().coilToSleep();
    }
}
