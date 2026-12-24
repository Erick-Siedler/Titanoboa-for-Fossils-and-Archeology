package com.fossilsaddon.client;

import com.fossilsaddon.entity.ShedSkin;
import com.fossilsaddon.entity.SnakeSpine;
import com.fossilsaddon.entity.Titanoboa;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2FloatFunction;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.model.GeoModel;

import java.util.function.Function;

/** Adjacent slices share a ring. Averaging their dimensions keeps the mesh continuous across bone boundaries. */
class TitanoboaBody {
    private static final int RINGS = SnakeSpine.SLICES + 1;
    private static final float MAX_TWIST = 0.7f;

    /** Each ring is a joint: position and the three axes (side, up, back) in model space, in blocks. */
    private final Vector3f[] center = new Vector3f[RINGS], side = new Vector3f[RINGS], up = new Vector3f[RINGS], back = new Vector3f[RINGS];
    /** Half width and height of each slice in the model. */
    private final float[] wide = new float[SnakeSpine.SLICES], tall = new float[SnakeSpine.SLICES];
    private final float[] plump = new float[RINGS], thick = new float[RINGS];
    private final Vector3f position = new Vector3f(), normal = new Vector3f();

    private final TitanoboaPose shape = new TitanoboaPose();

    TitanoboaBody() {
        for (int i = 0; i < RINGS; i++) {
            center[i] = new Vector3f();
            side[i] = new Vector3f(1, 0, 0);
            up[i] = new Vector3f();
            back[i] = new Vector3f();
        }
    }

    void render(GeoModel<Titanoboa> model, Titanoboa snake, float partial, PoseStack.Pose pose, VertexConsumer buffer,
                int light, int overlay, float red, float green, float blue, float alpha) {
        if (!snake.spine.isReady()) return;
        measure(name -> model.getBone(name).orElse(null));
        placeRings(snake, partial);
        for (int i = 0; i < RINGS; i++) plump[i] = thick[i] = shape.breath(SnakeSpine.SLICE_Z[i] - SnakeSpine.SLICE_Z[0]);
        draw(name -> model.getBone(name).orElse(null), pose, buffer, light, overlay, red, green, blue, alpha);
    }

