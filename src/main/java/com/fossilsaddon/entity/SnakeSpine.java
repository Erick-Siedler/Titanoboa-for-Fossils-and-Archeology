package com.fossilsaddon.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Server collision and client rendering follow the same trail of head positions. Each sample retains its
 * lateral offset so turns do not swing the tail sideways. Model lengths use pixels (16 per block), world
 * positions use blocks and angles use radians.
 */
public class SnakeSpine {
    /** Measures of each Blockbench bone: neck1, neck2, body1..4, tail1..4. */
    static final int[] BONE_LENGTHS = {16, 18, 22, 24, 24, 22, 20, 18, 16, 12};
    static final float[] WIDTHS = {9, 11, 14, 16, 17, 16, 13, 9, 6, 3};
    static final float[] HEIGHTS = {8, 10, 12, 13, 14, 13, 11, 8, 6, 4};
    public static final float NECK_WIDTH = WIDTHS[0], NECK_HEIGHT = HEIGHTS[0];
    public static final int BONES = BONE_LENGTHS.length;
    /** The body is drawn in short slices (build.gradle cuts the bones the same way). */
    private static final int[] FIRST_SLICE = new int[BONES + 1];
    public static final int SLICES;
    private static final float[] LENGTHS;
    /** Where each slice starts in the model, on the Z axis. */
    public static final int[] SLICE_Z;
    /** From the center of the head (position of the creature) to where the neck starts. */
    public static final float HEAD_LENGTH = 6;

    static {
        for (int i = 0; i < BONES; i++) FIRST_SLICE[i + 1] = FIRST_SLICE[i] + Math.round(BONE_LENGTHS[i] / 8f);
        SLICES = FIRST_SLICE[BONES];
        LENGTHS = new float[SLICES];
        SLICE_Z = new int[SLICES + 1];
        int front = -68;
        for (int i = 0; i < BONES; i++) {
            int count = FIRST_SLICE[i + 1] - FIRST_SLICE[i];
            for (int n = 0; n <= count; n++) SLICE_Z[FIRST_SLICE[i] + n] = front + (int) Math.round(BONE_LENGTHS[i] * n / (double) count);
            front += BONE_LENGTHS[i];
        }
        for (int i = 0; i < SLICES; i++) LENGTHS[i] = SLICE_Z[i + 1] - SLICE_Z[i];
    }

    private static final float WAVE_WIDTH = 9;
    private static final float WAVE_LENGTH = 110;
    private static final float SWIM_WAVE = 0.12f;
    /** How far the body goes up or down per tick, at most (blocks). */
    private static final double MAX_CLIMB = 0.16;
    /** How far the head can tilt (tangent of the angle) to follow the neck. */
    private static final double MAX_TILT = 0.9;
    private static final double MAX_BEND = 0.7;
    /** Largest gap between the collision of a block and what is drawn, as in mud, soul sand and snow (blocks). */
    private static final double MAX_SINK = 0.2;
    /** Movement per tick that no longer counts (blocks). */
    private static final double STILL = 1e-5;
    /** Minimum trail separation for self-crossing and ramp length, in pixels. */
    private static final float SELF_GAP = 48;
    private static final double SELF_SLOPE = 1.3;
    private static final float MARK = 2;
    private static final int MAX_MARKS = 240, BODY_MARKS = 112;
    /** Marks whose ground is checked again every tick (someone may break or place blocks). */
    private static final int RECHECKS = 6;

    // Marks, from newest to oldest
    private final float[] phase = new float[MAX_MARKS], room = new float[MAX_MARKS];
    private final double[] markX = new double[MAX_MARKS], markZ = new double[MAX_MARKS];
    private final double[] wayX = new double[MAX_MARKS], wayZ = new double[MAX_MARKS];
    private final double[] passY = new double[MAX_MARKS], floorY = new double[MAX_MARKS], bodyY = new double[MAX_MARKS];
    private final double[] base = new double[MAX_MARKS];
    private int marks, recheck;

