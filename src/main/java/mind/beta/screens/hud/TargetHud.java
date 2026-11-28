package mind.beta.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import mind.beta.client.draggables.AbstractHudElement;
import mind.beta.modules.impl.combat.Aura;
import mind.beta.util.network.Network;
import mind.beta.util.render.Render2D;
import mind.beta.util.render.GuiTransform;
import mind.beta.util.render.font.Fonts;

import java.awt.Color;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import mind.beta.util.render.font.FontPipeline;
import mind.beta.util.render.item.ItemRender;

public class TargetHud extends AbstractHudElement {

    private static final Identifier STEVE_TEXTURE =
            Identifier.of("minecraft", "textures/entity/player/wide/steve.png");

    private static final float HUD_WIDTH = 140f;
    private static final float HUD_HEIGHT = 38f;
    private static final float LEFT_WIDTH = 38f;
    private static final float RADIUS = HUD_HEIGHT / 2f;

    private static final float FACE_SIZE = 21f;
    private static final float FONT_SIZE = 9f;
    private static final float HP_FONT_SIZE = 9f;


    private LivingEntity lastTarget;


    private float visibilityAnimation;
    private float blurAnimation;

    private float healthAnimation;
    private float trailAnimation;
    private float absorptionAnimation;
    private final char[] digits = {' ', ' '};
    private final char[] oldDigits = {' ', ' '};
    private final float[] digitProgress = {1f, 1f};
    private final float[] digitDirection = {1f, 1f};
    private int lastHp = -1;

    private long lastFrameTime = System.currentTimeMillis();

    public TargetHud() {
        super("TargetHud", 10, 80, (int) HUD_WIDTH, (int) HUD_HEIGHT, true);
    }

    @Override
    public boolean visible() {
        return visibilityAnimation > 0f
                || blurAnimation > 0f
                || isLiveTarget(Aura.target)
                || isChat(mc.currentScreen);
    }

    @Override
    public void render(DrawContext context, float tickDelta) {
        syncTarget();
        this.lastTickDelta = tickDelta;
        drawDraggable(context, 200);
    }

    @Override
    public void tick() {
        syncTarget();
    }

    private void syncTarget() {
        LivingEntity auraTarget = Aura.target;

        if (isLiveTarget(auraTarget)) {
            if (lastTarget != auraTarget) {
                lastTarget = auraTarget;
                resetTargetAnimations();
            }

            return;
        }

        if (isChat(mc.currentScreen) && mc.player != null) {
            if (lastTarget != mc.player) {
                lastTarget = mc.player;
                resetTargetAnimations();
            }
        }
    }

    private boolean isLiveTarget(LivingEntity entity) {
        return entity != null && entity.isAlive() && entity.getHealth() > 0f;
    }

    private void resetTargetAnimations() {
        if (lastTarget == null) {
            return;
        }

        float health = getHealth(lastTarget);
        float maxHealth = Math.max(1f, lastTarget.getMaxHealth());
        float absorption = lastTarget.getAbsorptionAmount();

        healthAnimation = clamp01(health / maxHealth);
        trailAnimation = healthAnimation;
        absorptionAnimation = clamp01(absorption / maxHealth);
        lastHp = -1;
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        long now = System.currentTimeMillis();
        float delta = Math.min((now - lastFrameTime) / 1000f, 0.05f);
        lastFrameTime = now;

        boolean shouldShow = isLiveTarget(Aura.target) || isChat(mc.currentScreen);

        visibilityAnimation = moveLinear(
                visibilityAnimation,
                shouldShow ? 1f : 0f,
                delta,
                shouldShow ? 7.5f : 8.5f
        );

        blurAnimation = visibilityAnimation;

        if (visibilityAnimation <= 0f && !shouldShow) {
            lastTarget = null;
            return;
        }

        if (lastTarget == null) {
            return;
        }

        setWidth((int) HUD_WIDTH);
        setHeight((int) HUD_HEIGHT);

        float x = getX();
        float y = getY();

        float centerX = x + HUD_WIDTH * 0.5f;
        float centerY = y + HUD_HEIGHT * 0.5f;

        float open = easeInOutCubic(visibilityAnimation);

        if (open <= 0.001f) {
            return;
        }

        float contentAlpha = 1f;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(centerX, centerY);
        context.getMatrices().scale(open, open);
        context.getMatrices().translate(-centerX, -centerY);

        GuiTransform.begin(open, centerX, centerY);

        try {
            drawBackground(
                    x,
                    y,
                    HUD_WIDTH,
                    HUD_HEIGHT,
                    RADIUS,
                    LEFT_WIDTH,
                    contentAlpha
            );

            if (contentAlpha > 0.002f) {
                drawFace(
                        x,
                        y,
                        HUD_HEIGHT,
                        LEFT_WIDTH,
                        contentAlpha
                );

                drawContent(
                        context,
                        x,
                        y,
                        HUD_WIDTH,
                        HUD_HEIGHT,
                        LEFT_WIDTH,
                        delta,
                        contentAlpha
                );
            }

        } finally {
            GuiTransform.end();
            context.getMatrices().popMatrix();
        }
    }

