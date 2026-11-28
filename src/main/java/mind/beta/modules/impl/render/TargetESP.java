package mind.beta.modules.impl.render;

import mind.beta.IMinecraft;
import mind.beta.events.api.EventHandler;
import mind.beta.events.impl.WorldRenderEvent;
import mind.beta.events.impl.AttackEvent;
import mind.beta.modules.impl.combat.Aura;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.modules.module.category.ModuleCategory;
import mind.beta.modules.module.setting.implement.BooleanSetting;
import mind.beta.modules.module.setting.implement.ColorSetting;
import mind.beta.modules.module.setting.implement.MultiSelectSetting;
import mind.beta.util.render.targetesp.PhantomSurface;
import mind.beta.modules.module.setting.implement.SliderSettings;
import mind.beta.util.render.targetesp.TargetEffectRenderer;
import net.minecraft.entity.LivingEntity;

public class TargetESP extends ModuleStructure implements IMinecraft {
    private static TargetESP instance;
    private final MultiSelectSetting effects = new MultiSelectSetting("Effects", "Phantom surface and ribbon effects")
            .value("Energy Flow", "Fresnel", "Ribbons", "Hurt Pulse", "Shockwave")
            .selected("Energy Flow", "Fresnel", "Ribbons", "Hurt Pulse", "Shockwave");
    private final ColorSetting color1 = new ColorSetting("Color 1", "Primary energy color").setColor(0xFF83B9FF);
    private final ColorSetting color2 = new ColorSetting("Color 2", "Secondary energy color").setColor(0xFFAA83EF);
    private final SliderSettings speed = new SliderSettings("Speed", "Motion speed").range(0.1f, 3f).setValue(1f);
    private final SliderSettings glow = new SliderSettings("Glow", "Soft outer glow").range(0f, 1f).setValue(0.55f);
    private final SliderSettings opacity = new SliderSettings("Opacity", "Effect opacity").range(0.1f, 1f).setValue(0.9f);
    private final BooleanSetting throughWalls = new BooleanSetting("Through Walls", "Render behind world geometry").setValue(false);
    private final BooleanSetting onArmor = new BooleanSetting("On Armor", "Apply surface effects to armor").setValue(true);
    private final TargetEffectRenderer renderer = new TargetEffectRenderer();

    public TargetESP() {
        super("TargetEsp", "Target Esp", ModuleCategory.RENDER);
        instance = this;
        settings(effects, color1, color2, speed, glow, opacity, throughWalls, onArmor);
    }

    public static TargetESP getInstance() { return instance; }

    @EventHandler
    public void onRender3D(WorldRenderEvent event) {
        if (mc.world == null || mc.player == null) return;
        LivingEntity target = Aura.getInstance() != null && Aura.getInstance().isState() ? Aura.target : null;
        if (target != null && (!target.isAlive() || target.isRemoved())) target = null;
        renderer.render(event, target, effects.isSelected("Ribbons"), color1.getColor(), color2.getColor(),
                speed.getValue(), glow.getValue(), opacity.getValue(), effects.isSelected("Hurt Pulse"), throughWalls.isValue());
        renderer.renderWaves(event, effects.isSelected("Shockwave"), color1.getColor(), color2.getColor(), glow.getValue(), opacity.getValue(), throughWalls.isValue());
    }

    public boolean armorEnabled() { return isState() && onArmor.isValue(); }

    @EventHandler
    public void onAttack(AttackEvent event) {
        if (isState() && mc.player != null && mc.world != null && effects.isSelected("Shockwave") && event.getTarget() instanceof LivingEntity target && target != mc.player && target.isAlive()) renderer.hit(target, mc.player.getEyePos());
    }

    public PhantomSurface.Frame surface(LivingEntity entity) {
        if (!isState() || mc.world == null || entity == mc.player) return null;
        int flags = (effects.isSelected("Energy Flow") ? 1 : 0)
                | (effects.isSelected("Fresnel") ? 2 : 0)
                | (effects.isSelected("Hurt Pulse") ? 4 : 0);
        if (flags == 0) return null;
        return renderer.surface(entity, flags, color1.getColor(), color2.getColor(),
                opacity.getValue(), glow.getValue(), throughWalls.isValue());
    }

    @Override
    public void deactivate() {
        renderer.close();
    }
}
