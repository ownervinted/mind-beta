package mind.beta.screens.hud;

import mind.beta.Initialization;
import mind.beta.client.draggables.AbstractHudElement;
import mind.beta.screens.clickgui.component.Motion;
import mind.beta.screens.hud.island.MediaSession;
import mind.beta.screens.hud.island.LyricsProvider;
import mind.beta.modules.impl.render.Hud;
import mind.beta.util.render.Render2D;
import mind.beta.util.render.font.Fonts;
import mind.beta.util.render.font.Font;
import mind.beta.util.render.font.FontPipeline;
import mind.beta.util.render.svg.SvgIcons;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class Watermark extends AbstractHudElement {
    private static final float TOP = 5f, BASE_HEIGHT = 24f, BASE_WIDTH = 65f, GAP = 7f;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private final SatelliteIsland satellite = new SatelliteIsland();
    private final MediaSession media = mind.beta.screens.hud.island.WorldLyricsSession.MEDIA;
    private Art currentArt = new Art("current"), previousArt = new Art("previous");
    private float artTransition = 1;
    private final LyricsProvider lyrics = mind.beta.screens.hud.island.WorldLyricsSession.LYRICS;
    private float fps = -1, lyricFade = 1;
    private String lyric = "", previousLyric = "";
    private MediaSession.Track current, previous;
    private long lastFrame, lastPlaying;
    private float islandWidth = BASE_WIDTH, islandHeight = BASE_HEIGHT, music, expansion, trackFade = 1, progress;
    private boolean expanded;
    private float pauseIconMix = -1f;
    private float lowHealthGlow;
    private int playerAccent = 0xff9277bd;
    private final float[] spectrum = new float[12];

    public Watermark() {
        super("Watermark",0,(int)TOP,(int)BASE_WIDTH,(int)BASE_HEIGHT,false);
        startAnimation();
    }

    @Override public void tick() { media.touch(); }

    @Override public void drawDraggable(DrawContext context, int alpha) {
        media.touch();
        long now = System.nanoTime();
        boolean resumed = lastFrame != 0 && now - lastFrame > 500_000_000L;
        float dt = lastFrame == 0 ? .016f : Math.min(.1f,(now-lastFrame)/1e9f);
        lastFrame = now;
        MediaSession.Track incoming = media.current();
        if (incoming != null && incoming.playing()) lastPlaying = now;
        if (!(mc.currentScreen instanceof ChatScreen) || incoming == null) expanded = false;
        boolean showMusic = incoming != null && (incoming.playing() || expanded || now-lastPlaying < 15_000_000_000L);
        if (showMusic) {
            if (current == null || !current.key().equals(incoming.key())) {
                previous = current;
                current = incoming;
                trackFade = previous == null ? 1 : 0;
                progress = fraction(current);
            } else {
                current = incoming;
            }
        }
        if (incoming != null) {
            float target = incoming.playing() ? 1f : 0f;
            if (pauseIconMix < 0f || resumed || music <= .001f) pauseIconMix = target;
            else pauseIconMix = Motion.approach(pauseIconMix,target,dt,18f);
        }
        music = Motion.approach(music,showMusic?1:0,dt,18);
        expansion = Motion.approach(expansion,showMusic && expanded?1:0,dt,18);
        trackFade = Math.min(1,trackFade+dt/.36f);
        updateArtwork(showMusic ? incoming : null,dt);
        if(trackFade >= .999f) previous = null;
        if(music == 0 && !showMusic) { current = null; currentArt.update(null); previous = null; previousArt.update(null); artTransition = 1; }
        float maxW = Math.max(BASE_WIDTH,Math.min(235,mc.getWindow().getScaledWidth()-94));
        float musicWidth = current == null ? BASE_WIDTH : Math.clamp(45 + Math.max(Fonts.MEDIUM.getWidth(current.title(),7.4f),Fonts.REGULAR.getWidth(current.artist(),6.2f)),Math.min(120,maxW),maxW);
        float compactWidth = 12+5+Fonts.MEDIUM.getWidth("Mind.club",8.3f)+14;
        float targetWidth = lerp(compactWidth,lerp(musicWidth,maxW,expansion),music);
        islandWidth = Motion.approach(islandWidth,targetWidth,dt,17);
        islandHeight = Motion.approach(islandHeight,BASE_HEIGHT+58*expansion,dt,17);
        float screenW = mc.getWindow().getScaledWidth();
        satellite.update(now,dt,screenW-islandWidth-112,false);
        float center = screenW*.5f-satellite.offset()*.5f;
        float left = center-islandWidth*.5f;
        x = Math.round(left); y = (int)TOP; width = Math.round(islandWidth); height = Math.round(islandHeight);
        satellite.background(left,TOP,islandWidth,islandHeight,lerp(12,9,expansion),alpha);
        float ambient = Motion.ease(expansion)*music;
        int targetAccent = currentArt.registered[0] ? (previousArt.registered[0] ? Motion.mix(previousArt.palette,currentArt.palette,artworkMix()) : currentArt.palette) : HudPanelStyle.accent(255);
        playerAccent = Motion.mix(playerAccent,targetAccent,1-(float)Math.exp(-dt*5));
        if(ambient > .001f) {
            float transition = artworkMix();
            float radius = lerp(12,9,expansion);
            previousArt.ambient(left,TOP,islandWidth,islandHeight,radius,opacity(alpha,ambient*(1-transition)),now);
            currentArt.ambient(left,TOP,islandWidth,islandHeight,radius,opacity(alpha,ambient*transition),now);
        }
        drawLowHealthGlow(left,TOP,islandWidth,islandHeight,lerp(12,9,expansion),alpha,dt,now);
        satellite.content(left+islandWidth,TOP,alpha);
        outside(left,TOP,islandWidth,alpha,dt);
        int brandAlpha = opacity(alpha,1-music);
        if (brandAlpha > 0) {
            float brandWidth = 12+5+Fonts.MEDIUM.getWidth("Mind.club",8.3f);
            float bx = center-brandWidth*.5f;
            SvgIcons.draw("logo",bx,TOP+6,12,HudPanelStyle.accent(brandAlpha));
            Fonts.MEDIUM.draw("Mind.club",bx+17,TOP+7.8f,8.3f,HudPanelStyle.text(brandAlpha));
        }
        drawLyrics(incoming,screenW*.5f,TOP+islandHeight+6,alpha,dt,showMusic,resumed);
        if (current == null || music <= .001f) return;
        int musicAlpha = opacity(alpha,music);
        float artSize = lerp(17,29,expansion);
        float artX = left+lerp(6,9,expansion), artY = TOP+lerp(3.5f,9,expansion);
        float textX = artX+artSize+5;
        float spectrumWidth = Math.min(46,Math.max(20,islandWidth*.23f));
        float textWidth = Math.max(0,left+islandWidth-textX-lerp(26,spectrumWidth+17,expansion));
        float transition = Motion.ease(trackFade);
        drawArtwork(artX,artY,artSize,musicAlpha);
        if (previous != null) drawTrack(previous,artY,artSize,textX,textWidth,opacity(musicAlpha,1-transition));
        drawTrack(current,artY,artSize,textX,textWidth,opacity(musicAlpha,transition));
        if(expansion < .999f) activity(left+islandWidth-19,TOP+12,opacity(musicAlpha,1-expansion),now,current.playing());
        if(expansion > .02f) expandedSpectrum(left+islandWidth-9-spectrumWidth,TOP+23.5f,spectrumWidth,opacity(musicAlpha,Motion.ease(expansion)),now,dt,current.playing());
        if(islandHeight > 74f && expansion > .02f) {
            progress = Motion.approach(progress,fraction(current),dt,12);
            controls(left,opacity(musicAlpha,Math.clamp((islandHeight-74f)/8f,0,1)),current);
        }
    }

    private void drawLowHealthGlow(float x,float y,float w,float h,float radius,int alpha,float dt,long now) {
        float target = 0;
        if(mc.player != null && mc.player.isAlive()) {
            float health = mc.player.getHealth()/Math.max(1f,mc.player.getMaxHealth());
            target = Math.clamp((.4f-health)/.25f,0f,1f);
        }
        lowHealthGlow = Motion.approach(lowHealthGlow,target,dt,target>lowHealthGlow?9f:5f);
        if(lowHealthGlow < .005f || alpha <= 0) return;
        float pulse = .85f+.15f*(float)Math.sin(now/270_000_000d);
        float strength = lowHealthGlow*pulse*alpha/255f;
        for(int i=6;i>=1;i--) {
            float spread = i*.65f;
            float weight = 1f-i/7f;
            Render2D.outline(x-spread,y-spread,w+spread*2,h+spread*2,1.15f,
                    HudPanelStyle.alpha(0xffff354c,Math.round(35f*weight*weight*strength)),radius+spread);
        }
        Render2D.outline(x+.35f,y+.35f,w-.7f,h-.7f,.7f,
                HudPanelStyle.alpha(0xffff5360,Math.round(165f*strength)),Math.max(0,radius-.35f));
    }

    private void outside(float left,float top,float w,int alpha,float dt) {
        String time = LocalTime.now().format(CLOCK);
        float size = 8.2f;
        float tx = left-GAP-Fonts.MEDIUM.getWidth(time,size), ty = top+7.8f;
        Fonts.MEDIUM.draw(time,tx+.45f,ty+.45f,size,HudPanelStyle.alpha(0xff000000,opacity(alpha,.65f)));
        Fonts.MEDIUM.draw(time,tx,ty,size,HudPanelStyle.alpha(0xffffffff,alpha));
        int actual = mc.getCurrentFps();
        fps = fps < 0 ? actual : Motion.approach(fps,actual,dt,10);
        String label = Math.round(fps) + " FPS";
        float fx = satellite.right(left+w)+GAP;
        Fonts.MEDIUM.draw(label,fx+.45f,ty+.45f,size,HudPanelStyle.alpha(0xff000000,opacity(alpha,.65f)));
        Fonts.MEDIUM.draw(label,fx,ty,size,HudPanelStyle.alpha(0xffffffff,alpha));
    }

    private void drawLyrics(MediaSession.Track incoming,float center,float y,int alpha,float dt,boolean showMusic,boolean resumed) {
        Hud hud = Hud.getInstance();
        String loaded = hud != null && hud.lyrics.isValue() ? lyrics.line(incoming,true) : "";
        String next = showMusic ? loaded : "";
        if (resumed) {
            lyric = next;
            previousLyric = "";
            lyricFade = 1;
        } else if (!next.equals(lyric)) {
            previousLyric = lyric;
            lyric = next;
            lyricFade = 0;
        }
        lyricFade = Motion.approach(lyricFade,1,dt,14);
        float t = Motion.ease(lyricFade);
        lyricText(previousLyric,center,y-3*t,opacity(alpha,1-t));
        lyricText(lyric,center,y+3*(1-t),opacity(alpha,t));
        if (lyricFade >= .999f) { lyricFade = 1; previousLyric = ""; }
    }

    private void lyricText(String text,float center,float y,int alpha) {
        text = LyricsProvider.cleanText(text);
        var atlas = mind.beta.Initialization.getInstance().getManager().getRenderCore().getFontRenderer().getFont(Fonts.MEDIUM.getName());
        if (atlas != null) {
            StringBuilder supported = new StringBuilder();
            text.codePoints().filter(atlas::hasGlyph).forEach(supported::appendCodePoint);
            text = LyricsProvider.cleanText(supported.toString());
        }
        if (text.isEmpty() || alpha <= 0) return;
        float size = 8.5f;
        float max = Math.max(1,mc.getWindow().getScaledWidth()-30);
        float x = center-Math.min(max,Fonts.MEDIUM.getWidth(text,size))*.5f;
        drawFaded(Fonts.MEDIUM,text,x+.5f,y+.5f,max-.5f,size,HudPanelStyle.alpha(0xff000000,opacity(alpha,.7f)));
        drawFaded(Fonts.MEDIUM,text,x,y,max,size,HudPanelStyle.alpha(0xffffffff,alpha));
    }

    private void updateArtwork(MediaSession.Track incoming,float dt) {
        artTransition = Math.min(1,artTransition + dt/.42f);
        currentArt.advance(dt);
        if(artTransition >= 1 && previousArt.registered[0]) previousArt.clear();
        if(incoming == null || artTransition < 1) return;
        int[] next = incoming.art();
        if(next == null || next.length != 96*96 || java.util.Arrays.equals(next,currentArt.pixels)) return;
        if(!currentArt.registered[0]) {
            currentArt.update(incoming);
            return;
        }
        previousArt.update(incoming);
        if(!previousArt.registered[0]) return;
        Art old = currentArt;
        currentArt = previousArt;
        previousArt = old;
        currentArt.reveal = 1;
        previousArt.reveal = 1;
        artTransition = 0;
    }

    private float artworkMix() {
        return Motion.ease(Math.clamp((artTransition-.30f)/.40f,0,1));
    }

    private void drawArtwork(float x,float y,float size,int alpha) {
        if(!previousArt.registered[0] || artTransition >= 1) {
            currentArt.draw(x,y,size,alpha,0);
            return;
        }
        float mix = artworkMix();
        float oldBlur = Motion.ease(Math.clamp(artTransition/.30f,0,1));
        float newBlur = 1-Motion.ease(Math.clamp((artTransition-.70f)/.30f,0,1));
        float total = alpha/255f;
        float upper = total*mix;
        int lowerAlpha = Math.round(255*total*(1-mix)/Math.max(.0001f,1-upper));
        previousArt.draw(x,y,size,lowerAlpha,oldBlur);
        currentArt.draw(x,y,size,Math.round(255*upper),newBlur);
    }

    private void drawTrack(MediaSession.Track t,float ay,float size,float tx,float max,int alpha) {
        if(alpha <= 0) return;
        float cy = ay+size*.5f;
        drawFaded(Fonts.MEDIUM,t.title(),tx,cy-7.5f,max,7.4f,HudPanelStyle.text(alpha));
        drawFaded(Fonts.REGULAR,t.artist(),tx,cy+1,max,6.2f,HudPanelStyle.muted(alpha));
    }

    private static void drawFaded(Font font,String text,float x,float y,float max,float size,int color) {
        if(max<=0 || text.isEmpty()) return;
        if(font.getWidth(text,size)<=max) {
            font.draw(text,x,y,size,color);
            return;
        }
        FontPipeline.beginTextFade(x,x+max,Math.min(10f,max),0,1);
        try { font.draw(text,x,y,size,color); }
        finally { FontPipeline.endTextFade(); }
    }

    private void activity(float x,float cy,int alpha,long now,boolean playing) {
        if(alpha <= 0) return;
        for(int i=0;i<4;i++) {
            float target = playing ? (float)(.5+.5*Math.sin(now/170_000_000d+i*1.6)) : 0;
            float h = 3+7*target;
            Render2D.rect(x+i*3.4f,cy-h*.5f,2,h,HudPanelStyle.accent(alpha),1);
        }
    }

    private void expandedSpectrum(float x,float cy,float w,int alpha,long now,float dt,boolean playing) {
        float gap = w/12f;
        float t = (float)((now%60_000_000_000L)/1e9);
        for(int i=0;i<spectrum.length;i++) {
            float envelope = (float)(.45+.55*Math.sin(Math.PI*(i+.5)/12));
            float signal = (float)(.5+.23*Math.sin(t*7.1+i*.83)+.17*Math.sin(t*11.3-i*1.41)+.10*Math.sin(t*3.2+i*.45));
            float goal = playing ? Math.clamp(signal*envelope,0,1) : 0;
            spectrum[i] = Motion.approach(spectrum[i],goal,dt,goal>spectrum[i]?18:8);
            float h = 2+20*spectrum[i];
            float bw = Math.min(2.2f,gap*.62f);
            Render2D.rect(x+i*gap+(gap-bw)*.5f,cy-h*.5f,bw,h,HudPanelStyle.alpha(playerAccent,opacity(alpha,.65f+.35f*spectrum[i])),bw*.5f);
        }
    }

    private float controlSpacing() { return Math.min(43,islandWidth*.22f); }

    private void controls(float left,int alpha,MediaSession.Track t) {
        if(alpha <= 0) return;
        float seekY=TOP+43, sx=left+10, sw=Math.max(0,islandWidth-20);
        Render2D.rect(sx,seekY,sw,2.5f,HudPanelStyle.track(alpha),1.25f);
        if(sw*progress>0) Render2D.rect(sx,seekY,sw*progress,2.5f,HudPanelStyle.alpha(playerAccent,alpha),1.25f);
        String elapsed = format(t.elapsed()), duration = t.duration()>0?format(t.duration()):"--:--";
        Fonts.REGULAR.draw(elapsed,sx,seekY+5,6,HudPanelStyle.muted(alpha));
        Fonts.REGULAR.draw(duration,sx+sw-Fonts.REGULAR.getWidth(duration,6),seekY+5,6,HudPanelStyle.muted(alpha));
        float center = left+islandWidth*.5f, cy=TOP+65, spacing=controlSpacing();
        SvgIcons.draw("island-previous",center-spacing-6,cy-6,12,HudPanelStyle.text(opacity(alpha,t.previous()?1:.35f)));
        float mix = Math.clamp(pauseIconMix,0f,1f);
        int controlAlpha = opacity(alpha,t.toggle()?1:.35f);
        float playSize = lerp(14f,11.5f,mix);
        float pauseSize = lerp(11.5f,14f,mix);
        if (mix < .999f) SvgIcons.draw("island-play",center-playSize*.5f,cy-playSize*.5f,playSize,HudPanelStyle.text(opacity(controlAlpha,1f-mix)));
        if (mix > .001f) SvgIcons.draw("island-pause",center-pauseSize*.5f,cy-pauseSize*.5f,pauseSize,HudPanelStyle.text(opacity(controlAlpha,mix)));
        SvgIcons.draw("island-next",center+spacing-6,cy-6,12,HudPanelStyle.text(opacity(alpha,t.next()?1:.35f)));
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0 || !(mc.currentScreen instanceof ChatScreen) || mx<x || mx>x+width || my<y || my>y+height || current==null) return false;
        if(expanded && expansion>.94f) {
            float center=x+islandWidth*.5f;
            if(my>=TOP+58 && my<=TOP+74) {
                if(Math.abs(mx-(center-controlSpacing()))<=10 && current.previous()) media.command("previous");
                else if(Math.abs(mx-center)<=10 && current.toggle()) media.command("toggle");
                else if(Math.abs(mx-(center+controlSpacing()))<=10 && current.next()) media.command("next");
                return true;
            }
            if(my>=TOP+39 && my<=TOP+49 && current.seek() && current.duration()>0) {
                double f=Math.clamp((mx-(x+10))/Math.max(1,islandWidth-20),0,1);
                media.seek(Math.round(current.duration()*f));
                return true;
            }
        }
        expanded=!expanded;
        return true;
    }

    private static float fraction(MediaSession.Track t) { return t.duration()>0?Math.clamp((float)t.elapsed()/t.duration(),0,1):0; }
    private static String format(long ms) { long s=Math.max(0,ms/1000); return String.format(Locale.ROOT,"%d:%02d",s/60,s%60); }
    private static int opacity(int alpha,float p) { return Math.round(alpha*Math.clamp(p,0,1)); }
    private static float lerp(float a,float b,float t) { return a+(b-a)*t; }

    private final class Art {
        private final Identifier[] ids = new Identifier[4];
        private final boolean[] registered = new boolean[4];
        private int[] pixels;
        private float reveal = 1;
        private int palette = 0xff9277bd;
        private Art(String name) {
            for(int i=0;i<ids.length;i++) ids[i]=Identifier.of("mind","dynamic/island/"+name+"_"+i);
        }
        private void advance(float dt) { reveal=Math.min(1,reveal+dt/.32f); }
        private void update(MediaSession.Track track) {
            int[] next=track==null?null:track.art();
            if(next==pixels || (next!=null && java.util.Arrays.equals(next,pixels))) return;
            clear();
            if(next==null || next.length!=96*96) return;
            try {
                upload(0,next);
                upload(1,blurPixels(next,3));
                upload(2,blurPixels(next,8));
                palette = artworkAccent(next);
                upload(3,ambientPixels(next));
                pixels=next;
                reveal=0;
            } catch(RuntimeException e) {
                clear();
                org.slf4j.LoggerFactory.getLogger("mind/MediaArtwork").warn("Artwork texture registration failed",e);
            }
        }
        private void clear() {
            for(int i=0;i<ids.length;i++) if(registered[i]) {
                mc.getTextureManager().destroyTexture(ids[i]);
                registered[i]=false;
            }
            pixels=null;
            reveal=1;
        }
        private void upload(int index,int[] data) {
            NativeImage image=new NativeImage(96,96,false);
            NativeImageBackedTexture texture=null;
            try {
                for(int yy=0;yy<96;yy++) for(int xx=0;xx<96;xx++) image.setColorArgb(xx,yy,data[yy*96+xx]);
                texture=new NativeImageBackedTexture(() -> "Mind album art",image);
                mc.getTextureManager().registerTexture(ids[index],texture);
                registered[index]=true;
                texture.upload();
            } catch(RuntimeException e) {
                if(!registered[index]) {
                    if(texture!=null) texture.close(); else image.close();
                }
                throw e;
            }
        }
        private void draw(float x,float y,float size,int alpha,float blur) {
            if(!registered[0]) {
                placeholder(x,y,size,alpha);
                return;
            }
            float r=Motion.ease(reveal);
            if(r<1) placeholder(x,y,size,opacity(alpha,1-r));
            int a=opacity(alpha,r);
            float level=Math.clamp(Math.max(blur,1-r)*2,0,2);
            int low=(int)level, high=Math.min(2,low+1);
            float blend=level-low;
            if(a<=0) return;
            float total=a/255f;
            float upper=total*blend;
            int lowerAlpha=Math.round(255*total*(1-blend)/Math.max(.0001f,1-upper));
            texture(low,x,y,size,lowerAlpha);
            if(high!=low) texture(high,x,y,size,Math.round(255*upper));
        }
        private void ambient(float x,float y,float w,float h,float radius,int alpha,long now) {
            if(!registered[3] || alpha<=0) return;
            int color = HudPanelStyle.alpha(0xffffffff,opacity(alpha,Motion.ease(reveal)));
            float r = Math.min(radius,Math.min(w,h)*.5f);
            double time = now / 1_000_000_000.0;
            float span = .68f + .06f*(float)Math.sin(time*.43);
            float room = (1-span)*.5f;
            float u = room*(1+.92f*(float)Math.sin(time*.61));
            float v = room*(1+.92f*(float)Math.cos(time*.47+.8));
            Initialization.getInstance().getManager().getRenderCore().getTexturePipeline().drawTexture(ids[3],x,y,w,h,u,v,u+span,v+span,
                    new int[]{color,color,color,color},new float[]{r,r,r,r},1);
        }
        private void placeholder(float x,float y,float size,int alpha) {
            if(alpha<=0) return;
            Render2D.rect(x,y,size,size,HudPanelStyle.track(alpha),size*.5f);
            SvgIcons.draw("island-music",x+size*.25f,y+size*.25f,size*.5f,HudPanelStyle.accent(alpha));
        }
        private void texture(int index,float x,float y,float size,int alpha) {
            if(alpha<=0 || !registered[index]) return;
            int color=HudPanelStyle.alpha(0xffffffff,alpha);
            Initialization.getInstance().getManager().getRenderCore().getTexturePipeline().drawTexture(ids[index],x,y,size,size,0,0,1,1,
                    new int[]{color,color,color,color},new float[]{size*.5f,size*.5f,size*.5f,size*.5f},1);
        }
    }

    private static int artworkAccent(int[] source) {
        double r=0,g=0,b=0,total=0;
        for(int i=0;i<source.length;i+=7) {
            int c=source[i], cr=(c>>>16)&255,cg=(c>>>8)&255,cb=c&255;
            int hi=Math.max(cr,Math.max(cg,cb)),lo=Math.min(cr,Math.min(cg,cb));
            double weight=(c>>>24)/255.0*(hi-lo+5)*Math.min(1,hi/100.0);
            r+=cr*weight;g+=cg*weight;b+=cb*weight;total+=weight;
        }
        if(total<1) return HudPanelStyle.accent(255);
        float[] hsv=java.awt.Color.RGBtoHSB((int)(r/total),(int)(g/total),(int)(b/total),null);
        if(hsv[1]<.12f) return HudPanelStyle.accent(255);
        return java.awt.Color.HSBtoRGB(hsv[0],Math.clamp(hsv[1],.28f,.65f),.86f);
    }

    private static int[] ambientPixels(int[] source) {
        int[] pixels=blurPixels(source,20);
        for(int y=0;y<96;y++) for(int x=0;x<96;x++) {
            int i=y*96+x,c=pixels[i];
            float u=x/95f,v=y/95f;
            float a=(float)Math.exp(-((u-.83f)*(u-.83f)*3+(v-.15f)*(v-.15f)*4));
            float b=(float)Math.exp(-((u-.15f)*(u-.15f)*5+(v-.9f)*(v-.9f)*5));
            int opacity=Math.round((c>>>24)*Math.min(.33f,.08f+.19f*a+.12f*b));
            pixels[i]=(opacity<<24)|(c&0xffffff);
        }
        return pixels;
    }

    private static int[] blurPixels(int[] source,int radius) {
        int[] a=source.clone(), b=new int[a.length];
        for(int pass=0;pass<2;pass++) {
            blurPass(a,b,radius,true);
            blurPass(b,a,radius,false);
        }
        return a;
    }

    private static void blurPass(int[] source,int[] dest,int radius,boolean horizontal) {
        int count=radius*2+1;
        for(int y=0;y<96;y++) for(int x=0;x<96;x++) {
            int a=0,r=0,g=0,b=0;
            for(int k=-radius;k<=radius;k++) {
                int xx=horizontal?Math.clamp(x+k,0,95):x;
                int yy=horizontal?y:Math.clamp(y+k,0,95);
                int c=source[yy*96+xx];
                a+=c>>>24; r+=(c>>>16)&255; g+=(c>>>8)&255; b+=c&255;
            }
            dest[y*96+x]=(a/count)<<24 | (r/count)<<16 | (g/count)<<8 | b/count;
        }
    }
}
