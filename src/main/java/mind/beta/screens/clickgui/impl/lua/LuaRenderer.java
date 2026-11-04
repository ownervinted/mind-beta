package mind.beta.screens.clickgui.impl.lua;

import net.minecraft.client.gui.DrawContext;
import mind.beta.screens.clickgui.impl.module.render.ScrollbarComponent;

import mind.beta.Initialization;
import mind.beta.scripting.LuaModule;
import mind.beta.scripting.LuaScript;
import mind.beta.scripting.ScriptManager;
import mind.beta.scripting.extensions.LuaExtensionRegistry;
import mind.beta.screens.clickgui.impl.collection.TabPanel;
import mind.beta.screens.clickgui.impl.collection.TabPanel.Frame;
import mind.beta.util.render.theme.ThemeColors;
import mind.beta.util.render.shader.Scissor;
import mind.beta.util.render.pipeline.BlurPipeline;
import mind.beta.util.render.font.Fonts;
import mind.beta.util.render.Render2D;

import java.util.HashSet;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.MinecraftClient;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

public final class LuaRenderer {
    private static final float LIST_TOP = 40f;
    private static final float LIST_HEIGHT = 164f;
    private static final float ROW_HEIGHT = 56f;
    private static final float ROW_STEP = 63f;
    private static final BlurPipeline POPUP_BLUR = new BlurPipeline();
    private static final float POPUP_WIDTH = 142f;
    private static final float ACTION_PILL_WIDTH = 110f;
    private static final float POPUP_HEIGHT = 25f;
    private final TabPanel panel = new TabPanel();
    private final ScrollbarComponent listScrollbar = new ScrollbarComponent();
    private final ScrollbarComponent editorVerticalScrollbar = new ScrollbarComponent();
    private final ScrollbarComponent editorHorizontalScrollbar = new ScrollbarComponent();
    private String popupScript;
    private String paintedPopupScript;
    private float popupAnimation;
    private float popupAnchorX;
    private float popupAnchorY;
    private float scroll;
    private float targetScroll;
    private boolean active;
    private String editorFile;
    private final StringBuilder editorText = new StringBuilder();
    private int caret;
    private int firstLine;
    private float smoothFirstLine;
    private float editorAppearance;
    private float horizontalScroll;
    private float smoothHorizontalScroll;
    private boolean draggingEditorScrollbar;
    private float scrollbarGrabOffset;
    private boolean draggingHorizontalScrollbar;
    private float horizontalGrabOffset;
    private float verticalThumbHover, horizontalThumbHover;
    private float deleteExpansion;
    private float popupContentAlpha = 1f;
    private final float[] editorButtonHover = new float[3];
    private final float[] editorButtonPress = new float[3];
    private float statusTransition = 1f;
    private String paintedStatus = "Saved";
    private String targetStatus = "Saved";
    private long editorFrameNanos;
    private float editorFrameDelta = .016f;
    private int selectionAnchor = -1;
    private boolean selectingMouse;
    private final Deque<EditorSnapshot> undo = new ArrayDeque<>();
    private final Deque<EditorSnapshot> redo = new ArrayDeque<>();
    private record EditorSnapshot(String text, int caret, int anchor) {}
    private static final Pattern LUA_TOKENS = Pattern.compile("--.*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|\\b(?:local|function|end|if|then|else|elseif|for|while|do|return|break|repeat|until|in|and|or|not|nil|true|false)\\b|\\b\\d+(?:\\.\\d+)?\\b");
    public boolean isEditing() { return editorFile != null || deleteConfirm || createMode || editorAppearance > 0.01f; }

    private boolean editorDirty;
    private boolean createMode;
    private boolean deleteConfirm;
    private String createName = "";
    private boolean createFocus;
    private float createX, createY, createW, createH;
    private float createAnimation;
    private String editorError = "";
    private String notice = "";
    private boolean noticeError;
    private long noticeUntil;

    public void reset(boolean active) {
        this.active = active;
        panel.reset(active);
        popupScript = null;
        paintedPopupScript = null;
        popupAnimation = 0f;
        editorFile = null;
        createMode = false;
        deleteConfirm = false;
        deleteExpansion = 0f;
    }

    public void onOpened() {
        reset(true);
    }

    public void onSelected() {
        setSelected(true);
    }

    public void setSelected(boolean active) {
        this.active = active;
        panel.setActive(active);
        if (!active) { popupScript = null; editorFile = null; createMode = false; deleteConfirm = false; }
    }

    public void render(DrawContext context, float bgX, float bgY, float mouseX, float mouseY,
                       float delta, float alphaMultiplier) {
        Frame f = panel.frame(bgX, bgY, alphaMultiplier);
        if (f.alpha() <= 0.001f) {
            return;
        }
        ScriptManager manager = getManager();
        List<String> files = manager == null ? List.of() : manager.getDiscoveredScripts();
        double mx = f.localX(mouseX);
        double my = f.localY(mouseY);
        f.bold("Lua scripts", 2f, 4f, 11f, f.color(235, 243, 255, 248));
        String count = manager == null ? "Scripts unavailable"
                : manager.getActiveScriptCount() + " active / " + files.size() + " scripts";
        f.regular(count, 3f, 23f, 6.5f, f.color(165, 186, 218, 220));
        panel.button(f, "reload-all", "Reload", 116f, 4f, 54f, 21f,
                TabPanel.inside(mx, my, 116f, 4f, 54f, 21f), manager != null, false);
        panel.button(f, "folder", "Folder", 176f, 4f, 52f, 21f,
                TabPanel.inside(mx, my, 176f, 4f, 52f, 21f), manager != null, false);
        panel.button(f, "create", "+ Create", 234f, 4f, 56f, 21f,
                TabPanel.inside(mx, my, 234f, 4f, 56f, 21f), manager != null, false);
        clampScroll(files.size());
        float maximum = Math.max(0f, contentHeight(files.size()) - LIST_HEIGHT);
        scroll = Math.max(0f, Math.min(maximum, panel.animate("scroll", targetScroll, scroll, 20f)));
        Scissor.enable(f.x(), f.y() + LIST_TOP * f.scale(), 292f * f.scale(), LIST_HEIGHT * f.scale(), 2f);
        try {
            panel.retainItems(new HashSet<>(files));
            int visible = 0;
            for (int i = 0; i < files.size(); i++) {
                String name = files.get(i);
                float rowY = panel.animate("row-y:" + name, i * ROW_STEP, i * ROW_STEP, 24f);
                float y = LIST_TOP + rowY - scroll;
                if (y + ROW_HEIGHT < LIST_TOP || y > LIST_TOP + LIST_HEIGHT) {
                    continue;
                }
                float entry = panel.entry(name, visible++);
                renderRow(manager, name, f.shift(0f, 7f * (1f - entry)).opacity(entry),
                        y, mx, my - 7f * (1f - entry));
            }
        } finally {
            Scissor.disable();
        }
        listScrollbar.render(f.x() + 287f * f.scale(), f.y() + (LIST_TOP + 3f) * f.scale(),
                (LIST_HEIGHT - 6f) * f.scale(), (LIST_HEIGHT - 6f) * f.scale(),
                Math.max(LIST_HEIGHT - 6f, contentHeight(files.size()) - 6f) * f.scale(),
                -scroll * f.scale(), (float) mouseX, (float) mouseY, f.alpha());
        popupAnimation = panel.animate("lua-popup", popupScript == null ? 0f : 1f, popupAnimation, 38f);
        deleteExpansion += ((deleteConfirm ? 1f : 0f) - deleteExpansion) * .24f;
        if (popupAnimation > 0.005f) {
            if (popupScript != null) paintedPopupScript = popupScript;
            renderPopup(f, mouseX, mouseY);
        } else if (popupScript == null) {
            paintedPopupScript = null;
        }
        createAnimation = panel.animate("lua-create", createMode ? 1f : 0f, createAnimation, 38f);
        float targetEditor = editorFile != null ? 1f : 0f;
        editorAppearance += (targetEditor - editorAppearance) * (1f - (float) Math.exp(-Math.max(.1f, delta) * .48f));
        if (Math.abs(editorAppearance - targetEditor) < .002f) editorAppearance = targetEditor;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (editorAppearance > .01f) renderEditorOverlay(context, f);
        if (createMode || createAnimation > 0.005f) renderCreatePopup(f);
    }

