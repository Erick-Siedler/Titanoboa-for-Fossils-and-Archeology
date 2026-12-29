package com.fossilsaddon.entity;

import com.fossilsaddon.block.HeatedPlatformBlock;
import com.fossilsaddon.registry.ModBlocks;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.Prehistoric;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

class WarmUpGoal extends Goal {
    private static final int RANGE = 24, PATIENCE = 800, STAY = 1200, PAUSE = 3000;
    /** F&A may make a creature stand up after 300 ticks sitting; sitting again starts that count over. */
    private static final int SIT_AGAIN = 200;
    private static final String REST_UNTIL = "FossilsAddonWarmUntil";

    private final Prehistoric reptile;
    private int wait = 60, time;
    private long restUntil;
    private boolean arrived;
    private Vec3 target;

    WarmUpGoal(Prehistoric reptile) {
        this.reptile = reptile;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private static boolean isFree(Prehistoric reptile) {
        return reptile.getCurrentOrder() == OrderType.WANDER && !reptile.hasTarget() && !reptile.isHungry()
                && reptile.getLastHurtByMob() == null && !reptile.isVehicle();
    }

    @Override
    public boolean canUse() {
        if (--wait > 0) return false;
        wait = reducedTickDelay(60);
        // Skip the cooldown at bedtime
        if (!isFree(reptile) || reptile.level().getGameTime() < restUntil && !reptile.sleepSystem.wantsToSleep() || HeatEvents.isWarm(reptile)) return false;
        target = findPlace();
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return isFree(reptile) && !arrived && time < PATIENCE;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        time = 0;
        arrived = false;
        if (reptile instanceof Titanoboa snake) snake.warming = true;
    }

    @Override
    public void stop() {
        reptile.getNavigation().stop();
        restUntil = reptile.level().getGameTime() + (arrived ? PAUSE + reptile.getRandom().nextInt(PAUSE) : 1200);
        if (reptile instanceof Titanoboa snake) snake.warming = false;
    }

    @Override
    public void tick() {
        if (arrived) return;
        double dx = target.x - reptile.getX(), dz = target.z - reptile.getZ();
        boolean near = dx * dx + dz * dz < Mth.square(0.5 + 0.5 * reptile.getBbWidth());
        if (!near && time++ % 40 == 0) reptile.getNavigation().moveTo(target.x, target.y, target.z, 1);
        if (near && !(reptile instanceof Titanoboa) && !HeatEvents.isWarm(reptile)) { // wide creatures stop short of the edge
            time++;
            reptile.getMoveControl().setWantedPosition(target.x, target.y, target.z, 1);
            return;
        }
        if (!near && !(reptile.getNavigation().isDone() && HeatEvents.isWarm(reptile))) return;
        arrived = true;
        reptile.getNavigation().stop();
        if (reptile instanceof Titanoboa snake) {
            snake.sleep().coilOnHeat(); // SnakeSleep takes over
        } else {
            reptile.getPersistentData().putLong(REST_UNTIL, reptile.level().getGameTime() + STAY + reptile.getRandom().nextInt(STAY));
            reptile.sitSystem.setSitting(true);
        }
    }

    /** Called on every tick, because goals do not run while a creature sits. */
    static void rest(Prehistoric reptile) {
        CompoundTag data = reptile.getPersistentData();
        if (!data.contains(REST_UNTIL)) return;
        if (!reptile.isSleeping() && isFree(reptile) && HeatEvents.isWarm(reptile) && reptile.level().getGameTime() < data.getLong(REST_UNTIL)) {
            if (!reptile.sitSystem.isSitting() || reptile.tickCount % SIT_AGAIN == 0) reptile.sitSystem.setSitting(true);
            return;
        }
        data.remove(REST_UNTIL);
        if (!reptile.isSleeping() && reptile.getCurrentOrder() != OrderType.STAY) reptile.sitSystem.setSitting(false);
    }

    private Vec3 findPlace() {
        if (!(reptile.level() instanceof ServerLevel level)) return null;
        BlockPos hot = level.getPoiManager().findClosest(type -> type.is(ModBlocks.HEAT.getKey()), reptile.blockPosition(), RANGE, PoiManager.Occupancy.ANY).orElse(null);
        if (hot == null || !HeatedPlatformBlock.isHot(level, hot)) return null;
        List<BlockPos> all = HeatedPlatformBlock.group(level, hot);
        if (reptile instanceof Titanoboa snake) {
            double x = all.stream().mapToInt(BlockPos::getX).average().orElse(0) + 0.5, z = all.stream().mapToInt(BlockPos::getZ).average().orElse(0) + 0.5;
            // She coils to one side: arriving off-center, the coils end up centered on the platform
            Vec3 way = new Vec3(x - snake.getX(), 0, z - snake.getZ()).normalize().scale(SnakeSleep.OUTER * snake.getScale());
            Vec3 beside = new Vec3(x - way.z, 0, z + way.x);
            BlockPos closest = all.stream().min(Comparator.comparingDouble(pos -> Mth.square(pos.getX() + 0.5 - beside.x) + Mth.square(pos.getZ() + 0.5 - beside.z))).orElse(hot);
            if (SnakeShade.avoidsSun(snake) && SnakeShade.isSunny(level, closest)) return null;
            return Vec3.atBottomCenterOf(closest);
        }
        return Vec3.atBottomCenterOf(all.get(reptile.getRandom().nextInt(all.size())));
    }
}
