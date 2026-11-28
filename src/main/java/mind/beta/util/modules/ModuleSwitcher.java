package mind.beta.util.modules;

import mind.beta.IMinecraft;
import mind.beta.events.api.EventHandler;
import mind.beta.events.api.EventManager;
import mind.beta.events.impl.KeyEvent;
import mind.beta.modules.module.ModuleStructure;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class ModuleSwitcher implements IMinecraft {
    private final List<ModuleStructure> moduleStructures;
    private final Map<ModuleStructure,Integer> held=new IdentityHashMap<>();

    public ModuleSwitcher(List<ModuleStructure> moduleStructures, EventManager eventManager) {
        this.moduleStructures=moduleStructures;
        eventManager.register(this);
    }

    @EventHandler
    public void onKey(KeyEvent event) {
        if(event.action()==GLFW.GLFW_RELEASE&&event.type()==InputUtil.Type.KEYSYM){
            var iterator=held.entrySet().iterator();
            while(iterator.hasNext()){
                var entry=iterator.next();
                if(entry.getValue()==event.key()){
                    ModuleStructure module=entry.getKey();iterator.remove();
                    try{module.setState(false);}catch(Exception ignored){}
                }
            }
        }
        if(mc.currentScreen!=null||event.action()!=GLFW.GLFW_PRESS)return;
        for(ModuleStructure module:moduleStructures){
            if(event.key()!=module.getKey())continue;
            try{
                if(module.getType()==2){
                    if(event.type()!=InputUtil.Type.KEYSYM)continue;
                    held.put(module,event.key());module.setState(true);
                }else module.switchState();
            }catch(Exception ignored){}
        }
    }
}
