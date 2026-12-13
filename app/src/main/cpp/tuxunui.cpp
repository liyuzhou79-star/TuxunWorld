// TuxunWorld native UI (original code).
//
// The in-game HUD and the main menu are drawn and hit-tested here in C++
// with OpenGL ES 3.0: pixel-bevel buttons, joystick, isometric textured
// hotbar cubes and the menu panel. Chinese text comes from a label atlas
// texture that the Kotlin side pre-renders (see NativeUi.kt); block faces
// sample the same procedural texture atlas as the 3D world. Kotlin keeps
// the Activity, lifecycle, files and saves, and falls back to its own HUD
// if this library cannot load.
#include <GLES3/gl3.h>
#include <jni.h>
#include <cmath>
#include <cstdint>
#include <map>
#include <vector>

namespace {

struct Vertex {
    float x, y, u, v, r, g, b, a;
};

struct Color {
    float r, g, b, a;
};

Color argb(uint32_t c, float alphaScale = 1.0f) {
    return {((c >> 16) & 0xFF) / 255.0f, ((c >> 8) & 0xFF) / 255.0f,
            (c & 0xFF) / 255.0f, ((c >> 24) & 0xFF) / 255.0f * alphaScale};
}

int gWidth = 0;
int gHeight = 0;
float gDensity = 2.0f;
GLuint gProgram = 0;
GLint gSizeLoc = -1;
GLint gTexLoc = -1;
GLuint gAtlasTex = 0;
GLuint gLabelTex = 0;

std::vector<Vertex> gAtlasBatch;
std::vector<Vertex> gLabelBatch;

float dp(float v) { return v * gDensity; }

// ---- batch primitives ------------------------------------------------------

void pushTri(std::vector<Vertex> &batch, float x1, float y1, float u1, float v1,
             float x2, float y2, float u2, float v2,
             float x3, float y3, float u3, float v3, Color c) {
    batch.push_back({x1, y1, u1, v1, c.r, c.g, c.b, c.a});
    batch.push_back({x2, y2, u2, v2, c.r, c.g, c.b, c.a});
    batch.push_back({x3, y3, u3, v3, c.r, c.g, c.b, c.a});
}

// Quad with corners in order top-left, top-right, bottom-right, bottom-left
// (any parallelogram works; UVs follow the same order).
void quad(std::vector<Vertex> &batch,
          float x1, float y1, float x2, float y2,
          float x3, float y3, float x4, float y4,
          float u0, float v0, float u1, float v1, Color c) {
    pushTri(batch, x1, y1, u0, v0, x2, y2, u1, v0, x3, y3, u1, v1, c);
    pushTri(batch, x1, y1, u0, v0, x3, y3, u1, v1, x4, y4, u0, v1, c);
}

void rect(float x, float y, float w, float h, Color c) {
    quad(gAtlasBatch, x, y, x + w, y, x + w, y + h, x, y + h,
         -1.0f, -1.0f, -1.0f, -1.0f, c);
}

void frame(float x, float y, float w, float h, float t, Color c) {
    rect(x, y, w, t, c);
    rect(x, y + h - t, w, t, c);
    rect(x, y, t, h, c);
    rect(x + w - t, y, t, h, c);
}

// Thick line segment as a quad.
void seg(float x1, float y1, float x2, float y2, float w, Color c) {
    float dx = x2 - x1, dy = y2 - y1;
    float len = std::sqrt(dx * dx + dy * dy);
    if (len < 0.001f) return;
    float nx = -dy / len * w * 0.5f, ny = dx / len * w * 0.5f;
    quad(gAtlasBatch, x1 + nx, y1 + ny, x2 + nx, y2 + ny,
         x2 - nx, y2 - ny, x1 - nx, y1 - ny,
         -1.0f, -1.0f, -1.0f, -1.0f, c);
}

void circle(float cx, float cy, float r, Color c, int steps = 40) {
    for (int i = 0; i < steps; i++) {
        float a1 = i * 6.2831853f / steps;
        float a2 = (i + 1) * 6.2831853f / steps;
        pushTri(gAtlasBatch, cx, cy, -1, -1,
                cx + std::cos(a1) * r, cy + std::sin(a1) * r, -1, -1,
                cx + std::cos(a2) * r, cy + std::sin(a2) * r, -1, -1, c);
    }
}

void ring(float cx, float cy, float r, float t, Color c, int steps = 40) {
    for (int i = 0; i < steps; i++) {
        float a1 = i * 6.2831853f / steps;
        float a2 = (i + 1) * 6.2831853f / steps;
        float c1 = std::cos(a1), s1 = std::sin(a1);
        float c2 = std::cos(a2), s2 = std::sin(a2);
        quad(gAtlasBatch,
             cx + c1 * (r - t), cy + s1 * (r - t),
             cx + c2 * (r - t), cy + s2 * (r - t),
             cx + c2 * r, cy + s2 * r,
             cx + c1 * r, cy + s1 * r,
             -1, -1, -1, -1, c);
    }
}

// Pixel-bevel panel: fill, light top edge, dark bottom edge, outline.
void bevel(float x, float y, float w, float h, Color fill, bool pressed) {
    float off = pressed ? dp(2) : 0.0f;
    rect(x + dp(2), y + dp(3), w, h, argb(0x66000000));
    rect(x, y + off, w, h, fill);
    float t = dp(3);
    rect(x, y + off, w, t, argb(pressed ? 0x22000000 : 0x55FFFFFF));
    rect(x, y + off + h - t, w, t, argb(0x55000000));
    rect(x, y + off, t, h, argb(0x33FFFFFF));
    rect(x + w - t, y + off, t, h, argb(0x44000000));
    frame(x, y + off, w, h, dp(1.5f), argb(0xAA0A1620));
}

// ---- label atlas -----------------------------------------------------------
// Grid shared with NativeUi.kt: 6 columns, cell 256x96 in a 1536x960 atlas.
constexpr int kLabelCols = 6;
constexpr float kLabelCellW = 256.0f / 1536.0f;
constexpr float kLabelCellH = 96.0f / 960.0f;

void label(int index, float cx, float cy, float heightPx, Color tint) {
    int col = index % kLabelCols;
    int row = index / kLabelCols;
    float u0 = col * kLabelCellW, v0 = row * kLabelCellH;
    float u1 = u0 + kLabelCellW, v1 = v0 + kLabelCellH;
    float w = heightPx * (256.0f / 96.0f);
    float x = cx - w * 0.5f, y = cy - heightPx * 0.5f;
    quad(gLabelBatch, x, y, x + w, y, x + w, y + heightPx, x, y + heightPx,
         u0, v0, u1, v1, tint);
}

// Label indices (must match NativeUi.LABELS).
enum Label {
    L_JUMP = 0, L_DOWN, L_DIG, L_PLACE, L_FLY, L_PAUSE, L_BAG, L_CRAFT,
    L_SPRINT, L_INFINITY,
    L_BLOCK_BASE = 10,          // block id 1..18 -> 10..27
    L_STICK = 28, L_WOOD_PICK, L_STONE_PICK, L_WOOD_AXE, L_STONE_AXE,
    L_TITLE, L_SUBTITLE, L_CONTINUE, L_SAVES, L_NEW_WORLD, L_SETTINGS,
    L_HELP, L_ABOUT, L_VERSION,
    L_DIGIT_BASE = 42,          // 0..9
    L_FLY_ON = 52, L_CRAFT_FULL, L_BAG_FULL, L_PAUSE_FULL
};

int itemLabel(int item) {
    if (item >= 1 && item <= 18) return L_BLOCK_BASE + item - 1;
    switch (item) {
        case 101: return L_STICK;
        case 102: return L_WOOD_PICK;
        case 103: return L_STONE_PICK;
        case 104: return L_WOOD_AXE;
        case 105: return L_STONE_AXE;
        default: return L_STICK;
    }
}

// ---- block tiles -----------------------------------------------------------
// Same tile numbers as Textures.kt (8x4 atlas).
int tileTop(int block) {
    switch (block) {
        case 1: return 0;   // grass top
        case 5: return 6;   // log rings
        default: break;
    }
    return -1;
}

int tileSide(int block) {
    switch (block) {
        case 1: return 1;   // grass side
        case 2: return 2;
        case 3: return 3;
        case 4: return 4;
        case 5: return 5;   // bark
        case 6: return 7;
        case 7: return 8;
        case 8: return 9;
        case 9: return 10;
        case 10: return 11;
        case 11: return 12;
        case 12: return 13;
        case 13: return 14;
        case 14: return 15;
        case 15: return 16;
        case 16: return 17;
        case 17: return 18;
        case 18: return 19;
        default: return 3;
    }
}

void tileUv(int tile, float &u0, float &v0, float &u1, float &v1) {
    int col = tile % 8, row = tile / 8;
    float insetU = 0.5f / 256.0f, insetV = 0.5f / 128.0f;
    u0 = col / 8.0f + insetU;
    u1 = (col + 1) / 8.0f - insetU;
    v0 = row / 4.0f + insetV;
    v1 = (row + 1) / 4.0f - insetV;
}

// Isometric cube: top face unshaded, left 0.72, right 0.88, dark outline.
void drawCube(float cx, float cy, float s, int item, float alpha) {
    if (item > 100) {
        // Tool / stick: bevelled square with handle and head strokes.
        uint32_t base = (item == 101) ? 0xFFB07F45
                        : (item == 102 || item == 104) ? 0xFFC49A5C
                                                       : 0xFF8B8B92;
        float half = s * 0.36f;
        bevel(cx - half, cy - half, half * 2, half * 2, argb(base, alpha), false);
        Color dark = argb(0xFF4A3220, alpha);
        seg(cx - half * 0.55f, cy + half * 0.6f, cx + half * 0.35f,
            cy - half * 0.35f, dp(4), dark);
        if (item == 102 || item == 103) {
            seg(cx - half * 0.5f, cy - half * 0.55f, cx + half * 0.6f,
                cy - half * 0.2f, dp(5), argb(0xFFE8E8EC, alpha));
        } else if (item == 104 || item == 105) {
            seg(cx + half * 0.1f, cy - half * 0.65f, cx + half * 0.65f,
                cy - half * 0.1f, dp(6), argb(0xFFE8E8EC, alpha));
        }
        return;
    }
    int top = tileTop(item);
    if (top < 0) top = tileSide(item);
    int side = tileSide(item);
    float u0, v0, u1, v1;
    float hw = s * 0.5f, hh = s * 0.25f;
    // Top face.
    tileUv(top, u0, v0, u1, v1);
    quad(gAtlasBatch,
         cx, cy - hh * 2, cx + hw, cy - hh, cx, cy, cx - hw, cy - hh,
         u0, v0, u1, v1, {alpha, alpha, alpha, alpha});
    // Left face.
    tileUv(side, u0, v0, u1, v1);
    float ls = 0.72f * alpha;
    quad(gAtlasBatch,
         cx - hw, cy - hh, cx, cy, cx, cy + hh * 2, cx - hw, cy + hh,
         u0, v0, u1, v1, {ls, ls, ls, alpha});
    // Right face.
    float rs = 0.88f * alpha;
    quad(gAtlasBatch,
         cx, cy, cx + hw, cy - hh, cx + hw, cy + hh, cx, cy + hh * 2,
         u0, v0, u1, v1, {rs, rs, rs, alpha});
    // Outline.
    Color line = argb(0xCC0A1620, alpha);
    float t = dp(1.5f);
    seg(cx, cy - hh * 2, cx + hw, cy - hh, t, line);
    seg(cx + hw, cy - hh, cx + hw, cy + hh, t, line);
    seg(cx + hw, cy + hh, cx, cy + hh * 2, t, line);
    seg(cx, cy + hh * 2, cx - hw, cy + hh, t, line);
    seg(cx - hw, cy + hh, cx - hw, cy - hh, t, line);
    seg(cx - hw, cy - hh, cx, cy - hh * 2, t, line);
    seg(cx - hw, cy - hh, cx, cy, t, line);
    seg(cx + hw, cy - hh, cx, cy, t, line);
    seg(cx, cy, cx, cy + hh * 2, t, line);
}

// ---- layout (mirrors the Kotlin HUD) ---------------------------------------

struct RectF {
    float x, y, w, h;
    bool contains(float px, float py) const {
        return px >= x && px < x + w && py >= y && py < y + h;
    }
};

enum Role {
    ROLE_NONE = 0, ROLE_LOOK = 1, ROLE_JOYSTICK = 2, ROLE_JUMP = 3,
    ROLE_DIG = 4, ROLE_PLACE = 5, ROLE_DOWN = 6, ROLE_FLY = 7,
    ROLE_PAUSE = 8, ROLE_BAG = 9, ROLE_CRAFT = 10
};

float gJoyScale = 1.0f;
float gJoyAlpha = 0.85f;
int gHotbarCount = 12;

float joyRadius() { return dp(72) * gJoyScale; }
float joyCenterX() { return dp(20) + joyRadius(); }
float joyCenterY() { return gHeight - dp(76) - joyRadius(); }

RectF buttonRect(int role) {
    float w = (float) gWidth, h = (float) gHeight;
    switch (role) {
        case ROLE_JUMP: return {w - dp(108), h - dp(168), dp(88), dp(88)};
        case ROLE_DIG: return {w - dp(196), h - dp(212), dp(78), dp(78)};
        case ROLE_PLACE: return {w - dp(206), h - dp(116), dp(78), dp(78)};
        case ROLE_DOWN: return {w - dp(96), h - dp(248), dp(64), dp(64)};
        case ROLE_CRAFT: return {w - dp(268), dp(10), dp(60), dp(60)};
        case ROLE_BAG: return {w - dp(198), dp(10), dp(60), dp(60)};
        case ROLE_FLY: return {w - dp(128), dp(10), dp(60), dp(60)};
        case ROLE_PAUSE: return {w - dp(58), dp(10), dp(50), dp(60)};
        default: return {0, 0, 0, 0};
    }
}

float hotbarSlotSize() {
    float available = gWidth * 0.62f;
    float byWidth = available / (gHotbarCount > 0 ? gHotbarCount : 1);
    return std::min(dp(50), byWidth);
}

RectF hotbarRect(int index, int selected) {
    float size = hotbarSlotSize();
    float total = size * gHotbarCount;
    float startX = (gWidth - total) * 0.5f;
    float top = gHeight - dp(10) - size * 1.18f;
    bool sel = index == selected;
    float raise = sel ? dp(7) : 0.0f;
    float grow = sel ? size * 0.07f : 0.0f;
    return {startX + index * size - grow, top - raise - grow,
            size + grow * 2, size * 1.18f + grow * 2};
}

// ---- touch state -----------------------------------------------------------

struct Pointer {
    int role = ROLE_NONE;
    float lastX = 0, lastY = 0;
};

std::map<int, Pointer> gPointers;
float gJoyX = 0, gJoyForward = 0;
float gLookDX = 0, gLookDY = 0;
int gPressedMask = 0;  // jump=1 dig=2 place=4 down=8
int gSelectedForHit = 0;

bool sprintPush() {
    float mag = std::sqrt(gJoyX * gJoyX + gJoyForward * gJoyForward);
    return mag > 0.92f && gJoyForward > 0.5f;
}

void refreshPressed() {
    gPressedMask = 0;
    for (auto &kv : gPointers) {
        switch (kv.second.role) {
            case ROLE_JUMP: gPressedMask |= 1; break;
            case ROLE_DIG: gPressedMask |= 2; break;
            case ROLE_PLACE: gPressedMask |= 4; break;
            case ROLE_DOWN: gPressedMask |= 8; break;
            default: break;
        }
    }
}

void updateJoystick(float x, float y) {
    float r = joyRadius();
    float dx = (x - joyCenterX()) / r;
    float dy = (y - joyCenterY()) / r;
    float len = std::sqrt(dx * dx + dy * dy);
    if (len > 1.0f) {
        dx /= len;
        dy /= len;
    }
    if (std::fabs(dx) < 0.12f) dx = 0;
    if (std::fabs(dy) < 0.12f) dy = 0;
    gJoyX = dx;
    gJoyForward = -dy;
}

int hitRole(float x, float y, int &hotbarIndex) {
    const int roles[] = {ROLE_JUMP, ROLE_DIG, ROLE_PLACE, ROLE_DOWN,
                         ROLE_CRAFT, ROLE_BAG, ROLE_FLY, ROLE_PAUSE};
    for (int role : roles) {
        if (buttonRect(role).contains(x, y)) return role;
    }
    for (int i = 0; i < gHotbarCount; i++) {
        if (hotbarRect(i, gSelectedForHit).contains(x, y)) {
            hotbarIndex = i;
            return 100 + i;
        }
    }
    float dx = x - joyCenterX(), dy = y - joyCenterY();
    if (std::sqrt(dx * dx + dy * dy) < joyRadius() * 1.35f) return ROLE_JOYSTICK;
    return ROLE_LOOK;
}

// ---- menu layout -----------------------------------------------------------

int gMenuPressed = -1;

struct MenuLayout {
    float panelX, panelY, panelW, panelH, scale;
    RectF buttons[6];
};

MenuLayout menuLayout() {
    MenuLayout m;
    float panelW = std::min(dp(680), gWidth - dp(32));
    float panelH = dp(352);
    m.scale = std::min(1.0f, (gHeight - dp(16)) / panelH);
    if (m.scale < 0.5f) m.scale = 0.5f;
    m.panelW = panelW * m.scale;
    m.panelH = panelH * m.scale;
    m.panelX = (gWidth - m.panelW) * 0.5f;
    m.panelY = (gHeight - m.panelH) * 0.5f;
    float btnW = dp(300) * m.scale, btnH = dp(58) * m.scale;
    float gapX = dp(16) * m.scale, gapY = dp(12) * m.scale;
    float startX = m.panelX + (m.panelW - btnW * 2 - gapX) * 0.5f;
    float startY = m.panelY + dp(118) * m.scale;
    for (int i = 0; i < 6; i++) {
        int col = i % 2, row = i / 2;
        m.buttons[i] = {startX + col * (btnW + gapX),
                        startY + row * (btnH + gapY), btnW, btnH};
    }
    return m;
}

// ---- GL plumbing -----------------------------------------------------------

const char *kVert = R"(#version 300 es
layout(location=0) in vec2 aPos;
layout(location=1) in vec2 aUv;
layout(location=2) in vec4 aColor;
uniform vec2 uSize;
out vec2 vUv;
out vec4 vColor;
void main() {
    vec2 ndc = vec2(aPos.x / uSize.x * 2.0 - 1.0,
                    1.0 - aPos.y / uSize.y * 2.0);
    gl_Position = vec4(ndc, 0.0, 1.0);
    vUv = aUv;
    vColor = aColor;
}
)";