    private void renderRow(ScriptManager manager, String name, Frame f, float y, double mx, double my) {
        LuaScript script = manager.getScript(name);
        boolean loaded = script != null;
        boolean enabled = loaded && script.isEnabled();
        boolean inList = my >= LIST_TOP && my <= LIST_TOP + LIST_HEIGHT;
        float hover = panel.hover("row:" + name, inList && TabPanel.inside(mx, my, 2f, y, 284f, ROW_HEIGHT));
        float toggle = panel.animate("toggle:" + name, enabled ? 1f : 0f, enabled ? 1f : 0f, 22f);
        float available = panel.animate("loaded:" + name, loaded ? 1f : 0f, loaded ? 1f : 0f, 22f);
        if (ThemeColors.isLight()) {
            int opacity = Math.min(255, Math.round((229f + 17f * hover) * f.alpha()));
            f.rect(2f, y, 284f, ROW_HEIGHT, (opacity << 24) | 0xFFFFFF, 6f);
        } else {
            f.rect(2f, y, 284f, ROW_HEIGHT, f.color(16, 32, 55, 70f + 32f * hover), 6f);
        }
        String title = name.toLowerCase(java.util.Locale.ROOT).endsWith(".lua")
                ? name.substring(0, name.length() - 4) : name;
        int titleColor = ThemeColors.isLight() ? 0xFF263044 : f.color(237, 244, 255, 250);
        int secondary = ThemeColors.isLight() ? 0xFF697588 : f.color(171, 191, 221, 225);
        f.bold(TabPanel.trim(title, 189f, 8f), 10f, y + 8f, 8f, titleColor);
        String description = loaded ? details(script) : loadError(manager, name);
        f.regular(TabPanel.trim(description, 233f, 6.4f), 10f, y + 23f, 6.4f,
                loaded ? secondary : f.color(226, 111, 111, 230));
        f.regular(TabPanel.trim("scripts/" + name, 227f, 6f), 10f, y + 39f, 6f, secondary);
        float switchHover = panel.hover("switch:" + name,
                loaded && inList && TabPanel.inside(mx, my, 233f, y + 15f, 24f, 20f));
        renderSwitch(f, 235f, y + 20f, toggle, available, switchHover);
        float dotsHover = panel.hover("details:" + name,
                inList && TabPanel.inside(mx, my, 264f, y + 15f, 16f, 20f));
        for (int i = 0; i < 3; i++) {
            f.rect(271f, y + 20f + i * 4f, 1.7f, 1.7f,
                    ThemeColors.isLight() ? ((Math.round(155f + dotsHover * 85f) << 24) | 0x586A83)
                            : f.color(191, 213, 243, 170f + dotsHover * 70f), 0.85f);
        }
    }

    private Frame popupFrame(Frame base) {
        float width = ACTION_PILL_WIDTH + (POPUP_WIDTH - ACTION_PILL_WIDTH) * deleteExpansion;
        float height = POPUP_HEIGHT + (54f - POPUP_HEIGHT) * deleteExpansion;
        float scale = base.scale() * .90f * Math.max(.001f, popupAnimation);
        float originX = base.x() + popupAnchorX * base.scale();
        float originY = base.y() + popupAnchorY * base.scale();
        float minX = base.x() + 3f * base.scale();
        float minY = base.y() + 3f * base.scale();
        float maxX = base.x() + 289f * base.scale() - width * scale;
        float maxY = base.y() + 201f * base.scale() - height * scale;
        return new Frame(Math.max(minX, Math.min(maxX, originX)),
                Math.max(minY, Math.min(maxY, originY)), scale, base.alpha());
    }

