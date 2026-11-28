package mind.beta.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mind.beta.modules.impl.render.TargetESP;
import mind.beta.util.render.targetesp.PhantomSurface;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.WeakHashMap;
import java.util.Map;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import mind.beta.IMinecraft;
import mind.beta.events.api.EventManager;
import mind.beta.events.impl.EntityColorEvent;
import mind.beta.modules.impl.combat.aura.RotationManager;

@SuppressWarnings("unchecked")
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<S extends LivingEntityRenderState, M extends EntityModel<? super S>> implements IMinecraft {

    @Shadow
    @Nullable
    protected abstract RenderLayer getRenderLayer(S state, boolean showBody, boolean translucent, boolean showOutline);

    @ModifyExpressionValue(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/MathHelper;lerpAngleDegrees(FFF)F"))
    private float lerpAngleDegreesHook(float original, @Local(ordinal = 0, argsOnly = true) LivingEntity entity, @Local(ordinal = 0, argsOnly = true) float delta) {
        RotationManager controller = RotationManager.INSTANCE;

        if (entity.equals(mc.player) && controller.getCurrentRotation() != null && !(mc.currentScreen instanceof HandledScreen)) {
            float prevYaw = controller.getPreviousRotation().getYaw();
            float currentYaw = controller.getRotation().getYaw();
            return MathHelper.lerpAngleDegrees(delta, prevYaw, currentYaw);
        }

        return original;
    }

    @ModifyExpressionValue(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getLerpedPitch(F)F"))
    private float getLerpedPitchHook(float original, @Local(ordinal = 0, argsOnly = true) LivingEntity entity, @Local(ordinal = 0, argsOnly = true) float delta) {
        RotationManager controller = RotationManager.INSTANCE;

        if (entity.equals(mc.player) && controller.getCurrentRotation() != null && !(mc.currentScreen instanceof HandledScreen)) {
            float prevPitch = controller.getPreviousRotation().getPitch();
            float currentPitch = controller.getRotation().getPitch();
            return MathHelper.lerp(delta, prevPitch, currentPitch);
        }

        return original;
    }

    @Redirect(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;getRenderLayer(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;ZZZ)Lnet/minecraft/client/render/RenderLayer;"))
    private RenderLayer renderLayerHook(LivingEntityRenderer<?, ?, ?> instance, LivingEntityRenderState state, boolean showBody, boolean translucent, boolean showOutline) {
        if (!translucent && state.width == 0.6F) {
            EntityColorEvent event = new EntityColorEvent(-1);
            EventManager.callEvent(event);
            if (event.isCancelled()) {
                translucent = true;
            }
        }
        return this.getRenderLayer((S) state, showBody, translucent, showOutline);
    }

    @Shadow
    public abstract Identifier getTexture(S state);

    @Unique
    private final Map<LivingEntityRenderState, PhantomSurface.Frame> mind$surfaceFrames = new WeakHashMap<>();

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void mind$capturePhantom(LivingEntity entity, S state, float delta, CallbackInfo ci) {
        TargetESP esp = TargetESP.getInstance();
        PhantomSurface.Frame frame = esp == null ? null : esp.surface(entity);
        PhantomSurface.capture(state, state.invisibleToPlayer ? null : frame);
        if (frame == null) mind$surfaceFrames.remove(state);
        else mind$surfaceFrames.put(state, frame);
    }

    @WrapOperation(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V"))
    private void mind$submitPhantom(OrderedRenderCommandQueue queue, Model model, Object state, MatrixStack matrices,
                                    RenderLayer layer, int light, int overlay, int color, Sprite sprite,
                                    int outline, ModelCommandRenderer.CrumblingOverlayCommand crumbling,
                                    Operation<Void> original) {
        S renderState = (S) state;
        if (renderState.invisibleToPlayer) {
            EntityColorEvent event = new EntityColorEvent(color);
            EventManager.callEvent(event);
            color = event.getColor();
        }
        original.call(queue, model, state, matrices, layer, light, overlay, color, sprite, outline, crumbling);
        TargetESP esp = TargetESP.getInstance();
        PhantomSurface.Frame frame = mind$surfaceFrames.get(renderState);
        if (esp == null || !esp.isState() || frame == null || renderState.invisibleToPlayer || frame.pose() < 0.001f) return;
        queue.getBatchingQueue(1).submitModel(model, state, matrices,
                PhantomSurface.layer(getTexture(renderState), frame.walls()),
                frame.light(), frame.overlay(), frame.color(), sprite, 0, null);
    }
}
