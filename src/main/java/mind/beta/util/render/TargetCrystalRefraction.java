package mind.beta.util.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Screen-space heat haze around a world-space entity; independent of TargetESP. */
public final class TargetCrystalRefraction {
    private TargetCrystalRefraction() { }

    /** Must be invoked after the world has rendered, on the render thread. */
    public static void render(LivingEntity target, float tickDelta, float opacity,
                              float strength, float speed) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || target == null || mc.world == null || mc.player == null
                || mc.getFramebuffer() == null || mc.getWindow() == null || opacity <= 0.01f) return;

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d eye = camera.getCameraPos();
        Vec3d base = target.getLerpedPos(tickDelta);
        double centerY = base.y + target.getHeight() * 0.53;
        Vector3f relative = new Vector3f((float) (base.x - eye.x),
                (float) (centerY - eye.y), (float) (base.z - eye.z));
        Quaternionf inverse = new Quaternionf(camera.getRotation()).conjugate();
        inverse.transform(relative);
        float depth = -relative.z;
        if (depth <= 0.15f) return;

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        if (sw <= 0 || sh <= 0) return;

        float fov = mc.options.getFov().getValue();
        float focal = (float) (sh * 0.5 / Math.tan(Math.toRadians(fov * 0.5)));
        float sx = sw * 0.5f + relative.x * focal / depth;
        float sy = sh * 0.5f - relative.y * focal / depth;
        float radiusX = Math.max(8f, target.getWidth() * focal / depth * 1.6f);
        float radiusY = Math.max(12f, target.getHeight() * focal / depth * 0.68f);
        radiusX = Math.min(radiusX, sw * 0.6f);
        radiusY = Math.min(radiusY, sh * 0.8f);
        if (sx + radiusX < 0 || sx - radiusX > sw || sy + radiusY < 0 || sy - radiusY > sh) return;

        ScreenRefraction.captureScene();
        ScreenRefraction.drawHeat(sx - radiusX, sy - radiusY,
                radiusX * 2f, radiusY * 2f, strength, speed, Math.min(1f, opacity));
    }
}