    private void renderPopup(Frame base, float mouseX, float mouseY) {
        Frame f = popupFrame(base);
        float width = ACTION_PILL_WIDTH + (POPUP_WIDTH - ACTION_PILL_WIDTH) * deleteExpansion;
        float height = POPUP_HEIGHT + (54f - POPUP_HEIGHT) * deleteExpansion;
        drawBlur(f.x(), f.y(), width * f.scale(), height * f.scale(), 6f * f.scale(), f.alpha());
        double mx = f.localX(mouseX), my = f.localY(mouseY);
        float target = deleteConfirm ? 0f : 1f;
        popupContentAlpha += (target - popupContentAlpha) * .24f;
        int primary = ThemeColors.isLight() ? 0xFF202736 : f.color(236, 241, 255, 245);
        int muted = ThemeColors.isLight() ? 0xFF5F6879 : f.color(170, 187, 210, 220);
        if (popupContentAlpha > .02f) {
            for (int i = 0; i < 2; i++) {
                float bx = 5f + i * 53f;
                float hover = panel.hover("lua-action:" + i, popupScript != null && !deleteConfirm
                        && TabPanel.inside(mx, my, bx, 4f, 47f, 17f));
                float pressed = panel.pressAmount("lua-action:" + i);
                f.rect(bx, 4f + pressed * .5f, 47f, 17f,
                        fadeColor(ThemeColors.isLight() ? 0xE8E8E6E6 : f.color(46, 93, 155, 45f + hover * 45f), popupContentAlpha), 4f);
                String title = i == 0 ? "Edit" : "Delete";
                f.text(title, bx + (47f - Fonts.MEDIUM.getWidth(title, 8f)) / 2f,
                        8.5f + pressed * .5f, 8f, fadeColor(primary, popupContentAlpha));
            }
        }
        float confirmAlpha = Math.max(0f, Math.min(1f, (deleteExpansion - .18f) / .82f));
        if (confirmAlpha > .01f) {
            f.bold("Delete script?", 9f, 5f, 8.5f, fadeColor(primary, confirmAlpha));
            f.regular(TabPanel.trim(paintedPopupScript == null ? "" : paintedPopupScript, 124f, 8f),
                    9f, 18f, 8f, fadeColor(muted, confirmAlpha));
            for (int i = 0; i < 2; i++) {
                float bx = i == 0 ? 9f : 75f;
                String key = i == 0 ? "lua-delete-cancel" : "lua-delete-confirm";
                float hover = panel.hover(key, deleteConfirm && TabPanel.inside(mx, my, bx, 34f, 58f, 15f));
                float pressed = panel.pressAmount(key);
                int bg = i == 1 ? (ThemeColors.isLight() ? 0xFFEFDBDB : f.color(178, 42, 52, 140f + 65f * hover))
                        : (ThemeColors.isLight() ? 0xFFE8E8E6 : f.color(46, 93, 155, 45f + hover * 45f));
                f.rect(bx, 34f + pressed * .5f, 58f, 15f, fadeColor(bg, confirmAlpha), 4f);
                String label = i == 0 ? "Cancel" : "Delete";
                int text = i == 1 ? (ThemeColors.isLight() ? 0xFFBA3039 : 0xFFFFE0E2) : primary;
                f.text(label, bx + (58f - Fonts.MEDIUM.getWidth(label, 8f)) / 2f,
                        37.5f + pressed * .5f, 8f, fadeColor(text, confirmAlpha));
            }
        }
    }

    private void drawBlur(float x, float y, float w, float h, float radius, float alpha) {
        int accent = ThemeColors.selected().accent();
        int r = (accent >>> 16) & 255, g = (accent >>> 8) & 255, b = accent & 255;
        int color = ThemeColors.isLight()
                ? (Math.round(226f * alpha) << 24) | 0xF0F0EF
                : (Math.round(189f * alpha) << 24) | ((r * 19 / 100) << 16)
                | ((g * 19 / 100) << 8) | (b * 19 / 100);
        POPUP_BLUR.drawBlur(x, y, w, h, Math.max(0.01f, 11f * alpha),
                new float[]{radius, radius, radius, radius}, color);
    }

    private float editorX, editorY, editorW, editorH;
    private double lastMouseX, lastMouseY;

    private void renderCreatePopup(Frame base) {
        float scale = base.scale() * .90f * Math.max(.001f, createAnimation);
        createW = 142f * scale;
        createH = 68f * scale;
        float originX = base.x() + 160f * base.scale();
        float originY = base.y() + 32f * base.scale();
        createX = Math.max(base.x() + 3f * base.scale(),
                Math.min(base.x() + 289f * base.scale() - createW, originX));
        createY = Math.max(base.y() + 3f * base.scale(),
                Math.min(base.y() + 201f * base.scale() - createH, originY));
        drawBlur(createX, createY, createW, createH, 6f * scale, base.alpha());
        if (!createMode) return;
        float unit = scale;
        boolean light = ThemeColors.isLight();
        int primary = light ? 0xFF242424 : 0xFFF0F4FF;
        int muted = light ? 0xFF686868 : 0xFFADBBD2;
        Fonts.BOLD.draw("New script", createX + 9f * unit, createY + 7f * unit, 8.5f * unit, primary);
        Fonts.MEDIUM.draw("Name", createX + 9f * unit, createY + 22f * unit, 6.5f * unit, muted);
        Render2D.rect(createX + 9f * unit, createY + 31f * unit, 124f * unit, 17f * unit,
                light ? 0xAAFFFFFF : 0x88040D1A, 3f * unit);
        Fonts.MEDIUM.draw(createName + (createFocus ? "|" : ""), createX + 15f * unit,
                createY + 35f * unit, 7f * unit, primary);
        Render2D.rect(createX + 9f * unit, createY + 52f * unit, 124f * unit, 12f * unit,
                light ? 0x2B777777 : 0x33477BAE, 3f * unit);
        String action = "Create";
        Fonts.MEDIUM.draw(action, createX + (142f - Fonts.MEDIUM.getWidth(action, 7f)) * .5f * unit,
                createY + 54f * unit, 7f * unit, primary);
        if (!editorError.isBlank()) {
            Fonts.MEDIUM.draw(editorError, createX + 9f * unit, createY + 70f * unit, 6f * unit, 0xFFFF7575);
        }
    }

    private int syntaxColor(String token, boolean light) {
        if (token.startsWith("--")) return light ? 0xFF63846E : 0xFF76A884;
        if (token.startsWith("\"") || token.startsWith("'")) return light ? 0xFF9A6840 : 0xFFD9A979;
        if (Character.isDigit(token.charAt(0))) return light ? 0xFF9362A8 : 0xFFC69BDF;
        return light ? 0xFF2C69B6 : 0xFF83B4F0;
    }

    private void drawSyntaxLine(String line, float x, float y, boolean light, int plain, float alpha) {
        Matcher matcher = LUA_TOKENS.matcher(line);
        int last = 0;
        float px = x;
        while (matcher.find()) {
            if (matcher.start() > last) {
                String part = line.substring(last, matcher.start());
                Fonts.MEDIUM.draw(part, px, y, 7f, plain);
                px += Fonts.MEDIUM.getWidth(part, 7f);
            }
            String token = matcher.group();
            Fonts.MEDIUM.draw(token, px, y, 7f, fadeColor(syntaxColor(token, light), alpha));
            px += Fonts.MEDIUM.getWidth(token, 7f);
            last = matcher.end();
        }
        if (last < line.length()) Fonts.MEDIUM.draw(line.substring(last), px, y, 7f, plain);
    }

