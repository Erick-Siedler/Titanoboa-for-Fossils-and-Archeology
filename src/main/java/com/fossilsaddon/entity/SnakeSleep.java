package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.system.SleepSystem;
import com.fossilsaddon.block.HeatedPlatformBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;

/** Coiling precedes sleep and can also occur during idle rest. Distances assume an adult at scale 1. */
class SnakeSleep extends SleepSystem {
    static final double OUTER = 1.72;
    private static final double INNER = 0.78, PITCH = 0.62, REST = 1.3, SPEED = 0.07;
    private static final int LONGEST = 600, TRIES = 3, REFRESH = 5000;
    private static final int REST_CHANCE = 1800, STAY_CHANCE = 100, REST_TIME = 1200, REST_PAUSE = 2400;

    /**
     * The albino's nap, in the hours of strongest sun: from 10:00 to 15:00 in game time (the day starts at
     * 6:00, tick 0).
     */
    private static final int NAP_START = 4000, NAP_END = 9000;

    private final Titanoboa snake;
    private boolean coiling, winding, toSleep, resting;
    private int restLeft, restPause = 600;
    private double coilX = Double.NaN, coilZ = Double.NaN;
    private int side, time, stuck, pause, failed, unfit, slept;
    private double radius, straight;

    SnakeSleep(Titanoboa snake) {
        super(snake);
        this.snake = snake;
    }

    boolean isCoiling() {
        return coiling;
    }

    boolean isResting() {
        return resting;
    }

    boolean isWinding() {
        return winding;
    }

    @Override
    protected boolean canSleep() {
        return super.canSleep() && !snake.isInWater() && !snake.isWeak() && !snake.eating.isFilling();
    }

    boolean isBedtime() {
        if (!snake.isAlbino()) return super.wantsToSleep();
        long time = snake.level().getDayTime() % 24000;
        return snake.level().isDay() && time >= NAP_START && time < NAP_END;
    }

    /** Shade is required only at the start of sleep. */
    @Override
    public boolean wantsToSleep() {
        if (!snake.isAlbino()) return super.wantsToSleep();
        return isBedtime() && (snake.isSleeping() || coiling || !SnakeShade.isSunny(snake.level(), snake.blockPosition()));
    }

    @Override
    protected void trySleeping() {
        if (snake.isSleeping() || coiling || snake.warming || snake.travelling || snake.charm.isListening() || snake.getRandom().nextInt(200) != 0 || !wantsToSleep() || !canSleep()) return;
        if (isCoiled()) {
            resting = false;
            setSleeping(true);
        } else {
            startCoil(true);
        }
    }

    private void tryResting() {
        if (restPause > 0) restPause--;
        if (restPause > 0 || snake.warming || snake.isSleeping() || coiling || resting || wantsToSleep() || snake.travelling || snake.charm.isListening() || SnakeShade.isInSun(snake)
                || SnakeBask.lovesSun(snake) && !SnakeBask.isInSun(snake)) return; // each color rests in the light it likes
        boolean stay = snake.getCurrentOrder() == OrderType.STAY;
        if (snake.getRandom().nextInt(stay ? STAY_CHANCE : REST_CHANCE) != 0 || !stay && snake.isHungry() || isCoiled() || !canSleep()) return;
        startCoil(false);
    }

    void coilOnHeat() {
        coilToRest();
    }

    void coilToRest() {
        if (!coiling && !resting && !snake.isSleeping()) startCoil(wantsToSleep());
    }

    void coilToSleep() {
        if (!coiling && !resting && !snake.isSleeping()) startCoil(true);
    }

    private boolean isCoiled() {
        double dx = snake.getX() - coilX, dz = snake.getZ() - coilZ, near = 0.3 * snake.getScale();
        return dx * dx + dz * dz < near * near; // NaN: never coiled up
    }

    private void startCoil(boolean sleep) {
        coiling = true;
        toSleep = sleep;
        unfit = 0;
        snake.sitSystem.setSitting(false); // a resting snake does not move, and coiling is moving
        snake.sitSystem.setDisabled(true);
    }

    @Override
    public void serverTick() {
        super.serverTick();
        // Avoid restarting the coil when F&A wakes sleeping creatures every five minutes
        slept = snake.isSleeping() ? slept + 1 : 0;
        if (slept >= REFRESH && wantsToSleep()) {
            slept = 0;
            setSleeping(true);
        }
        tryResting();
        if (resting && (--restLeft <= 0 || snake.isHungry() || snake.getCurrentOrder() != OrderType.WANDER)) stopResting();
        if (!coiling && !resting) return;
        unfit = canSleep() ? 0 : unfit + 1; // allow brief loss of ground contact on steps
        if (unfit > 20 || snake.hurtTime > 0 || snake.hasTarget() || snake.isInWater()) cancel();
    }

    void interrupt() {
        if (coiling || resting) cancel();
    }