const char *kFrag = R"(#version 300 es
precision mediump float;
uniform sampler2D uTex;
in vec2 vUv;
in vec4 vColor;
out vec4 outColor;
void main() {
    if (vUv.x < 0.0) {
        outColor = vColor;
    } else {
        vec4 tex = texture(uTex, vUv);
        outColor = vec4(tex.rgb * vColor.rgb, tex.a * vColor.a);
    }
}
)";

GLuint compileShader(GLenum type, const char *src) {
    GLuint shader = glCreateShader(type);
    glShaderSource(shader, 1, &src, nullptr);
    glCompileShader(shader);
    GLint ok = 0;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        glDeleteShader(shader);
        return 0;
    }
    return shader;
}

bool ensureProgram() {
    if (gProgram != 0) return true;
    GLuint vs = compileShader(GL_VERTEX_SHADER, kVert);
    GLuint fs = compileShader(GL_FRAGMENT_SHADER, kFrag);
    if (vs == 0 || fs == 0) return false;
    gProgram = glCreateProgram();
    glAttachShader(gProgram, vs);
    glAttachShader(gProgram, fs);
    glLinkProgram(gProgram);
    glDeleteShader(vs);
    glDeleteShader(fs);
    GLint ok = 0;
    glGetProgramiv(gProgram, GL_LINK_STATUS, &ok);
    if (!ok) {
        glDeleteProgram(gProgram);
        gProgram = 0;
        return false;
    }
    gSizeLoc = glGetUniformLocation(gProgram, "uSize");
    gTexLoc = glGetUniformLocation(gProgram, "uTex");
    return true;
}

