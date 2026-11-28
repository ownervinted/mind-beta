package mind.beta.modules.impl.combat;

import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import mind.beta.modules.impl.render.Hud;
import org.lwjgl.glfw.GLFW;
import mind.beta.Initialization;
import mind.beta.mixin.ClientPlayerInteractionManagerAccessor;
import mind.beta.events.api.EventHandler;
import mind.beta.events.impl.KeyEvent;
import mind.beta.events.impl.TickEvent;
import mind.beta.events.impl.DrawEvent;
import mind.beta.events.impl.GameLeftEvent;
import mind.beta.screens.hud.SpearIndicator;
import mind.beta.modules.impl.combat.aura.RotationManager;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.modules.module.category.ModuleCategory;
import mind.beta.modules.module.setting.implement.BindSetting;
import mind.beta.util.modules.BindKeys;
import mind.beta.util.Instance;
import net.minecraft.util.Hand;
import mind.beta.util.string.chat.ChatMessage;

public class AutoSpear extends ModuleStructure {
    private final BindSetting lungeKey = new BindSetting(
            "Lunge Key",
            "Select a Lunge spear from the hotbar, jab, and restore the previous item"
    );

    private final SpearIndicator spearIndicator = new SpearIndicator();
    private boolean requested;
    private boolean active;
    private int spearSlot = -1;
    private int previousSlot = -1;
    private int readyAge = Integer.MIN_VALUE;

    public AutoSpear() {
        super("AutoSpear", "Lunge with a spear using a dedicated key", ModuleCategory.COMBAT);
        settings(lungeKey);
    }

    public static AutoSpear getInstance() {
        return Instance.get(AutoSpear.class);
    }

    public boolean isSequenceActive() {
        return isState() && (active || requested);
    }

    @Override
    public void activate() {
        requested = false;
        finishSequence();
    }

    @Override
    public void deactivate() {
        requested = false;
        finishSequence();
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (isState() && !active && !requested && event.action() == GLFW.GLFW_PRESS && matchesBind(event) && ready()) {
            requested = true;
        }
    }

    private boolean matchesBind(KeyEvent event) {
        int key = lungeKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN) {
            return false;
        }
        if (lungeKey.getType() == 2) {
            return key == BindKeys.MIDDLE_MOUSE_BIND
                    && event.type() == InputUtil.Type.MOUSE
                    && event.key() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
        }
        if (lungeKey.getType() == 0) {
            return event.type() == InputUtil.Type.MOUSE && event.key() == key;
        }
        return lungeKey.getType() == 1
                && event.type() == InputUtil.Type.KEYSYM && event.key() == key;
    }

    private boolean available() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null
                || mc.currentScreen != null || !canLunge(false)) {
            return false;
        }
        MaceHelper helper = MaceHelper.getInstance();
        return helper == null || !helper.isThrowSequenceActive();
    }

    private boolean ready() {
        return available() && findSpear() >= 0
                && mc.player.getAttackCooldownProgress(0.0F) >= 1.0F;
    }

    private void selectSlot(int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
        ((ClientPlayerInteractionManagerAccessor) mc.interactionManager).mind$syncSelectedSlot();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        if (active) {
            if (!isState() || mc.player == null || mc.world == null || mc.interactionManager == null) {
                finishSequence();
                return;
            }
            if (mc.player.getInventory().getSelectedSlot() != spearSlot) {
                clearSequence();
                return;
            }
            if (mc.player.age >= readyAge) finishSequence();
            return;
        }
        if (!requested) return;
        requested = false;
        if (!isState() || !ready()) return;
        spearSlot = findSpear();
        previousSlot = mc.player.getInventory().getSelectedSlot();
        if (spearSlot < 0) {
            clearSequence();
            return;
        }
        var weapon = mc.player.getInventory().getStack(spearSlot).get(DataComponentTypes.PIERCING_WEAPON);
        if (weapon == null) {
            clearSequence();
            return;
        }
        Aura aura = Aura.getInstance();
        if (aura != null && aura.isState()) {
            Initialization.getInstance().getManager().getAttackPerpetrator()
                    .getAttackHandler().resetPendingStateForItemUse();
            RotationManager.INSTANCE.releaseControl(aura);
        }
        active = true;
        try {
            selectSlot(spearSlot);
            mc.interactionManager.attackWithPiercingWeapon(weapon);
            mc.player.swingHand(Hand.MAIN_HAND);
            readyAge = mc.player.age + 1;
        } catch (RuntimeException exception) {
            finishSequence();
            throw exception;
        }
    }

    @EventHandler
    private void onDraw(DrawEvent event) {
        Hud hud = Hud.getInstance();
        if (hud == null || !hud.isState() || !hud.interfaceSettings.isSelected("SpearIndicator")) return;
        if (!isState() || mc.player == null || mc.world == null
                || mc.currentScreen != null || mc.options.hudHidden || findSpear() < 0) return;
        spearIndicator.render(mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight(),
                mc.player.getAttackCooldownProgress(0.0F), available());
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        requested = false;
        clearSequence();
    }

    private void finishSequence() {
        if (active && mc.player != null && mc.interactionManager != null
                && previousSlot >= 0 && previousSlot < 9
                && mc.player.getInventory().getSelectedSlot() == spearSlot
                && previousSlot != spearSlot) {
            selectSlot(previousSlot);
        }
        clearSequence();
    }

    private void clearSequence() {
        active = false;
        spearSlot = previousSlot = -1;
        readyAge = Integer.MIN_VALUE;
    }

    private boolean canLunge(boolean report) {
        String reason = null;
        if (!mc.player.isAlive() || mc.player.isSpectator()) {
            reason = "player cannot attack.";
        } else if (mc.player.isUsingItem()) {
            reason = "finish using the current item first.";
        } else if (mc.player.isTouchingWater()) {
            reason = "Lunge does not work in water.";
        } else if (mc.player.isGliding()) {
            reason = "Lunge does not work while gliding.";
        } else if (!mc.player.getAbilities().creativeMode
                && mc.player.getHungerManager().getFoodLevel() < 6) {
            reason = "Lunge requires at least 6 hunger points.";
        }
        if (reason != null && report) {
            ChatMessage.brandmessage("AutoSpear: " + reason);
        }
        return reason == null;
    }

    private int findSpear() {
        int selected = mc.player.getInventory().getSelectedSlot();
        if (lungeLevel(mc.player.getInventory().getStack(selected)) > 0) {
            return selected;
        }
        int bestSlot = -1;
        int bestLevel = 0;
        for (int slot = 0; slot < 9; slot++) {
            int level = lungeLevel(mc.player.getInventory().getStack(slot));
            if (level > bestLevel) {
                bestSlot = slot;
                bestLevel = level;
            }
        }
        return bestSlot;
    }

    private int lungeLevel(ItemStack stack) {
        if (stack.isEmpty() || stack.get(DataComponentTypes.PIERCING_WEAPON) == null) {
            return 0;
        }
        var enchantments = stack.get(DataComponentTypes.ENCHANTMENTS);
        if (enchantments == null) {
            return 0;
        }
        for (var enchantment : enchantments.getEnchantments()) {
            if ("minecraft:lunge".equals(enchantment.getIdAsString())) {
                return enchantments.getLevel(enchantment);
            }
        }
        return 0;
    }

}