    private void drawBackground(
            float x,
            float y,
            float width,
            float height,
            float radius,
            float leftWidth,
            float contentAlpha
    ) {
        HudPanelStyle.island(x, y, width, height, radius, 255);

    }

    private void drawFace(
            float x,
            float y,
            float height,
            float leftWidth,
            float contentAlpha
    ) {
        Identifier texture = STEVE_TEXTURE;
        boolean player = lastTarget instanceof PlayerEntity;

        if (player) {
            EntityRenderer<? super LivingEntity, ?> baseRenderer =
                    mc.getEntityRenderDispatcher().getRenderer(lastTarget);

            if (baseRenderer instanceof LivingEntityRenderer<?, ?, ?>) {
                @SuppressWarnings("unchecked")
                LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?> renderer =
                        (LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>) baseRenderer;

                LivingEntityRenderState state =
                        renderer.getAndUpdateRenderState(lastTarget, lastTickDelta);

                texture = renderer.getTexture(state);
            }
        }

        float hurt = lastTarget.hurtTime > 0
                ? Math.min(1f, lastTarget.hurtTime / 10f)
                : 0f;

        int greenBlue = (int) (255f * (1f - hurt * 0.65f));
        int color = (Math.round(255f * contentAlpha) << 24)
                | (255 << 16) | (greenBlue << 8) | greenBlue;

        float faceSize = Math.min(leftWidth, height) - 10f;
        float faceX = x + leftWidth * 0.5f - faceSize * 0.5f;
        float faceY = y + height * 0.5f - faceSize * 0.5f;
        float faceRadius = faceSize * .5f;

        drawFaceTexture(
                texture,
                faceX,
                faceY,
                faceSize,
                faceSize,
                8f / 64f,
                8f / 64f,
                16f / 64f,
                16f / 64f,
                color,
                1f,
                faceRadius
        );

        drawFaceTexture(
                texture,
                faceX,
                faceY,
                faceSize,
                faceSize,
                40f / 64f,
                8f / 64f,
                48f / 64f,
                16f / 64f,
                color,
                1f,
                faceRadius
        );
    }

    private void drawFaceTexture(Identifier texture, float x, float y, float w, float h,
                                 float u0, float v0, float u1, float v1, int color, float smoothing, float radius) {
        mind.beta.Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawNearestTexture(texture, x, y, w, h, u0, v0, u1, v1,
                        new int[]{color,color,color,color}, new float[]{radius,radius,radius,radius}, smoothing);
    }