void flushBatch(std::vector<Vertex> &batch, GLuint texture) {
    if (batch.empty()) return;
    glBindTexture(GL_TEXTURE_2D, texture);
    glEnableVertexAttribArray(0);
    glEnableVertexAttribArray(1);
    glEnableVertexAttribArray(2);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), &batch[0].x);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), &batch[0].u);
    glVertexAttribPointer(2, 4, GL_FLOAT, GL_FALSE, sizeof(Vertex), &batch[0].r);
    glDrawArrays(GL_TRIANGLES, 0, (GLsizei) batch.size());
    glDisableVertexAttribArray(0);
    glDisableVertexAttribArray(1);
    glDisableVertexAttribArray(2);
    batch.clear();
}

void beginUi() {
    gAtlasBatch.clear();
    gLabelBatch.clear();
}

void endUi() {
    if (!ensureProgram()) {
        gAtlasBatch.clear();
        gLabelBatch.clear();
        return;
    }
    glDisable(GL_DEPTH_TEST);
    glDepthMask(GL_FALSE);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glUseProgram(gProgram);
    glUniform2f(gSizeLoc, (float) gWidth, (float) gHeight);
    glUniform1i(gTexLoc, 0);
    glActiveTexture(GL_TEXTURE0);
    flushBatch(gAtlasBatch, gAtlasTex);
    flushBatch(gLabelBatch, gLabelTex);
    glUseProgram(0);
    glBindTexture(GL_TEXTURE_2D, 0);
    glDisable(GL_BLEND);
    glDepthMask(GL_TRUE);
    glEnable(GL_DEPTH_TEST);
}

