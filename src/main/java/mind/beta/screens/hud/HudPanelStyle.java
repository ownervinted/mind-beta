package mind.beta.screens.hud;

import java.awt.Color;
import java.util.Arrays;
import mind.beta.screens.clickgui.GuiPreferences;
import mind.beta.screens.clickgui.component.Motion;
import mind.beta.util.render.Render2D;
import mind.beta.util.render.pipeline.FrostedGlassPipeline;

public final class HudPanelStyle {
    private static FrostedGlassPipeline glass;
    private static final float[] radii = new float[4];
    private static float dark, blur, dim;
    private static int accentColor;
    private static long lastFrame;
    private HudPanelStyle() {}
    public static void beginFrame() {
        var p = GuiPreferences.INSTANCE;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 1 : Math.min(.1f, (now-lastFrame)/1e9f);
        int target = switch(p.accent) { case 0 -> 0xff777f8e; case 2 -> 0xff568e69; default -> 0xff9277bd; };
        if(lastFrame == 0) { dark=p.dark?1:0; blur=p.blur?1:0; accentColor=target; }
        else { dark=Motion.approach(dark,p.dark?1:0,dt,18); blur=Motion.approach(blur,p.blur?1:0,dt,18); accentColor=Motion.mix(accentColor,target,1-(float)Math.exp(-dt*18)); }
        dim=lastFrame==0?p.dimming/100f:Motion.approach(dim,p.dimming/100f,dt,16);
        lastFrame=now;
        if(glass != null) { glass.beginFrame(); }
    }
    public static void close() { if(glass != null) { glass.close(); glass=null; } }
    static int alpha(int color,int a) { return (Math.clamp(a,0,255)<<24)|(color&0xffffff); }
    private static int tone(int light,int night) { return Motion.mix(light,night,dark); }
    private static int surfaceTone(int light,int night) { return tone(light,Motion.mix(night,0xff08090b,dim)); }
    static int accent(int a) { return alpha(accentColor==0?0xff9277bd:accentColor,a); }
    static int text(int a) { return alpha(tone(0xff354152,0xffe2e5eb),a); }
    static int muted(int a) { return alpha(tone(0xff596779,0xffa1a8b5),a); }
    static int field(int a) { return alpha(surfaceTone(0xfff3f6f9,0xff30343d),a); }
    static int line(int a) { return alpha(surfaceTone(0xffcbd6e2,0xff414651),a); }
    static int track(int a) { return alpha(surfaceTone(0xffd5e0ec,0xff484e5a),a); }
    static Color color(int r,int g,int b,int a) {
        if(r==0 && g==128 && b==255) return new Color(accent(a),true);
        if((r>=225 && g>=228 && b>=234)) return new Color(text(a),true);
        if(r==8 && g==18 && b==30) return new Color(track(a),true);
        if(r>=100 && r<=180 && g>=r && b>=g && b-r<=32) return new Color(muted(a),true);
        return new Color(r,g,b,Math.clamp(a,0,255));
    }
    static void panel(float x,float y,float w,float h,float radius,int a) {
        surface(x,y,w,h,5f,a);
    }
    static void island(float x,float y,float w,float h,float radius,int a) {
        surface(x,y,w,h,radius,a);
    }
    static void islandUnion(float x,float y,float w,float h,float r,float sx,float sy,float sw,float sh,float join,int a) {
        if(a<=0) return;
        if(glass==null) { glass=new FrostedGlassPipeline(); glass.beginFrame(); }
        int card=surfaceTone(0xfffafcfe,0xff2b2e36);
        float tint=1-blur*(1-(.24f*(1-dark)+(.12f+.55f*dim)*dark));
        glass.setPureBlur(false);
        glass.setOpacity(a/255f);
        try { glass.drawIslandUnion(x,y,w,h,r,sx,sy,sw,sh,join,24,alpha(card,Math.round(255*tint))); }
        finally { glass.setOpacity(1); }
    }
    private static void surface(float x,float y,float w,float h,float radius,int a) {
        if(w<=0 || h<=0 || a<=0) return;
        radius=Math.min(radius,Math.min(w,h)*.5f);
        int card=surfaceTone(0xfffafcfe,0xff2b2e36);
        if(blur>0) {
            if(glass==null) { glass=new FrostedGlassPipeline(); glass.beginFrame(); }
            Arrays.fill(radii,radius);
            glass.setPureBlur(false);
            glass.setOpacity(Math.clamp(a/255f,0,1));
            float tint=1-blur*(1-(.24f*(1-dark)+(.12f+.55f*dim)*dark));
            try { glass.drawBlur(x,y,w,h,24,radii,alpha(card,Math.round(255*tint))); }
            finally { glass.setOpacity(1); }
        } else Render2D.rect(x,y,w,h,alpha(card,a),radius);
    }
    static void originalPanel(float x,float y,float w,float h,float radius,int a) { panel(x,y,w,h,radius,a); }
    static void keyBox(float x,float y,float w,float h,int a) {
        if(w<=0 || h<=0 || a<=0) return;
        float r=Math.min(3,Math.min(w,h)*.5f);
        Render2D.rect(x,y,w,h,field(Math.round(a*(1-.65f*blur))),r);
        Render2D.outline(x,y,w,h,.5f,line(a),r);
    }
    static void separator(float x,float y,float w,float h,float opacity) {
        if(w>0 && h>0) Render2D.rect(x,y,w,h,line(Math.round(255*Math.clamp(opacity,0,1))),0);
    }
    static void headerDivider(float x,float y,float width,int a) { separator(x+4,y+19,Math.max(0,width-8),.5f,a/255f); }
}
