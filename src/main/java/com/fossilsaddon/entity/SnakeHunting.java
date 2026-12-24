package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.ai.DelayedAttackGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.HuntingTargetGoal;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.AbstractVillager;

final class SnakeHunting {
    private SnakeHunting() {
    }

    static boolean canBite(Titanoboa snake, Entity target) {
        double reach = 0.4 + 0.9 * snake.getScale();
        return snake.getBoundingBox().inflate(reach, reach * 0.8, reach).intersects(target.getBoundingBox()) && snake.getSensing().hasLineOfSight(target);
    }

    static class Bite extends DelayedAttackGoal {
        private final Titanoboa snake;

        Bite(Titanoboa snake, double speed) {
            super(snake, speed, false);
            this.snake = snake;
        }

        @Override
        protected boolean isInRange(Entity target) {
            return canBite(snake, target);
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = snake.getTarget();
            if (target == null || !target.isAlive()) return snake.level().getGameTime() < attackEndTick; // finishes the bite
            return super.canContinueToUse();
        }
    }

    static class HuntFood extends HuntingTargetGoal {
        private final Titanoboa snake;

        HuntFood(Titanoboa snake) {
            super(snake);
            this.snake = snake;
        }

        @Override
        public boolean canUse() {
            return snake.needsToHunt() && super.canUse();
        }
    }

    /** Restrict prey to mobs because F&A eggs and toys also extend LivingEntity. */
    static class HuntAnything extends NearestAttackableTargetGoal<LivingEntity> {
        private final Titanoboa snake;

        HuntAnything(Titanoboa snake) {
            super(snake, LivingEntity.class, 20, true, true, target -> target instanceof Mob && !(target instanceof Titanoboa
                    || target instanceof AbstractVillager || target instanceof Creeper));
            this.snake = snake;
        }

        @Override
        public boolean canUse() {
            return snake.needsToHunt() && !snake.isBaby() && !snake.isImmobile() && super.canUse();
        }
    }
}