    private int[] caretLineColumn(int position) {
        int line = 0, col = 0;
        for (int i = 0; i < Math.min(position, editorText.length()); i++) {
            if (editorText.charAt(i) == '\n') { line++; col = 0; } else col++;
        }
        return new int[]{line, col};
    }

    private int lineStart(int line) {
        int pos = 0;
        for (int i = 0; i < line && pos < editorText.length(); i++) {
            int next = editorText.indexOf("\n", pos);
            if (next < 0) return editorText.length();
            pos = next + 1;
        }
        return pos;
    }

    private int editorDisplayLines() { return Math.max(1, (int)((editorH - 87f) / 10f)); }
    private int editorMaxLine() { return Math.max(0, editorText.toString().split("\n", -1).length - editorDisplayLines()); }
    private void revealCaret() {
        int line = caretLineColumn(caret)[0];
        if (line < firstLine) firstLine = line;
        if (line >= firstLine + editorDisplayLines()) firstLine = line - editorDisplayLines() + 1;
        firstLine = Math.max(0, Math.min(editorMaxLine(), firstLine));
        String[] lines = editorText.toString().split("\n", -1);
        int[] lc = caretLineColumn(caret);
        float x = Fonts.MEDIUM.getWidth(lines[Math.min(lc[0], lines.length - 1)].substring(0,
                Math.min(lc[1], lines[Math.min(lc[0], lines.length - 1)].length())), 7f);
        float viewport = Math.max(30f, editorW - 55f);
        if (x < horizontalScroll + 5f) horizontalScroll = Math.max(0f, x - 8f);
        if (x > horizontalScroll + viewport - 8f) horizontalScroll = Math.max(0f, x - viewport + 14f);
    }

    private void renderEditorOverlay(DrawContext context, Frame base) {
        float guiScale = base.scale();
        float guiX = base.x() - 98f * guiScale;
        float guiY = base.y() - 38f * guiScale;
        editorX = guiX + 7f * guiScale;
        editorY = guiY + 7f * guiScale;
        editorW = 386f * guiScale;
        editorH = 236f * guiScale;
        float a = editorAppearance;
        long now = System.nanoTime();
        editorFrameDelta = editorFrameNanos == 0 ? .016f : Math.min(.05f, (now - editorFrameNanos) / 1_000_000_000f);
        editorFrameNanos = now;
        for (int i = 0; i < editorButtonPress.length; i++) editorButtonPress[i] = Math.max(0f, editorButtonPress[i] - editorFrameDelta * 5f);
        drawBlur(guiX, guiY, 400f * guiScale, 250f * guiScale, 7f * guiScale, a);
        if (a < .08f) return;
        boolean light = ThemeColors.isLight();
        int main = fadeColor(light ? 0xFF282B34 : 0xFFE5E9F1, a);
        int muted = fadeColor(light ? 0xFF717781 : 0xFF91A0B5, a);
        String header = deleteConfirm ? "Delete Lua Script?" : editorFile == null ? "Lua editor" : editorFile;
        Fonts.BOLD.draw(header, editorX + 8f, editorY + 5f, 9f, main);
        drawEditorButton("Close", editorX + editorW - 38f, editorY + 1f, 36f, 17f, false);
        if (deleteConfirm) {
            Fonts.MEDIUM.draw("Delete " + popupScript + " permanently?", editorX + 8f, editorY + 38f, 8f, muted);
            drawEditorButton("Cancel", editorX + 8f, editorY + 61f, 64f, 20f, false);
            drawEditorButton("Delete", editorX + 80f, editorY + 61f, 64f, 20f, true);
            return;
        }
        Fonts.MEDIUM.draw("Ctrl+S Save  |  Ctrl+A Select  |  Ctrl+Z Undo  |  Ctrl+Y Redo", editorX + 8f,
                editorY + 22f, 6f, muted);
        float codeX = editorX + 8f, codeY = editorY + 36f;
        float codeW = editorW - 16f, codeH = editorH - 80f;
        String[] lines = editorText.toString().split("\n", -1);
        int displayLines = Math.max(1, (int)((codeH - 7f) / 10f));
        firstLine = Math.max(0, Math.min(firstLine, Math.max(0, lines.length - displayLines)));
        smoothFirstLine += (firstLine - smoothFirstLine) * .23f;
        if (Math.abs(smoothFirstLine - firstLine) < .003f) smoothFirstLine = firstLine;
        smoothHorizontalScroll += (horizontalScroll - smoothHorizontalScroll) *
                (1f - (float) Math.exp(-editorFrameDelta * 18f));
        float textClipW = codeW - 10f;
        float textStartX = codeX + 26f;
        Scissor.enable(textStartX, codeY, Math.max(1f, textClipW - 26f), codeH, 2f);
        int from = Math.max(0, (int)Math.floor(smoothFirstLine));
        int to = Math.min(lines.length, from + displayLines + 2);
        int selectionStart = selectionAnchor < 0 ? caret : Math.min(selectionAnchor, caret);
        int selectionEnd = selectionAnchor < 0 ? caret : Math.max(selectionAnchor, caret);
        for (int i = from; i < to; i++) {
            float yy = codeY + 3f + (i - smoothFirstLine) * 10f;

            int start = lineStart(i), end = start + lines[i].length();
            int lo = Math.max(start, selectionStart), hi = Math.min(end, selectionEnd);
            if (selectionEnd > end && selectionStart <= end) hi = end + 1;
            if (lo < hi) {
                float selX = codeX + 26f - smoothHorizontalScroll + Fonts.MEDIUM.getWidth(lines[i].substring(0, Math.min(lines[i].length(), lo - start)), 7f);
                float selW = Fonts.MEDIUM.getWidth(lines[i].substring(Math.min(lines[i].length(), lo - start), Math.min(lines[i].length(), hi - start)), 7f);
                if (hi > end) selW += 4f;
                Render2D.rect(selX, yy - 1f, Math.max(2f, selW), 9f,
                        light ? 0x665A92CD : 0x77558CC2, 1f);
            }
            drawSyntaxLine(lines[i], codeX + 26f - smoothHorizontalScroll, yy, light, main, a);
        }
        int[] lc = caretLineColumn(caret);
        if (lc[0] >= smoothFirstLine - 1 && lc[0] < smoothFirstLine + displayLines + 1) {
            String prefix = lines[lc[0]].substring(0, Math.min(lc[1], lines[lc[0]].length()));
            float cx = codeX + 26f - smoothHorizontalScroll + Fonts.MEDIUM.getWidth(prefix, 7f);
            float cy = codeY + 2f + (lc[0] - smoothFirstLine) * 10f;
            if ((System.currentTimeMillis() / 500L) % 2L == 0) Render2D.rect(cx, cy, .75f, 8f, main, 0f);
        }
        Scissor.disable();
        Scissor.enable(codeX, codeY, 25f, codeH, 2f);
        for (int i = from; i < to; i++) {
            float yy = codeY + 3f + (i - smoothFirstLine) * 10f;
            Fonts.MEDIUM.draw(Integer.toString(i + 1), codeX + 2f, yy, 6f, muted);
        }
        Scissor.disable();
        editorVerticalScrollbar.render(codeX + codeW - 6f, codeY,
                codeH, codeH, codeH + editorMaxLine() * 10f,
                (double) (-smoothFirstLine * 10f), (float) lastMouseX, (float) lastMouseY, a);
        float trackX = codeX + 26f;
        float trackW = Math.max(20f, codeW - 38f);
        float trackY = codeY + codeH + 3f;
        float longest = 0f;
        for (String line : lines) longest = Math.max(longest, Fonts.MEDIUM.getWidth(line, 7f));
        float maxHorizontal = Math.max(0f, longest - trackW + 12f);
        horizontalScroll = Math.max(0f, Math.min(maxHorizontal, horizontalScroll));
        smoothHorizontalScroll = Math.max(0f, Math.min(maxHorizontal, smoothHorizontalScroll));
        editorHorizontalScrollbar.renderHorizontal(trackX, trackY, trackW,
                trackW, trackW + maxHorizontal, (double) -smoothHorizontalScroll,
                (float) lastMouseX, (float) lastMouseY, a);
        String nextStatus = editorError.isEmpty() ? (editorDirty ? "Unsaved changes" : "Saved") : editorError;
        if (!nextStatus.equals(targetStatus)) { targetStatus = nextStatus; statusTransition = 0f; }
        statusTransition = Math.min(1f, statusTransition + editorFrameDelta * 5f);
        if (statusTransition < .5f) {
            Fonts.MEDIUM.draw(paintedStatus, editorX + 8f, editorY + editorH - 22f, 6.5f,
                    fadeColor(muted, 1f - statusTransition * 2f));
        } else {
            paintedStatus = targetStatus;
            Fonts.MEDIUM.draw(paintedStatus, editorX + 8f, editorY + editorH - 22f, 6.5f,
                    fadeColor(editorError.isEmpty() ? muted : 0xFFE66A6A, (statusTransition - .5f) * 2f));
        }
        drawEditorButton("Reload", editorX + editorW - 147f, editorY + editorH - 30f, 66f, 22f, false);
        drawEditorButton("Save", editorX + editorW - 73f, editorY + editorH - 30f, 66f, 22f, false);
    }

