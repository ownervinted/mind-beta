package mind.beta.screens.clickgui.impl.module.render;

import mind.beta.util.render.Render2D;
import mind.beta.util.render.theme.ThemeColors;

public final class ScrollbarComponent {
    private boolean horizontal, dragging, ready;
    private float x, y, length, viewport, content, maximum, thumbLength, thumbPosition;
    private float hover, down, spring, springVelocity, motion, motionVelocity;
    private double grabOffset;
    private long previousFrame = System.nanoTime();

    public boolean isDragging() { return dragging; }

    public void render(float x, float y, float height, float viewport, float content,
                       double scroll, float mouseX, float mouseY, float alpha) {
        renderInternal(false, x, y, height, viewport, content, scroll, mouseX, mouseY, alpha);
    }

    public void renderHorizontal(float x, float y, float width, float viewport, float content,
                                 double scroll, float mouseX, float mouseY, float alpha) {
        renderInternal(true, x, y, width, viewport, content, scroll, mouseX, mouseY, alpha);
    }

    private void renderInternal(boolean horizontal, float x, float y, float length,
                                float viewport, float content, double scroll,
                                float mouseX, float mouseY, float alpha) {
        long now = System.nanoTime();
        float dt = Math.max(.001f, Math.min(.05f, (now - previousFrame) / 1_000_000_000f));
        previousFrame = now;
        this.horizontal = horizontal;
        this.x = x; this.y = y; this.length = Math.max(0f, length);
        this.viewport = Math.max(0f, viewport); this.content = Math.max(0f, content);
        maximum = Math.max(0f, content - viewport);
        ready = maximum > .5f && length > 16f;
        if (!ready) { dragging = false; return; }
        thumbLength = Math.min(length, Math.max(18f, length * viewport / Math.max(.001f, content)));
        float travel = Math.max(0f, length - thumbLength);
        float wanted = (horizontal ? x : y) + Math.max(0f, Math.min(maximum, (float)-scroll)) / maximum * travel;
        if (!dragging) thumbPosition = wanted;
        else thumbPosition += (wanted - thumbPosition) * (1f - (float)Math.exp(-22f * dt));
        float axis = horizontal ? mouseX : mouseY;
        float cross = horizontal ? mouseY : mouseX;
        float crossCenter = horizontal ? y + 2f : x + 2f;
        boolean over = axis >= thumbPosition - 3f && axis <= thumbPosition + thumbLength + 3f
                && Math.abs(cross - crossCenter) <= 7f;
        float blend = 1f - (float)Math.exp(-12f * dt);
        hover += ((over || dragging ? 1f : 0f) - hover) * blend;
        down += ((dragging ? 1f : 0f) - down) * (1f - (float)Math.exp(-18f * dt));
        float desiredStretch = dragging ? Math.min(3.5f, Math.abs(motionVelocity) * .05f) : 0f;
        motion += (desiredStretch - motion) * (1f - (float)Math.exp(-15f * dt));
        motionVelocity *= (float)Math.exp(-18f * dt);
        springVelocity += ((dragging ? 1f : 0f) - spring) * 160f * dt;
        springVelocity *= (float)Math.exp(-15f * dt);
        spring += springVelocity * dt;
        float thickness = Math.max(1f, 1.1f + 1.15f * hover + .35f * spring);
        float pullBack = motionVelocity < 0 ? motion : motion * .22f;
        float pushForward = motionVelocity > 0 ? motion : motion * .22f;
        float start = Math.max(horizontal ? x : y, thumbPosition - pullBack);
        float end = Math.min((horizontal ? x : y) + length, thumbPosition + thumbLength + pushForward);
        int rgb = ThemeColors.isLight() ? 0x637187 : 0xB7C8DF;
        float opacity = Math.max(0f, Math.min(1f, alpha));
        int trackA = Math.min(255, Math.round((7f + 13f * hover) * opacity));
        int knobA = Math.min(255, Math.round((73f + 98f * hover + 24f * down) * opacity));
        if (horizontal) {
            Render2D.rect(x, crossCenter - .45f, length, .9f, (trackA << 24) | rgb, .45f);
            Render2D.rect(start, crossCenter - thickness * .5f, Math.max(.6f, end - start), thickness,
                    (knobA << 24) | rgb, thickness * .5f);
        } else {
            Render2D.rect(crossCenter - .45f, y, .9f, length, (trackA << 24) | rgb, .45f);
            Render2D.rect(crossCenter - thickness * .5f, start, thickness, Math.max(.6f, end - start),
                    (knobA << 24) | rgb, thickness * .5f);
        }
    }

    public boolean press(double mouseX, double mouseY) {
        if (!ready) return false;
        double axis = horizontal ? mouseX : mouseY;
        double cross = horizontal ? mouseY : mouseX;
        float center = (horizontal ? y : x) + 2f;
        float origin = horizontal ? x : y;
        if (axis < origin - 3f || axis > origin + length + 3f || Math.abs(cross - center) > 7f) return false;
        dragging = true;
        grabOffset = axis >= thumbPosition && axis <= thumbPosition + thumbLength
                ? axis - thumbPosition : thumbLength * .5f;
        springVelocity += 2.8f;
        return true;
    }

    public double drag(double mouseY) { return dragAxis(mouseY); }
    public double dragHorizontal(double mouseX) { return dragAxis(mouseX); }

    private double dragAxis(double axis) {
        if (!dragging || !ready) return Double.NaN;
        float origin = horizontal ? x : y;
        float next = (float)Math.max(origin, Math.min(origin + length - thumbLength, axis - grabOffset));
        motionVelocity = next - thumbPosition;
        thumbPosition = next;
        return -(next - origin) / Math.max(.001f, length - thumbLength) * maximum;
    }

    public void release() {
        if (dragging) springVelocity -= 3.5f;
        dragging = false;
    }
}
