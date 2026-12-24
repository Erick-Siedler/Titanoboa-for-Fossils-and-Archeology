package com.fossilsaddon.entity;

import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.AmphibiousNodeEvaluator;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.entity.Mob;
import java.util.Set;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** Turn while advancing to keep the neck from folding back on itself. */
public final class SnakeMovement {
    private SnakeMovement() {
    }

    public static float turnLimit(Titanoboa snake) {
        return Mth.clamp((snake.isInWater() ? 5 : 4) / snake.getScale(), 4, 16);
    }

    static float turnForStep(Titanoboa snake, double step) {
        return Math.max(1.5f, (float) (step / (0.7 * snake.getScale())) * Mth.RAD_TO_DEG);
    }

    /** Slow down before a waypoint falls inside the turning radius. */
    public static double speedForTurn(double fullSpeed, double distance, float degreesLeft, float turnLimit) {
        return speedForTurn(fullSpeed, distance, degreesLeft, turnLimit, 0.55);
    }

    private static double speedForTurn(double fullSpeed, double distance, float degreesLeft, float turnLimit, double slowest) {
        double angle = Math.min(Math.abs(degreesLeft), 90) * Mth.DEG_TO_RAD;
        if (angle < 0.08) return fullSpeed;
        double radius = distance / (2 * Math.sin(angle));
        return Mth.clamp(radius * turnLimit * Mth.DEG_TO_RAD * 0.8, fullSpeed * slowest, fullSpeed);
    }

    static double reach(Titanoboa snake) {
        return snake.isInWater() ? 0.6 + 1.4 * snake.getScale() : landReach(snake);
    }

    private static double landReach(Titanoboa snake) {
        return 0.5 + 0.4 * snake.getScale();
    }

    static class Move extends SmoothSwimmingMoveControl {
        private static final double EDGE = 3;

        private final Titanoboa snake;
        /** Swimming pitch; positive goes up. XRot cannot be used: the game's LookControl resets it every tick. */
        private float climb;

        Move(Titanoboa snake) {
            super(snake, 45, 5, 1, 1, false);
            this.snake = snake;
        }

        private boolean isGoingAshore() {
            return ((Navigation) snake.getNavigation()).isGoingAshore();
        }

        boolean isBelowShore() {
            return operation == Operation.MOVE_TO && isGoingAshore() && snake.getY() < wantedY
                    && Mth.square(wantedX - snake.getX()) + Mth.square(wantedZ - snake.getZ()) < EDGE * EDGE;
        }

        @Override
        public void tick() {
            if (snake.sleep().isWinding()) {
                climb = 0;
                snake.sleep().wind();
                return;
            }
            if (operation != Operation.MOVE_TO || snake.getNavigation().isDone()) {
                climb = 0;
                super.tick(); // stops
                return;
            }
            double dx = wantedX - snake.getX(), dy = wantedY - snake.getY(), dz = wantedZ - snake.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            float wanted = distance < 0.01 ? snake.getYRot() : (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
            // Point right above or below: goes straight up or down, without circling in search of it
            boolean swimming = snake.isInWater() || snake.isHaulingOut(), ashore = isGoingAshore();
            boolean above = swimming && !ashore && distance < reach(snake);
            if (above) wanted = snake.getYRot();
            // Turning mid-fall would twist the trailing segments
            float limit = swimming || snake.onGround() ? turnLimit(snake) : 0, left = Mth.wrapDegrees(wanted - snake.getYRot());
            snake.setYRot(rotlerp(snake.getYRot(), wanted, Math.min(limit, turnForStep(snake, snake.getLastStep()))));
            double attribute = speedModifier * snake.getAttributeValue(Attributes.MOVEMENT_SPEED);

            if (swimming) {
                // In travel(), the speed in water reaches 10 times the impulse
                double speed = speedForTurn(attribute * Mth.lerp(snake.getGrowth(), 0.7, 1.1), distance, left, limit, ashore ? 0.3 : 0.55);
                float steepest = above ? 75 : ashore ? 60 : Mth.lerp(snake.getGrowth(), 60, 35);
                float up = Mth.clamp((float) (Mth.atan2(dy, distance) * Mth.RAD_TO_DEG), -steepest, steepest);
                climb = Mth.approach(climb, up, turnLimit(snake));
                float pitch = climb * Mth.DEG_TO_RAD;
                snake.setSpeed((float) speed / 10);
                snake.setZza(Mth.cos(pitch));
                snake.setYya(Mth.sin(pitch));
            } else {
                // On land, the speed grows with the square of the impulse
                double full = attribute * attribute;
                snake.setYya(0);
                snake.setSpeed((float) Math.sqrt(speedForTurn(full * 2.2, distance, left, turnLimit(snake)) / 2.2));
            }
        }
    }

