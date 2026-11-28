package mind.beta.modules.impl.render;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import mind.beta.modules.module.category.ModuleCategory;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.modules.module.setting.implement.MultiSelectSetting;
import mind.beta.modules.module.setting.implement.BooleanSetting;
import mind.beta.util.Instance;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Hud extends ModuleStructure {
    public static Hud getInstance() {
        return Instance.get(Hud.class);
    }

    public MultiSelectSetting interfaceSettings = new MultiSelectSetting("Elements", "Interface element settings") {
                @Override
                public boolean isSelected(String name) {
                    return !"Chat".equals(name) && !"Hotbar".equals(name) && !"SpearIndicator".equals(name) && super.isSelected(name);
                }
            }
            .value("Watermark",
                    "HotKeys",
                    "Potions",
                    "Staff",
                    "TargetHud",
                    "Inventory",
                    "Notifications")

            .selected("Watermark",
                    "HotKeys",
                    "Potions",
                    "Staff",
                    "TargetHud",
                    "Notifications");

    public BooleanSetting lyrics = new BooleanSetting("Lyrics", "Show synchronized song lyrics").setValue(false);

    public Hud() {
        super("Hud", ModuleCategory.RENDER);
        settings(interfaceSettings, lyrics);
    }
}