    private void drawContent(
            DrawContext context,
            float x,
            float y,
            float width,
            float height,
            float leftWidth,
            float delta,
            float contentAlpha
    ) {

        float maxHealth = Math.max(1f, lastTarget.getMaxHealth());
        float health = getHealth(lastTarget);
        float absorption = lastTarget.getAbsorptionAmount();

        boolean hiddenHealth =
                lastTarget.isInvisible()
                        && !Network.isSlothAC()
                        && !Network.isCopyTime();

        float targetHealth = hiddenHealth ? 1f : clamp01(health / maxHealth);
        float targetAbsorption = hiddenHealth ? 0f : clamp01(absorption / maxHealth);


        healthAnimation = dampSnap(healthAnimation, targetHealth, delta, 11f, 0.001f);

        if (targetHealth > trailAnimation) {
            trailAnimation = targetHealth;
        }

        trailAnimation = dampSnap(trailAnimation, targetHealth, delta, 6.5f, 0.001f);
        absorptionAnimation = dampSnap(absorptionAnimation, targetAbsorption, delta, 9f, 0.001f);


        float ringSize = 27f;
        float ringX = x + width - 6f - ringSize;
        float ringY = y + (height - ringSize) * .5f;
        float contentX = x + leftWidth + 2f;
        float nameSpace = Math.max(0f, ringX - contentX - 5f);
        String name = lastTarget.getName().getString();
        if (Fonts.MEDIUM.getWidth(name, FONT_SIZE) > nameSpace) {
            FontPipeline.beginTextFade(contentX, contentX + nameSpace, Math.min(9f, nameSpace), 0f, 1f);
            try { Fonts.MEDIUM.draw(name, contentX, y + 5f, FONT_SIZE, withAlpha(HudPanelStyle.text(255), contentAlpha)); }
            finally { FontPipeline.endTextFade(); }
        } else Fonts.MEDIUM.draw(name, contentX, y + 5f, FONT_SIZE, withAlpha(HudPanelStyle.text(255), contentAlpha));
        drawEquipment(context, contentX, y + 19f, nameSpace, contentAlpha);

        float hp = clamp01(healthAnimation);
        float trail = clamp01(trailAnimation);
        float extra = Network.isFunTime() ? 0f : Math.min(clamp01(absorptionAnimation), 1f - hp);
        drawHealthArc(ringX, ringY, ringSize, 0f, 1f,
                withAlpha(HudPanelStyle.track(210), contentAlpha));
        drawHealthArc(ringX, ringY, ringSize, 0f, trail,
                withAlpha(HudPanelStyle.accent(90), contentAlpha));
        drawHealthArc(ringX, ringY, ringSize, 0f, hp,
                withAlpha(HudPanelStyle.accent(245), contentAlpha));
        drawHealthArc(ringX, ringY, ringSize, hp, extra,
                withAlpha(0xE1E1B64B, contentAlpha));

        drawDigits(Math.round(targetHealth * 20f), ringX + ringSize * .5f, ringY + ringSize * .5f, delta, contentAlpha);
    }

