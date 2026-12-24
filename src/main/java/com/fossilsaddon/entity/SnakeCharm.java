package com.fossilsaddon.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;

/** Damage cancels the flute's effect. After playback ends, only players retain temporary protection. */
public final class SnakeCharm {
    /** Hearing range in blocks, extended for the owner. */
    private static final int EARSHOT = 16, OWNER_EARSHOT = 48;
    private static final int CALM = 1200, DEAF = 100, MEMORY = 25;

    private final Titanoboa snake;
    private Player player;
    private long heardAt = -1000, calmUntil, deafUntil;

    SnakeCharm(Titanoboa snake) {
        this.snake = snake;
    }

    public static void play(Player player) {
        for (Titanoboa snake : player.level().getEntitiesOfClass(Titanoboa.class, player.getBoundingBox().inflate(OWNER_EARSHOT))) {
            double range = snake.isOwnedBy(player) ? OWNER_EARSHOT : EARSHOT;
            if (snake.distanceToSqr(player) < range * range) snake.charm.hear(player);
        }
    }

    private long now() {
        return snake.level().getGameTime();
    }

    boolean isListening() {
        return player != null && player.isAlive() && player.level() == snake.level() && now() - heardAt < MEMORY;
    }

    private void hear(Player from) {
        if (now() < deafUntil || snake.isWeak() || isListening() && player != from) return;
        if (snake.isSleeping()) {
            if (!snake.isOwnedBy(from)) return; // only the owner can wake a sleeping snake
            snake.sleepSystem.setSleeping(false);
        }
        player = from;
        heardAt = now();
        calmUntil = now() + CALM;
        snake.sleep().interrupt();
        snake.sitSystem.setSitting(false);
        snake.setLastHurtByMob(null);
        if (snake.getTarget() != null) snake.setTarget(null);
    }

    /** Block all attacks during playback and only attacks on players afterwards. */
    boolean spares(LivingEntity target) {
        return isListening() || target instanceof Player && now() < calmUntil;
    }

    void breakSpell() {
        deafUntil = now() + DEAF;
        calmUntil = 0;
        heardAt = -1000;
    }

    static class Listen extends Goal {
        private static final int STUCK = 60, CALM_DOWN = 10;

        private final Titanoboa snake;
        private final double hurry;
        private int wait, still;
        private double reach;

        Listen(Titanoboa snake, double hurry) {
            this.snake = snake;
            this.hurry = hurry;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return !snake.isWeak() && snake.charm.isListening();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            wait = still = 0;
            reach = 0;
            snake.getNavigation().stop();
        }

        @Override
        public void stop() {
            snake.setDancing(false);
            snake.getNavigation().stop();
        }

        @Override
        public void tick() {
            Player player = snake.charm.player;
            snake.getLookControl().setLookAt(player, 10, snake.getMaxHeadXRot());
            double dx = player.getX() - snake.getX(), dz = player.getZ() - snake.getZ(), distance = Math.sqrt(dx * dx + dz * dz);
            double near = 3 + snake.getScale();
            boolean steady = snake.onGround() && !snake.isInWater();
            if (snake.isDancing()) {
                if (!steady || distance > reach + 4) snake.setDancing(false);
                return;
            }
            still = snake.getLastStep() < 0.01 ? still + 1 : 0;
            if ((distance > near || snake.isInWater()) && still < STUCK) { // requires dry ground
                if (--wait > 0) return;
                wait = 20;
                snake.getNavigation().moveTo(player, snake.isOwnedBy(player) ? hurry : 1);
                return;
            }
            snake.getNavigation().stop();
            if (still < CALM_DOWN || !steady) return;
            if (hasRoom()) {
                reach = Math.max(near, distance);
                snake.setDancing(true);
            } else if (still >= STUCK) {
                still = CALM_DOWN; // low ceiling prevents rearing
            }
        }

        private boolean hasRoom() {
            double scale = snake.getScale(), half = 0.4 * scale;
            for (int bone = 1; bone <= 2; bone++) {
                var foot = snake.spine.boneStart(bone);
                if (!snake.level().noCollision(null, new AABB(foot.x - half, foot.y + 0.4 * scale, foot.z - half, foot.x + half, foot.y + 2.9 * scale, foot.z + half))) return false;
            }
            return true;
        }
    }
}
