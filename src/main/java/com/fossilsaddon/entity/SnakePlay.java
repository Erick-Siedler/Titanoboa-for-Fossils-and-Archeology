package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.ai.PlayGoal;
import com.github.teamfossilsarcheology.fossil.entity.animation.ServerAnimationInfo;

import java.util.EnumSet;

class SnakePlay extends PlayGoal {
    private static final int PATIENCE = 600;

    private final Titanoboa snake;
    private int tries;

    SnakePlay(Titanoboa snake, double speed) {
        super(snake, speed);
        this.snake = snake;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canContinueToUse() {
        if (target == null || !target.isAlive() || snake.getTarget() != null) return false;
        if (tries > PATIENCE) {
            snake.moodSystem.setPlayingCooldown(1200);
            return false;
        }
        return super.canContinueToUse();
    }

    @Override
    public void start() {
        super.start();
        tries = 0;
    }

    @Override
    public void stop() {
        super.stop();
        snake.getNavigation().stop();
    }

    @Override
    public void tick() {
        tries++;
        snake.getLookControl().setLookAt(target, 30, 30);
        long now = snake.level().getGameTime();
        boolean near = SnakeHunting.canBite(snake, target);
        if (now == attackDamageTick) {
            if (near) target.hurt(snake.damageSources().mobAttack(snake), 0);
            attackDamageTick = -1;
        }
        if (!near) {
            if (snake.getNavigation().isDone() || tries % 20 == 0) snake.getNavigation().moveTo(target, speedModifier);
        } else if (now > attackEndTick + 20) {
            ServerAnimationInfo bite = snake.startAttack();
            attackDamageTick = now + Math.max(1, (long) bite.actionDelay);
            attackEndTick = Math.max(attackDamageTick, now + (long) bite.animation.length());
            snake.getNavigation().stop();
        }
    }
}
