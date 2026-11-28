package mind.beta.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import mind.beta.client.draggables.AbstractHudElement;
import mind.beta.util.render.GuiTransform;
import mind.beta.util.render.font.Fonts;
import mind.beta.util.render.svg.SvgIcons;
import mind.beta.util.render.font.FontPipeline;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

public class Potions extends AbstractHudElement {


    private static final float CLOSED_WIDTH = 76f;
    private static final float MIN_OPEN_WIDTH = 76f;
    private static final float BASE_HEIGHT = 20f;
    private static final float LEFT_WIDTH = 22f;
    private static final float ROW_HEIGHT = 13f;
    private static final float VERTICAL_PADDING = 3f;
    private static final float RADIUS = 5f;
    private static final float FONT_SIZE = 7.0f;
    private static int accentTextColor() {
        return HudPanelStyle.accent(230);
    }


    private final List<PotionEntry> entries = new ArrayList<>();

    private float visibilityAnimation;
    private float blurAnimation;
    private float widthAnimation = CLOSED_WIDTH;
    private float heightAnimation = BASE_HEIGHT;

    private long lastFrameTime = System.currentTimeMillis();

    private static final class PotionEntry {
        private final String id;
        private String name;
        private String duration;
        private boolean visible;
        private float animation;
        private float renderOffsetY = Float.NaN;

        private PotionEntry(String id, String name, String duration) {
            this.id = id;
            this.name = name;
            this.duration = duration;
            this.visible = true;
        }
    }

    public Potions() {
        super("Potions", 300, 100, (int) CLOSED_WIDTH, (int) BASE_HEIGHT, true);
    }

    @Override
    public boolean visible() {
        return visibilityAnimation > 0.01f
                || blurAnimation > 0.01f
                || hasVisibleEntries()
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
        for (PotionEntry entry : entries) {
            entry.visible = false;
        }

        if (mc.player != null) {
            Collection<StatusEffectInstance> effects = mc.player.getStatusEffects();

            for (StatusEffectInstance effect : effects) {
                if (!effect.shouldShowIcon()) {
                    continue;
                }

                String id = effect.getEffectType().getKey()
                        .map(key -> key.getValue().toString())
                        .orElse("unknown_" + effect.hashCode());

                String name = effect.getEffectType().value().getName().getString();
                int amplifier = effect.getAmplifier();
                if (amplifier > 0) name += " " + (amplifier + 1);
                String duration = formatDuration(effect.getDuration());

                PotionEntry entry = findEntry(id);

                if (entry == null) {
                    entries.add(new PotionEntry(id, name, duration));
                } else {
                    entry.name = name;
                    entry.duration = duration;
                    entry.visible = true;
                }
            }
        }

        entries.sort(Comparator.comparing(entry -> entry.name));
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        long now = System.currentTimeMillis();
        float delta = Math.max(0f, Math.min((now - lastFrameTime) / 1000f, 0.05f));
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
        float y = getY();

        int opacity = Math.round(alpha * easeInOutCubic(visibilityAnimation));
        HudPanelStyle.island(x, y, widthAnimation, heightAnimation, 7f, opacity);
        SvgIcons.draw("hud-potions", x + 7f, y + 5.5f, 9f, HudPanelStyle.text(opacity));
        Fonts.MEDIUM.draw("Potions", x + 21f, y + (BASE_HEIGHT - Fonts.MEDIUM.getHeight(9f)) * .5f, 9f, HudPanelStyle.text(opacity));
        float currentY = y + BASE_HEIGHT;
        if (example) {
            renderRow("Speed II", "01:24", x, currentY + ROW_HEIGHT * .5f, widthAnimation, 1f, opacity);
        } else {
            for (PotionEntry entry : entries) {
                float progress = easeInOutCubic(entry.animation);
                if (progress <= .001f) continue;
                float center = currentY + ROW_HEIGHT * progress * .5f;
                renderRow(entry.name, entry.duration, x, center, widthAnimation, progress, opacity);
                currentY += ROW_HEIGHT * progress;
            }
        }
    }

    private void renderRow(String name, String detail, float x, float center, float width, float progress, int opacity) {
        int a = Math.round(opacity * progress);
        float ty = center - Fonts.MEDIUM.getHeight(FONT_SIZE) * .5f + 2f * (1f - progress);
        float dw = Fonts.MEDIUM.getWidth(detail, FONT_SIZE);
        float max = width - 24f - dw;
        if (max <= 0f || a <= 0) return;
        float tx = x + 8f;
        Fonts.MEDIUM.draw(detail, x + width - 8f - dw, ty, FONT_SIZE, HudPanelStyle.muted(a));
        if (Fonts.MEDIUM.getWidth(name, FONT_SIZE) > max) {
            FontPipeline.beginTextFade(tx, tx + max, Math.min(7f, max), 0f, 1f);
            try { Fonts.MEDIUM.draw(name, tx, ty, FONT_SIZE, HudPanelStyle.text(a)); }
            finally { FontPipeline.endTextFade(); }
        } else Fonts.MEDIUM.draw(name, tx, ty, FONT_SIZE, HudPanelStyle.text(a));
    }

    private float calculateWidth(boolean example) {
        float target = Math.max(MIN_OPEN_WIDTH, 29f + Fonts.MEDIUM.getWidth("Potions", 9f));
        if (example) target = Math.max(target, 24f + Fonts.MEDIUM.getWidth("Speed II", FONT_SIZE) + Fonts.MEDIUM.getWidth("01:24", FONT_SIZE));
        for (PotionEntry entry : entries) {
            if (entry.visible || entry.animation > .001f) target = Math.max(target, 24f + Fonts.MEDIUM.getWidth(entry.name, FONT_SIZE) + Fonts.MEDIUM.getWidth(entry.duration, FONT_SIZE));
        }
        return Math.min(190f, target);
    }

    private float calculateHeight(boolean example) {
        return BASE_HEIGHT + 4f + (example ? ROW_HEIGHT : getAnimatedRowsHeight());
    }

    private float getAnimatedRowsHeight() {
        float result = 0f;

        for (PotionEntry entry : entries) {
            result += ROW_HEIGHT * easeInOutCubic(entry.animation);
        }

        return result;
    }

    private void updateEntryAnimations(float delta) {
        for (PotionEntry entry : entries) {
            entry.animation = moveLinear(
                    entry.animation,
                    entry.visible ? 1f : 0f,
                    delta,
                    entry.visible ? 5.5f : 6.5f
            );

            if (entry.animation < 0.0001f) {
                entry.animation = 0f;
                entry.renderOffsetY = Float.NaN;
            } else if (entry.animation > 0.9999f) {
                entry.animation = 1f;
            }
        }
    }

    private PotionEntry findEntry(String id) {
        for (PotionEntry entry : entries) {
            if (entry.id.equals(id)) {
                return entry;
            }
        }

        return null;
    }

    private boolean hasTargetEntries() {
        for (PotionEntry entry : entries) {
            if (entry.visible) {
                return true;
            }
        }

        return false;
    }

    private boolean hasVisibleEntries() {
        for (PotionEntry entry : entries) {
            if (entry.animation > 0.005f) {
                return true;
            }
        }

        return false;
    }

    private String formatDuration(int ticks) {
        if (ticks == -1) {
            return "--:--";
        }

        int totalSeconds = Math.max(0, ticks / 20);
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;

        return String.format("%02d:%02d", minutes, seconds);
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
}