    // Finished curve of this tick: the head and then the marks, already waving
    private final double[] curveX = new double[MAX_MARKS + 1], curveY = new double[MAX_MARKS + 1], curveZ = new double[MAX_MARKS + 1];
    private final double[] along = new double[MAX_MARKS + 1], shape = new double[MAX_MARKS + 1], rolled = new double[MAX_MARKS + 1];
    private final double[] hill = new double[MAX_MARKS + 1], lean = new double[MAX_MARKS + 1], arc = new double[MAX_MARKS + 1];

    // Slice ends in this tick and in the previous one
    private final double[] x = new double[SLICES + 1], y = new double[SLICES + 1], z = new double[SLICES + 1];
    private final double[] oldX = new double[SLICES + 1], oldY = new double[SLICES + 1], oldZ = new double[SLICES + 1];

    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private Level level;
    private float scale = 1, swim, travelled;
    private double headY, oldHeadY, lastX, lastY, lastZ;
    /** While coiling, the body follows the spiral without waving. */
    private boolean coiling;
    private boolean ready, restored;
    /** The last tick changed nothing: until something around moves, the next ones would not either. */
    private boolean still;
    private double lastYaw, lastGround;

    static int firstSlice(int bone) {
        return FIRST_SLICE[bone];
    }

    public boolean isReady() {
        return ready;
    }

    public Vec3 joint(int index, float partialTick) {
        return new Vec3(Mth.lerp(partialTick, oldX[index], x[index]), Mth.lerp(partialTick, oldY[index], y[index]),
                Mth.lerp(partialTick, oldZ[index], z[index]));
    }

    /** Head tilt, in radians; positive looks up. */
    public float headTilt(float partialTick) {
        return (float) Mth.atan2(Mth.lerp(partialTick, oldHeadY - oldY[0], headY - y[0]), HEAD_LENGTH * pixel());
    }

    /** Start of the bone; bone BONES is the tip of the tail. */
    Vec3 boneStart(int bone) {
        return joint(FIRST_SLICE[bone], 1);
    }

    public void tick(Titanoboa snake) {
        level = snake.level();
        boolean undisturbed = still && isUndisturbed(snake);
        if (undisturbed && !recheckFloor()) {
            oldHeadY = headY;
            System.arraycopy(x, 0, oldX, 0, x.length);
            System.arraycopy(y, 0, oldY, 0, y.length);
            System.arraycopy(z, 0, oldZ, 0, z.length);
            return;
        }
        scale = snake.getScale();
        coiling = snake.isCoiling();
        double dx = snake.getX() - lastX, dy = snake.getY() - lastY, dz = snake.getZ() - lastZ;
        boolean first = !ready || dx * dx + dy * dy + dz * dz > 64;
        lastX = snake.getX();
        lastY = snake.getY();
        lastZ = snake.getZ();
        oldHeadY = headY;
        System.arraycopy(x, 0, oldX, 0, x.length);
        System.arraycopy(y, 0, oldY, 0, y.length);
        System.arraycopy(z, 0, oldZ, 0, z.length);

        if (first) {
            headY = oldHeadY = visibleGround();
            if (!level.isClientSide) {
                float yaw = findSpace(snake.yBodyRot, snake.isInWater());
                if (yaw != snake.yBodyRot) {
                    snake.setYRot(yaw);
                    snake.yBodyRot = snake.yHeadRot = yaw;
                }
            }
            layMarks(snake.yBodyRot * Mth.DEG_TO_RAD, snake.isInWater());
        } else {
            double over = headOverBody(), climb = over - headY;
            // The game climbs a step all at once; here the head takes a few ticks (and follows real falls)
            double limit = Math.max(MAX_CLIMB, Math.abs(climb) - 1.1);
            headY = Math.abs(climb) < 0.002 ? over : headY + Mth.clamp(climb * 0.5, -limit, limit);
            leaveMarks();
        }
        if (snake.isInWater()) swim += SWIM_WAVE;
        boolean sameFloor = !undisturbed && !recheckFloor(); // already checked, and it had changed
        drawCurve();
        layOverItself();
        settle(first);
        placeBody(snake.yBodyRot * Mth.DEG_TO_RAD);
        ready = true;
        if (first || restored) {
            System.arraycopy(x, 0, oldX, 0, x.length);
            System.arraycopy(y, 0, oldY, 0, y.length);
            System.arraycopy(z, 0, oldZ, 0, z.length);
            restored = false;
        }
        lastYaw = snake.yBodyRot;
        lastGround = visibleGround();
        still = !first && sameFloor && !snake.isInWater() && dx * dx + dy * dy + dz * dz == 0 && hasSettled();
    }