// ---- HUD drawing -----------------------------------------------------------

void drawIcon(int role, float cx, float cy, float s) {
    Color white = argb(0xFFFFFFFF);
    float t = dp(5);
    switch (role) {
        case ROLE_JUMP:
            seg(cx - s * 0.3f, cy + s * 0.12f, cx, cy - s * 0.28f, t, white);
            seg(cx, cy - s * 0.28f, cx + s * 0.3f, cy + s * 0.12f, t, white);
            break;
        case ROLE_DOWN:
            seg(cx - s * 0.3f, cy - s * 0.12f, cx, cy + s * 0.28f, t, white);
            seg(cx, cy + s * 0.28f, cx + s * 0.3f, cy - s * 0.12f, t, white);
            break;
        case ROLE_DIG: {
            // Pickaxe: arc head + handle.
            for (int i = 0; i < 6; i++) {
                float a1 = 3.4f + i * 0.42f, a2 = 3.4f + (i + 1) * 0.42f;
                seg(cx + std::cos(a1) * s * 0.34f, cy - s * 0.05f + std::sin(a1) * s * 0.3f,
                    cx + std::cos(a2) * s * 0.34f, cy - s * 0.05f + std::sin(a2) * s * 0.3f,
                    t, white);
            }
            seg(cx, cy - s * 0.18f, cx + s * 0.16f, cy + s * 0.34f, t,
                argb(0xFFD8B98A));
            break;
        }
        case ROLE_PLACE: {
            float hw = s * 0.3f, hh = s * 0.15f;
            seg(cx, cy - hh * 2, cx + hw, cy - hh, dp(3.5f), white);
            seg(cx + hw, cy - hh, cx + hw, cy + hh, dp(3.5f), white);
            seg(cx + hw, cy + hh, cx, cy + hh * 2, dp(3.5f), white);
            seg(cx, cy + hh * 2, cx - hw, cy + hh, dp(3.5f), white);
            seg(cx - hw, cy + hh, cx - hw, cy - hh, dp(3.5f), white);
            seg(cx - hw, cy - hh, cx, cy - hh * 2, dp(3.5f), white);
            seg(cx - hw, cy - hh, cx, cy, dp(3.5f), white);
            seg(cx + hw, cy - hh, cx, cy, dp(3.5f), white);
            seg(cx, cy, cx, cy + hh * 2, dp(3.5f), white);
            break;
        }
        case ROLE_FLY: {
            // Two wings.
            pushTri(gAtlasBatch, cx, cy - s * 0.05f, -1, -1,
                    cx - s * 0.42f, cy - s * 0.3f, -1, -1,
                    cx - s * 0.34f, cy + s * 0.16f, -1, -1, white);
            pushTri(gAtlasBatch, cx, cy - s * 0.05f, -1, -1,
                    cx + s * 0.42f, cy - s * 0.3f, -1, -1,
                    cx + s * 0.34f, cy + s * 0.16f, -1, -1, white);
            circle(cx, cy, s * 0.09f, white, 16);
            break;
        }
        case ROLE_PAUSE:
            rect(cx - s * 0.22f, cy - s * 0.28f, s * 0.15f, s * 0.56f, white);
            rect(cx + s * 0.07f, cy - s * 0.28f, s * 0.15f, s * 0.56f, white);
            break;
        case ROLE_BAG:
            frame(cx - s * 0.26f, cy - s * 0.18f, s * 0.52f, s * 0.48f,
                  dp(4), white);
            seg(cx - s * 0.14f, cy - s * 0.18f, cx - s * 0.14f,
                cy - s * 0.34f, dp(4), white);
            seg(cx + s * 0.14f, cy - s * 0.18f, cx + s * 0.14f,
                cy - s * 0.34f, dp(4), white);
            seg(cx - s * 0.14f, cy - s * 0.34f, cx + s * 0.14f,
                cy - s * 0.34f, dp(4), white);
            break;
        case ROLE_CRAFT:
            seg(cx - s * 0.3f, cy + s * 0.32f, cx + s * 0.14f,
                cy - s * 0.12f, dp(5), argb(0xFFD8B98A));
            seg(cx - s * 0.05f, cy - s * 0.36f, cx + s * 0.36f,
                cy - s * 0.05f, dp(9), white);
            break;
        default:
            break;
    }
}