    private int fadeColor(int color, float amount) {
        int alpha = (color >>> 24) & 255;
        return (Math.max(0, Math.min(255, Math.round(alpha * amount))) << 24) | (color & 0xFFFFFF);
    }

    private void drawEditorButton(String title, float x, float y, float w, float h, boolean danger) {
        boolean light = ThemeColors.isLight();
        int index = title.equals("Close") ? 0 : title.equals("Reload") ? 1 : title.equals("Save") ? 2 : -1;
        float hover = lastMouseX >= x && lastMouseX <= x + w && lastMouseY >= y && lastMouseY <= y + h ? 1f : 0f;
        float press = 0f;
        if (index >= 0) {
            editorButtonHover[index] += (hover - editorButtonHover[index]) *
                    (1f - (float) Math.exp(-editorFrameDelta * 15f));
            hover = editorButtonHover[index];
            press = editorButtonPress[index];
        }
        float lift = .6f * press;
        Render2D.rect(x, y + lift, w, h, fadeColor(danger ? 0xBEBD313B :
                light ? 0x55A6A6A6 : 0x66476B96, editorAppearance), 4f);
        if (hover > .001f || press > .001f) Render2D.rect(x, y + lift, w, h,
                fadeColor(light ? 0x3C777777 : 0x5579A7D7,
                        editorAppearance * Math.min(1f, hover * .75f + press * .65f)), 4f);
        int color = danger ? 0xFFFFFFFF : (light ? 0xFF292929 : 0xFFE3EEFF);
        Fonts.MEDIUM.draw(title, x + (w - Fonts.MEDIUM.getWidth(title, 7f)) / 2f,
                y + (h - 7f) / 2f + lift, 7f, fadeColor(color, editorAppearance));
    }

    private void renderSwitch(Frame f, float x, float y, float value, float available, float hover) {
        float opacity = 0.3f + 0.7f * available;
        if (ThemeColors.isLight()) {
            f.rect(x, y, 22f, 11f, ThemeColors.switchTrack(value, hover,
                    Math.round((205f + 50f * value) * opacity * f.alpha())), 5.5f);
            f.rect(x + 1.3f + 11f * value, y + 1.3f, 8.4f, 8.4f,
                    ThemeColors.switchKnob(value, Math.round(255f * opacity * f.alpha())), 4.2f);
            return;
        }
        int accent = ThemeColors.selected().accent();
        int r = (accent >> 16) & 255, g = (accent >> 8) & 255, b = accent & 255;
        f.rect(x, y, 22f, 11f,
                f.color(Math.round(9f + (r - 9f) * value), Math.round(25f + (g - 25f) * value),
                        Math.round(44f + (b - 44f) * value), (125f + 75f * value) * opacity), 5.5f);
        f.rect(x + 1.3f + 11f * value, y + 1.3f, 8.4f, 8.4f,
                f.color(210, 225, 244, (190f + 55f * value) * opacity), 4.2f);
    }