    private void cancel() {
        coiling = winding = false;
        stopResting();
    }

    private void stopResting() {
        if (resting) restPause = REST_PAUSE;
        resting = false;
    }

    private void settle() {
        coiling = false;
        if (toSleep) {
            setSleeping(true);
        } else if (snake.getCurrentOrder() == OrderType.WANDER) { // F&A handles STAY
            resting = true;
            restLeft = (REST_TIME + snake.getRandom().nextInt(REST_TIME)) * (HeatEvents.isWarm(snake) || SnakeBask.isInSun(snake) ? 2 : 1); // stays longer where it is warm
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!isCoiled()) return;
        tag.putDouble("CoilX", coilX);
        tag.putDouble("CoilZ", coilZ);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (!tag.contains("CoilX")) return;
        coilX = tag.getDouble("CoilX");
        coilZ = tag.getDouble("CoilZ");
    }

    private void begin() {
        radius = OUTER;
        straight = REST;
        time = stuck = 0;
        pause = 20;
        side = snake.getRandom().nextBoolean() ? 1 : -1;
        if (isHot(-side)) side = -side; // preferably with the coils on top of the platform
        if (!hasRoom(side)) side = -side;
        winding = hasRoom(side);
        if (winding) {
            failed = 0;
        } else if (!toSleep) {
            restPause = 600;
            cancel();
        } else if (++failed < TRIES) {
            cancel(); // tries again in a little while, somewhere else
        } else {
            failed = 0; // no room: sleeps stretched out
        }
    }

    private boolean isHot(int side) {
        double yaw = snake.getYRot() * Mth.DEG_TO_RAD, away = side * OUTER * snake.getScale();
        return HeatedPlatformBlock.isHot(snake.level(), BlockPos.containing(snake.getX() - Math.cos(yaw) * away, snake.getY(), snake.getZ() - Math.sin(yaw) * away));
    }

    private boolean hasRoom(int side) {
        double scale = snake.getScale(), yaw = snake.getYRot() * Mth.DEG_TO_RAD;
        double middleX = snake.getX() - Math.cos(yaw) * side * OUTER * scale, middleZ = snake.getZ() - Math.sin(yaw) * side * OUTER * scale;
        for (double ring : new double[]{INNER, OUTER}) {
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6;
                if (!isFree(middleX + Math.cos(angle) * ring * scale, middleZ + Math.sin(angle) * ring * scale, 0.45 * scale)) return false;
            }
        }
        return true;
    }

    private boolean isFree(double x, double z, double half) {
        for (double up : new double[]{0, 0.3, 1, -1}) { // 0.3: the height of the heated platform
            double y = snake.getY() + up;
            AABB box = new AABB(x - half, y + 0.05, z - half, x + half, y + 0.05 + 1.6 * half, z + half);
            if (snake.level().noCollision(null, box) && !snake.level().noCollision(null, box.move(0, -0.6, 0))
                    && snake.level().getFluidState(BlockPos.containing(x, y + 0.1, z)).isEmpty()) return true;
        }
        return false;
    }

    /** Use actual travel distance to maintain the spiral radius on slopes. */
    void wind() {
        double scale = snake.getScale(), step = Math.min(snake.getLastStep() / scale, 0.5), slow = 1;
        if (radius > INNER) {
            snake.setYRot(snake.getYRot() + (float) (side * step / radius * Mth.RAD_TO_DEG));
            radius -= PITCH * step / radius / (2 * Math.PI);
        } else {
            straight -= step;
            slow = Mth.clamp(straight / REST, 0.3, 1);
        }
        stuck = time > 20 && step < 0.003 ? stuck + 1 : 0;
        if (straight <= 0 || stuck > 40 || ++time > LONGEST) {
            winding = false;
            snake.setSpeed(0);
            coilX = snake.getX();
            coilZ = snake.getZ();
            return;
        }
        // On land, the speed grows with the square of the impulse
        snake.setYya(0);
        snake.setSpeed((float) Math.sqrt(Math.max(SPEED * scale, 0.02) * slow / 2.2));
    }

    static class Coil extends Goal {
        private final Titanoboa snake;

        Coil(Titanoboa snake) {
            this.snake = snake;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return snake.sleep().coiling;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            snake.getNavigation().stop();
            snake.sleep().begin();
        }

        @Override
        public void tick() {
            SnakeSleep sleep = snake.sleep();
            if (!sleep.coiling || sleep.winding || --sleep.pause > 0) return;
            sleep.settle();
        }

        @Override
        public void stop() {
            snake.sleep().coiling = snake.sleep().winding = false;
        }
    }

    static class Rest extends Goal {
        private final Titanoboa snake;

        Rest(Titanoboa snake) {
            this.snake = snake;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return snake.sleep().resting;
        }

        @Override
        public void start() {
            snake.getNavigation().stop();
        }
    }
}