    private void drawEquipment(DrawContext context, float x, float y, float width, float alpha) {
        ItemStack[] stacks = {
                lastTarget.getEquippedStack(EquipmentSlot.HEAD),
                lastTarget.getEquippedStack(EquipmentSlot.CHEST),
                lastTarget.getEquippedStack(EquipmentSlot.LEGS),
                lastTarget.getEquippedStack(EquipmentSlot.FEET),
                lastTarget.getMainHandStack(), lastTarget.getOffHandStack()
        };
        int count = 0;
        for (ItemStack stack : stacks) if (!stack.isEmpty()) count++;
        if (count == 0) return;
        float gap = 2f;
        float size = Math.min(12f, (width - (count - 1) * gap) / count);
        if (size <= 0f) return;
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            ItemRender.drawItemWithContext(context, stack, x, y + (12f - size) * .5f, size / 16f, alpha);
            x += size + gap;
        }
    }

    private void drawDigits(int hp, float cx, float cy, float delta, float alpha) {
        hp = Math.clamp(hp, 0, 20);
        char[] next = {hp >= 10 ? (char) ('0' + hp / 10) : ' ', (char) ('0' + hp % 10)};
        for (int i = 0; i < 2; i++) {
            if (lastHp < 0) {
                digits[i] = oldDigits[i] = next[i];
                digitProgress[i] = 1f;
            } else if (digits[i] != next[i]) {
                oldDigits[i] = digits[i];
                digits[i] = next[i];
                digitProgress[i] = 0f;
                digitDirection[i] = hp < lastHp ? -1f : 1f;
            }
            digitProgress[i] = Math.min(1f, digitProgress[i] + delta / .24f);
        }
        lastHp = hp;
        float slot = Fonts.MEDIUM.getWidth("0", HP_FONT_SIZE) + .5f;
        float baseY = cy - Fonts.MEDIUM.getHeight(HP_FONT_SIZE) * .5f;
        float shift = digits[0] == ' ' ? 0f : slot * .5f;
        if (oldDigits[0] != digits[0]) {
            float previous = oldDigits[0] == ' ' ? 0f : slot * .5f;
            shift = previous + (shift - previous) * smoothStep(digitProgress[0]);
        }
        for (int i = 0; i < 2; i++) {
            float center = cx + (i == 0 ? -slot : 0f) + shift;
            float t = smoothStep(digitProgress[i]);
            float dy = 5f * digitDirection[i];
            if (t < 1f && oldDigits[i] != ' ') drawDigit(oldDigits[i], center, baseY + dy * t, alpha * (1f - t));
            if (digits[i] != ' ') drawDigit(digits[i], center, baseY - dy * (1f - t), alpha * t);
        }
    }

    private void drawDigit(char digit, float cx, float y, float alpha) {
        String text = String.valueOf(digit);
        Fonts.MEDIUM.draw(text, cx - Fonts.MEDIUM.getWidth(text, HP_FONT_SIZE) * .5f, y,
                HP_FONT_SIZE, withAlpha(HudPanelStyle.text(255), alpha));
    }

    private void drawHealthArc(float x, float y, float size, float start, float length, int color) {
        if (length <= 0.001f) return;
        float degree = Math.min(360f, length * 360f);
        Render2D.arc(GuiTransform.transformX(x), GuiTransform.transformY(y),
                GuiTransform.transformWidth(size), GuiTransform.transformThickness(2.2f),
                degree, 90f + start * 360f + degree * 0.5f, color);
    }

    private String formatHealth(float health) {
        int tenths = Math.round(Math.max(0f, health) * 10f);
        return tenths % 10 == 0 ? Integer.toString(tenths / 10)
                : (tenths / 10) + "." + (tenths % 10);
    }

    private float getHealth(LivingEntity entity) {
        if (entity.isInvisible()
                && !Network.isSlothAC()
                && !Network.isCopyTime()) {
            return entity.getMaxHealth();
        }

        return entity.getHealth();
    }

    private Color targetHudColor(int red, int green, int blue, int alpha) {
        return HudPanelStyle.color(red, green, blue, alpha);
    }

    private float moveLinear(
            float current,
            float target,
            float delta,
            float speed
    ) {
        float step = speed * delta;

        if (current < target) {
            return Math.min(target, current + step);
        }

        if (current > target) {
            return Math.max(target, current - step);
        }

        return current;
    }

    private float easeInOutCubic(float value) {
        float t = clamp01(value);

        return t < 0.5f
                ? 4f * t * t * t
                : 1f - (float) Math.pow(-2f * t + 2f, 3f) * 0.5f;
    }

    private float dampSnap(
            float current,
            float target,
            float delta,
            float speed,
            float snapDistance
    ) {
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
        float t = clamp01(value);
        return t * t * (3f - 2f * t);
    }

    private int withAlpha(int color, float factor) {
        int alpha = (color >>> 24) & 0xFF;
        int multiplied = Math.max(
                0,
                Math.min(
                        255,
                        Math.round(alpha * clamp01(factor))
                )
        );

        return (multiplied << 24) | (color & 0x00FFFFFF);
    }

    private float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
