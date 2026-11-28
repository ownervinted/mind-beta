package mind.beta.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import mind.beta.client.draggables.AbstractHudElement;
import mind.beta.util.animations.Direction;
import mind.beta.util.render.Render2D;
import mind.beta.util.render.font.Fonts;
import mind.beta.util.render.svg.SvgIcons;
import mind.beta.util.render.item.ItemRender;

import java.util.ArrayList;
import java.util.List;

public class Inventory extends AbstractHudElement {

    private static final int SLOT_SIZE = 13;
    private static final int SLOTS_PER_ROW = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final float ITEM_SCALE = 0.625f;
    private static final float RADIUS = 7f;
    private static final float HEADER_HEIGHT = 20f;
    private static final float PADDING = 7f;
    private static final float SLOT_GAP = 2f;

    private int filledSlots = 0;

    public Inventory() {
        super("Inventory", 20, 60, 200, 80, true);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        if (mc.player == null) {
            filledSlots = 0;
            stopAnimation();
            return;
        }

        filledSlots = 0;

        for (int i = 9; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty()) {
                filledSlots++;
            }
        }

        if (filledSlots > 0 || isChat(mc.currentScreen)) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        if (alpha <= 0 || mc.player == null) return;

        float alphaFactor = alpha / 255f;
        float x = getX();
        float y = getY();

        float slotsWidth = SLOTS_PER_ROW * SLOT_SIZE + (SLOTS_PER_ROW - 1) * SLOT_GAP;
        float slotsHeight = INVENTORY_ROWS * SLOT_SIZE + (INVENTORY_ROWS - 1) * SLOT_GAP;
        float width = slotsWidth + PADDING * 2f;
        float height = HEADER_HEIGHT + slotsHeight + PADDING + 1f;

        setWidth((int) Math.ceil(width));
        setHeight((int) Math.ceil(height));

        int panelAlpha = Math.max(0, Math.min(255, alpha));

        HudPanelStyle.island(x, y, width, height, RADIUS, panelAlpha);
        SvgIcons.draw("hud-inventory", x + 7f, y + 5.5f, 9f, HudPanelStyle.text(panelAlpha));

        Fonts.MEDIUM.draw(
                "Inventory",
                x + 21f,
                y + (HEADER_HEIGHT - Fonts.MEDIUM.getHeight(9f)) * .5f,
                9f,
                HudPanelStyle.text(panelAlpha)
        );

        String count = String.valueOf(filledSlots);
        float countWidth = Fonts.MEDIUM.getWidth(count, 7f);

        Fonts.MEDIUM.draw(
                count,
                x + width - countWidth - 8f,
                y + (HEADER_HEIGHT - Fonts.MEDIUM.getHeight(7f)) * .5f,
                7f,
                HudPanelStyle.muted(panelAlpha)
        );

        float slotsStartX = x + PADDING;
        float slotsStartY = y + HEADER_HEIGHT + 1f;

        List<CountLabel> countLabels = new ArrayList<>();

        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < SLOTS_PER_ROW; col++) {
                int slotIndex = 9 + row * SLOTS_PER_ROW + col;

                float slotX = slotsStartX + col * (SLOT_SIZE + SLOT_GAP);
                float slotY = slotsStartY + row * (SLOT_SIZE + SLOT_GAP);

                ItemStack stack = mc.player.getInventory().getStack(slotIndex);

                Render2D.rect(
                        slotX,
                        slotY,
                        SLOT_SIZE,
                        SLOT_SIZE,
                        HudPanelStyle.field(Math.round(65f * alphaFactor)),
                        3f
                );

                if (!stack.isEmpty()) {
                    float itemSize = 16f * ITEM_SCALE;
                    float itemX = slotX + (SLOT_SIZE - itemSize) / 2f;
                    float itemY = slotY + (SLOT_SIZE - itemSize) / 2f;

                    if (ItemRender.needsContextRender(stack)) {
                        ItemRender.drawItemWithContext(context, stack, itemX, itemY, ITEM_SCALE, alphaFactor);
                    } else {
                        ItemRender.drawItem(stack, itemX, itemY, ITEM_SCALE, alphaFactor);
                    }

                    if (stack.getCount() > 1) {
                        countLabels.add(new CountLabel(slotX, slotY, stack.getCount()));
                    }
                }
            }
        }

        int textAlpha = Math.max(0, Math.min(255, Math.round(230f * alphaFactor)));
        int textColor = HudPanelStyle.color(228, 232, 238, textAlpha).getRGB();

        for (CountLabel label : countLabels) {
            String countText = String.valueOf(label.count);
            int textWidth = mc.textRenderer.getWidth(countText);
            int textX = (int) (label.slotX + SLOT_SIZE - textWidth);
            int textY = (int) (label.slotY + SLOT_SIZE - mc.textRenderer.fontHeight + 1);

            context.drawText(mc.textRenderer, countText, textX, textY, textColor, true);
        }
    }

    private record CountLabel(float slotX, float slotY, int count) {}
}