    /** Whether the snake and the ground under its head are as in the last tick. */
    private boolean isUndisturbed(Titanoboa snake) {
        return snake.getX() == lastX && snake.getY() == lastY && snake.getZ() == lastZ && snake.yBodyRot == lastYaw && snake.getScale() == scale
                && snake.isCoiling() == coiling && !snake.isInWater() && visibleGround() == lastGround;
    }

    private boolean hasSettled() {
        if (Math.abs(headY - oldHeadY) > STILL) return false;
        for (int i = 0; i <= SLICES; i++) {
            if (Math.abs(x[i] - oldX[i]) > STILL || Math.abs(y[i] - oldY[i]) > STILL || Math.abs(z[i] - oldZ[i]) > STILL) return false;
        }
        return true;
    }

    /** Returns whether the ground changed under any of the marks checked now. */
    private boolean recheckFloor() {
        boolean changed = false;
        for (int i = 0; i < Math.min(RECHECKS, marks); i++) {
            recheck = (recheck + 1) % marks;
            double floor = findFloor(recheck);
            changed |= floor != floorY[recheck];
            floorY[recheck] = floor;
        }
        return changed;
    }

    private double pixel() {
        return scale / 16.0;
    }

    private void leaveMarks() {
        double step = MARK * pixel(), dx = lastX - markX[0], dz = lastZ - markZ[0], distance = Math.sqrt(dx * dx + dz * dz);
        step = Math.max(step, distance / 60);
        int added = (int) (distance / step + 1e-6);
        double fromX = markX[0], fromY = passY[0], fromZ = markZ[0], fromBody = bodyY[0];
        for (int i = 1; i <= added; i++) {
            double t = i * step / distance;
            makeSpace();
            travelled += step / pixel();
            phase[0] = travelled;
            markX[0] = fromX + dx * t;
            markZ[0] = fromZ + dz * t;
            wayX[0] = dx / distance;
            wayZ[0] = dz / distance;
            passY[0] = Mth.lerp(t, fromY, lastY);
            bodyY[0] = Mth.lerp(t, fromBody, headY);
            finishMark(0, 1);
        }
    }

    private void makeSpace() {
        int kept = Math.min(marks, MAX_MARKS - 1);
        for (double[] line : new double[][]{markX, markZ, wayX, wayZ, passY, floorY, bodyY}) System.arraycopy(line, 0, line, 1, kept);
        for (float[] line : new float[][]{phase, room}) System.arraycopy(line, 0, line, 1, kept);
        marks = kept + 1;
    }

    private void finishMark(int i, int older) {
        float space = 0;
        for (float option = 1; option > 0.2f && space == 0 && !coiling; option -= 0.25f) {
            if (isOpen(i, option) && isOpen(i, -option)) space = option;
        }
        // Changes gradually along the body, so the curve has no corners
        float change = 0.05f;
        room[i] = older < marks ? Math.min(space, room[older] + change) : space;
        for (int k = i + 1; k < marks && room[k] > room[k - 1] + change; k++) room[k] = room[k - 1] + change;
        floorY[i] = findFloor(i);
    }

    private boolean isOpen(int i, float side) {
        double offset = side * WAVE_WIDTH * pixel(), px = markX[i] - wayZ[i] * offset, pz = markZ[i] + wayX[i] * offset;
        if (isWater(px, passY[i], pz)) return !blocked(px, passY[i], pz);
        double ground = support(px, passY[i], pz, 0.6);
        return ground > passY[i] - 1.1 && !blocked(px, ground, pz);
    }

    private double sway(int i) {
        return WAVE_WIDTH * pixel() * room[i] * Mth.sin(phase[i] * Mth.TWO_PI / WAVE_LENGTH + swim);
    }

