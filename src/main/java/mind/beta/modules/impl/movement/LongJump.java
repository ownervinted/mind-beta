package mind.beta.modules.impl.movement;

import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.entity.projectile.ArrowEntity;
import mind.beta.events.impl.InputEvent;
import mind.beta.events.impl.TickEvent;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Box;
import org.lwjgl.glfw.GLFW;
import mind.beta.events.api.EventHandler;
import mind.beta.events.api.types.EventType;
import mind.beta.events.impl.KeyEvent;
import mind.beta.events.impl.RotationUpdateEvent;
import mind.beta.modules.impl.combat.aura.Rotation;
import mind.beta.modules.impl.combat.aura.RotationManager;
import mind.beta.modules.module.ModuleStructure;
import mind.beta.modules.module.category.ModuleCategory;
import mind.beta.modules.module.setting.implement.BindSetting;
import mind.beta.modules.module.setting.implement.SelectSetting;
import mind.beta.util.modules.BindKeys;

public class LongJump extends ModuleStructure {
    private final SelectSetting mode = new SelectSetting("Mode").value("Bow", "Bow + WindCharge");
    private final BindSetting jumpBind = new BindSetting("Jump Bind", "Starts the long jump sequence");
    private static final int BOW_CHARGE = 4;
    private static final float BOW_PITCH = -74.0F;
    private final RotationManager rotations = RotationManager.INSTANCE;
    private Phase phase = Phase.IDLE;
    private int originalSlot = -1;
    private int bowSlot = -1;
    private int windSlot = -1;
    private int phaseAge;
    private float yaw;
    private boolean ownsUseKey;
    private boolean wind;
    private boolean windThrown;
    private int jumps;
    private int releaseAge;
    private int lastHurtTime;
    private int nearbyArrowAge;
    private boolean hit;
    private static boolean sprintBlocked;

    public static boolean isSprintBlocked() { return sprintBlocked; }
    private enum Phase { IDLE, AIM, DRAW, AIRBORNE, WIND_AIM }

    public LongJump() {
        super("LongJump", "Long Jump", ModuleCategory.MOVEMENT);
        settings(mode, jumpBind);
    }

    @Override
    public void deactivate() {
        reset();
    }

    @EventHandler
    private void onKey(KeyEvent event) {
        if (phase != Phase.IDLE || !isState() || mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null || event.action() != GLFW.GLFW_PRESS || !matches(event)) return;
        if (!mc.player.isOnGround() || mc.player.isUsingItem() || mc.options.useKey.isPressed()) return;
        bowSlot = findSlot(Items.BOW);
        wind = mode.isSelected("Bow + WindCharge");
        windSlot = wind ? findSlot(Items.WIND_CHARGE) : -1;
        if (bowSlot < 0 || (wind && windSlot < 0)) return;
        jumps = 0;
        windThrown = false;
        hit = false;
        releaseAge = -1;
        nearbyArrowAge = -1000;
        lastHurtTime = mc.player.hurtTime;
        sprintBlocked = true;
        mc.player.setSprinting(false);
        originalSlot = mc.player.getInventory().getSelectedSlot();
        yaw = mc.player.getYaw();
        mc.player.getInventory().setSelectedSlot(bowSlot);
        rotations.beginRotationOverride(this);
        enter(Phase.AIM);
    }

    @EventHandler
    private void onInput(InputEvent event) {
        if (phase == Phase.IDLE) return;
        if (sprintBlocked) {
            event.setSprinting(false);
            event.setJumping(false);
            if (mc.player != null) mc.player.setSprinting(false);
        }
    }

    @EventHandler
    private void onTick(TickEvent event) {
        if (phase == Phase.IDLE || mc.player == null || mc.world == null) return;
        if (phase == Phase.AIRBORNE && jumps >= 2 && mc.player.isOnGround() && mc.player.age - phaseAge > 1 && !hit) {
            reset();
            return;
        }
        if (sprintBlocked) mc.player.setSprinting(false);
        if (releaseAge < 0 || hit) return;
        int age = mc.player.age;
        for (ArrowEntity arrow : mc.world.getEntitiesByClass(ArrowEntity.class, mc.player.getBoundingBox().expand(2.0), a -> a.getOwner() == mc.player && a.getVelocity().y < 0)) {
            nearbyArrowAge = age;
        }
        if (mc.player.hurtTime > lastHurtTime && age - nearbyArrowAge <= 4) {
            hit = true;
            sprintBlocked = false;
            if (mc.player.forwardSpeed > 0 && !mc.player.isSneaking()) mc.player.setSprinting(true);
        }
        lastHurtTime = mc.player.hurtTime;
    }

