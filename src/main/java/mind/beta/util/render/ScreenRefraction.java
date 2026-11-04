package mind.beta.util.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Reusable screen-space refraction. All coordinates are Minecraft scaled-screen pixels.
 * Render-thread usage: captureScene() after the world is drawn, then draw(...) for each mask.
 * Never sample and write the same framebuffer attachment: all passes sample a separate copy.
 * Does not do world projection, occlusion, or a 3D silhouette; callers supply screen bounds.
 */
public final class ScreenRefraction {
    public enum Shape { ELLIPSE, ROUNDED_RECT }

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("mind", "pipeline/screen_refraction"))
                    .withVertexShader(Identifier.of("mind", "core/refraction/screen_refraction"))
                    .withFragmentShader(Identifier.of("mind", "core/refraction/screen_refraction"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("RefractionData", UniformType.UNIFORM_BUFFER)
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final Vector4f WHITE = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int UNIFORM_BYTES = 80;
    private static final ScreenRefraction INSTANCE = new ScreenRefraction();

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer uniformData;
    private GpuTexture sceneTexture;
    private GpuTextureView sceneView;
    private int textureWidth;
    private int textureHeight;
    private boolean captured;

    private ScreenRefraction() { }

    /** Take exactly one snapshot after world rendering and before refraction passes. */
    public static void captureScene() {
        INSTANCE.capture();
    }

    /**
     * Draws animated heat haze within a screen-space ellipse.
     * strength is displacement in physical framebuffer pixels (typically 1.5-5).
     * speed is animation multiplier (typically 0.5-2).
     * opacity is 0..1; for a natural heat shimmer use 0.9-1.
     */
    public static void drawHeat(float x, float y, float width, float height,
                                float strength, float speed, float opacity) {
        draw(x, y, width, height, Shape.ELLIPSE, 0f, strength, speed, opacity, 0f);
    }

    /**
     * General purpose mask: radius in scaled-screen pixels is used for ROUNDED_RECT.
     * chroma is an optional chromatic offset in framebuffer pixels; 0 disables it.
     */
    public static void draw(float x, float y, float width, float height, Shape shape,
                            float radius, float strength, float speed, float opacity, float chroma) {
        INSTANCE.render(x, y, width, height, shape, radius, strength, speed, opacity, chroma);
    }

    /** Call on shutdown/resource cleanup. */
    public static void dispose() {
        INSTANCE.close();
    }

    private void initialize() {
        if (uniformData != null) return;
        uniformData = MemoryUtil.memAlloc(UNIFORM_BYTES);
        ByteBuffer empty = MemoryUtil.memAlloc(4);
        try {
            empty.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "mind:refraction_dummy", GpuBuffer.USAGE_VERTEX, empty);
        } finally {
            MemoryUtil.memFree(empty);
        }
        uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "mind:refraction_uniform", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                UNIFORM_BYTES);
    }

    private void ensureSceneTexture(int width, int height) {
        if (sceneTexture != null && textureWidth == width && textureHeight == height) return;
        if (sceneView != null) sceneView.close();
        if (sceneTexture != null) sceneTexture.close();
        sceneTexture = RenderSystem.getDevice().createTexture(
                () -> "mind:refraction_scene", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8, width, height, 1, 1);
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);
        textureWidth = width;
        textureHeight = height;
    }

    private void capture() {
        captured = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getFramebuffer() == null || mc.getFramebuffer().getColorAttachment() == null) return;
        initialize();
        int w = mc.getFramebuffer().textureWidth;
        int h = mc.getFramebuffer().textureHeight;
        if (w <= 0 || h <= 0) return;
        ensureSceneTexture(w, h);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                mc.getFramebuffer().getColorAttachment(), sceneTexture, 0, 0, 0, 0, 0, w, h);
        captured = true;
    }

    private void render(float x, float y, float w, float h, Shape shape, float radius,
                        float strength, float speed, float opacity, float chroma) {
        if (!captured || w <= 0f || h <= 0f || opacity <= 0f || strength <= 0f) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getFramebuffer() == null || mc.getFramebuffer().getColorAttachmentView() == null) return;

        int scaledWidth = mc.getWindow().getScaledWidth();
        int scaledHeight = mc.getWindow().getScaledHeight();
        if (scaledWidth <= 0 || scaledHeight <= 0) return;

        float scaleX = textureWidth / (float) scaledWidth;
        float scaleY = textureHeight / (float) scaledHeight;
        float seconds = (float) ((System.nanoTime() / 1_000_000_000.0) % 4096.0);
        uniformData.clear();
        put4(x, y, w, h);
        put4(scaledWidth, scaledHeight, scaleX, scaleY);
        put4(textureWidth, textureHeight, seconds, shape == Shape.ELLIPSE ? 0f : 1f);
        put4(Math.max(0f, strength), Math.max(0f, speed), Math.min(1f, opacity), Math.max(0f, chroma));
        put4(Math.max(0f, radius), 0f, 0f, 0f);
        uniformData.flip();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), uniformData);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), WHITE, ZERO, TEXTURE_MATRIX);
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(
                () -> "mind:screen_refraction_pass", mc.getFramebuffer().getColorAttachmentView(),
                OptionalInt.empty(), mc.getFramebuffer().getDepthAttachmentView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("Sampler0", sceneView, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("RefractionData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void put4(float a, float b, float c, float d) {
        uniformData.putFloat(a).putFloat(b).putFloat(c).putFloat(d);
    }

    private void close() {
        captured = false;
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (sceneTexture != null) { sceneTexture.close(); sceneTexture = null; }
        if (uniformBuffer != null) { uniformBuffer.close(); uniformBuffer = null; }
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (uniformData != null) { MemoryUtil.memFree(uniformData); uniformData = null; }
        textureWidth = textureHeight = 0;
    }
}