    private static class Evaluator extends AmphibiousNodeEvaluator {
        private Evaluator() {
            super(false);
        }

        /** Vanilla land costs can exhaust the search budget before reaching shore. */
        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            mob.setPathfindingMalus(BlockPathTypes.WALKABLE, 0);
            mob.setPathfindingMalus(BlockPathTypes.WATER_BORDER, 1);
        }

        @Override
        public int getNeighbors(Node[] neighbors, Node node) {
            Titanoboa snake = (Titanoboa) mob;
            snake.stepFromWater = level.getFluidState(node.asBlockPos()).is(FluidTags.WATER);
            int count = super.getNeighbors(neighbors, node);
            snake.stepFromWater = false;
            return count;
        }
    }

    static class Navigation extends AmphibiousPathNavigation {
        private final Titanoboa snake;

        Navigation(Titanoboa snake, Level level) {
            super(snake, level);
            this.snake = snake;
        }

        @Override
        protected PathFinder createPathFinder(int maxNodes) {
            nodeEvaluator = new Evaluator();
            nodeEvaluator.setCanPassDoors(true);
            return new PathFinder(nodeEvaluator, maxNodes);
        }

        @Nullable
        Path createLongPath(BlockPos target, int range) {
            setMaxVisitedNodesMultiplier(4);
            Path found = createPath(Set.of(target), 8, false, 0, range);
            resetMaxVisitedNodesMultiplier();
            return found;
        }

        boolean isGoingAshore() {
            return path != null && !path.isDone() && (snake.isInWater() || snake.isHaulingOut()) && isDry(path.getNextNodePos());
        }

        private boolean isDry(BlockPos pos) {
            return level.getFluidState(pos).isEmpty();
        }