    @EventHandler
    private void onRotation(RotationUpdateEvent event) {
        if (phase == Phase.IDLE) return;
        if (!isState() || mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null || !mc.player.isAlive()) {
            reset();
            return;
        }
        if (event.getType() == EventType.PRE) {
            if (phase == Phase.AIM || phase == Phase.DRAW) rotations.setOverrideRotation(this, new Rotation(yaw, BOW_PITCH));
            if (phase == Phase.AIRBORNE && wind && !windThrown && !mc.player.isOnGround() && (hit || arrowApproaching(2))) {
                mc.player.getInventory().setSelectedSlot(windSlot);
                rotations.beginRotationOverride(this);
                enter(Phase.WIND_AIM);
            }
            if (phase == Phase.WIND_AIM) rotations.setOverrideRotation(this, new Rotation(yaw, 90.0F));
            return;
        }
        if (event.getType() != EventType.POST) return;
        int elapsed = mc.player.age - phaseAge;
        if (elapsed > (phase == Phase.AIRBORNE ? 65 : 40) || elapsed < 0) {
            reset();
            return;
        }
        switch (phase) {
            case AIM -> {
                if (!aligned(BOW_PITCH)) return;
                if (!mc.player.isOnGround() || !mc.player.getMainHandStack().isOf(Items.BOW)) { reset(); return; }
                rotations.clearItemUseRotationLock();
                mc.options.useKey.setPressed(true);
                ownsUseKey = true;
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                enter(Phase.DRAW);
            }
            case DRAW -> {
                if (!mc.player.isOnGround() || !mc.player.isUsingItem() || !mc.player.getMainHandStack().isOf(Items.BOW)) { reset(); return; }
                if (mc.player.getItemUseTime() < BOW_CHARGE || !aligned(BOW_PITCH)) return;
                releaseKey();
                mc.interactionManager.stopUsingItem(mc.player);
                releaseAge = mc.player.age;
                rotations.clearItemUseRotationLock();
                rotations.releaseControl(this);
                jump();
            }
            case AIRBORNE -> {
                if (hit && (!wind || windThrown)) { reset(); return; }
                if (elapsed > 1 && mc.player.isOnGround()) {
                    if (!hit && jumps < 2) { jump(); return; }
                    if (hit) { reset(); return; }
                    reset();
                    return;
                }

            }
            case WIND_AIM -> {
                if (mc.player.isOnGround() || !mc.player.getMainHandStack().isOf(Items.WIND_CHARGE)) { reset(); return; }
                if (!hit && !arrowApproaching(1)) {
                    if (!arrowApproaching(3)) {
                        rotations.releaseControl(this);
                        enter(Phase.AIRBORNE);
                    }
                    return;
                }
                if (!aligned(90.0F)) return;
                rotations.clearItemUseRotationLock();
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                windThrown = true;
                rotations.clearItemUseRotationLock();
                rotations.releaseControl(this);
                restoreSlot();
                if (hit) reset();
                else enter(Phase.AIRBORNE);
            }
            default -> { }
        }
    }

    private boolean arrowApproaching(int ticks) {
        if (releaseAge < 0) return false;
        Box target = mc.player.getBoundingBox().expand(0.3);
        Vec3d playerVelocity = mc.player.getVelocity();
        for (ArrowEntity arrow : mc.world.getEntitiesByClass(ArrowEntity.class, target.expand(6.0), a -> a.getOwner() == mc.player && a.getVelocity().y < 0)) {
            Vec3d pos = new Vec3d(arrow.getX(), arrow.getY(), arrow.getZ());;
            Vec3d velocity = arrow.getVelocity();
            for (int i = 0; i < ticks; i++) {
                Vec3d next = pos.add(velocity);
                Box predicted = target.offset(playerVelocity.multiply(i + 1));
                if (predicted.contains(pos) || predicted.contains(next) || predicted.raycast(pos, next).isPresent()) return true;
                pos = next;
                velocity = velocity.multiply(0.99).add(0.0, -0.05, 0.0);
            }
        }
        return false;
    }

    private void jump() {
        if (!mc.player.isOnGround()) { reset(); return; }
        mc.player.setSprinting(false);
        mc.player.jump();
        jumps++;
        if (!wind && jumps == 1) restoreSlot();
        enter(Phase.AIRBORNE);
    }

    private boolean aligned(float pitch) {
        Rotation server = rotations.getServerRotation();
        return server != null && Math.abs(server.getPitch() - pitch) <= 0.05F && Math.abs(MathHelper.wrapDegrees(server.getYaw() - yaw)) <= 0.1F;
    }

    private boolean matches(KeyEvent event) {
        int key = jumpBind.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN) return false;
        return switch (jumpBind.getType()) {
            case 0 -> event.type() == InputUtil.Type.MOUSE && event.key() == key;
            case 1 -> event.type() == InputUtil.Type.KEYSYM && event.key() == key;
            case 2 -> key == BindKeys.MIDDLE_MOUSE_BIND && event.type() == InputUtil.Type.MOUSE && event.key() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            default -> false;
        };
    }

    private int findSlot(Item item) {
        for (int i = 0; i < 9; i++) if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        return -1;
    }

    private void enter(Phase next) {
        phase = next;
        phaseAge = mc.player.age;
    }

    private void releaseKey() {
        if (ownsUseKey) mc.options.useKey.setPressed(false);
        ownsUseKey = false;
    }

    private void restoreSlot() {
        if (mc.player != null && originalSlot >= 0) mc.player.getInventory().setSelectedSlot(originalSlot);
        originalSlot = -1;
    }

    private void reset() {
        if (phase == Phase.IDLE) return;
        sprintBlocked = false;
        releaseKey();
        restoreSlot();
        rotations.clearItemUseRotationLock();
        rotations.releaseControl(this);
        phase = Phase.IDLE;
    }
}