void drawButton(int role, int labelIndex, uint32_t fill, bool pressed) {
    RectF r = buttonRect(role);
    float off = pressed ? dp(2) : 0.0f;
    bevel(r.x, r.y, r.w, r.h, argb(fill), pressed);
    drawIcon(role, r.x + r.w * 0.5f, r.y + off + r.h * 0.4f,
             std::min(r.w, r.h));
    label(labelIndex, r.x + r.w * 0.5f, r.y + off + r.h * 0.82f,
          dp(17), argb(0xFFFFFFFF));
}

void drawCount(int count, bool creative, float right, float top, float size) {
    if (creative) {
        label(L_INFINITY, right - size * 0.16f, top + size * 0.16f,
              dp(18), argb(0xFFFFD54A));
        return;
    }
    // Digits right-aligned in the corner badge.
    char buf[16];
    int len = 0;
    int v = count;
    if (v == 0) buf[len++] = '0';
    char rev[16];
    int rlen = 0;
    while (v > 0) {
        rev[rlen++] = (char) ('0' + v % 10);
        v /= 10;
    }
    while (rlen > 0) buf[len++] = rev[--rlen];
    float digitH = dp(16);
    float digitW = digitH * 0.62f;
    float badgeW = digitW * len + dp(8);
    float badgeH = digitH + dp(4);
    Color badge = count == 0 ? argb(0xCC8A2A22) : argb(0xCC0A1620);
    rect(right - badgeW, top, badgeW, badgeH, badge);
    for (int i = 0; i < len; i++) {
        float cx = right - badgeW + dp(4) + digitW * (i + 0.5f);
        label(L_DIGIT_BASE + (buf[i] - '0'), cx, top + badgeH * 0.5f,
              digitH, argb(0xFFFFFFFF));
    }
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_tuxunworld_android_NativeUi_nativeVersion(JNIEnv *env, jobject) {
    return env->NewStringUTF("tuxunui-1");
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativeInit(JNIEnv *, jobject,
                                                jint atlasTex, jint labelTex) {
    gAtlasTex = (GLuint) atlasTex;
    gLabelTex = (GLuint) labelTex;
    gProgram = 0;  // GL context may be new; rebuild lazily.
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativeResize(JNIEnv *, jobject,
                                                  jint width, jint height,
                                                  jfloat density) {
    gWidth = width;
    gHeight = height;
    if (density > 0) gDensity = density;
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativeDrawHud(
        JNIEnv *env, jobject, jboolean fly, jint selected, jboolean creative,
        jfloat joyX, jfloat joyForward, jboolean sprint, jint pressedMask,
        jfloat joyScale, jfloat joyAlpha, jintArray items, jintArray counts) {
    if (gWidth == 0 || gHeight == 0) return;
    gJoyScale = joyScale;
    gJoyAlpha = joyAlpha;
    gSelectedForHit = selected;
    jsize count = env->GetArrayLength(items);
    gHotbarCount = count;
    std::vector<jint> itemVec(count), countVec(count);
    env->GetIntArrayRegion(items, 0, count, itemVec.data());
    env->GetIntArrayRegion(counts, 0, count, countVec.data());

    beginUi();

    // Joystick.
    float jr = joyRadius(), jcx = joyCenterX(), jcy = joyCenterY();
    circle(jcx, jcy, jr, argb(0xFF10222E, 0.45f * gJoyAlpha));
    ring(jcx, jcy, jr, dp(3),
         sprint ? argb(0xFFFF8A3C, gJoyAlpha) : argb(0xFFBFE3F2, 0.7f * gJoyAlpha));
    for (int i = 0; i < 4; i++) {
        float a = i * 1.5707963f;
        circle(jcx + std::cos(a) * jr * 0.82f, jcy + std::sin(a) * jr * 0.82f,
               dp(3), argb(0xFFBFE3F2, 0.8f * gJoyAlpha), 12);
    }
    float knobR = jr * 0.42f;
    float kx = jcx + joyX * jr * 0.58f;
    float ky = jcy - joyForward * jr * 0.58f;
    bevel(kx - knobR, ky - knobR, knobR * 2, knobR * 2,
          sprint ? argb(0xE6E8710C, gJoyAlpha) : argb(0xD91E3A4A, gJoyAlpha),
          false);
    if (sprint) {
        label(L_SPRINT, jcx, jcy - jr - dp(16), dp(20), argb(0xFFFFB74D));
    }

    // Action buttons.
    drawButton(ROLE_JUMP, L_JUMP, 0xCC3E8E41, (pressedMask & 1) != 0);
    drawButton(ROLE_DIG, L_DIG, 0xCC8A5A33, (pressedMask & 2) != 0);
    drawButton(ROLE_PLACE, L_PLACE, 0xCC2E6FD8, (pressedMask & 4) != 0);
    drawButton(ROLE_DOWN, L_DOWN, 0xCC1E3A4A, (pressedMask & 8) != 0);
    drawButton(ROLE_CRAFT, L_CRAFT_FULL, 0xCC2E7A6F, false);
    drawButton(ROLE_BAG, L_BAG_FULL, 0xCC8A5A33, false);
    drawButton(ROLE_FLY, fly ? L_FLY_ON : L_FLY,
               fly ? 0xE63E8E41 : 0xCC1E3A4A, false);
    drawButton(ROLE_PAUSE, L_PAUSE_FULL, 0xCC1E3A4A, false);

    // Hotbar backing + slots.
    float slot = hotbarSlotSize();
    float total = slot * count;
    float startX = (gWidth - total) * 0.5f;
    float top = gHeight - dp(10) - slot * 1.18f;
    bevel(startX - dp(6), top - dp(6), total + dp(12), slot * 1.18f + dp(12),
          argb(0x9910222E), false);
    for (int i = 0; i < count; i++) {
        RectF r = hotbarRect(i, selected);
        bool sel = i == selected;
        bevel(r.x, r.y, r.w, r.h,
              sel ? argb(0xE62E5A3E) : argb(0xB31E3A4A), false);
        if (sel) frame(r.x, r.y, r.w, r.h, dp(3), argb(0xFFFFFFFF));
        int item = itemVec[i];
        int cnt = countVec[i];
        float alpha = (!creative && cnt == 0) ? 0.35f : 1.0f;
        drawCube(r.x + r.w * 0.5f, r.y + r.h * 0.42f, slot * 0.78f,
                 item, alpha);
        label(itemLabel(item), r.x + r.w * 0.5f, r.y + r.h * 0.88f,
              dp(13), argb(0xFFFFFFFF, alpha));
        drawCount(cnt, creative, r.x + r.w - dp(2), r.y + dp(2), slot);
    }

    endUi();
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativeDrawMenu(JNIEnv *, jobject,
                                                    jboolean hasSave) {
    if (gWidth == 0 || gHeight == 0) return;
    beginUi();
    rect(0, 0, (float) gWidth, (float) gHeight, argb(0x33000000));
    MenuLayout m = menuLayout();
    bevel(m.panelX, m.panelY, m.panelW, m.panelH, argb(0xD9122433), false);
    float cx = m.panelX + m.panelW * 0.5f;
    label(L_TITLE, cx, m.panelY + dp(44) * m.scale, dp(56) * m.scale,
          argb(0xFFFFFFFF));
    label(L_SUBTITLE, cx, m.panelY + dp(88) * m.scale, dp(24) * m.scale,
          argb(0xFFBFE3F2));
    const int labels[6] = {L_CONTINUE, L_SAVES, L_NEW_WORLD,
                           L_SETTINGS, L_HELP, L_ABOUT};
    for (int i = 0; i < 6; i++) {
        RectF r = m.buttons[i];
        bool enabled = i != 0 || hasSave;
        uint32_t fill = i == 0 ? 0xE63E8E41 : 0xCC1E3A4A;
        bevel(r.x, r.y, r.w, r.h, argb(fill, enabled ? 1.0f : 0.45f),
              gMenuPressed == i);
        float off = gMenuPressed == i ? dp(2) : 0.0f;
        label(labels[i], r.x + r.w * 0.5f, r.y + off + r.h * 0.5f,
              dp(30) * m.scale, argb(0xFFFFFFFF, enabled ? 1.0f : 0.5f));
    }
    label(L_VERSION, cx, m.panelY + m.panelH - dp(18) * m.scale,
          dp(20) * m.scale, argb(0x99FFFFFF));
    endUi();
}

// action: 0=down 1=move 2=up 3=cancel-all. Returns role code on down
// (hotbar = 100+index), 0 otherwise.
JNIEXPORT jint JNICALL
Java_com_tuxunworld_android_NativeUi_nativeTouchHud(JNIEnv *, jobject,
                                                    jint action, jint pointerId,
                                                    jfloat x, jfloat y,
                                                    jint selected) {
    gSelectedForHit = selected;
    if (action == 3) {
        gPointers.clear();
        gJoyX = 0;
        gJoyForward = 0;
        refreshPressed();
        return 0;
    }
    if (action == 0) {
        int hotbarIndex = -1;
        int role = hitRole(x, y, hotbarIndex);
        Pointer p;
        p.role = role >= 100 ? ROLE_NONE : role;
        p.lastX = x;
        p.lastY = y;
        gPointers[pointerId] = p;
        if (role == ROLE_JOYSTICK) updateJoystick(x, y);
        refreshPressed();
        return role;
    }
    auto it = gPointers.find(pointerId);
    if (it == gPointers.end()) return 0;
    if (action == 1) {
        if (it->second.role == ROLE_LOOK) {
            gLookDX += x - it->second.lastX;
            gLookDY += y - it->second.lastY;
            it->second.lastX = x;
            it->second.lastY = y;
        } else if (it->second.role == ROLE_JOYSTICK) {
            updateJoystick(x, y);
        }
    } else if (action == 2) {
        if (it->second.role == ROLE_JOYSTICK) {
            gJoyX = 0;
            gJoyForward = 0;
        }
        gPointers.erase(it);
        refreshPressed();
    }
    return 0;
}

// out: [joyX, joyForward, lookDX, lookDY, pressedMask, sprint]
JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativeHudState(JNIEnv *env, jobject,
                                                    jfloatArray out) {
    jfloat values[6] = {gJoyX, gJoyForward, gLookDX, gLookDY,
                        (jfloat) gPressedMask, sprintPush() ? 1.0f : 0.0f};
    gLookDX = 0;
    gLookDY = 0;
    env->SetFloatArrayRegion(out, 0, 6, values);
}

// action: 0=down 1=move 2=up 3=cancel. Returns button index+1 on release
// inside the same button, else 0.
JNIEXPORT jint JNICALL
Java_com_tuxunworld_android_NativeUi_nativeTouchMenu(JNIEnv *, jobject,
                                                     jint action,
                                                     jfloat x, jfloat y,
                                                     jboolean hasSave) {
    MenuLayout m = menuLayout();
    if (action == 0) {
        gMenuPressed = -1;
        for (int i = 0; i < 6; i++) {
            if (m.buttons[i].contains(x, y) && (i != 0 || hasSave)) {
                gMenuPressed = i;
                break;
            }
        }
        return 0;
    }
    if (action == 2) {
        int pressed = gMenuPressed;
        gMenuPressed = -1;
        if (pressed >= 0 && m.buttons[pressed].contains(x, y)) {
            return pressed + 1;
        }
        return 0;
    }
    if (action == 3) gMenuPressed = -1;
    return 0;
}

}  // extern "C"