    private String details(LuaScript script) {
        Set<String> categories = new LinkedHashSet<>();
        String description = "";
        for (LuaModule module : script.getModules()) {
            categories.add(module.getCategory().getReadableName());
            if (description.isBlank() && module.getDescription() != null && !module.getDescription().isBlank()) {
                description = module.getDescription();
            }
        }
        LuaExtensionRegistry registry = LuaExtensionRegistry.getInstance();
        List<String> rotations = registry.auraRotationNamesFor(script);
        List<String> resolvers = registry.maceResolverNamesFor(script);
        if (!rotations.isEmpty()) {
            categories.add("Aura: " + String.join(", ", rotations));
        }
        if (!resolvers.isEmpty()) {
            categories.add("Mace: " + String.join(", ", resolvers));
        }
        String types = categories.isEmpty() ? "Script plugin" : String.join(" / ", categories);
        return description.isBlank() ? types : types + " · " + description;
    }

    private String loadError(ScriptManager manager, String name) {
        for (String error : manager.getErrors()) {
            if (error.startsWith(name + ":")) {
                return error.substring(name.length() + 1).trim();
            }
        }
        return "Reload to try again";
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, float bgX, float bgY) {
        if (!active) return false;
        if (editorFile != null) return handleEditorClick(mouseX, mouseY, button);
        if (editorAppearance > .01f) return true;
        if (createMode) {
            if (button != 0) return true;
            if (TabPanel.inside(mouseX, mouseY, createX + 9f * createW / 142f,
                    createY + 52f * createH / 68f, 124f * createW / 142f, 12f * createH / 68f)) createScript();
            else if (TabPanel.inside(mouseX, mouseY, createX + 9f * createW / 142f,
                    createY + 31f * createH / 68f, 124f * createW / 142f, 17f * createH / 68f)) createFocus = true;
            else createMode = false;
            return true;
        }
        Frame f = panel.snapshot(bgX, bgY, 1f);
        double mx = f.localX(mouseX);
        double my = f.localY(mouseY);
        if (!panel.isActive()) return false;
        if (popupScript == null && button == 0 && listScrollbar.press(mouseX, mouseY)) return true;
        if (popupScript != null) {
            Frame popup = popupFrame(f);
            if (deleteConfirm) {
                if (button == 0 && deleteExpansion > .85f) {
                    double px = popup.localX(mouseX), py = popup.localY(mouseY);
                    if (TabPanel.inside(px, py, 9f, 34f, 58f, 15f)) { deleteConfirm = false; panel.press("lua-delete-cancel"); }
                    else if (TabPanel.inside(px, py, 75f, 34f, 58f, 15f)) {
                        panel.press("lua-delete-confirm");
                        Path path = scriptPath(popupScript);
                        if (path != null) {
                            try { Files.deleteIfExists(path); ScriptManager manager = getManager(); if (manager != null) manager.reload(); }
                            catch (IOException e) { editorError = e.getMessage(); }
                        }
                        deleteConfirm = false;
                        popupScript = null;
                    }
                }
                return true;
            }
            if (button == 0 && popupAnimation > .5f) {
                double px = popup.localX(mouseX), py = popup.localY(mouseY);
                if (TabPanel.inside(px, py, 5f, 4f, 47f, 17f)) { panel.press("lua-action:0"); openEditor(popupScript); }
                else if (TabPanel.inside(px, py, 58f, 4f, 47f, 17f)) { panel.press("lua-action:1"); deleteConfirm = true; }
            }
            if (!deleteConfirm) popupScript = null;
            return true;
        }
        if (!TabPanel.inside(mx, my, 0f, 0f, 292f, 204f)) return false;
        if (button != 0) return true;
        ScriptManager manager = getManager();
        if (manager == null) {
            return true;
        }
        if (TabPanel.inside(mx, my, 116f, 4f, 54f, 21f)) {
            panel.press("reload-all");
            manager.reload();
            targetScroll = 0f;
            showNotice("Scripts reloaded", false);
            return true;
        }
        if (TabPanel.inside(mx, my, 176f, 4f, 52f, 21f)) {
            panel.press("folder");
            if (!manager.openScriptsDirectory()) {
                showNotice("Could not open scripts folder", true);
            }
            return true;
        }
        if (TabPanel.inside(mx, my, 234f, 4f, 56f, 21f)) {
            createMode = true;
            createFocus = true;
            createName = "";
            editorError = "";
            return true;
        }
        if (!TabPanel.inside(mx, my, 0f, LIST_TOP, 292f, LIST_HEIGHT)) {
            return true;
        }
        List<String> files = manager.getDiscoveredScripts();
        for (int i = 0; i < files.size(); i++) {
            String name = files.get(i);
            float entry = panel.entryValue(name);
            float y = LIST_TOP + panel.value("row-y:" + name, i * ROW_STEP)
                    - scroll + 7f * (1f - entry);
            if (entry < 0.15f) {
                continue;
            }
            if (TabPanel.inside(mx, my, 264f, y + 15f, 16f, 20f)) {
                popupScript = name;
                popupAnchorX = (float) mx;
                popupAnchorY = (float) my;
                panel.press("details:" + name);
                return true;
            }
            if (TabPanel.inside(mx, my, 233f, y + 15f, 24f, 20f)) {
                LuaScript script = manager.getScript(name);
                if (script != null) {
                    panel.press("switch:" + name);
                    manager.toggleScript(script);
                }
                return true;
            }
        }
        return true;
    }

    public void mouseReleased() {
        selectingMouse = false;
        draggingEditorScrollbar = false;
        draggingHorizontalScrollbar = false;
        listScrollbar.release();
        editorVerticalScrollbar.release();
        editorHorizontalScrollbar.release();
        panel.release();
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double vertical, float bgX, float bgY) {
        if (editorFile != null) {
            if (mouseX >= editorX && mouseX <= editorX + editorW && mouseY >= editorY) {
                firstLine = Math.max(0, Math.min(editorMaxLine(), firstLine + (vertical < 0 ? 3 : -3)));
                return true;
            }
        }
        if (!active || popupScript != null || editorFile != null || createMode || deleteConfirm) {
            return false;
        }
        Frame f = panel.snapshot(bgX, bgY, 1f);
        if (!panel.isActive() || !TabPanel.inside(f.localX(mouseX), f.localY(mouseY), 0f, LIST_TOP, 292f, LIST_HEIGHT)) {
            return false;
        }
        ScriptManager manager = getManager();
        if (manager != null) {
            targetScroll -= (float) vertical * 31f;
            clampScroll(manager.getDiscoveredScripts().size());
            panel.scrolled();
        }
        return true;
    }

