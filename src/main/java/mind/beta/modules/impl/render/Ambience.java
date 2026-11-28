


package mind.beta.modules.impl.render;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import mind.beta.modules.impl.render.ambience.FogSettings;
import net.minecraft.client.render.Camera;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import mind.beta.IMinecraft;
import mind.beta.events.api.EventHandler;
import mind.beta.events.impl.PacketEvent;
import mind.beta.events.impl.TickEvent;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.modules.module.category.ModuleCategory;
import mind.beta.modules.module.setting.implement.SelectSetting;
import mind.beta.modules.module.setting.implement.SliderSettings;
import mind.beta.util.Instance;
import mind.beta.util.render.WetWorldPipeline;

@FieldDefaults(level = AccessLevel.PUBLIC)
public class Ambience extends ModuleStructure implements IMinecraft {

    public mind.beta.modules.impl.render.ambience.SnowSettings snow = new mind.beta.modules.impl.render.ambience.SnowSettings();
    private float snowAnimationTime;
    private long snowFrameTime;

    public FogSettings fog = new FogSettings();
    public mind.beta.modules.impl.render.ambience.RainSettings rain = new mind.beta.modules.impl.render.ambience.RainSettings();
    public mind.beta.modules.impl.render.ambience.SkySettings sky = new mind.beta.modules.impl.render.ambience.SkySettings();

    public static Ambience getInstance() {
        return Instance.get(Ambience.class);
    }

    public SliderSettings time = new SliderSettings("Time", "Time of day (0-24000)")
            .range(0, 24000)
            .setValue(1000);

    public SelectSetting season = new SelectSetting("Season").value("Off", "Spring", "Winter");

    public SelectSetting weather = new SelectSetting("Weather")
            .value("Clear", "Rain", "Snow", "Thunderstorm");

    public SliderSettings weatherIntensity = new SliderSettings("Intensity", "Precipitation intensity")
            .range(0, 100)
            .setValue(100);

    public SelectSetting wetWorld = new SelectSetting("Wet World")
            .value("Off", "On");

    public SelectSetting wetQuality = new SelectSetting("Wet Quality")
            .value("High", "Low", "Medium", "Ultra");

    public SliderSettings reflectionStrength = new SliderSettings("Reflection Strength", "Wet surface reflections")
            .range(10, 150)
            .setValue(75);

    public SliderSettings wetDarkening = new SliderSettings("Wet Darkening", "Wet surface darkening")
            .range(0, 80)
            .setValue(30);

    public SelectSetting ripples = new SelectSetting("Ripples")
            .value("On", "Off");

    public SliderSettings rippleSpeed = new SliderSettings("Ripple Speed", "Speed of surface ripples")
            .range(10, 300)
            .setValue(100);

    public SelectSetting rainOnly = new SelectSetting("Rain Only")
            .value("Off", "On");

    private double animatedTime = 1000;

    public Ambience() {
        super("Ambience", "Change the world's atmosphere", ModuleCategory.RENDER);
        weather.visible(() -> !season.isSelected("Winter"));
        weatherIntensity.visible(() -> !season.isSelected("Winter") && !weather.isSelected("Clear"));
        wetQuality.visible(() -> wetWorld.isSelected("On"));
        reflectionStrength.visible(() -> wetWorld.isSelected("On"));
        wetDarkening.visible(() -> wetWorld.isSelected("On"));
        rainOnly.visible(() -> wetWorld.isSelected("On"));
        ripples.visible(() -> wetWorld.isSelected("On"));
        rippleSpeed.visible(() -> wetWorld.isSelected("On") && ripples.isSelected("On"));
        settings(time, season, weather, weatherIntensity);
        settings(rain.settings());
        settings(snow.settings());
        settings(sky.settings());
        settings(fog.settings());
        settings(wetWorld, wetQuality, rainOnly, reflectionStrength, wetDarkening, ripples, rippleSpeed);
    }

    @Override
    public void activate() {
        animatedTime = time.getValue();
        updateWeather();
    }

    @Override
    public void deactivate() {
        if (mc.world != null) {
            mc.world.setRainGradient(0.0F);
            mc.world.setThunderGradient(0.0F);
        }
    }

    @EventHandler
    public void onTick(TickEvent event) {
        double targetTime = time.getValue();
        double speed = 150 / 1000.0;
        double diff = targetTime - animatedTime;

        animatedTime += diff * speed;
        updateWeather();
    }

