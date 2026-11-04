package mind.beta.client.draggables;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import mind.beta.util.animations.Animation;
import mind.beta.util.animations.Decelerate;
import mind.beta.util.animations.Direction;
import mind.beta.util.render.GuiTransform;

public abstract class AbstractHudElement implements HudElement {
    protected int x, y, width, height;
    protected String name;
    protected boolean enabled = true;
    protected boolean draggable = true;

    protected final MinecraftClient mc = MinecraftClient.getInstance();
    protected final Animation scaleAnimation = new Decelerate().setMs(300).setValue(1);
    protected float lastTickDelta = 0f;

    private static final long BOUNCE_DURATION_NS = 350_000_000L;
    private long bounceStartNs = -1L;

    public AbstractHudElement(String name, int x, int y, int width, int height, boolean draggable) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.draggable = draggable;
    }

    public void triggerClickBounce() {
        bounceStartNs = System.nanoTime();
    }

    @Override
    public void render(DrawContext context, float tickDelta) {
        if (!visible()) return;

        this.lastTickDelta = tickDelta;
        scaleAnimation.update();
        int alpha = (int) (scaleAnimation.getOutput().floatValue() * 255);
        if (alpha <= 0) return;

        float scale = getClickBounceScale();
        float lift = getClickBounceLift();
        float centerX = x + width * 0.5f;
        float centerY = y + height * 0.5f;
        context.getMatrices().pushMatrix();
        try {
            context.getMatrices().translate(centerX, centerY + lift);
            context.getMatrices().scale(scale, scale);
            context.getMatrices().translate(-centerX, -centerY);
            GuiTransform.begin(scale, centerX, centerY + lift);
            try {
                drawDraggable(context, alpha);
            } finally {
                GuiTransform.end();
            }
        } finally {
            context.getMatrices().popMatrix();
        }
    }

    public float getClickBounceScale() {
        float elapsed = bounceElapsedMs();
        if (elapsed < 0f || elapsed >= 350f) return 1f;
        if (elapsed < 70f) return 1f - 0.04f * easeOutCubic(elapsed / 70f);
        if (elapsed < 170f) return 0.96f + 0.09f * easeOutBack((elapsed - 70f) / 100f);
        float t = (elapsed - 170f) / 180f;
        return 1f + 0.05f * (float) Math.exp(-5.5f * t) * (float) Math.cos(t * Math.PI * 3.0);
    }

    public float getClickBounceLift() {
        float elapsed = bounceElapsedMs();
        if (elapsed < 70f || elapsed >= 350f) return 0f;
        if (elapsed < 170f) return -3f * smoothStep((elapsed - 70f) / 100f);
        return -3f * (1f - smoothStep((elapsed - 170f) / 180f));
    }

    private float bounceElapsedMs() {
        if (bounceStartNs < 0L) return -1f;
        float elapsed = (System.nanoTime() - bounceStartNs) / 1_000_000f;
        if (elapsed >= 350f) bounceStartNs = -1L;
        return elapsed;
    }

    private static float easeOutCubic(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 1f - (float) Math.pow(1f - t, 3);
    }

    private static float smoothStep(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    private static float easeOutBack(float t) {
        t = Math.max(0f, Math.min(1f, t));
        float c = 1.70158f;
        return 1f + (c + 1f) * (float) Math.pow(t - 1f, 3) + c * (float) Math.pow(t - 1f, 2);
    }

    public abstract void drawDraggable(DrawContext context, int alpha);

    @Override
    public void tick() {}

    @Override
    public boolean visible() { return true; }

    public void startAnimation() { scaleAnimation.setDirection(Direction.FORWARDS); }
    public void stopAnimation() { scaleAnimation.setDirection(Direction.BACKWARDS); }
    protected boolean isChat(Screen screen) { return screen instanceof ChatScreen; }
    public boolean isDraggable() { return draggable; }
    public float getLastTickDelta() { return lastTickDelta; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public void setEnabled(boolean enabled) { this.enabled = enabled; }
    @Override public String getName() { return name; }
    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setX(int x) { this.x = x; }
    @Override public void setY(int y) { this.y = y; }
    @Override public int getWidth() { return width; }
    @Override public int getHeight() { return height; }
    @Override public void setWidth(int width) { this.width = width; }
    @Override public void setHeight(int height) { this.height = height; }
}
