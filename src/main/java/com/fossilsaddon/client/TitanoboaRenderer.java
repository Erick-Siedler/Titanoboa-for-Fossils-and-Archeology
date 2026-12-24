package com.fossilsaddon.client;

import com.fossilsaddon.entity.SnakeSpine;
import com.fossilsaddon.entity.Titanoboa;
import com.github.teamfossilsarcheology.fossil.client.gui.DinopediaScreen;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class TitanoboaRenderer extends GeoEntityRenderer<Titanoboa> {
    private static final RenderType SHADOW = RenderType.entityShadow(new ResourceLocation("textures/misc/shadow.png"));

    private static final float DINOPEDIA_YAW = 110, DINOPEDIA_WIDTH = 4.5f;

    private final TitanoboaBody body = new TitanoboaBody();

    public TitanoboaRenderer(EntityRendererProvider.Context context) {
        super(context, new TitanoboaModel());
    }

    @Override
    public void render(Titanoboa snake, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (Minecraft.getInstance().screen instanceof DinopediaScreen && light == LightTexture.FULL_BRIGHT && snake.yBodyRot == DINOPEDIA_YAW) {
            renderInDinopedia(snake, yaw, partialTick, pose, buffers, light);
            return;
        }
        shadowRadius = 0.6f * snake.getScale();
        super.render(snake, yaw, partialTick, pose, buffers, light);
        if (Minecraft.getInstance().options.entityShadows().get() && !snake.isInvisible()) renderShadows(snake, partialTick, pose, buffers);
    }

    /** Fit the full body on the page. Dinopedia scales by head width. */
    private void renderInDinopedia(Titanoboa snake, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        double left = 0, right = 0, near = 0, far = 0;
        if (snake.spine.isReady()) {
            for (int i = 0; i <= SnakeSpine.SLICES; i++) {
                Vec3 joint = snake.spine.joint(i, partial);
                left = Math.min(left, joint.x - snake.getX());
                right = Math.max(right, joint.x - snake.getX());
                near = Math.min(near, joint.z - snake.getZ());
                far = Math.max(far, joint.z - snake.getZ());
            }
        }
        double length = Math.max(Math.hypot(right - left, far - near), 0.01);
        float fit = (float) Math.min(1, DINOPEDIA_WIDTH * snake.getBbWidth() / length);
        pose.pushPose();
        pose.scale(fit, fit, fit);
        // Use a fixed side view in the Dinopedia
        Vec3 tail = snake.spine.isReady() ? snake.spine.joint(SnakeSpine.SLICES, partial).subtract(snake.position()) : Vec3.ZERO;
        pose.mulPose(Axis.YP.rotation((float) Mth.atan2(tail.z, tail.x)));
        pose.translate(-(left + right) / 2, 0, -(near + far) / 2);
        super.render(snake, yaw, partial, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public void preRender(PoseStack pose, Titanoboa snake, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        withScale(snake.getScale());
        super.preRender(pose, snake, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
    }

    @Override
    public void renderRecursively(PoseStack pose, Titanoboa snake, GeoBone bone, RenderType type, MultiBufferSource buffers, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        if (!bone.getName().startsWith("spine_")) {
            super.renderRecursively(pose, snake, bone, type, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
        } else if (bone.getName().equals("spine_0")) { // the whole body at once
            body.render(getGeoModel(), snake, partialTick, pose.last(), buffer, light, overlay, red, green, blue, alpha);
        }
    }

    /** Vanilla draws a shadow only under the head. */
    private void renderShadows(Titanoboa snake, float partial, PoseStack pose, MultiBufferSource buffers) {
        Level level = snake.level();
        double originX = Mth.lerp(partial, snake.xOld, snake.getX()), originY = Mth.lerp(partial, snake.yOld, snake.getY());
        double originZ = Mth.lerp(partial, snake.zOld, snake.getZ());
        VertexConsumer buffer = buffers.getBuffer(SHADOW);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (PartEntity<?> part : snake.getParts()) {
            double x = Mth.lerp(partial, part.xOld, part.getX()), y = Mth.lerp(partial, part.yOld, part.getY()), z = Mth.lerp(partial, part.zOld, part.getZ());
            float fade = (float) (1 - entityRenderDispatcher.distanceToSqr(x, y, z) / 1024), radius = part.getBoundingBox().getXsize() > 0
                    ? (float) part.getBoundingBox().getXsize() * 0.6f : 0;
            if (fade <= 0 || radius <= 0) continue;
            for (int bx = Mth.floor(x - radius); bx <= Mth.floor(x + radius); bx++) {
                for (int bz = Mth.floor(z - radius); bz <= Mth.floor(z + radius); bz++) {
                    for (int by = Mth.floor(y + 0.1); by >= Mth.floor(y - 1); by--) {
                        BlockState below = level.getBlockState(pos.set(bx, by - 1, bz));
                        if (below.getRenderShape() == RenderShape.INVISIBLE || !below.isCollisionShapeFullBlock(level, pos)) continue;
                        int brightness = level.getMaxLocalRawBrightness(pos.setY(by));
                        float alpha = Math.min(1, (1 - (float) (y - by) * 0.5f) * 0.5f * fade * LightTexture.getBrightness(level.dimensionType(), brightness));
                        if (brightness > 3 && alpha > 0) {
                            float x0 = (float) (bx - x), z0 = (float) (bz - z), left = (float) (bx - originX), near = (float) (bz - originZ);
                            float height = (float) (by - originY);
                            for (int corner = 0; corner < 4; corner++) {
                                int cx = corner / 2, cz = corner == 1 || corner == 2 ? 1 : 0;
                                buffer.vertex(pose.last().pose(), left + cx, height, near + cz).color(1, 1, 1, alpha)
                                        .uv(0.5f - (x0 + cx) / 2 / radius, 0.5f - (z0 + cz) / 2 / radius).overlayCoords(OverlayTexture.NO_OVERLAY)
                                        .uv2(LightTexture.FULL_BRIGHT).normal(pose.last().normal(), 0, 1, 0).endVertex();
                            }
                        }
                        break;
                    }
                }
            }
        }
    }
}