    private float findSpace(float yaw, boolean water) {
        float best = yaw;
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < 12 && fewest > 0; i++) {
            float option = yaw + (i + 1) / 2 * 30 * (i % 2 == 0 ? 1 : -1);
            int hits = layPath(option * Mth.DEG_TO_RAD, water, 8);
            if (hits < fewest) {
                fewest = hits;
                best = option;
            }
        }
        return best;
    }

    /** Seed the trail around obstacles before the first movement tick. */
    private void layMarks(float yaw, boolean water) {
        travelled = 0;
        layPath(yaw, water, MARK);
        for (int k = 0; k < marks; k++) finishMark(k, k);
        for (int k = 1; k < marks; k++) room[k] = Math.min(room[k], room[k - 1] + 0.05f);
        for (int k = marks - 2; k >= 0; k--) room[k] = Math.min(room[k], room[k + 1] + 0.05f);
    }

    private int layPath(float yaw, boolean water, float stride) {
        double step = stride * pixel(), ahead = 10 * pixel();
        double px = lastX, py = lastY, pz = lastZ;
        float direction = yaw;
        int hits = 0, total = (int) (BODY_MARKS * MARK / stride);
        marks = 0;
        for (int k = 0; k < total; k++) {
            boolean found = false;
            for (int i = 0; i < 25 && !found; i++) {
                float option = direction + (i + 1) / 2 * 0.13f * (i % 2 == 0 ? 1 : -1);
                double nx = px + Mth.sin(option) * ahead, nz = pz - Mth.cos(option) * ahead;
                double ground = water ? py : support(nx, py, nz, 1.05);
                if (!(ground >= py - 1.2) || blocked(nx, ground, nz) || touchesPath(nx, nz, (int) (40 / stride))) continue;
                // Turns gradually, so the curve is never tighter than the body
                direction += Mth.clamp(option - direction, -0.11f * stride / MARK, 0.11f * stride / MARK);
                found = true;
            }
            px += Mth.sin(direction) * step;
            pz -= Mth.cos(direction) * step;
            double ground = water ? py : support(px, py, pz, 1.05);
            if (ground >= py - 1.2) py = ground;
            // As the curve is wide, the body may touch a block even after finding a way to turn
            if (!found || blocked(px, py, pz)) hits++;
            markX[k] = px;
            markZ[k] = pz;
            passY[k] = bodyY[k] = py;
            wayX[k] = -Mth.sin(direction);
            wayZ[k] = Mth.cos(direction);
            phase[k] = -(k + 1) * stride;
            marks = k + 1;
        }
        return hits;
    }

    private boolean touchesPath(double px, double pz, int skip) {
        for (int k = 0; k < marks - skip; k++) {
            if (square(markX[k] - px) + square(markZ[k] - pz) < square(17 * pixel())) return true;
        }
        return false;
    }

    private void drawCurve() {
        curveX[0] = lastX;
        curveY[0] = headY;
        curveZ[0] = lastZ;
        double fromX = lastX, fromZ = lastZ;
        for (int i = 0; i < marks; i++) {
            along[i + 1] = along[i] + Math.sqrt(square(markX[i] - fromX) + square(markZ[i] - fromZ));
            fromX = markX[i];
            fromZ = markZ[i];
            double grow = Mth.clamp((along[i + 1] / pixel() - 6) / 56, 0, 1), side = sway(i) * grow * grow * (3 - 2 * grow);
            curveX[i + 1] = markX[i] - wayZ[i] * side;
            curveZ[i + 1] = markZ[i] + wayX[i] * side;
        }
    }

    /** Bone at this distance from the head, in pixels; BONES past the tip of the tail. */
    private static int boneAt(double pixels) {
        double left = pixels - HEAD_LENGTH;
        int bone = 0;
        while (bone < BONES && left >= BONE_LENGTHS[bone]) left -= BONE_LENGTHS[bone++];
        return bone;
    }

    private double headOverBody() {
        double ground = visibleGround(), height = ground, far = HEAD_LENGTH;
        for (int i = 0; i < SLICES; i++) {
            far += LENGTHS[i];
            if (far < SELF_GAP) continue;
            int bone = Math.min(boneAt(far), BONES - 1);
            if (lastY + HEIGHTS[0] * pixel() < y[i + 1]) continue; // passes underneath
            double distance = Math.sqrt(square(x[i + 1] - lastX) + square(z[i + 1] - lastZ));
            double gap = Math.max(distance - (WIDTHS[bone] + WIDTHS[0]) * 0.5 * pixel(), 0);
            height = Math.max(height, y[i + 1] + HEIGHTS[bone] * pixel() - gap * SELF_SLOPE);
        }
        return Math.min(height, ground + 1.2 * scale);
    }

    /** Height where the head rests: the feet of the hitbox sink into blocks such as mud. */
    private double visibleGround() {
        double ground = highest(lastY, support(lastX, lastY, lastZ, MAX_SINK)), half = 0.5 * scale;
        for (int side = 0; side < 4; side++) {
            ground = highest(ground, support(lastX + (side % 2 * 2 - 1) * half, lastY, lastZ + (side / 2 * 2 - 1) * half, MAX_SINK));
        }
        return ground;
    }

    /** At crossings, older segments support newer ones. */
    private void layOverItself() {
        System.arraycopy(floorY, 0, base, 0, marks);
        for (int i = 1; i <= marks; i++) {
            double fromY = i == 1 ? headY : bodyY[i - 2];
            arc[i] = arc[i - 1] + Math.sqrt(square(curveX[i] - curveX[i - 1]) + square(bodyY[i - 1] - fromY) + square(curveZ[i] - curveZ[i - 1]));
        }
        for (int i = 1; i <= marks; i++) {
            int mine = boneAt(arc[i] / pixel());
            if (mine >= BONES) break;
            double height = Math.max(passY[i - 1], bodyY[i - 1]) + HEIGHTS[mine] * 0.9 * pixel();
            for (int k = i + 1; k <= marks; k++) {
                if (arc[k] - arc[i] < SELF_GAP * pixel()) continue;
                double dx = curveX[k] - curveX[i], dz = curveZ[k] - curveZ[i], distance = dx * dx + dz * dz;
                if (distance > square(30 * pixel()) || bodyY[k - 1] > height) continue; // far away, or passes underneath
                int other = boneAt(arc[k] / pixel());
                if (other >= BONES) break;
                double gap = Math.max(Math.sqrt(distance) - (WIDTHS[mine] + WIDTHS[other]) * 0.5 * pixel(), 0);
                double back = bodyY[k - 1] + HEIGHTS[other] * pixel();
                // Far below it there is no contact
                if (back > passY[i - 1] - 0.5 * scale) base[i - 1] = Math.max(base[i - 1], back - gap * SELF_SLOPE);
            }
        }
    }

    boolean isInTheWay(Vec3 target) {
        double dx = target.x - lastX, dz = target.z - lastZ, size = Math.max(dx * dx + dz * dz, 1e-6);
        for (int i = (int) (SELF_GAP / 8); i <= SLICES; i++) {
            double t = Mth.clamp(((x[i] - lastX) * dx + (z[i] - lastZ) * dz) / size, 0, 1);
            if (Math.abs(y[i] - Mth.lerp(t, lastY, target.y)) < scale
                    && square(lastX + dx * t - x[i]) + square(lastZ + dz * t - z[i]) < square(14 * pixel())) return true;
        }
        return false;
    }

    private static Vec3 bend(Vec3 from, Vec3 to) {
        double cos = from.dot(to);
        if (cos >= Math.cos(MAX_BEND)) return to;
        Vec3 side = to.subtract(from.scale(cos));
        if (side.lengthSqr() < 1e-6) side = new Vec3(-from.z, 0, from.x); // almost straight back: picks a side
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        return from.scale(Math.cos(MAX_BEND)).add(side.normalize().scale(Math.sin(MAX_BEND))).normalize();
    }

    /** Round both edges of each step and approach the resulting height gradually to limit bending. */
    private void settle(boolean snap) {
        double round = 0.6 * scale, steep = Mth.lerp(Mth.clamp((scale - 0.12) / 0.88, 0, 1), 2.2, 1.3), bend = steep * round;
        double ball = 1.1 * scale, fall = Mth.clamp(0.5 - 0.25 * scale, 0.25, 0.5);
        // The hill without the steps: fills in the corners and measures its slope at each point
        shape[0] = headY;
        System.arraycopy(base, 0, shape, 1, marks);
        for (int i = 0; i <= marks; i++) rolled[i] = roll(shape, i, ball, 1);
        for (int i = 0; i <= marks; i++) hill[i] = roll(rolled, i, ball, -1);
        for (int i = 0; i <= marks; i++) lean[i] = slope(i);
        lean[0] = Math.min(lean[0], 0);
        // The body follows the slope of the hill; only at the edges does it leave the ground to make the curve
        for (int i = 1; i <= marks; i++) {
            double wanted = hill[i];
            for (int side = -1; side <= 1; side += 2) {
                for (int k = i + side; k >= 0 && k <= marks; k += side) {
                    double distance = Math.abs(along[k] - along[i]), lower = drop(distance, round, steep, bend);
                    if (distance > 4 || lower > 9) break;
                    wanted = Math.max(wanted, hill[k] + lean[k] * (along[i] - along[k]) - lower);
                }
            }
            shape[i] = wanted;
        }
        // Rolls a "ball" over the curve: it does not enter corners tighter than the body
        for (int i = 0; i <= marks; i++) rolled[i] = roll(shape, i, ball, 1);
        for (int i = 1; i <= marks; i++) {
            double change = roll(rolled, i, ball, -1) - bodyY[i - 1];
            bodyY[i - 1] += snap ? change : Mth.clamp(change * (change > 0 ? 0.45 : fall), -MAX_CLIMB, MAX_CLIMB);
            curveY[i] = bodyY[i - 1];
        }
    }

    /** sign 1: highest value around, minus the ball; sign -1: lowest value around, plus the ball. */
    private double roll(double[] line, int i, double ball, int sign) {
        double best = line[i];
        for (int side = -1; side <= 1; side += 2) {
            for (int k = i + side; k >= 0 && k <= marks; k += side) {
                double distance = Math.abs(along[k] - along[i]);
                if (distance > 3 * ball) break;
                double value = line[k] - sign * distance * distance / (2 * ball);
                best = sign > 0 ? Math.max(best, value) : Math.min(best, value);
            }
        }
        return best;
    }

    private double slope(int i) {
        int newer = i, older = i;
        while (newer > 0 && along[i] - along[newer] < 1) newer--;
        while (older < marks && along[older] - along[i] < 1) older++;
        double before = along[i] - along[newer], after = along[older] - along[i];
        double front = before < 0.3 ? Double.NaN : (hill[i] - hill[newer]) / before;
        double rear = after < 0.3 ? Double.NaN : (hill[older] - hill[i]) / after;
        if (Double.isNaN(front)) front = rear;
        if (Double.isNaN(rear)) rear = front;
        if (Double.isNaN(front) || front * rear <= 0) return 0;
        return Mth.clamp(Math.abs(front) < Math.abs(rear) ? front : rear, -4, 4);
    }

    private double drop(double distance, double round, double steep, double bend) {
        if (distance < bend) return distance * distance / (2 * round);
        double beyond = Math.max(distance - bend / 2 - 1.3 * scale / steep, 0);
        return steep * (distance - bend / 2) + beyond * beyond / (2 * round);
    }

    private void placeBody(float yaw) {
        x[0] = lastX + Mth.sin(yaw) * HEAD_LENGTH * pixel();
        z[0] = lastZ - Mth.cos(yaw) * HEAD_LENGTH * pixel();
        // The neck comes out at body height, and the head tilts to follow it
        int next = 1;
        while (next < marks && along[next] < HEAD_LENGTH * pixel()) next++;
        double tilt = MAX_TILT * HEAD_LENGTH * pixel();
        y[0] = marks == 0 ? headY : Mth.clamp(curveY[next], headY - tilt, headY + tilt);
        // Point of the curve where the slice should start. It only drifts away from x, y, z when the bend had to be opened.
        double fromX = x[0], fromY = y[0], fromZ = z[0];
        if (next <= marks) {
            double t = Mth.clamp((HEAD_LENGTH * pixel() - along[next - 1]) / Math.max(along[next] - along[next - 1], 1e-6), 0, 1);
            fromX = Mth.lerp(t, curveX[next - 1], curveX[next]);
            fromY = Mth.lerp(t, curveY[next - 1], curveY[next]);
            fromZ = Mth.lerp(t, curveZ[next - 1], curveZ[next]);
        }
        Vec3 direction = new Vec3(x[0] - lastX, y[0] - headY, z[0] - lastZ).normalize();
        for (int i = 0; i < SLICES; i++) {
            double length = LENGTHS[i] * pixel();
            double reach = length + Math.sqrt(square(fromX - x[i]) + square(fromY - y[i]) + square(fromZ - z[i]));
            while (next <= marks && square(curveX[next] - x[i]) + square(curveY[next] - y[i]) + square(curveZ[next] - z[i]) < reach * reach) {
                fromX = curveX[next];
                fromY = curveY[next];
                fromZ = curveZ[next++];
            }
            if (next <= marks) { // point of the segment that is exactly "reach" away from the previous end
                double toX = curveX[next] - fromX, toY = curveY[next] - fromY, toZ = curveZ[next] - fromZ;
                double ax = fromX - x[i], ay = fromY - y[i], az = fromZ - z[i];
                double a = Math.max(toX * toX + toY * toY + toZ * toZ, 1e-12), b = ax * toX + ay * toY + az * toZ;
                double c = ax * ax + ay * ay + az * az - reach * reach;
                double t = (-b + Math.sqrt(Math.max(b * b - a * c, 0))) / a;
                fromX += toX * t;
                fromY += toY * t;
                fromZ += toZ * t;
                direction = bend(direction, new Vec3(fromX - x[i], fromY - y[i], fromZ - z[i]).normalize());
            } else { // the curve is over: continues in the same direction
                Vec3 flat = new Vec3(direction.x, 0, direction.z);
                if (flat.lengthSqr() > 1e-4) direction = bend(direction, flat.normalize());
            }
            x[i + 1] = x[i] + direction.x * length;
            y[i + 1] = y[i] + direction.y * length;
            z[i + 1] = z[i] + direction.z * length;
            if (next > marks) {
                fromX = x[i + 1];
                fromY = y[i + 1];
                fromZ = z[i + 1];
            }
        }
        marks = Math.min(marks, Math.max(next + 12, BODY_MARKS));
        // To a baby, a step is a cliff: rounds off the corners that are left
        double soft = Mth.clamp((0.5 - scale) / 0.3, 0, 1) * 0.25;
        for (int pass = 0; pass < 3 && soft > 0; pass++) {
            for (double[] line : new double[][]{x, y, z}) {
                double before = line[0];
                for (int i = 1; i < SLICES; i++) {
                    double here = line[i];
                    line[i] += (before - 2 * here + line[i + 1]) * soft;
                    before = here;
                }
            }
        }
    }

    private double findFloor(int i) {
        double side = sway(i), px = markX[i] - wayZ[i] * side, pz = markZ[i] + wayX[i] * side, width = 5.5 * pixel();
        double ground = highest(support(px, passY[i], pz, 0.6), highest(
                support(px - wayZ[i] * width, passY[i], pz + wayX[i] * width, 0.6),
                support(px + wayZ[i] * width, passY[i], pz - wayX[i] * width, 0.6)));
        if (isWater(px, passY[i], pz)) return highest(ground, Math.min(passY[i], surface(px, passY[i], pz) - 0.95 * scale));
        return Double.isNaN(ground) ? passY[i] - 4 : ground;
    }

    private boolean isWater(double px, double py, double pz) {
        return level.getFluidState(cursor.set(px, py + 0.1, pz)).is(FluidTags.WATER);
    }

    private double surface(double px, double py, double pz) {
        int by = Mth.floor(py + 0.1), last = by + 3;
        cursor.set(px, by, pz);
        while (by < last && level.getFluidState(cursor.setY(by + 1)).is(FluidTags.WATER)) by++;
        cursor.setY(by);
        return by + level.getFluidState(cursor).getHeight(level, cursor);
    }

    private boolean blocked(double px, double floor, double pz) {
        double radius = 7.5 * pixel(), bottom = floor + 0.08 * scale;
        return level.getBlockCollisions(null, new AABB(px - radius, bottom, pz - radius, px + radius, bottom + 0.7 * scale, pz + radius))
                .iterator().hasNext();
    }

    /**
     * Top of the ground at this point, no more than "up" above the reference height; NaN if there is no ground
     * nearby.
     */
    private double support(double px, double reference, double pz, double up) {
        int bx = Mth.floor(px), bz = Mth.floor(pz);
        for (int by = Mth.floor(reference + up); by >= Mth.floor(reference) - 4; by--) {
            double top = by + top(level.getBlockState(cursor.set(bx, by, bz)));
            if (top <= reference + up) return top;
        }
        return Double.NaN;
    }

    /** Top of the block at the cursor as the player sees it, a little above its collision in some blocks; NaN if nothing rests on it. */
    private double top(BlockState state) {
        VoxelShape solid = state.getCollisionShape(level, cursor);
        boolean snow = state.getBlock() instanceof SnowLayerBlock; // a single layer has no collision
        if (solid.isEmpty() && !snow) return Double.NaN;
        double top = solid.isEmpty() ? 0 : solid.max(Direction.Axis.Y);
        VoxelShape outline = state.getShape(level, cursor);
        double seen = outline.isEmpty() ? top : outline.max(Direction.Axis.Y);
        return seen > top && seen - top <= MAX_SINK ? seen : top;
    }

    private static double highest(double a, double b) {
        return Double.isNaN(a) ? b : Double.isNaN(b) ? a : Math.max(a, b);
    }

    private static double square(double value) {
        return value * value;
    }

    /** The marks as numbers, with positions relative to the snake. */
    public int[] save(Titanoboa snake) {
        if (!ready) return new int[0];
        int[] data = new int[4 + marks * 9];
        int at = 0;
        for (double value : new double[]{marks, swim, travelled, headY - snake.getY()}) data[at++] = Float.floatToIntBits((float) value);
        for (int i = 0; i < marks; i++) {
            for (double value : new double[]{markX[i] - snake.getX(), passY[i] - snake.getY(), markZ[i] - snake.getZ(), wayX[i], wayZ[i],
                    phase[i], room[i], bodyY[i] - snake.getY(), floorY[i] - snake.getY()}) data[at++] = Float.floatToIntBits((float) value);
        }
        return data;
    }

    public void load(int[] data, Titanoboa snake) {
        if (data.length < 13) return;
        int count = (int) Float.intBitsToFloat(data[0]);
        if (count < 1 || count > MAX_MARKS || data.length != 4 + count * 9) return;
        marks = count;
        swim = Float.intBitsToFloat(data[1]);
        travelled = Float.intBitsToFloat(data[2]);
        lastX = snake.getX();
        lastY = snake.getY();
        lastZ = snake.getZ();
        headY = oldHeadY = lastY + Float.intBitsToFloat(data[3]);
        int at = 4;
        for (int i = 0; i < marks; i++) {
            markX[i] = lastX + Float.intBitsToFloat(data[at++]);
            passY[i] = lastY + Float.intBitsToFloat(data[at++]);
            markZ[i] = lastZ + Float.intBitsToFloat(data[at++]);
            wayX[i] = Float.intBitsToFloat(data[at++]);
            wayZ[i] = Float.intBitsToFloat(data[at++]);
            phase[i] = Float.intBitsToFloat(data[at++]);
            room[i] = Float.intBitsToFloat(data[at++]);
            bodyY[i] = lastY + Float.intBitsToFloat(data[at++]);
            floorY[i] = lastY + Float.intBitsToFloat(data[at++]);
        }
        ready = restored = true;
        still = false;
    }
}
