package mind.beta.modules.module.setting;

import lombok.Getter;
import lombok.Setter;
import mind.beta.screens.clickgui.GuiLocalization;

import java.util.function.Supplier;

@Getter
public class Setting {
    private final String name;
    private String description;

    @Setter
    private Supplier<Boolean> visible;

    public Setting(String name) {
        this.name = name;
    }

    public Setting(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String getDescription() {
        return GuiLocalization.settingDescription(name, description);
    }

    public boolean isVisible() {
        return visible == null || visible.get();
    }
}