    private void updateWeather() {
        if (mc.world == null) {
            return;
        }

        float intensity = getWeatherIntensity();

        if (isWeather("Clear")) {
            mc.world.setRainGradient(0.0F);
            mc.world.setThunderGradient(0.0F);
            return;
        }

        if (isWeather("Rain")) {
            mc.world.setRainGradient(intensity);
            mc.world.setThunderGradient(0.0F);
            return;
        }

        if (isWeather("Snow")) {
            mc.world.setRainGradient(intensity);
            mc.world.setThunderGradient(0.0F);
            return;
        }

        if (isWeather("Thunderstorm")) {
            mc.world.setRainGradient(intensity);
            mc.world.setThunderGradient(intensity);
        }
    }

    public void renderWetWorld() {
        if (!isState() || !wetWorld.isSelected("On") || mc.world == null || mc.player == null
                || mc.gameRenderer == null || mc.options == null) {
            return;
        }

        float rainGradient = mc.world.getRainGradient(1.0F);
        if (rainOnly.isSelected("On") && rainGradient <= 0.01F) {
            return;
        }

        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) {
            return;
        }

        Vec3d cameraPosition = camera.getCameraPos();
        float fov = mc.options.getFov().getValue().floatValue();
        Matrix4f projection = mc.gameRenderer.getBasicProjectionMatrix(fov);
        if (projection == null) {
            return;
        }

        Matrix4f inverseProjection = new Matrix4f(projection).invert();
        Matrix4f viewRotation = new Matrix4f().rotation(camera.getRotation());
        float strength = reflectionStrength.getValue() / 100.0F;

        if (rainOnly.isSelected("On")) {
            strength *= Math.max(0.0F, Math.min(1.0F, rainGradient));
        }

        float fogEnd = mc.options.getClampedViewDistance() * 16.0F;
        float fogStart = fogEnd * 0.75F;
        if (fog != null && fog.isEnabled()) {
            fogStart = Math.max(0.0F, fog.getStartDistance());
            fogEnd = fogStart + Math.max(8.0F, fog.getDistance() / Math.max(0.10F, fog.getDensity()));
        }