    public boolean mouseDragged(double mx, double my) {
        if (editorHorizontalScrollbar.isDragging()) {
            double value = editorHorizontalScrollbar.dragHorizontal(mx);
            if (!Double.isNaN(value)) horizontalScroll = (float)-value;
            return true;
        }
        if (editorVerticalScrollbar.isDragging()) {
            double value = editorVerticalScrollbar.drag(my);
            if (!Double.isNaN(value)) firstLine = Math.max(0, Math.min(editorMaxLine(), Math.round((float)-value / 10f)));
            return true;
        }
        if (listScrollbar.isDragging()) {
            double value = listScrollbar.drag(my);
            if (!Double.isNaN(value)) {
                ScriptManager manager = getManager();
                if (manager != null) targetScroll = Math.max(0f, Math.min(Math.max(0f, contentHeight(manager.getDiscoveredScripts().size()) - LIST_HEIGHT), (float)(-value / Math.max(.001f, panel.snapshot(0f, 0f, 1f).scale()))));
            }
            return true;
        }
        if (!selectingMouse || editorFile == null) return false;
        float codeX = editorX + 8f, codeY = editorY + 36f;
        int targetLine = Math.max(0, Math.min(editorText.toString().split("\n", -1).length - 1,
                firstLine + (int)((my - codeY - 3f) / 10f)));
        int start = lineStart(targetLine), end = start;
        while (end < editorText.length() && editorText.charAt(end) != '\n') end++;
        String line = editorText.substring(start, end);
        int column = 0;
        while (column < line.length() && Fonts.MEDIUM.getWidth(line.substring(0, column + 1), 7f) < mx - codeX - 26f + smoothHorizontalScroll) column++;
        if (selectionAnchor < 0) selectionAnchor = caret;
        caret = start + column;
        revealCaret();
        return true;
    }

