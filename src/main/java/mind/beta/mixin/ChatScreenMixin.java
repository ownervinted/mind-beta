package mind.beta.mixin;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mind.beta.screens.hud.ChatStyle;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import mind.beta.Initialization;
import mind.beta.client.draggables.Drag;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    protected ChatScreenMixin(Text title) {
        super(title);
    }

    @WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V"),require=0)
    private void mindInputBackground(DrawContext context,int x1,int y1,int x2,int y2,int color,Operation<Void> original) {
        if(!ChatStyle.enabled() || y1<height-20){original.call(context,x1,y1,x2,y2,color);return;}
        ChatStyle.rounded(context,x1,y1,x2,y2,5,ChatStyle.tint(color));
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        int mouseX = (int) click.x();
        int mouseY = (int) click.y();
        int button = click.button();

        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getHudManager() != null) {
            if (Initialization.getInstance().getManager().getHudManager().mouseClicked(mouseX, mouseY, button)) {
                cir.setReturnValue(true);
                return;
            }
        }

        Drag.onMouseClick(click);
        if (Drag.isDragging()) {
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseReleased(Click click) {
        Drag.onMouseRelease(click);
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public void removed() {
        Drag.resetDragging();
        super.removed();
    }

    @Override
    public void close() {
        Drag.resetDragging();
        super.close();
    }
}