        WetWorldPipeline.render(
                projection,
                inverseProjection,
                viewRotation,
                cameraPosition,
                fov,
                strength,
                wetDarkening.getValue() / 100.0F,
                (System.currentTimeMillis() % 120_000L) / 1000.0F,
                getWetQualityIndex(),
                ripples.isSelected("On"),
                rippleSpeed.getValue() / 100.0F,
                rainGradient,
                fogStart,
                fogEnd,
                0.0F,
                null,
                1.0F
        );
    }

    public boolean isShaderSnowActive() {
        return isState() && (isWinterSeason() || snow.isEnabled()) && isWeather("Snow");
    }

    private void renderSnow(Matrix4f projection) {
        if (!isShaderSnowActive() || mc.world == null || mc.player == null || getWeatherIntensity() <= 0f) {
            snowFrameTime = 0;
            return;
        }
        long now = System.nanoTime();
        if (snowFrameTime != 0 && !mc.isPaused()) {
            snowAnimationTime += Math.min((now - snowFrameTime) / 1_000_000_000f, 0.1f);
        }
        snowFrameTime = now;
        Camera camera = mc.gameRenderer.getCamera();
        var submersion = camera.getSubmersionType();
        if (submersion != net.minecraft.block.enums.CameraSubmersionType.NONE
                && submersion != net.minecraft.block.enums.CameraSubmersionType.ATMOSPHERIC) return;
        mind.beta.util.render.RainPipeline.renderSnow(projection, new Matrix4f(projection).invert(),
                new Matrix4f().rotation(camera.getRotation()), camera.getCameraPos(), getWeatherIntensity(),
                isWinterSeason() ? 0.7f : snow.speed.getValue() / 100f, snowAnimationTime, isWinterSeason() ? 0.25f : snow.wind.getValue() / 100f,
                isWinterSeason() ? 1f : snow.density.getValue() / 100f, isWinterSeason() ? 1f : snow.size.getValue() / 100f, isWinterSeason() ? new java.awt.Color(0xDFEFFF) : snow.color.getAwtColor());
    }
    public boolean isShaderRainActive() {
        return isState() && rain.isEnabled() && (isWeather("Rain") || isWeather("Thunderstorm"));
    }

    public void renderRain(Matrix4f projection) {
        renderSnow(projection);
        if (!isShaderRainActive() || mc.world == null || mc.player == null || getWeatherIntensity() <= 0f) return;
        Camera camera = mc.gameRenderer.getCamera();
        var submersion = camera.getSubmersionType();
        if (submersion != net.minecraft.block.enums.CameraSubmersionType.NONE
                && submersion != net.minecraft.block.enums.CameraSubmersionType.ATMOSPHERIC) return;
        mind.beta.util.render.RainPipeline.render(projection, new Matrix4f(projection).invert(),
                new Matrix4f().rotation(camera.getRotation()), camera.getCameraPos(), 0f,
                getWeatherIntensity(), rain.speed.getValue() / 100f,
                (System.nanoTime() % 100_000_000_000_000L) / 1_000_000_000f,
                rain.strength.getValue() / 100f, rain.ripples.isValue(), rain.rippleSpeed.getValue() / 100f,
                rain.wind.getValue() / 100f, rain.opacity.getValue() / 100f,
                rain.thickness.getValue() / 100f, rain.length.getValue() / 100f, rain.color.getAwtColor(), 1f);
    }

    public void renderSky(Matrix4f projection) {
        if (!isState() || !sky.isEnabled() || mc.world == null || mc.player == null) return;
        if (!mc.world.getRegistryKey().equals(net.minecraft.world.World.OVERWORLD)) return;
        Camera camera = mc.gameRenderer.getCamera();
        var submersion = camera.getSubmersionType();
        if (submersion != net.minecraft.block.enums.CameraSubmersionType.NONE
                && submersion != net.minecraft.block.enums.CameraSubmersionType.ATMOSPHERIC) return;
        if (mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS)
                || mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.DARKNESS)) return;
        mind.beta.util.render.SkyPipeline.render(projection, new Matrix4f(projection).invert(),
                new Matrix4f().rotation(camera.getRotation()), camera.getCameraPos(), 0f,
                sky.clouds.getValue() / 100f, sky.aurora.getValue() / 100f,
                (System.nanoTime() % 100_000_000_000_000L) / 1_000_000_000f,
                sky.stars.getValue() / 100f, sky.lightning.isValue(), sky.speed.getValue() / 100f,
                sky.interval.getValue(), sky.brightness.getValue() / 100f, 0f, 0f, sky.color.getAwtColor(), 1f);
    }

    public void renderFog(Matrix4f projection) {
        if (!isState() || !fog.isEnabled() || mc.world == null || mc.player == null) return;
        Camera camera = mc.gameRenderer.getCamera();
        var submersion = camera.getSubmersionType();
        if (submersion != net.minecraft.block.enums.CameraSubmersionType.NONE
                && submersion != net.minecraft.block.enums.CameraSubmersionType.ATMOSPHERIC) return;
        if (mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS)
                || mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.DARKNESS)) return;
        java.awt.Color custom = fog.color.getAwtColor();
        float blend = fog.colorMode.isSelected("Custom") ? fog.getColorStrength() : 0f;
        java.awt.Color tint = new java.awt.Color(
                (int) (155 + (custom.getRed() - 155) * blend),
                (int) (177 + (custom.getGreen() - 177) * blend),
                (int) (202 + (custom.getBlue() - 202) * blend));

        mind.beta.util.render.AtmospherePipeline.render(projection, new Matrix4f(projection).invert(),
                new Matrix4f().rotation(camera.getRotation()), camera.getCameraPos(), 0f,
                fog.getDensity(), fog.height.getValue(), (System.nanoTime() % 100_000_000_000_000L) / 1_000_000_000f,
                fog.blurRadius.getValue(), fog.mode.isSelected("Fog Blur"), fog.speed.getValue() / 100f, fog.mist.getValue() / 100f,
                fog.getStartDistance(), fog.getDistance(), fog.heightFalloff.getValue(), tint, 1f);
    }

    private int getWetQualityIndex() {
        if (wetQuality.isSelected("Low")) return 0;
        if (wetQuality.isSelected("Medium")) return 1;
        if (wetQuality.isSelected("Ultra")) return 3;
        return 2;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof WorldTimeUpdateS2CPacket) {
            event.cancel();
        }
    }

    public long getCustomTime() {
        return (long) animatedTime;
    }

    public boolean isWinterSeason() {
        return isState() && season.isSelected("Winter") && mc.world != null
                && mc.world.getRegistryKey().equals(net.minecraft.world.World.OVERWORLD);
    }

    public boolean isWeather(String name) {
        return isWinterSeason() ? "Snow".equals(name) : weather.isSelected(name);
    }

    public float getWeatherIntensity() {
        if (isWinterSeason()) return 0.8f;
        return Math.max(0.0F, Math.min(1.0F, weatherIntensity.getValue() / 100.0F));
    }

    public float getActiveWeatherIntensity() {
        return isWeather("Clear") ? 0.0F : getWeatherIntensity();
    }
}
