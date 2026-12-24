package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import net.minecraft.core.BlockPos;

class SnakeBask extends SnakeTravel {
    /** Ticks between one sunbath and the next. */
    private static final int PAUSE = 2400;

    private long restUntil;

    SnakeBask(Titanoboa snake) {
        super(snake, 24);
    }

    static boolean lovesSun(Titanoboa snake) {
        return snake.isMelanistic() && snake.level().isDay() && !snake.level().isRaining();
    }

    static boolean isInSun(Titanoboa snake) {
        return lovesSun(snake) && !snake.isInWater() && SnakeShade.isSunny(snake.level(), snake.blockPosition());
    }

    @Override
    protected boolean shouldStart() {
        return snake.level().getGameTime() >= restUntil && !snake.isSleeping() && !snake.sleep().isCoiling() && !snake.sleep().isResting();
    }

    @Override
    protected boolean isWilling() {
        return lovesSun(snake) && snake.getCurrentOrder() == OrderType.WANDER && !snake.hasTarget() && !snake.isWeak()
                && !snake.isHungry() && snake.getLastHurtByMob() == null && !snake.warming;
    }

    @Override
    protected boolean isGoodLight(BlockPos pos) {
        return SnakeShade.isSunny(snake.level(), pos);
    }

    @Override
    protected void arrive() {
        restUntil = snake.level().getGameTime() + PAUSE + snake.getRandom().nextInt(PAUSE);
        snake.sleep().coilToRest();
    }
}