        @Override
        protected void followThePath() {
            while (!path.isDone()) {
                Vec3 node = path.getNextEntityPos(snake);
                double dx = node.x - snake.getX(), dz = node.z - snake.getZ(), distance = Math.sqrt(dx * dx + dz * dz);
                boolean ashore = isGoingAshore(); // shore waypoints require leaving the water
                double reach = ashore ? landReach(snake) : reach(snake);
                float angle = Math.abs(Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90 - snake.getYRot()));
                boolean passed = angle > 100 && distance < reach * 2;
                if (Math.abs(node.y - snake.getY()) > (ashore ? 0.3 : snake.isInWater() ? 1 + reach : 1.5) || distance > reach && !passed) break;
                path.advance();
            }
            if (!path.isDone()) super.followThePath();
        }
    }

    static class Wander extends RandomStrollGoal {
        private final Titanoboa snake;

        Wander(Titanoboa snake) {
            super(snake, 1, 60);
            this.snake = snake;
        }

        @Override
        public boolean canUse() {
            return snake.getCurrentOrder() == OrderType.WANDER && !snake.hasTarget() && super.canUse();
        }

        @Nullable
        @Override
        protected Vec3 getPosition() {
            double range = 7 + 9 * snake.getScale();
            boolean shy = SnakeShade.avoidsSun(snake), hidden = shy && !SnakeShade.isInSun(snake); // albino by day
            boolean bask = SnakeBask.lovesSun(snake); // melanistic by day: prefers the sun
            boolean swim = snake.isInWater() && (shy || snake.getRandom().nextInt(bask ? 2 : 8) != 0);
            for (int i = 0; i < 30; i++) {
                float spread = i < 14 ? 50 : i < 22 ? 100 : 180;
                float yaw = snake.yBodyRot + (snake.getRandom().nextFloat() * 2 - 1) * spread;
                Vec3 target = snake.position().add(Vec3.directionFromRotation(0, yaw).scale(range * (0.6 + 0.4 * snake.getRandom().nextDouble())));
                if (i < 22 && snake.spine.isReady() && snake.spine.isInTheWay(target)) continue; // avoid crossing the body
                if (swim) {
                    BlockPos pos = BlockPos.containing(target.x, target.y + snake.getRandom().nextInt(7) - 3, target.z);
                    // Keep one block of water above the back
                    if (isWater(pos) && isWater(pos.above())) return Vec3.atBottomCenterOf(pos);
                } else {
                    Vec3 found = DefaultRandomPos.getPosTowards(snake, (int) range, 7, target, Math.PI / 4);
                    if (found == null) continue;
                    boolean sunny = SnakeShade.isSunny(snake.level(), BlockPos.containing(found));
                    if (!(hidden && sunny) && !(bask && !sunny && i < 22)) return found;
                }
            }
            return null;
        }

        private boolean isWater(BlockPos pos) {
            return snake.level().getFluidState(pos).is(FluidTags.WATER);
        }
    }

    /** Vanilla accepts a point below the surface, leaving large snakes submerged. */
    static class Breathe extends Goal {
        private static final int LOW_AIR = 30 * 20, SEARCH = 12;

        private final Titanoboa snake;

        Breathe(Titanoboa snake) {
            this.snake = snake;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return needsAir(snake);
        }

        static boolean needsAir(Titanoboa snake) {
            return snake.isInWater() && snake.getAirSupply() < LOW_AIR;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            double surface = surfaceAbove(snake.blockPosition());
            if (!Double.isNaN(surface)) {
                // Goes straight up and slows down until the eyes are out
                snake.getNavigation().stop();
                double missing = surface + 0.15 - snake.getEyeY();
                Vec3 motion = snake.getDeltaMovement();
                Vec3 aside = awayFromCeiling();
                snake.setDeltaMovement(motion.x + aside.x, Mth.clamp(missing * 0.3, -0.05, 0.12), motion.z + aside.z);
            } else if (snake.getNavigation().isDone()) { // there is a ceiling above: looks for a way out nearby
                for (int i = 0; i < 40; i++) {
                    BlockPos pos = snake.blockPosition().offset(snake.getRandom().nextInt(SEARCH * 2 + 1) - SEARCH, 0, snake.getRandom().nextInt(SEARCH * 2 + 1) - SEARCH);
                    if (!Double.isNaN(surfaceAbove(pos)) && snake.getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.2)) return;
                }
            }
        }

        private Vec3 awayFromCeiling() {
            AABB box = snake.getBoundingBox();
            double x = 0, z = 0;
            for (int side = 0; side < 4; side++) {
                int dx = side % 2 * 2 - 1, dz = side / 2 * 2 - 1;
                BlockPos corner = BlockPos.containing(dx < 0 ? box.minX : box.maxX, snake.getY(), dz < 0 ? box.minZ : box.maxZ);
                if (!Double.isNaN(surfaceAbove(corner))) continue;
                x -= dx;
                z -= dz;
            }
            return new Vec3(x, 0, z).normalize().scale(0.02);
        }

        /**
         * Height of the surface if there is only water up to the air; NaN if there is a ceiling in the way or if
         * this is not water.
         */
        private double surfaceAbove(BlockPos from) {
            BlockPos.MutableBlockPos pos = from.mutable();
            double surface = Double.NaN;
            for (int i = 0; i < 64; i++, pos.move(Direction.UP)) {
                FluidState fluid = snake.level().getFluidState(pos);
                boolean solid = !snake.level().getBlockState(pos).getCollisionShape(snake.level(), pos).isEmpty();
                if (solid) return Double.NaN;
                if (!fluid.is(FluidTags.WATER)) return surface;
                surface = pos.getY() + fluid.getHeight(snake.level(), pos);
            }
            return Double.NaN;
        }
    }

    static class Body extends BodyRotationControl {
        private final Titanoboa snake;

        Body(Titanoboa snake) {
            super(snake);
            this.snake = snake;
        }

        @Override
        public void clientTick() {
            double dx = snake.getX() - snake.xo, dz = snake.getZ() - snake.zo;
            double step = Math.sqrt(dx * dx + dz * dz);
            if (step > 0.003) snake.yBodyRot = Mth.approachDegrees(snake.yBodyRot, snake.getYRot(), Math.min(turnLimit(snake) * 1.5f, turnForStep(snake, step)));
            snake.yHeadRot = Mth.rotateIfNecessary(snake.yHeadRot, snake.yBodyRot, snake.getMaxHeadYRot());
        }
    }
}
