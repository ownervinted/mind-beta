package mind.beta.screens.hud;

import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;
import mind.beta.Initialization;
import mind.beta.client.draggables.AbstractHudElement;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.util.render.GuiTransform;
import mind.beta.util.render.font.Fonts;
import mind.beta.util.render.svg.SvgIcons;
import mind.beta.util.render.font.FontPipeline;
import mind.beta.util.string.KeyHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public class HotKeys extends AbstractHudElement {


    private static final float CLOSED_WIDTH = 86f;
    private static final float MIN_OPEN_WIDTH = 86f;
    private static final float BASE_HEIGHT = 18f;
    private static final float LEFT_WIDTH = 22f;
    private static final float ROW_HEIGHT = 14f;
    private static final float VERTICAL_PADDING = 3f;
    private static final float RADIUS = 5f;
    private static final float FONT_SIZE = 8f;
    private static int accentTextColor() {
        return HudPanelStyle.accent(230);
    }


    private final List<BindEntry> entries = new ArrayList<>();

    private float visibilityAnimation;
    private float blurAnimation;
    private float widthAnimation = CLOSED_WIDTH;
    private float heightAnimation = BASE_HEIGHT;

    private long lastFrameTime = System.currentTimeMillis();
    private long lastKeyChange;
    private String currentRandomKey = "A";

    private static final class BindEntry {
        private final String name;
        private String key;
        private boolean visible;
        private float animation;
        private float renderOffsetY = Float.NaN;

        private BindEntry(String name, String key) {
            this.name = name;
            this.key = key;
            this.visible = true;
        }
    }

    public HotKeys() {
        super("HotKeys", 300, 40, (int) CLOSED_WIDTH, (int) BASE_HEIGHT, true);
    }

    @Override
    public boolean visible() {
        return visibilityAnimation > 0.01f
                || blurAnimation > 0.01f
                || hasVisibleEntries()
                || hasTargetEntries()
                || isChat(mc.currentScreen);
    }

    @Override
    public void render(DrawContext context, float tickDelta) {
        syncEntries();
        this.lastTickDelta = tickDelta;
        drawDraggable(context, 255);
    }

    @Override
    public void tick() {
        syncEntries();
    }

    private void syncEntries() {
        if (Initialization.getInstance() == null
                || Initialization.getInstance().getManager() == null
                || Initialization.getInstance().getManager().getModuleProvider() == null) {
            return;
        }

        for (BindEntry entry : entries) {
            entry.visible = false;
        }

        List<ModuleStructure> modules = Initialization.getInstance()
                .getManager()
                .getModuleProvider()
                .getModuleStructures();

        for (ModuleStructure module : modules) {
            if (!module.isState() || !module.isBindVisible() || module.getKey() == GLFW.GLFW_KEY_UNKNOWN) {
                continue;
            }

            String name = module.getName();
            String key = KeyHelper.getKeyName(module.getKey());

            BindEntry entry = findEntry(name);

            if (entry == null) {
                entries.add(new BindEntry(name, key));
            } else {
                entry.key = key;
                entry.visible = true;
            }
        }

        entries.sort(Comparator.comparing(entry -> entry.name));

        boolean chat = isChat(mc.currentScreen);

        if (!hasTargetEntries() && chat) {
            long now = System.currentTimeMillis();

            if (now - lastKeyChange >= 1000L) {
                List<String> keys = List.of("A", "B", "C", "D", "E");
                currentRandomKey = "R";
                lastKeyChange = now;
            }
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        long now = System.currentTimeMillis();
        float delta = Math.min((now - lastFrameTime) / 1000f, 0.05f);
        lastFrameTime = now;

        if (alpha <= 0) {
            return;
        }

        updateEntryAnimations(delta);
        entries.removeIf(entry -> !entry.visible && entry.animation <= 0f);

        boolean chat = isChat(mc.currentScreen);
        boolean example = !hasTargetEntries() && !hasVisibleEntries() && chat;
        boolean shouldShow = hasTargetEntries() || hasVisibleEntries() || chat;

        visibilityAnimation = moveLinear(
                visibilityAnimation,
                shouldShow ? 1f : 0f,
                delta,
                shouldShow ? 7.8f : 9.0f
        );

        blurAnimation = visibilityAnimation;

        if (visibilityAnimation <= 0f && !shouldShow) {
            widthAnimation = CLOSED_WIDTH;
            heightAnimation = BASE_HEIGHT;
            this.width = (int) CLOSED_WIDTH;
            this.height = (int) BASE_HEIGHT;
            return;
        }

        float targetWidth = calculateWidth(example);
        float targetHeight = calculateHeight(example);

        widthAnimation = dampSnap(widthAnimation, targetWidth, delta, 34f, 0.08f);
        heightAnimation = targetHeight;

        this.width = (int) Math.ceil(widthAnimation);
        this.height = (int) Math.ceil(heightAnimation);

        float x = getX();
        float y = getY() + getClickBounceLift();
        float clickScale = getClickBounceScale();

        float open = easeInOutCubic(visibilityAnimation);
        float centerX = x + widthAnimation * 0.5f;
        float centerY = y + heightAnimation * 0.5f;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(centerX, centerY);
        context.getMatrices().scale(clickScale, clickScale);
        context.getMatrices().translate(-centerX, -centerY);

        GuiTransform.begin(clickScale, centerX, centerY);

        try {
            int opacity = Math.round(alpha * open);
            HudPanelStyle.island(x, y, widthAnimation, heightAnimation, 7f, opacity);
            SvgIcons.draw("keyboard", x + 7f, y + 5f, 9f, HudPanelStyle.text(opacity));
            Fonts.MEDIUM.draw("Hotkeys", x + 21f, y + (BASE_HEIGHT - Fonts.MEDIUM.getHeight(9f)) * .5f, 9f, HudPanelStyle.text(opacity));
            float currentY = y + BASE_HEIGHT;
            float keyWidth = keyColumnWidth(example);
            if (example) {
                renderRow("Example Module", currentRandomKey, x, currentY + ROW_HEIGHT * .5f, widthAnimation, keyWidth, 1f, opacity);
            } else {
                for (BindEntry entry : entries) {
                    float progress = easeInOutCubic(entry.animation);
                    if (progress <= .001f) continue;
                    float center = currentY + ROW_HEIGHT * .5f * progress;
                    renderRow(entry.name, entry.key.toUpperCase(java.util.Locale.ROOT), x, center,
                            widthAnimation, keyWidth, progress, opacity);
                    currentY += ROW_HEIGHT * progress;
                }
            }
        } finally {
            GuiTransform.end();
            context.getMatrices().popMatrix();
        }
    }

    private float keyColumnWidth(boolean example) {
        float w = 20f;
        if (example) w = Math.max(w, Fonts.MEDIUM.getWidth(currentRandomKey, FONT_SIZE) + 10f);
        for (BindEntry entry : entries) {
            if (entry.visible || entry.animation > .001f)
                w = Math.max(w, Fonts.MEDIUM.getWidth(entry.key.toUpperCase(java.util.Locale.ROOT), FONT_SIZE) + 10f);
        }
        return Math.min(w, 55f);
    }

    private void renderRow(String name, String key, float x, float cy, float width, float keyWidth, float progress, int alpha) {
        int a = Math.round(alpha * progress);
        if (a <= 0 || progress < .12f) return;
        float size = FONT_SIZE;
        float ty = cy - Fonts.MEDIUM.getHeight(size) * .5f + 3f * (1f - progress);
        float tx = x + 8f;
        float max = width - keyWidth - 16f;
        int color = HudPanelStyle.text(a);
        float kx = x + width - 8f - Fonts.MEDIUM.getWidth(key, size);
        Fonts.MEDIUM.draw(key, kx, ty, size, HudPanelStyle.muted(a));
        if (max > 0f) {
            if (Fonts.MEDIUM.getWidth(name, size) > max) {
                FontPipeline.beginTextFade(tx, tx + max, Math.min(8f, max), 0f, 1f);
                try { Fonts.MEDIUM.draw(name, tx, ty, size, color); }
                finally { FontPipeline.endTextFade(); }
            } else Fonts.MEDIUM.draw(name, tx, ty, size, color);
        }
    }

    private float calculateWidth(boolean example) {
        float target = MIN_OPEN_WIDTH;
        float keyWidth = keyColumnWidth(example);
        if (example) target = Math.max(target, Fonts.MEDIUM.getWidth("Example Module", FONT_SIZE) + keyWidth + 17f);
        for (BindEntry entry : entries) {
            if (entry.visible || entry.animation > .001f)
                target = Math.max(target, Fonts.MEDIUM.getWidth(entry.name, FONT_SIZE) + keyWidth + 17f);
        }
        return Math.min(190f, target);
    }

    private float calculateHeight(boolean example) {
        return BASE_HEIGHT + 4f + (example ? ROW_HEIGHT : getAnimatedRowsHeight());
    }

    private float getAnimatedRowsHeight() {
        float result = 0f;

        for (BindEntry entry : entries) {
            result += ROW_HEIGHT * easeInOutCubic(entry.animation);
        }

        return result;
    }

    private void updateEntryAnimations(float delta) {
        for (BindEntry entry : entries) {
            entry.animation = moveLinear(
                    entry.animation,
                    entry.visible ? 1f : 0f,
                    delta,
                    entry.visible ? 4.5f : 5.5f
            );

            if (entry.animation < 0.0001f) {
                entry.animation = 0f;
                entry.renderOffsetY = Float.NaN;
            } else if (entry.animation > 0.9999f) {
                entry.animation = 1f;
            }
        }
    }

    private BindEntry findEntry(String name) {
        for (BindEntry entry : entries) {
            if (entry.name.equals(name)) {
                return entry;
            }
        }

        return null;
    }

    private boolean hasTargetEntries() {
        for (BindEntry entry : entries) {
            if (entry.visible) {
                return true;
            }
        }

        return false;
    }

    private boolean hasVisibleEntries() {
        for (BindEntry entry : entries) {
            if (entry.animation > 0.005f) {
                return true;
            }
        }

        return false;
    }

    private float easeInOutCubic(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return t < 0.5f
                ? 4f * t * t * t
                : 1f - (float) Math.pow(-2f * t + 2f, 3f) * 0.5f;
    }

    private float dampSnap(float current, float target, float delta, float speed, float snapDistance) {
        float diff = target - current;

        if (Math.abs(diff) <= snapDistance) {
            return target;
        }

        float factor = 1f - (float) Math.exp(-speed * delta);
        float next = current + diff * factor;

        if (Math.abs(target - next) <= snapDistance) {
            return target;
        }

        return next;
    }

    private float softEase(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        float smooth = t * t * (3f - 2f * t);
        return t + (smooth - t) * 0.35f;
    }

    private float smootherStep(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private float smoothStep(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return t * t * (3f - 2f * t);
    }

    private float moveLinear(float current, float target, float delta, float speed) {
        float step = speed * delta;

        if (current < target) {
            return Math.min(target, current + step);
        }

        if (current > target) {
            return Math.max(target, current - step);
        }

        return current;
    }

    private float approach(float current, float target, float delta, float speed) {
        float factor = 1f - (float) Math.exp(-speed * delta);
        return current + (target - current) * factor;
    }

    private float spring(float current, float target, float delta, float speed) {
        float factor = 1f - (float) Math.exp(-speed * delta);
        float eased = 1f - (1f - factor) * (1f - factor);
        return current + (target - current) * eased;
    }

    private float easeOutQuart(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return 1f - (float) Math.pow(1f - t, 4f);
    }

    private float easeOutQuint(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return 1f - (float) Math.pow(1f - t, 5f);
    }

    private int clampAlpha(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }
}
