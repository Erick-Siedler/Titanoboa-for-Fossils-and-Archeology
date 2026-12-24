package com.fossilsaddon.client;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.block.LivePreyFeederBlock;
import com.fossilsaddon.block.LivePreyFeederEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Only the hinged door needs a block entity renderer. */
class LivePreyFeederRenderer implements BlockEntityRenderer<LivePreyFeederEntity> {
    private static final ResourceLocation DOOR = FossilsAddon.id("block/live_prey_feeder_door");
    private static final float P = 1 / 16f, WIDE = 10 * P, TALL = 6 * P;

    LivePreyFeederRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(LivePreyFeederEntity feeder, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(DOOR);
        VertexConsumer buffer = buffers.getBuffer(RenderType.cutout());
        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-feeder.getBlockState().getValue(LivePreyFeederBlock.FACING).toYRot()));
        stack.translate(0, P, 7.5f * P); // hinge at the bottom, on the front
        stack.mulPose(Axis.XP.rotationDegrees(feeder.getOpen(partial) * 95));
        PoseStack.Pose pose = stack.last();
        float x = WIDE / 2, z = P / 2;
        quad(buffer, pose, sprite, light, 0, 0, 1, 0, 0, 10, 6, -x, TALL, z, -x, 0, z, x, 0, z, x, TALL, z);
        quad(buffer, pose, sprite, light, 0, 0, -1, 0, 0, 10, 6, x, TALL, -z, x, 0, -z, -x, 0, -z, -x, TALL, -z);
        quad(buffer, pose, sprite, light, 0, 1, 0, 0, 0, 10, 1, -x, TALL, -z, -x, TALL, z, x, TALL, z, x, TALL, -z);
        quad(buffer, pose, sprite, light, 0, -1, 0, 0, 5, 10, 6, -x, 0, z, -x, 0, -z, x, 0, -z, x, 0, z);
        quad(buffer, pose, sprite, light, 1, 0, 0, 0, 0, 1, 6, x, TALL, z, x, 0, z, x, 0, -z, x, TALL, -z);
        quad(buffer, pose, sprite, light, -1, 0, 0, 0, 0, 1, 6, -x, TALL, -z, -x, 0, -z, -x, 0, z, -x, TALL, z);
        stack.popPose();
    }

    /** Four corners in this order: top left, bottom left, bottom right, top right. */
    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int light, float nx, float ny, float nz,
                             float u0, float v0, float u1, float v1, float... corners) {
        float shade = ny != 0 ? ny > 0 ? 1 : 0.5f : nz != 0 ? 0.8f : 0.6f;
        for (int i = 0; i < 4; i++) {
            buffer.vertex(pose.pose(), corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2]).color(shade, shade, shade, 1)
                    .uv(sprite.getU(i < 2 ? u0 : u1), sprite.getV(i == 0 || i == 3 ? v0 : v1)).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
        }
    }
}
