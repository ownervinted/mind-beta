package mind.beta.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.command.RenderDispatcher;
import mind.beta.modules.impl.render.ShaderHands;
import mind.beta.util.render.shader.ShaderHandsRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import mind.beta.Initialization;
import mind.beta.client.draggables.Drag;
import mind.beta.events.api.EventManager;
import mind.beta.events.impl.FovEvent;
import mind.beta.events.impl.WorldRenderEvent;
import mind.beta.modules.impl.player.NoEntityTrace;
import mind.beta.modules.impl.render.Hud;
import mind.beta.modules.impl.render.NoRender;
import mind.beta.util.render.Render3D;
import mind.beta.util.render.camera.CameraObstructionFade;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Shadow @Final
    private RenderDispatcher entityRenderDispatcher;

    @Shadow @Final
    private BufferBuilderStorage buffers;

    @Inject(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"))
    private void mindShaderHandsBegin(float tickDelta, boolean sleeping, Matrix4f matrix, CallbackInfo ci) {
        if (ShaderHands.enabled()) {
            ShaderHandsRenderer.getInstance().begin(tickDelta);
        }
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void mindShaderHandsEnd(float tickDelta, boolean sleeping, Matrix4f matrix, CallbackInfo ci) {
        if (!ShaderHands.enabled()) return;
        var renderer = ShaderHandsRenderer.getInstance();
        if (renderer.isCapturing()) {

            entityRenderDispatcher.render();
            buffers.getEntityVertexConsumers().draw();
            renderer.end();
        } else {
            renderer.resetHistory();
        }
    }

    @Shadow
    @Final
    private MinecraftClient client;

    @Shadow
    @Final
    private Camera camera;

    @Shadow
    @Final
    GuiRenderState guiState;

    @Shadow
    @Final
    private GuiRenderer guiRenderer;

    @Shadow
    @Final
    private FogRenderer fogRenderer;

    @Unique
    private final MatrixStack matrices = new MatrixStack();

    @Shadow
    protected abstract void bobView(MatrixStack matrices, float tickDelta);

    @Shadow
    protected abstract void tiltViewWhenHurt(MatrixStack matrices, float tickDelta);

    @Shadow
    public abstract float getFov(Camera camera, float tickDelta, boolean changingFov);

    @Inject(method = "close", at = @At("RETURN"))
    private void onClose(CallbackInfo ci) {
        mind.beta.screens.clickgui.ClickGuiAnimation.clearDetached();
        ShaderHandsRenderer.getInstance().close();
        if (Initialization.getInstance() != null
                && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getRenderCore() != null) {
            Initialization.getInstance()
                    .getManager()
                    .getRenderCore()
                    .close();
        }
    }

    @ModifyExpressionValue(
            method = "getFov",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/Integer;intValue()I",
                    remap = false
            )
    )
    private int hookGetFov(int original) {
        FovEvent event = new FovEvent();
        EventManager.callEvent(event);

        if (event.isCancelled()) {
            return event.getFov();
        }

        return original;
    }

    @Inject(
            method = "updateCrosshairTarget",
            at = @At("HEAD"),
            cancellable = true
    )
    private void updateCrosshairTargetHook(
            float tickProgress,
            CallbackInfo ci
    ) {
        NoEntityTrace noEntityTrace =
                NoEntityTrace.getInstance();

        if (noEntityTrace != null
                && noEntityTrace.shouldIgnoreEntityTrace()) {
            Entity entity =
                    this.client.getCameraEntity();

            if (entity != null
                    && this.client.world != null
                    && this.client.player != null) {
                double range = Math.max(
                        this.client.player.getBlockInteractionRange(),
                        this.client.player.getEntityInteractionRange()
                );

                this.client.crosshairTarget =
                        entity.raycast(
                                range,
                                tickProgress,
                                false
                        );

                this.client.targetedEntity = null;
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "renderWorld",
            at = @At(
                    value = "INVOKE_STRING",
                    target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V",
                    args = {"ldc=hand"}
            )
    )
    public void hookWorldRender(
            RenderTickCounter tickCounter,
            CallbackInfo ci,
            @Local(ordinal = 0) Matrix4f projection,
            @Local(ordinal = 1) Matrix4f view,
            @Local(ordinal = 0) float tickDelta,
            @Local MatrixStack matrixStack
    ) {
        if (client.world == null
                || client.player == null) {
            return;
        }

        mind.beta.modules.impl.render.Ambience ambience = mind.beta.modules.impl.render.Ambience.getInstance();
        if (ambience != null) {
            ambience.renderSky(projection);
            ambience.renderFog(projection);
            ambience.renderRain(projection);
        }

        MatrixStack worldSpaceStack =
                new MatrixStack();

        worldSpaceStack.multiply(
                RotationAxis.POSITIVE_X
                        .rotationDegrees(
                                camera.getPitch()
                        )
        );

        worldSpaceStack.multiply(
                RotationAxis.POSITIVE_Y
                        .rotationDegrees(
                                camera.getYaw() + 180.0F
                        )
        );

        Render3D.lastProjMat.set(
                client.gameRenderer
                        .getBasicProjectionMatrix(
                                getFov(
                                        camera,
                                        tickDelta,
                                        true
                                )
                        )
        );

        Render3D.lastModMat.set(
                RenderSystem.getModelViewMatrix()
        );

        Render3D.lastWorldSpaceMatrix.set(
                worldSpaceStack.peek()
                        .getPositionMatrix()
        );

        Render3D.setLastWorldSpaceEntry(
                matrixStack.peek()
        );

        Render3D.setLastTickDelta(
                tickDelta
        );

        Render3D.setLastCameraPos(
                camera.getCameraPos()
        );

        Render3D.setLastCameraRotation(
                new Quaternionf(
                        camera.getRotation()
                )
        );

        Matrix4fStack modelViewStack =
                RenderSystem.getModelViewStack();

        modelViewStack.pushMatrix()
                .mul(view);

        matrices.push();

        tiltViewWhenHurt(
                matrices,
                camera.getLastTickProgress()
        );

        if (client.options
                .getBobView()
                .getValue()) {
            bobView(
                    matrices,
                    camera.getLastTickProgress()
            );
        }

        modelViewStack.mul(
                matrices.peek()
                        .getPositionMatrix()
                        .invert(
                                new Matrix4f()
                        )
        );

        matrices.pop();

        CameraObstructionFade.updateAndRender(
                camera
        );

        WorldRenderEvent event =
                new WorldRenderEvent(
                        matrixStack,
                        tickDelta
                );

        EventManager.callEvent(event);
        Render3D.onWorldRender(event);
        mind.beta.screens.clickgui.ClickGuiAnimation.renderWorld(client,camera,projection,view);

        modelViewStack.popMatrix();
    }

    @Inject(
            method = "tiltViewWhenHurt",
            at = @At("HEAD"),
            cancellable = true
    )
    private void onTiltViewWhenHurt(
            MatrixStack matrices,
            float tickDelta,
            CallbackInfo ci
    ) {
        NoRender noRender =
                NoRender.getInstance();

        if (noRender != null
                && noRender.isState()
                && noRender.modeSetting
                .isSelected("Damage")) {
            ci.cancel();
        }
    }

    @ModifyExpressionValue(
            method = "renderWorld",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/Math;max(FF)F",
                    ordinal = 0
            )
    )
    private float onNauseaDistortion(
            float original
    ) {
        NoRender noRender =
                NoRender.getInstance();

        if (noRender != null
                && noRender.isState()
                && noRender.modeSetting
                .isSelected("Nausea")) {
            return 0.0F;
        }

        return original;
    }

    @Inject(method="render",at=@At("HEAD"))
    private void mindChatFrame(RenderTickCounter tickCounter,boolean tick,CallbackInfo ci) {
        mind.beta.screens.hud.ChatStyle.beginFrame();
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void afterGuiRender(
            RenderTickCounter tickCounter,
            boolean tick,
            CallbackInfo ci
    ) {
        if (client.world == null
                || client.player == null) {
            mind.beta.screens.clickgui.ClickGuiAnimation.clearDetached();
            return;
        }

        if (isLoadingScreen(
                client.currentScreen
        )) {
            return;
        }

        if (client.getOverlay() != null) {
            return;
        }

        if (!shouldRenderOnTop(
                client.currentScreen
        )) {
            return;
        }

        mind.beta.screens.hud.ChatStyle.renderOverlay();
        guiState.clear();

        int mouseX =
                (int) client.mouse
                        .getScaledX(
                                client.getWindow()
                        );

        int mouseY =
                (int) client.mouse
                        .getScaledY(
                                client.getWindow()
                        );

        float tickDelta =
                tickCounter.getTickProgress(
                        false
                );

        DrawContext context =
                new DrawContext(
                        client,
                        guiState,
                        mouseX,
                        mouseY
                );

        Hud hud = Hud.getInstance();

        if (hud != null
                && hud.isState()
                && !client.options.hudHidden) {
            boolean isChatScreen =
                    client.currentScreen
                            instanceof ChatScreen;

            Drag.onDraw(
                    context,
                    mouseX,
                    mouseY,
                    tickDelta,
                    isChatScreen
            );
        }

        if (client.currentScreen instanceof mind.beta.screens.clickgui.LightClickGui lightGui) {
            lightGui.renderOverlay(context, tickCounter);
        }


        guiRenderer.render(
                fogRenderer.getFogBuffer(
                        FogRenderer.FogType.NONE
                )
        );
    }

    @Unique
    private boolean shouldRenderOnTop(
            Screen screen
    ) {
        if (screen == null) {
            return true;
        }

        if (screen instanceof mind.beta.screens.clickgui.LightClickGui) {
            return true;
        }

        if (screen instanceof ChatScreen) {
            return true;
        }

        return false;
    }

    @Unique
    private boolean isLoadingScreen(
            Screen screen
    ) {
        if (screen == null) {
            return false;
        }

        String className =
                screen.getClass()
                        .getSimpleName()
                        .toLowerCase();

        String fullName =
                screen.getClass()
                        .getName()
                        .toLowerCase();

        if (className.contains("loading")) {
            return true;
        }

        if (className.contains("progress")) {
            return true;
        }

        if (className.contains("connecting")) {
            return true;
        }

        if (className.contains("downloading")) {
            return true;
        }

        if (className.contains("terrain")) {
            return true;
        }

        if (className.contains("generating")) {
            return true;
        }

        if (className.contains("saving")) {
            return true;
        }

        if (className.contains("reload")) {
            return true;
        }

        if (className.contains("resource")) {
            return true;
        }

        if (className.contains("pack")) {
            return true;
        }

        if (fullName.contains("mojang")) {
            return true;
        }

        return false;
    }
}