    private Path scriptPath(String fileName) {
        ScriptManager manager = getManager();
        if (manager == null || fileName == null || fileName.isBlank()) return null;
        Path root = manager.getScriptsDirectory().toAbsolutePath().normalize();
        Path target = root.resolve(fileName).normalize();
        return target.getParent().equals(root) && fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".lua") ? target : null;
    }

    private void openEditor(String fileName) {
        Path path = scriptPath(fileName);
        if (path == null) return;
        try {
            editorText.setLength(0);
            editorText.append(Files.readString(path, StandardCharsets.UTF_8));
            editorFile = fileName;
            caret = 0;
            firstLine = 0;
            smoothFirstLine = 0f;
            editorAppearance = 0f;
            horizontalScroll = smoothHorizontalScroll = 0f;
            draggingEditorScrollbar = false;
            draggingHorizontalScrollbar = false;
            selectionAnchor = -1;
            undo.clear(); redo.clear();
            editorDirty = false;
            editorError = "";
        } catch (IOException e) {
            editorError = e.getMessage();
        }
    }

    private void saveEditor(boolean reload) {
        Path path = scriptPath(editorFile);
        if (path == null) return;
        try {
            Files.writeString(path, editorText.toString(), StandardCharsets.UTF_8);
            editorDirty = false;
            editorError = "";
            if (reload) { ScriptManager manager = getManager(); if (manager != null) manager.reloadScript(editorFile); }
        } catch (IOException e) { editorError = e.getMessage(); }
    }

    private boolean handleHorizontalScrollbarClick(double mx, double my) {
        if (editorHorizontalScrollbar.press(mx, my)) {
            mouseDragged(mx, my);
            return true;
        }
        return false;
    }

    private boolean handleEditorClick(double mx, double my, int button) {
        if (button != 0) return true;
        lastMouseX = mx; lastMouseY = my;
        if (TabPanel.inside(mx, my, editorX + editorW - 38f, editorY + 1f, 36f, 17f)) {
            editorButtonPress[0] = 1f;
            editorFile = null; createMode = false; deleteConfirm = false; popupScript = null;
            return true;
        }
        if (deleteConfirm) {
            if (TabPanel.inside(mx, my, editorX + 8f, editorY + 61f, 64f, 20f)) deleteConfirm = false;
            if (TabPanel.inside(mx, my, editorX + 80f, editorY + 61f, 64f, 20f)) {
                Path path = scriptPath(popupScript);
                if (path != null) {
                    try { Files.deleteIfExists(path); ScriptManager manager = getManager(); if (manager != null) manager.reload(); }
                    catch (IOException e) { editorError = e.getMessage(); }
                }
                deleteConfirm = false; popupScript = null;
            }
            return true;
        }
        if (editorFile != null) {
            if (TabPanel.inside(mx, my, editorX + editorW - 73f, editorY + editorH - 30f, 66f, 22f)) {
                editorButtonPress[2] = 1f; saveEditor(false);
            } else if (TabPanel.inside(mx, my, editorX + editorW - 147f, editorY + editorH - 30f, 66f, 22f)) {
                editorButtonPress[1] = 1f; saveEditor(true);
            } else if (handleHorizontalScrollbarClick(mx, my)) {
                return true;
            } else if (TabPanel.inside(mx, my, editorX + 8f, editorY + 36f, editorW - 16f, editorH - 80f)) {
                float codeX = editorX + 8f, codeY = editorY + 36f;
                float codeW = editorW - 16f, codeH = editorH - 80f;
                int linesCount = editorText.toString().split("\n", -1).length;
                int displayLines = Math.max(1, (int)((codeH - 7f) / 10f));
                if (editorVerticalScrollbar.press(mx, my)) {
                    mouseDragged(mx, my);
                    return true;
                }
                int clickedLine = Math.max(0, firstLine + (int)((my - editorY - 39f) / 10f));
                String[] lines = editorText.toString().split("\n", -1);
                int position = 0;
                for (int i = 0; i < Math.min(clickedLine, lines.length); i++) position += lines[i].length() + 1;
                if (clickedLine < lines.length) {
                    int col = 0;
                    while (col < lines[clickedLine].length() && Fonts.MEDIUM.getWidth(lines[clickedLine].substring(0, col + 1), 7f) < mx - editorX - 34f + smoothHorizontalScroll) col++;
                    caret = Math.min(editorText.length(), position + col);
                    selectionAnchor = -1;
                    selectingMouse = true;
                }
            }
        }
        return true;
    }

    private void createScript() {
        String name = createName.trim();
        if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".lua")) name += ".lua";
        if (!name.matches("[A-Za-z0-9_ .-]+\\.lua") || name.equals(".lua")) { editorError = "Invalid script name"; return; }
        Path path = scriptPath(name);
        if (path == null || Files.exists(path)) { editorError = "Script already exists"; return; }
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, "-- " + name + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            ScriptManager manager = getManager(); if (manager != null) manager.reload();
            createMode = false;
            openEditor(name);
        } catch (IOException e) { editorError = e.getMessage(); }
    }

    private void snapshotEdit() {
        undo.push(new EditorSnapshot(editorText.toString(), caret, selectionAnchor));
        while (undo.size() > 100) undo.removeLast();
        redo.clear();
    }
    private void restore(EditorSnapshot state) {
        editorText.setLength(0); editorText.append(state.text());
        caret = Math.min(state.caret(), editorText.length());
        selectionAnchor = state.anchor();
        editorDirty = true;
        revealCaret();
    }
    private void undoEdit(boolean reverse) {
        Deque<EditorSnapshot> source = reverse ? redo : undo;
        Deque<EditorSnapshot> target = reverse ? undo : redo;
        if (source.isEmpty()) return;
        target.push(new EditorSnapshot(editorText.toString(), caret, selectionAnchor));
        restore(source.pop());
    }
    private boolean hasSelection() { return selectionAnchor >= 0 && selectionAnchor != caret; }
    private String selectedText() {
        return hasSelection() ? editorText.substring(Math.min(selectionAnchor, caret), Math.max(selectionAnchor, caret)) : "";
    }
    private void deleteSelection() {
        if (!hasSelection()) return;
        int from = Math.min(selectionAnchor, caret), to = Math.max(selectionAnchor, caret);
        editorText.delete(from, to); caret = from; selectionAnchor = -1;
    }
    private void insertEditor(String text) {
        snapshotEdit(); deleteSelection();
        editorText.insert(caret, text); caret += text.length(); editorDirty = true;
        revealCaret();
    }
    private void moveCaret(int next, boolean shift) {
        if (shift && selectionAnchor < 0) selectionAnchor = caret;
        if (!shift) selectionAnchor = -1;
        caret = Math.max(0, Math.min(editorText.length(), next));
        revealCaret();
    }
    public boolean keyPressed(int key, int modifiers) {
        if (!active || (editorFile == null && !createMode && !deleteConfirm)) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) { editorFile = null; createMode = false; deleteConfirm = false; popupScript = null; return true; }
        if (deleteConfirm) return true;
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        if (createMode) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !createName.isEmpty()) createName = createName.substring(0, createName.length() - 1);
            if (key == GLFW.GLFW_KEY_ENTER) createScript();
            return true;
        }
        if (ctrl) {
            long window = MinecraftClient.getInstance().getWindow().getHandle();
            if (key == GLFW.GLFW_KEY_A) { selectionAnchor = 0; caret = editorText.length(); revealCaret(); return true; }
            if (key == GLFW.GLFW_KEY_C) { if (hasSelection()) GLFW.glfwSetClipboardString(window, selectedText()); return true; }
            if (key == GLFW.GLFW_KEY_X) {
                if (hasSelection()) { GLFW.glfwSetClipboardString(window, selectedText()); snapshotEdit(); deleteSelection(); editorDirty = true; }
                return true;
            }
            if (key == GLFW.GLFW_KEY_V) {
                String clip = GLFW.glfwGetClipboardString(window);
                if (clip != null) insertEditor(clip.replace("\r\n", "\n").replace('\r', '\n'));
                return true;
            }
            if (key == GLFW.GLFW_KEY_S) { saveEditor(false); return true; }
            if (key == GLFW.GLFW_KEY_Z) { undoEdit(shift); return true; }
            if (key == GLFW.GLFW_KEY_Y) { undoEdit(true); return true; }
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (hasSelection() || caret > 0) { snapshotEdit(); if (hasSelection()) deleteSelection(); else editorText.deleteCharAt(--caret); editorDirty = true; }
        } else if (key == GLFW.GLFW_KEY_DELETE) {
            if (hasSelection() || caret < editorText.length()) { snapshotEdit(); if (hasSelection()) deleteSelection(); else editorText.deleteCharAt(caret); editorDirty = true; }
        } else if (key == GLFW.GLFW_KEY_LEFT) moveCaret(caret - 1, shift);
        else if (key == GLFW.GLFW_KEY_RIGHT) moveCaret(caret + 1, shift);
        else if (key == GLFW.GLFW_KEY_HOME) moveCaret(lineStart(caretLineColumn(caret)[0]), shift);
        else if (key == GLFW.GLFW_KEY_END) {
            int pos = caret; while (pos < editorText.length() && editorText.charAt(pos) != '\n') pos++;
            moveCaret(pos, shift);
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) insertEditor("\n");
        else if (key == GLFW.GLFW_KEY_TAB) insertEditor("    ");
        else if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            int[] lc = caretLineColumn(caret);
            int newLine = Math.max(0, Math.min(editorText.toString().split("\n", -1).length - 1,
                    lc[0] + (key == GLFW.GLFW_KEY_UP ? -1 : 1)));
            int start = lineStart(newLine), end = start;
            while (end < editorText.length() && editorText.charAt(end) != '\n') end++;
            moveCaret(Math.min(start + lc[1], end), shift);
        }
        revealCaret();
        return true;
    }

    public boolean charTyped(char c, int modifiers) {
        if (!active || (editorFile == null && !createMode && !deleteConfirm)) return false;
        if (deleteConfirm) return true;
        if (c >= 32 && c != 127) {
            if (createMode) { if (createName.length() < 64 && "\\/:*?\"<>|".indexOf(c) < 0) createName += c; }
            else if ((modifiers & GLFW.GLFW_MOD_CONTROL) == 0) insertEditor(Character.toString(c));
        }
        return true;
    }

    private float contentHeight(int count) {
        return Math.max(0f, count * ROW_STEP - (ROW_STEP - ROW_HEIGHT));
    }

    private void clampScroll(int count) {
        float max = Math.max(0f, contentHeight(count) - LIST_HEIGHT);
        targetScroll = Math.max(0f, Math.min(max, targetScroll));
    }

    private void showNotice(String text, boolean error) {
        notice = text;
        noticeError = error;
        noticeUntil = System.currentTimeMillis() + 2600;
    }

    private ScriptManager getManager() {
        Initialization instance = Initialization.getInstance();
        return instance == null || instance.getManager() == null ? null : instance.getManager().getScriptManager();
    }
}
