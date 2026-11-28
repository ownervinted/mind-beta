package mind.beta.mixin;

import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import mind.beta.events.api.EventManager;
import mind.beta.events.impl.KeyEvent;
import mind.beta.screens.clickgui.LightClickGui;
import mind.beta.util.config.impl.bind.BindConfig;

@Mixin(Keyboard.class)
public class KeyboardMixin {

    @Final
    @Shadow
    private MinecraftClient client;

    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKey(long window, int action, KeyInput input, CallbackInfo ci) {
        if (input.key() != GLFW.GLFW_KEY_UNKNOWN && window == client.getWindow().getHandle()) {

            if (action == GLFW.GLFW_PRESS && input.key() == GLFW.GLFW_KEY_INSERT && canOpenClickGui()) {
                client.setScreen(new LightClickGui());
                ci.cancel();
                return;
            }

            if (action == GLFW.GLFW_REPEAT && input.key() == GLFW.GLFW_KEY_INSERT && client.currentScreen instanceof LightClickGui) {
                ci.cancel();
                return;
            }

            if (action == 0 && input.key() != GLFW.GLFW_KEY_INSERT && input.key() == BindConfig.getInstance().getBindKey() && canOpenClickGui()) {
                client.setScreen(new LightClickGui());
            }

            EventManager.callEvent(new KeyEvent(client.currentScreen, InputUtil.Type.KEYSYM, input.key(), action));
        }
    }

    private boolean canOpenClickGui() {
        if (client.world == null || client.player == null) return false;
        if (client.currentScreen != null) return false;
        return true;
    }
}