    void renderSkin(BakedGeoModel model, ShedSkin skin, float width, Int2FloatFunction height, PoseStack.Pose pose, VertexConsumer buffer, int light) {
        measure(name -> model.getBone(name).orElse(null));
        for (int i = 0; i < RINGS; i++) {
            Vec3 joint = skin.joint(i).scale(1 / skin.getSize());
            center[i].set((float) joint.x, (float) joint.y, (float) joint.z);
            plump[i] = width;
            thick[i] = height.get(i);
        }
        turnRings();
        draw(name -> model.getBone(name).orElse(null), pose, buffer, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
    }

    private void draw(Function<String, GeoBone> bones, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha) {
        for (int i = 0; i < SnakeSpine.SLICES; i++) {
            GeoBone bone = bones.apply("spine_" + i);
            if (bone == null) continue;
            float front = SnakeSpine.SLICE_Z[i] / 16f, end = SnakeSpine.SLICE_Z[i + 1] / 16f, middle = (front + end) / 2;
            for (GeoCube cube : bone.getCubes()) {
                for (GeoQuad quad : cube.quads()) {
                    if (quad == null) continue;
                    for (GeoVertex vertex : quad.vertices()) {
                        Vector3f point = vertex.position();
                        boolean first = point.z() < middle;
                        int ring = first ? i : i + 1;
                        turn(ring, point.x() * taper(wide, i, ring) * plump[ring], point.y() * taper(tall, i, ring) * thick[ring], point.z() - (first ? front : end), position).add(center[ring]);
                        turn(ring, quad.normal().x(), quad.normal().y(), quad.normal().z(), normal);
                        pose.pose().transformPosition(position);
                        pose.normal().transform(normal);
                        buffer.vertex(position.x, position.y, position.z, red, green, blue, alpha, vertex.texU(), vertex.texV(),
                                overlay, light, normal.x, normal.y, normal.z);
                    }
                }
            }
        }
    }

    private void measure(Function<String, GeoBone> bones) {
        for (int i = 0; i < SnakeSpine.SLICES; i++) {
            wide[i] = tall[i] = 0;
            GeoBone bone = bones.apply("spine_" + i);
            if (bone == null) continue;
            for (GeoCube cube : bone.getCubes()) {
                for (GeoQuad quad : cube.quads()) {
                    if (quad == null) continue;
                    for (GeoVertex vertex : quad.vertices()) {
                        wide[i] = Math.max(wide[i], Math.abs(vertex.position().x()));
                        tall[i] = Math.max(tall[i], vertex.position().y());
                    }
                }
            }
        }
    }

    private static float taper(float[] size, int slice, int ring) {
        int other = ring == slice ? slice - 1 : slice + 1;
        if (other < 0 || other >= size.length || size[slice] <= 0 || size[other] <= 0) return 1;
        return (size[slice] + size[other]) / 2 / size[slice];
    }

    private Vector3f turn(int ring, float x, float y, float z, Vector3f result) {
        Vector3f s = side[ring], u = up[ring], b = back[ring];
        return result.set(s.x * x + u.x * y + b.x * z, s.y * x + u.y * y + b.y * z, s.z * x + u.z * y + b.z * z);
    }

    /** Limit roll between adjacent rings to avoid flipping at vertical tangents. */
    private void untwist(int i, float level) {
        Vector3f b = back[i], same = new Vector3f(side[i - 1]);
        same.sub(new Vector3f(b).mul(same.dot(b)));
        if (same.lengthSquared() < 1e-4f) return;
        same.normalize();
        float angle = level <= 0.01f ? 0 : (float) Math.atan2(new Vector3f(same).cross(side[i]).dot(b), same.dot(side[i]));
        float most = MAX_TWIST * Math.min(1, level * 3);
        if (level > 0.01f && Math.abs(angle) <= most) return; // normal: back facing up
        angle = Mth.clamp(angle, -most, most);
        side[i].set(new Vector3f(b).cross(same).mul(Mth.sin(angle)).add(same.mul(Mth.cos(angle)))).normalize();
    }

    /** Rings in model space, in blocks, without any pose. */
    static void rings(Titanoboa snake, float partial, Vector3f[] center) {
        float body = Mth.rotLerp(partial, snake.yBodyRotO, snake.yBodyRot) * Mth.DEG_TO_RAD, sin = Mth.sin(body), cos = Mth.cos(body);
        double originX = Mth.lerp(partial, snake.xOld, snake.getX()), originY = Mth.lerp(partial, snake.yOld, snake.getY());
        double originZ = Mth.lerp(partial, snake.zOld, snake.getZ()), scale = snake.getScale();
        for (int i = 0; i < RINGS; i++) {
            Vec3 joint = snake.spine.joint(i, partial);
            double x = (joint.x - originX) / scale, z = (joint.z - originZ) / scale;
            center[i].set((float) -(x * cos + z * sin), (float) ((joint.y - originY) / scale), (float) (x * sin - z * cos));
        }
    }

    private void placeRings(Titanoboa snake, float partial) {
        rings(snake, partial, center);
        shape.read(snake, partial);
        for (int i = 0; i < RINGS; i++) center[i].add(0, shape.bite(shape.lift, i), -shape.bite(shape.go, i));
        SnakeDance.raise(center, shape.dance, shape.groove, shape.beat);
        turnRings();
        for (int i = 0; i < RINGS && shape.down > 0; i++) tip(i);
    }

    private void turnRings() {
        for (int i = 0; i < RINGS; i++) {
            // Average direction between neighboring slices: this is what keeps the bend soft
            center[Math.min(i + 1, RINGS - 1)].sub(center[Math.max(i - 1, 0)], back[i]);
            if (back[i].lengthSquared() < 1e-8f) back[i].set(0, 0, 1);
            back[i].normalize();
            side[i].set(back[i].z, 0, -back[i].x);
            float level = side[i].length(); // 0 when the body is vertical
            if (level > 0.01f) side[i].div(level);
            if (i == 0) {
                if (level <= 0.01f) side[i].set(1, 0, 0);
            } else {
                untwist(i, level);
            }
            back[i].cross(side[i], up[i]).normalize();
        }
    }

    private void tip(int i) {
        float angle = shape.roll(i);
        if (angle == 0) return;
        int slice = Math.min(i, SnakeSpine.SLICES - 1);
        float half = tall[slice] / 2, sin = Mth.sin(angle), cos = Mth.cos(angle);
        Vector3f s = new Vector3f(side[i]), u = new Vector3f(up[i]);
        side[i].set(s).mul(cos).add(new Vector3f(u).mul(sin));
        up[i].set(u).mul(cos).sub(new Vector3f(s).mul(sin));
        center[i].add(new Vector3f(u).mul(half)).sub(new Vector3f(up[i]).mul(half)).add(0, shape.raise(i, wide[slice], tall[slice]), 0);
    }
}
