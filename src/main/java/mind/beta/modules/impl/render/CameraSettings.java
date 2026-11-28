



package mind.beta.modules.impl.render;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.Entity;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import mind.beta.util.render.camera.CinematicMotion;
import mind.beta.events.api.EventHandler;
import mind.beta.events.impl.CameraEvent;
import mind.beta.events.impl.FovEvent;
import mind.beta.events.impl.HotBarScrollEvent;
import mind.beta.events.impl.KeyEvent;
import mind.beta.modules.impl.combat.aura.RotationUtils;
import mind.beta.modules.impl.player.FreeLook;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.modules.module.category.ModuleCategory;
import mind.beta.modules.module.setting.implement.BindSetting;
import mind.beta.modules.module.setting.implement.BooleanSetting;
import mind.beta.modules.module.setting.implement.SliderSettings;
import mind.beta.util.Instance;
import mind.beta.util.math.MathUtils;
import mind.beta.util.string.PlayerInteractionHelper;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class CameraSettings extends ModuleStructure {

    final CinematicMotion cinematicDistance = new CinematicMotion();
    final CinematicMotion cinematicX = new CinematicMotion();
    final CinematicMotion cinematicY = new CinematicMotion();
    final CinematicMotion cinematicZ = new CinematicMotion();
    boolean resetCinematicPosition = true;
    double cinematicDelta;
    long cinematicFrame;
    Entity cinematicEntity;
    Object cinematicWorld;
    Vec3d cinematicPosition;
    int cinematicPerspective = -1;
    boolean cinematicFreeLook;

    BooleanSetting cinematicSetting = new BooleanSetting(
            "CinematicCamera", "Smooth third-person camera following while preserving direct mouse control"
    ).setValue(false);
    SliderSettings cinematicSmoothness = new SliderSettings(
            "Cinematic Smoothness", "Third-person following inertia in seconds; mouse rotation stays direct"
    ).setValue(.22f).range(.06f, .6f).visible(() -> cinematicSetting.isValue());

    float fov = 110;
    float smoothFov = 30;
    float lastChangedFov = 30;

    BooleanSetting clipSetting = new BooleanSetting(
            "Camera Clipping",
            "Allow the camera to pass through blocks"
    ).setValue(true);

    BooleanSetting transparentBlocksSetting = new BooleanSetting(
            "Transparent Blocks",
            "Fade blocks between the player and third person camera"
    ).setValue(true)
            .visible(() -> clipSetting.isValue());

    SliderSettings blockAlphaSetting = new SliderSettings(
            "Block Alpha",
            "Opacity of blocks obstructing the third person camera"
    ).setValue(0.24F)
            .range(0.05F, 0.70F)
            .visible(() -> clipSetting.isValue() && transparentBlocksSetting.isValue());

    SliderSettings fadeRadiusSetting = new SliderSettings(
            "Fade Radius",
            "Radius of the camera obstruction fade"
    ).setValue(0.38F)
            .range(0.10F, 0.85F)
            .visible(() -> clipSetting.isValue() && transparentBlocksSetting.isValue());

    SliderSettings distanceSetting = new SliderSettings(
            "Camera Distance",
            "Camera distance"
    ).setValue(3.0F)
            .range(2.0F, 5.0F);

    BindSetting zoomSetting = new BindSetting(
            "Zoom",
            "Key to increase the camera distance"
    );

    public CameraSettings() {
        super("CameraSettings", "Camera Settings", ModuleCategory.RENDER);
        settings(
                cinematicSetting,
                cinematicSmoothness,
                clipSetting,
                transparentBlocksSetting,
                blockAlphaSetting,
                fadeRadiusSetting,
                distanceSetting,
                zoomSetting
        );
    }

    public static CameraSettings getInstance() {
        return Instance.get(CameraSettings.class);
    }


    public static boolean applyCinematic(CameraEvent event, Entity focused, boolean thirdPerson, boolean inverseView) {
        CameraSettings module = getInstance();
        if (module == null) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!thirdPerson || !module.isState() || !module.cinematicSetting.isValue() || focused != client.player
                || client.player == null || client.world == null || client.player.isSleeping()
                || client.currentScreen != null || client.isPaused()) {
            module.cinematicFrame = 0;
            return false;
        }
        long now = System.nanoTime();
        double dt = (now - module.cinematicFrame) / 1_000_000_000.0;
        int perspective = inverseView ? 2 : 1;
        Vec3d position = focused.getEntityPos();
        FreeLook freeLook = Instance.get(FreeLook.class);
        boolean free = freeLook != null && freeLook.isState() && PlayerInteractionHelper.isKey(FreeLook.freeLookSetting);
        boolean reset = module.cinematicFrame == 0 || dt > .25 || dt < 0
                || module.cinematicEntity != focused || module.cinematicWorld != client.world
                || module.cinematicPerspective != perspective || module.cinematicFreeLook != free
                || module.cinematicPosition == null || position.squaredDistanceTo(module.cinematicPosition) > 64;
        module.resetCinematicPosition = reset;
        module.cinematicDelta = dt;
        if (reset) {
            module.cinematicDistance.reset(event.getDistance());
        } else {
            double response = module.cinematicSmoothness.getValue();

            event.setDistance((float)module.cinematicDistance.step(event.getDistance(), dt, response, false));
        }
        module.cinematicFrame = now;
        module.cinematicEntity = focused;
        module.cinematicWorld = client.world;
        module.cinematicPerspective = perspective;
        module.cinematicFreeLook = free;
        module.cinematicPosition = position;
        return true;
    }

    public static Vec3d cinematicAnchor(Vec3d target, Entity focused, boolean allowClip) {
        CameraSettings module = getInstance();
        if (module == null) return target;
        if (module.resetCinematicPosition) {
            module.resetPosition(target);
            return target;
        }
        double response = module.cinematicSmoothness.getValue() * .6;
        Vec3d result = new Vec3d(
                module.cinematicX.step(target.x, module.cinematicDelta, response, false),
                module.cinematicY.step(target.y, module.cinematicDelta, response, false),
                module.cinematicZ.step(target.z, module.cinematicDelta, response, false));

        boolean obstructed = false;
        if (!allowClip && mc.world != null) {
            for (int i = 0; i < 8; i++) {
                Vec3d offset = new Vec3d((i & 1) == 0 ? -.1 : .1,
                        (i & 2) == 0 ? -.1 : .1, (i & 4) == 0 ? -.1 : .1);
                if (mc.world.raycast(new RaycastContext(target.add(offset), result.add(offset),
                        RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, focused))
                        .getType() != HitResult.Type.MISS) { obstructed = true; break; }
            }
        }
        if (obstructed || result.squaredDistanceTo(target) > 9) {
            module.resetPosition(target);
            return target;
        }
        return result;
    }

    private void resetPosition(Vec3d target) {
        cinematicX.reset(target.x); cinematicY.reset(target.y); cinematicZ.reset(target.z);
    }

    @Override
    public void activate() { super.activate(); cinematicFrame = 0; }

    @Override
    public void deactivate() { super.deactivate(); cinematicFrame = 0; }

    public static boolean shouldUseTransparentBlocks() {
        CameraSettings module = getInstance();
        MinecraftClient client = MinecraftClient.getInstance();

        return module != null
                && module.isState()
                && module.clipSetting.isValue()
                && module.transparentBlocksSetting.isValue()
                && client.player != null
                && client.world != null
                && !client.options.getPerspective().isFirstPerson();
    }

    public static float getTransparentBlockAlpha() {
        CameraSettings module = getInstance();
        return module == null ? 0.24F : module.blockAlphaSetting.getValue();
    }

    public static float getTransparentBlockRadius() {
        CameraSettings module = getInstance();
        return module == null ? 0.38F : module.fadeRadiusSetting.getValue();
    }

    @EventHandler
    public void onKey(KeyEvent e) {
        if (e.isKeyDown(zoomSetting.getKey())) {
            fov = Math.min(lastChangedFov, mc.options.getFov().getValue() - 20);
        }

        if (e.isKeyReleased(zoomSetting.getKey(), true)) {
            lastChangedFov = fov;
            fov = mc.options.getFov().getValue();
        }
    }

    @EventHandler
    public void onHotBarScroll(HotBarScrollEvent e) {
        if (PlayerInteractionHelper.isKey(zoomSetting)) {
            fov = (int) MathHelper.clamp(
                    fov - e.getVertical() * 10,
                    10,
                    mc.options.getFov().getValue()
            );
            e.cancel();
        }
    }

    @EventHandler
    public void onFov(FovEvent e) {
        e.setFov(
                (int) MathHelper.clamp(
                        (smoothFov = MathUtils.interpolateSmooth(1.6, smoothFov, fov)) + 1,
                        10,
                        mc.options.getFov().getValue()
                )
        );
        e.cancel();
    }

    @EventHandler
    public void onCamera(CameraEvent e) {
        e.setCameraClip(clipSetting.isValue());
        e.setDistance(distanceSetting.getValue());

        FreeLook freeLook = Instance.get(FreeLook.class);

        if (!freeLook.isState()
                || !PlayerInteractionHelper.isKey(freeLook.freeLookSetting)) {
            e.setRotation(RotationUtils.cameraAngle());
        }

        e.cancel();
    }
}
