// TuxunWorld native UI (original code).
//
// The in-game HUD, main menu and panels (settings, save list, inventory,
// crafting, pause) are drawn and hit-tested here in C++
// with OpenGL ES 3.0: pixel-bevel buttons, joystick, isometric textured
// hotbar cubes and the menu panel. Chinese text comes from a label atlas
// texture that the Kotlin side pre-renders (see NativeUi.kt); block faces
// sample the same procedural texture atlas as the 3D world. Kotlin keeps
// the Activity, lifecycle, files and saves, and falls back to its own HUD
// if this library cannot load.
#include <GLES3/gl3.h>
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <map>
#include <ctime>
#include <vector>

#include "panel_gesture.h"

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
float gFontScale = 1.15f;  // v1.17.0 default large
GLuint gProgram = 0;
GLint gSizeLoc = -1;
GLint gTexLoc = -1;
GLuint gAtlasTex = 0;
GLuint gLabelTex = 0;
GLuint gDynTex = 0;

std::vector<Vertex> gAtlasBatch;
std::vector<Vertex> gLabelBatch;
std::vector<Vertex> gDynBatch;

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

// Classic inventory slot (v6.117.0): Kenney UI Pack
// 2.0 (CC0) slot colours -- dark border, white frame,
// light grey face, inner line (green when selected).
// Every item cell uses this; no bevel gradient face.
void slot(float x, float y, float w, float h,
          bool selected, float alpha) {
    rect(x, y, w, h, argb(0xFF747487, alpha));
    rect(x + dp(2), y + dp(2), w - dp(4), h - dp(4),
         argb(0xFFFFFFFF, alpha));
    rect(x + dp(4), y + dp(4), w - dp(8), h - dp(8),
         argb(0xFFDADCE7, alpha));
    frame(x + dp(6), y + dp(6), w - dp(12), h - dp(12),
          dp(2), argb(selected ? 0xFF2FD792 : 0xFF9696A3,
                      alpha));
}

// ---- label atlas -----------------------------------------------------------
// Grid shared with NativeUi.kt: 6 columns, cell 256x96, 34 rows
// (199 labels since v1.65.0) in a 1536x3264 atlas.
constexpr int kLabelCols = 6;
constexpr float kLabelCellW = 256.0f / 1536.0f;
constexpr float kLabelCellH = 96.0f / 3264.0f;

void label(int index, float cx, float cy, float heightPx, Color tint) {
    heightPx *= gFontScale;
    int col = index % kLabelCols;
    int row = index / kLabelCols;
    float u0 = col * kLabelCellW, v0 = row * kLabelCellH;
    float u1 = u0 + kLabelCellW, v1 = v0 + kLabelCellH;
    float w = heightPx * (256.0f / 96.0f);
    float x = cx - w * 0.5f, y = cy - heightPx * 0.5f;
    quad(gLabelBatch, x, y, x + w, y, x + w, y + heightPx, x, y + heightPx,
         u0, v0, u1, v1, tint);
}

// Fixed label, left edge at x (cell is centre-rendered, so shift by the
// measured text width fraction stored by the Kotlin side is unavailable;
// use for short labels where centring in a known box is handled by caller).
void labelLeft(int index, float x, float cy, float heightPx, Color tint) {
    float w = heightPx * (256.0f / 96.0f);
    label(index, x + w * 0.5f, cy, heightPx, tint);
}

// Dynamic label atlas: 4 columns, cell 512x48 in a 2048x1536 atlas,
// left-aligned text; gDynWidths[i] is the used fraction of the cell.
std::vector<float> gDynWidths;

void dynText(int index, float x, float cy, float heightPx, Color tint) {
    if (index < 0) return;
    heightPx *= gFontScale;
    int col = index % 4;
    int row = index / 4;
    float frac = (index < (int) gDynWidths.size()) ? gDynWidths[index] : 1.0f;
    if (frac <= 0.0f) frac = 1.0f;
    float u0 = col * 0.25f;
    float v0 = row * (48.0f / 1536.0f);
    float u1 = u0 + 0.25f * frac;
    float v1 = v0 + 48.0f / 1536.0f;
    float w = heightPx * (512.0f / 48.0f) * frac;
    float y = cy - heightPx * 0.5f;
    quad(gDynBatch, x, y, x + w, y, x + w, y + heightPx, x, y + heightPx,
         u0, v0, u1, v1, tint);
}

float dynTextWidth(int index, float heightPx) {
    if (index < 0) return 0.0f;
    heightPx *= gFontScale;
    float frac = (index < (int) gDynWidths.size()) ? gDynWidths[index] : 1.0f;
    return heightPx * (512.0f / 48.0f) * frac;
}

void dynTextCenter(int index, float cx, float cy, float heightPx, Color tint) {
    dynText(index, cx - dynTextWidth(index, heightPx) * 0.5f, cy, heightPx, tint);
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
    L_FLY_ON = 52, L_CRAFT_FULL, L_BAG_FULL, L_PAUSE_FULL,
    // v0.7.0 panels (56..)
    L_CLOSE = 56, L_NEW_SAVE, L_RENAME, L_DELETE, L_PAUSED, L_RESPAWN,
    L_SAVE_HOME, L_VIEW_DIST, L_SENSITIVITY, L_VOLUME, L_JOY_SIZE,
    L_JOY_ALPHA, L_MUTE, L_SHOW_FPS, L_FPS_CAP, L_RENDER_SCALE,
    L_FPS_NOTE, L_MODE_SURVIVAL, L_MODE_CREATIVE, L_BAG_HINT,
    L_CRAFT_HINT, L_NOT_ENOUGH, L_ON, L_OFF,
    // v0.8.0 new blocks (80..)
    L_CACTUS = 80, L_SANDSTONE, L_ICE,
    // v0.9.0 (83..)
    L_BED = 83, L_NORTH,
    L_JUNGLE_GRASS = 85, L_BERRY_BUSH, L_BERRY, L_BERRY_BREAD,
    // v1.5.0-v1.8.0 (89..)
    L_WOOL = 89, L_STAIRS, L_SLAB, L_FENCE, L_DOOR, L_TORCH,
    L_STONE_STAIRS, L_STONE_SLAB, L_STONE_WALL, L_CHEST,
    L_FARMLAND_DRY, L_FARMLAND_WET, L_BERRY_CROP_1, L_BERRY_CROP_2,
    L_BERRY_CROP_3, L_WHEAT_CROP_1, L_WHEAT_CROP_2, L_WHEAT_CROP_3,
    L_WOOD_HOE, L_STONE_HOE, L_BERRY_SEEDS, L_WHEAT_SEEDS, L_WHEAT, L_BREAD,
    // v1.12.0 fishing + iron (113..)
    L_IRON_ORE, L_FISHING_ROD, L_RAW_FISH, L_COOKED_FISH, L_IRON_INGOT,
    L_IRON_PICK, L_IRON_AXE, L_IRON_HOE,
    // v1.13.0 tree variety (121..)
    L_LEAVES_DARK, L_LEAVES_LIGHT, L_FLOWER, L_GRASS_TUFT,
    // v1.15.0 ecology (125..)
    L_MUSHROOM_RED, L_MUSHROOM_BROWN, L_FLOWER_YELLOW, L_FLOWER_BLUE,
    L_DEAD_BUSH, L_REED,
    // v1.18.0 waterfall (131..)
    L_WATERFALL,
    // v1.19.0 enchanting (132..)
    L_ENCHANT_TABLE, L_ENCHANT,
    // v1.20.0 star-sand dimension (134..)
    L_STAR_GATE, L_STAR_SAND, L_EMBER_ROCK, L_EMBER_ORE, L_LAVA,
    L_EMBER_BLOCK, L_EMBER_CRYSTAL,
    // v1.23.0 star-glow signal blocks (141..)
    L_SIGNAL_WIRE, L_SIGNAL_LEVER, L_SIGNAL_PLATE, L_SIGNAL_LAMP,
    // v1.24.0 rainforest blocks (145..)
    L_VINE, L_RAIN_GRASS, L_BIG_LEAF, L_RAIN_FLOWER,
    L_CHERRY_LEAVES, L_BAMBOO, L_BACK,
    // v1.26.0 pistons (152..)
    L_PISTON, L_STICKY_PISTON,
    // v1.27.0 rails + minecart (154..)
    L_RAIL, L_POWERED_RAIL, L_MINECART,
    // v1.30.0 building blocks (157..)
    L_WOOL_RED, L_WOOL_BLUE, L_WOOL_YELLOW, L_WOOL_GREEN, L_ROOF_TILE,
    L_ROOF_STAIRS, L_WINDOW, L_PILLAR, L_BEAM, L_LANTERN,
    // v1.36.0 building blocks II (167..)
    L_CARPET_RED, L_CARPET_BLUE, L_FENCE_GATE, L_CHIMNEY_BRICK,
    L_GLASS_CYAN, L_GLASS_PINK,
    // v1.38.0 building blocks III (173..)
    L_BOOKSHELF, L_FRAME, L_FLOWER_POT, L_BRICK_STAIRS,
    // v1.40.0 building blocks IV (177..)
    L_TABLE, L_CHAIR, L_BENCH,
    // v1.42.0 building blocks V (180..)
    L_CABINET, L_MOSSY_WALL, L_BRICK_WALL, L_LOG_STAIRS,
    // v1.44.0 building blocks VI (184..)
    L_CARPET_YELLOW, L_CARPET_GREEN, L_CARPET_PURPLE, L_CARPET_WHITE,
    // v1.46.0 building blocks VII (188..)
    L_MOSSY_STONE_BRICK,
    // v1.47.0 building blocks VIII (189..)
    L_BLUE_PATTERN_BRICK,
    // v1.49.0 building blocks IX (190..)
    L_MAPLE_STAIRS,
    // v1.51.0 building blocks X (191..)
    L_DISPLAY_CABINET,
    // v1.53.0 building blocks XI (192..)
    L_BLUESTONE_STAIRS,
    // v1.55.0 building blocks XII (193..)
    L_CHERRY_STAIRS,
    // v1.57.0 building blocks XIII (194..)
    L_STONE_BRICK_STAIRS,
    // v1.59.0 building blocks XIV (195..)
    L_BAMBOO_STAIRS,
    // v1.61.0 building blocks XV (196..)
    L_MOSSY_STAIRS,
    // v1.63.0 building blocks XVI (197..)
    L_BLUE_PATTERN_STAIRS,
    // v1.65.0 building blocks XVII (198..)
    L_SANDSTONE_STAIRS,
    // v1.67.0 building blocks XVIII (199..)
    L_BASALT_STAIRS,
    // v1.69.0 building blocks XIX (200..)
    L_AWNING,
    // v1.71.0 building blocks XX (201..)
    L_BALUSTRADE,
    // v1.78.0 building blocks XXI (202..)
    L_ARCH_DECK
};

int itemLabel(int item) {
    if (item >= 1 && item <= 18) return L_BLOCK_BASE + item - 1;
    if (item == 19) return L_CACTUS;
    if (item == 20) return L_SANDSTONE;
    if (item == 21) return L_ICE;
    if (item == 22) return L_BED;
    if (item == 23) return L_JUNGLE_GRASS;
    if (item == 24) return L_BERRY_BUSH;
    if (item == 25) return L_WOOL;
    if (item == 26 || item == 32 || item == 33 || item == 34) return L_STAIRS;
    if (item == 27) return L_SLAB;
    if (item == 28) return L_FENCE;
    if (item >= 29 && item <= 54 && item != 31 &&
        !(item >= 35 && item <= 40)) return L_DOOR;
    if (item == 31) return L_TORCH;
    if (item >= 35 && item <= 38) return L_STONE_STAIRS;
    if (item == 39) return L_STONE_SLAB;
    if (item == 40) return L_STONE_WALL;
    if (item == 55 || item == 56) return L_CHEST;
    if (item == 58) return L_FARMLAND_DRY;
    if (item == 59) return L_FARMLAND_WET;
    if (item == 60) return L_BERRY_CROP_1;
    if (item == 61) return L_BERRY_CROP_2;
    if (item == 62) return L_BERRY_CROP_3;
    if (item == 63) return L_WHEAT_CROP_1;
    if (item == 64) return L_WHEAT_CROP_2;
    if (item == 65) return L_WHEAT_CROP_3;
    if (item == 66) return L_IRON_ORE;
    if (item == 67) return L_LEAVES_DARK;
    if (item == 68) return L_LEAVES_LIGHT;
    if (item == 69) return L_FLOWER;
    if (item == 70) return L_GRASS_TUFT;
    if (item == 71) return L_MUSHROOM_RED;
    if (item == 72) return L_MUSHROOM_BROWN;
    if (item == 73) return L_FLOWER_YELLOW;
    if (item == 74) return L_FLOWER_BLUE;
    if (item == 75) return L_DEAD_BUSH;
    if (item == 76) return L_REED;
    if (item == 85) return L_WATERFALL;
    if (item == 86) return L_ENCHANT_TABLE;
    if (item == 87 || item == 88) return L_STAR_GATE;
    if (item == 89) return L_STAR_SAND;
    if (item == 90) return L_EMBER_ROCK;
    if (item == 91) return L_EMBER_ORE;
    if (item == 92) return L_LAVA;
    if (item == 93) return L_EMBER_BLOCK;
    if (item == 94 || item == 95) return L_SIGNAL_WIRE;
    if (item == 96 || item == 97) return L_SIGNAL_LEVER;
    if (item == 98 || item == 99) return L_SIGNAL_PLATE;
    if (item == 100 || item == 101) return L_SIGNAL_LAMP;
    if (item == 122) return L_VINE;
    if (item == 123) return L_RAIN_GRASS;
    if (item == 124) return L_BIG_LEAF;
    if (item == 125) return L_RAIN_FLOWER;
    if (item == 126) return L_CHERRY_LEAVES;
    if (item == 127) return L_BAMBOO;
    if (item == 128) return L_PISTON;
    if (item == 129) return L_STICKY_PISTON;
    if (item == 130) return L_RAIL;
    if (item == 131) return L_POWERED_RAIL;
    if (item == 132) return L_MINECART;
    if (item == 133) return L_WOOL_RED;
    if (item == 134) return L_WOOL_BLUE;
    if (item == 135) return L_WOOL_YELLOW;
    if (item == 136) return L_WOOL_GREEN;
    if (item == 137) return L_ROOF_TILE;
    if (item == 138) return L_ROOF_STAIRS;
    if (item == 139) return L_WINDOW;
    if (item == 140) return L_PILLAR;
    if (item == 141) return L_BEAM;
    if (item == 142) return L_LANTERN;
    if (item == 143) return L_CARPET_RED;
    if (item == 144) return L_CARPET_BLUE;
    if (item == 145) return L_FENCE_GATE;
    if (item == 146) return L_CHIMNEY_BRICK;
    if (item == 147) return L_GLASS_CYAN;
    if (item == 148) return L_GLASS_PINK;
    if (item == 149) return L_BOOKSHELF;
    if (item == 150) return L_FRAME;
    if (item == 151) return L_FLOWER_POT;
    if (item == 152) return L_BRICK_STAIRS;
    if (item == 153) return L_TABLE;
    if (item == 154) return L_CHAIR;
    if (item == 155) return L_BENCH;
    if (item == 156) return L_CABINET;
    if (item == 157) return L_MOSSY_WALL;
    if (item == 158) return L_BRICK_WALL;
    if (item == 159) return L_LOG_STAIRS;
    if (item == 160) return L_CARPET_YELLOW;
    if (item == 161) return L_CARPET_GREEN;
    if (item == 162) return L_CARPET_PURPLE;
    if (item == 163) return L_CARPET_WHITE;
    if (item == 164) return L_MOSSY_STONE_BRICK;
    if (item == 165) return L_BLUE_PATTERN_BRICK;
    if (item == 166) return L_MAPLE_STAIRS;
    if (item == 167) return L_DISPLAY_CABINET;
    if (item == 168) return L_BLUESTONE_STAIRS;
    if (item == 169) return L_CHERRY_STAIRS;
    if (item == 170) return L_STONE_BRICK_STAIRS;
    if (item == 171) return L_BAMBOO_STAIRS;
    if (item == 172) return L_MOSSY_STAIRS;
    if (item == 173) return L_BLUE_PATTERN_STAIRS;
    if (item == 174) return L_SANDSTONE_STAIRS;
    if (item == 175) return L_BASALT_STAIRS;
    if (item == 176) return L_AWNING;
    if (item == 177) return L_BALUSTRADE;
    if (item == 178) return L_ARCH_DECK;
    // Enchanted variant ids label as their plain tool; dual
    // two-enchantment ids live above 10000 (v1.34.0).
    if (item >= 10000) item = 100 + (item - 10000) / 10000;
    else if (item >= 1000) item = 100 + (item - 1000) / 100;
    switch (item) {
        case 101: return L_STICK;
        case 102: return L_WOOD_PICK;
        case 103: return L_STONE_PICK;
        case 104: return L_WOOD_AXE;
        case 105: return L_STONE_AXE;
        case 106: return L_BERRY;
        case 107: return L_BERRY_BREAD;
        case 108: return L_WOOD_HOE;
        case 109: return L_STONE_HOE;
        case 110: return L_BERRY_SEEDS;
        case 111: return L_WHEAT_SEEDS;
        case 112: return L_WHEAT;
        case 113: return L_BREAD;
        case 114: return L_FISHING_ROD;
        case 115: return L_RAW_FISH;
        case 116: return L_COOKED_FISH;
        case 117: return L_IRON_INGOT;
        case 118: return L_IRON_PICK;
        case 119: return L_IRON_AXE;
        case 120: return L_IRON_HOE;
        case 121: return L_EMBER_CRYSTAL;
        default: return L_STICK;
    }
}

// ---- block tiles -----------------------------------------------------------
// Same tile numbers as Textures.kt (8x18 atlas).
int tileTop(int block) {
    switch (block) {
        case 1: return 0;   // grass top
        case 5: return 6;   // log rings
        case 22: return 23; // bed top (blanket + pillow)
        case 128: return 81; // piston push face
        case 129: return 82; // sticky piston push face
        case 130: return 86; // rail top
        case 131: return 89; // powered rail top
        case 132: return 91; // minecart side
        case 133: return 92; // red wool
        case 134: return 93; // blue wool
        case 135: return 94; // yellow wool
        case 136: return 95; // green wool
        case 137: return 96; // roof tile
        case 138: return 96; // roof stairs
        case 139: return 97; // window
        case 140: return 99; // pillar top
        case 141: return 100; // beam side
        case 142: return 102; // lantern
        case 143: return 103; // red carpet
        case 144: return 104; // blue carpet
        case 145: return 105; // fence gate
        case 146: return 106; // chimney brick
        case 147: return 107; // cyan glass
        case 148: return 108; // pink glass
        case 149: return 109; // bookshelf front
        case 150: return 110; // picture frame
        case 151: return 111; // flower pot
        case 152: return 106; // brick stairs (chimney brick tile)
        case 153: return 112; // wooden table
        case 154: return 113; // wooden chair
        case 155: return 114; // bench
        case 156: return 115; // cabinet doors
        case 157: return 116; // mossy wall
        case 158: return 117; // brick wall
        case 159: return 118; // log stairs rings
        case 160: return 119; // yellow carpet
        case 161: return 120; // green carpet
        case 162: return 121; // purple carpet
        case 163: return 122; // white carpet
        case 164: return 123; // mossy stone brick
        case 165: return 124; // blue-pattern stone brick
        case 166: return 125; // maple stairs
        case 167: return 126; // display cabinet
        case 168: return 127; // bluestone stairs
        case 169: return 128; // cherry-wood stairs
        case 170: return 129; // stone-brick stairs
        case 171: return 130; // bamboo stairs
        case 172: return 131; // mossy stairs
        case 173: return 132; // blue-pattern stairs
        case 174: return 133; // sandstone stairs
        case 175: return 134; // basalt stairs
        case 176: return 135; // wooden awning
        case 177: return 136; // stone balustrade
        case 178: return 137; // wooden arch bridge deck
        case 23: return 25; // jungle grass top
        case 58: return 33; // dry farmland top
        case 59: return 34; // wet farmland top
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
        case 19: return 20;  // cactus
        case 20: return 21;  // sandstone
        case 21: return 22;  // ice
        case 22: return 24;  // bed side
        case 23: return 26;  // jungle grass side
        case 24: return 27;  // berry bush
        case 25: return 28;  // wool
        case 26: case 27: case 28:  // wood stairs/slab/fence
        case 32: case 33: case 34: return 8;
        case 35: case 36: case 37: case 38:  // stone stairs/slab/wall
        case 39: case 40: return 17;
        case 29: case 30:  // door (all facings/states)
        case 41: case 42: case 43: case 44: case 45: case 46:
        case 47: case 48: case 49: case 50: case 51: case 52:
        case 53: case 54: return 29;
        case 31: return 30;  // torch
        case 55: case 56: return 31;  // chest
        case 57: return 32;  // campfire
        case 58: case 59: return 2;   // farmland side is dirt
        case 60: case 63: return 35;  // sprout
        case 61: case 62: return 36;  // berry crop
        case 64: return 37;           // young wheat
        case 65: return 38;           // mature wheat
        case 66: return 39;           // iron ore
        case 67: case 68: return 7;   // leaf species
        case 69: return 27;           // flower
        case 70: return 35;           // grass tuft
        case 71: return 40;           // red mushroom
        case 72: return 41;           // brown mushroom
        case 73: return 42;           // yellow flower
        case 74: return 43;           // blue flower
        case 75: return 44;           // dead bush
        case 76: return 45;           // reed
        case 85: return 48;           // waterfall curtain
        case 86: return 49;           // enchanting table
        case 87: case 88: return 50;  // star gate
        case 89: return 51;           // star sand
        case 90: return 52;           // ember rock
        case 91: return 53;           // ember ore
        case 92: return 54;           // lava
        case 93: return 55;           // ember block
        case 94: return 56;           // signal wire off
        case 95: return 57;           // signal wire on
        case 96: return 58;           // signal lever off
        case 97: return 59;           // signal lever on
        case 98: return 60;           // signal plate loose
        case 99: return 61;           // signal plate pressed
        case 100: return 62;          // signal lamp off
        case 101: return 63;          // signal lamp on
        case 122: return 64;          // vine
        case 123: return 66;          // rainforest grass side
        case 124: return 67;          // big leaf
        case 125: return 68;          // rainforest flower
        case 126: return 69;          // cherry leaves
        case 127: return 70;          // bamboo
        case 128: return 80;          // piston side
        case 129: return 80;          // sticky piston side
        case 130: return 86;          // rail
        case 131: return 89;          // powered rail
        case 132: return 91;          // minecart
        case 133: return 92;          // red wool
        case 134: return 93;          // blue wool
        case 135: return 94;          // yellow wool
        case 136: return 95;          // green wool
        case 137: case 138: return 96; // roof tile / stairs
        case 139: return 97;          // window
        case 140: return 98;          // pillar side
        case 141: return 100;         // beam side
        case 142: return 102;         // lantern
        case 143: return 103;         // red carpet
        case 144: return 104;         // blue carpet
        case 145: return 105;         // fence gate
        case 146: return 106;         // chimney brick
        case 147: return 107;         // cyan glass
        case 148: return 108;         // pink glass
        case 149: return 109;         // bookshelf front
        case 150: return 110;         // picture frame
        case 151: return 111;         // flower pot
        case 152: return 106;         // brick stairs (chimney tile)
        case 153: return 112; // wooden table
        case 154: return 113; // wooden chair
        case 155: return 114; // bench
        case 156: return 115; // cabinet doors
        case 157: return 116; // mossy wall
        case 158: return 117; // brick wall
        case 159: return 118; // log stairs rings
        case 160: return 119; // yellow carpet
        case 161: return 120; // green carpet
        case 162: return 121; // purple carpet
        case 163: return 122; // white carpet
        case 164: return 123; // mossy stone brick
        case 165: return 124; // blue-pattern stone brick
        case 166: return 125; // maple stairs
        case 167: return 126; // display cabinet
        case 168: return 127; // bluestone stairs
        case 169: return 128; // cherry-wood stairs
        case 170: return 129; // stone-brick stairs
        case 171: return 130; // bamboo stairs
        case 172: return 131; // mossy stairs
        case 173: return 132; // blue-pattern stairs
        case 174: return 133; // sandstone stairs
        case 175: return 134; // basalt stairs
        case 176: return 135; // wooden awning
        case 177: return 136; // stone balustrade
        case 178: return 137; // wooden arch bridge deck
        // Unreachable for bag items (audited); bedrock tile
        // as an obvious placeholder, never stone (v1.73.0).
        default: return 14;
    }
}

void tileUv(int tile, float &u0, float &v0, float &u1, float &v1) {
    // Atlas is 8 columns x 18 rows (1024x2304) since v1.71.0;
    // the row divisor must track Textures.ROWS or icons sample
    // the wrong tile band.
    int col = tile % 8, row = tile / 8;
    float insetU = 0.5f / 1024.0f, insetV = 0.5f / 2304.0f;
    u0 = col / 8.0f + insetU;
    u1 = (col + 1) / 8.0f - insetU;
    v0 = row / 18.0f + insetV;
    v1 = (row + 1) / 18.0f - insetV;
}

// Gold diamond(s) marking enchanted variants: one per enchantment,
// so dual two-enchantment tools (id >= 10000) show two (v1.34.0).
void enchantDiamonds(float mx, float my, float r, int item,
                     float alpha) {
    int marks = item >= 10000 ? 2 : 1;
    for (int i = 0; i < marks; i++) {
        float x = mx + i * r * 2.4f;
        pushTri(gAtlasBatch, x, my - r, -1, -1,
                x + r, my, -1, -1, x, my + r, -1, -1,
                argb(0xFFF2C230, alpha));
        pushTri(gAtlasBatch, x, my - r, -1, -1,
                x - r, my, -1, -1, x, my + r, -1, -1,
                argb(0xFFE3B84A, alpha));
    }
}

// Isometric cube: top face unshaded, left 0.72, right 0.88, dark outline.
void drawCube(float cx, float cy, float s, int item, float alpha) {
    // Enchanted variants draw their plain tool icon; dual
    // two-enchantment ids live above 10000 (v1.34.0).
    if (item >= 10000) item = 100 + (item - 10000) / 10000;
    else if (item >= 1000) item = 100 + (item - 1000) / 100;
    if (item == 110 || item == 111 || item == 112 || item == 113) {
        // Farming icons: seed pouch / wheat ear / bread loaf.
        if (item == 113) {
            bevel(cx - s * 0.40f, cy - s * 0.22f, s * 0.80f, s * 0.50f,
                  argb(0xFFC98A4A, alpha), false);
            rect(cx - s * 0.40f, cy + s * 0.12f, s * 0.80f, s * 0.16f,
                 argb(0xFF9A642E, alpha));
            seg(cx - s * 0.18f, cy - s * 0.12f, cx - s * 0.08f,
                cy + s * 0.02f, dp(3), argb(0xFFFFE0B0, alpha));
            seg(cx + s * 0.02f, cy - s * 0.12f, cx + s * 0.12f,
                cy + s * 0.02f, dp(3), argb(0xFFFFE0B0, alpha));
        } else if (item == 112) {
            seg(cx, cy + s * 0.38f, cx, cy - s * 0.30f, dp(4),
                argb(0xFFB8862E, alpha));
            for (int i = 0; i < 5; i++) {
                float y = cy - s * 0.34f + i * s * 0.13f;
                circle(cx - s * 0.14f, y, s * 0.10f,
                       argb(0xFFE3B84A, alpha), 12);
                circle(cx + s * 0.14f, y + s * 0.05f, s * 0.10f,
                       argb(0xFFF0C85E, alpha), 12);
            }
            circle(cx, cy - s * 0.42f, s * 0.11f,
                   argb(0xFFF6D878, alpha), 12);
        } else {
            uint32_t pouch = (item == 110) ? 0xFF8A4A6A : 0xFFB8A84A;
            bevel(cx - s * 0.30f, cy - s * 0.16f, s * 0.60f, s * 0.54f,
                  argb(pouch, alpha), false);
            seg(cx, cy - s * 0.16f, cx, cy - s * 0.36f, dp(4),
                argb(0xFF4E9A3E, alpha));
            circle(cx - s * 0.15f, cy - s * 0.34f, s * 0.12f,
                   argb(0xFF5FA83C, alpha), 12);
            circle(cx + s * 0.15f, cy - s * 0.40f, s * 0.12f,
                   argb(0xFF6FB84A, alpha), 12);
            circle(cx - s * 0.10f, cy + s * 0.08f, s * 0.05f,
                   argb(0xFFFFFFFF, alpha), 10);
            circle(cx + s * 0.09f, cy + s * 0.18f, s * 0.05f,
                   argb(0xFFFFFFFF, alpha), 10);
        }
        return;
    }
    if (item == 106 || item == 107) {
        // Food icons: berry cluster / berry bread loaf.
        if (item == 106) {
            circle(cx, cy - s * 0.26f, s * 0.16f, argb(0xFF3E7A2E, alpha), 16);
            circle(cx - s * 0.15f, cy + s * 0.06f, s * 0.25f,
                   argb(0xFFC83A4A, alpha), 20);
            circle(cx + s * 0.17f, cy + s * 0.14f, s * 0.21f,
                   argb(0xFFB02E40, alpha), 20);
            circle(cx - s * 0.23f, cy - s * 0.02f, s * 0.07f,
                   argb(0xFFFFB3C0, alpha), 12);
        } else {
            bevel(cx - s * 0.38f, cy - s * 0.24f, s * 0.76f, s * 0.52f,
                  argb(0xFFD89A4A, alpha), false);
            rect(cx - s * 0.38f, cy + s * 0.10f, s * 0.76f, s * 0.18f,
                 argb(0xFFB57A34, alpha));
            circle(cx - s * 0.16f, cy - s * 0.08f, s * 0.07f,
                   argb(0xFFC83A4A, alpha), 12);
            circle(cx + s * 0.15f, cy - s * 0.02f, s * 0.07f,
                   argb(0xFFC83A4A, alpha), 12);
        }
        return;
    }
    if (item == 114 || item == 115 || item == 116 || item == 117) {
        // Fishing rod / fish / iron ingot icons.
        if (item == 114) {
            seg(cx - s * 0.34f, cy + s * 0.36f, cx + s * 0.36f,
                cy - s * 0.38f, dp(4), argb(0xFF8A6A3A, alpha));
            seg(cx + s * 0.36f, cy - s * 0.38f, cx + s * 0.36f,
                cy + s * 0.08f, dp(1.5f), argb(0xFFE8E8EC, alpha));
            circle(cx + s * 0.36f, cy + s * 0.16f, s * 0.09f,
                   argb(0xFFC83A4A, alpha), 12);
            circle(cx + s * 0.36f, cy + s * 0.12f, s * 0.09f,
                   argb(0xFFFFFFFF, alpha), 12);
        } else if (item == 117) {
            bevel(cx - s * 0.36f, cy - s * 0.16f, s * 0.72f, s * 0.36f,
                  argb(0xFFD8D8DE, alpha), false);
            rect(cx - s * 0.36f, cy + s * 0.08f, s * 0.72f, s * 0.12f,
                 argb(0xFF9A9EA8, alpha));
            rect(cx - s * 0.28f, cy - s * 0.10f, s * 0.44f, s * 0.07f,
                 argb(0xFFFFFFFF, alpha));
        } else {
            uint32_t body = (item == 115) ? 0xFF7AB8D8 : 0xFFD89A5A;
            circle(cx - s * 0.08f, cy, s * 0.30f, argb(body, alpha), 20);
            rect(cx - s * 0.38f, cy - s * 0.20f, s * 0.60f, s * 0.40f,
                 argb(body, alpha));
            seg(cx + s * 0.22f, cy, cx + s * 0.42f, cy - s * 0.26f,
                dp(6), argb(body, alpha));
            seg(cx + s * 0.22f, cy, cx + s * 0.42f, cy + s * 0.26f,
                dp(6), argb(body, alpha));
            circle(cx - s * 0.26f, cy - s * 0.06f, s * 0.055f,
                   argb(0xFF18242E, alpha), 10);
        }
        return;
    }
    if (item == 121) {
        // Ember crystal: glowing orange diamond shard.
        bevel(cx - s * 0.20f, cy - s * 0.40f, s * 0.40f, s * 0.80f,
              argb(0xFFFF7A2E, alpha), false);
        rect(cx - s * 0.20f, cy - s * 0.40f, s * 0.18f, s * 0.80f,
             argb(0xFFFFA64A, alpha));
        circle(cx - s * 0.06f, cy - s * 0.22f, s * 0.07f,
               argb(0xFFFFE2B0, alpha), 10);
        return;
    }
    if (item == 132) {
        // Minecart: steel tub on two wheels over a rail line.
        bevel(cx - s * 0.40f, cy - s * 0.30f, s * 0.80f, s * 0.36f,
              argb(0xFF6E7684, alpha), false);
        rect(cx - s * 0.40f, cy - s * 0.30f, s * 0.80f, s * 0.12f,
             argb(0xFF9AA2B0, alpha));
        circle(cx - s * 0.22f, cy + s * 0.20f, s * 0.11f,
               argb(0xFF3E4450, alpha), 14);
        circle(cx + s * 0.22f, cy + s * 0.20f, s * 0.11f,
               argb(0xFF3E4450, alpha), 14);
        circle(cx - s * 0.22f, cy + s * 0.20f, s * 0.045f,
               argb(0xFFC8CCD4, alpha), 10);
        circle(cx + s * 0.22f, cy + s * 0.20f, s * 0.045f,
               argb(0xFFC8CCD4, alpha), 10);
        rect(cx - s * 0.46f, cy + s * 0.32f, s * 0.92f, s * 0.07f,
             argb(0xFF8A5A33, alpha));
        return;
    }
    if (item >= 101 && item <= 120) {
        // Tool / stick only (101..120; food/farm/fish/crystal
        // handled above). Building items 133+ must fall through
        // to the isometric tile cube below -- the old item > 100
        // guard swallowed them into this grey square (v1.71.0).
        // Bevelled square with handle and head strokes.
        uint32_t base = (item == 101) ? 0xFFB07F45
                        : (item == 102 || item == 104 || item == 108)
                              ? 0xFFC49A5C
                              : 0xFF8B8B92;
        float half = s * 0.36f;
        bevel(cx - half, cy - half, half * 2, half * 2, argb(base, alpha), false);
        Color dark = argb(0xFF4A3220, alpha);
        seg(cx - half * 0.55f, cy + half * 0.6f, cx + half * 0.35f,
            cy - half * 0.35f, dp(4), dark);
        if (item == 102 || item == 103 || item == 118) {
            seg(cx - half * 0.5f, cy - half * 0.55f, cx + half * 0.6f,
                cy - half * 0.2f, dp(5), argb(0xFFE8E8EC, alpha));
        } else if (item == 104 || item == 105 || item == 119) {
            seg(cx + half * 0.1f, cy - half * 0.65f, cx + half * 0.65f,
                cy - half * 0.1f, dp(6), argb(0xFFE8E8EC, alpha));
        } else if (item == 108 || item == 109 || item == 120) {
            // Hoe: bent blade hanging from the handle top.
            seg(cx + half * 0.35f, cy - half * 0.35f, cx + half * 0.62f,
                cy - half * 0.05f, dp(6),
                argb(item == 108 ? 0xFF8A5A33 : 0xFFE8E8EC, alpha));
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
float gButtonScale = 1.0f;
float gHotbarAlpha = 1.0f;
float gLayout[20] = {0};
int gHotbarCount = 12;

float layoutDx(int index) { return dp(gLayout[index * 2]); }
float layoutDy(int index) { return dp(gLayout[index * 2 + 1]); }

float joyRadius() { return dp(64) * gJoyScale; }
float joyCenterX() { return dp(18) + joyRadius() + layoutDx(8); }
float joyCenterY() {
    return gHeight - dp(64) - joyRadius() + layoutDy(8);
}

RectF buttonRect(int role) {
    // v1.1.0 minimal HUD: smaller, tighter, scaled by the setting.
    float w = (float) gWidth, h = (float) gHeight;
    float s = gButtonScale;
    auto btn = [&](float right, float bottom, float size) {
        float sz = dp(size) * s;
        return RectF{w - dp(right) - sz, h - dp(bottom) - sz, sz, sz};
    };
    auto top = [&](float right, float size) {
        float sz = dp(size) * s;
        return RectF{w - dp(right) - sz, dp(8), sz, sz};
    };
    RectF r{0, 0, 0, 0};
    int layoutIndex = -1;
    switch (role) {
        case ROLE_JUMP: r = btn(14, 14, 68); layoutIndex = 0; break;
        case ROLE_DIG: r = btn(92, 96, 60); layoutIndex = 1; break;
        case ROLE_PLACE: r = btn(96, 22, 60); layoutIndex = 2; break;
        case ROLE_DOWN: r = btn(20, 92, 50); layoutIndex = 3; break;
        case ROLE_CRAFT: r = top(168, 48); layoutIndex = 4; break;
        case ROLE_BAG: r = top(112, 48); layoutIndex = 5; break;
        case ROLE_FLY: r = top(56, 48); layoutIndex = 6; break;
        case ROLE_PAUSE: r = top(8, 44); layoutIndex = 7; break;
        default: return r;
    }
    r.x += layoutDx(layoutIndex);
    r.y += layoutDy(layoutIndex);
    return r;
}

float hotbarSlotSize() {
    float available = gWidth * 0.56f;
    float byWidth = available / (gHotbarCount > 0 ? gHotbarCount : 1);
    return std::min(dp(42), byWidth);
}

RectF hotbarRect(int index, int selected) {
    float size = hotbarSlotSize();
    float total = size * gHotbarCount;
    float startX = (gWidth - total) * 0.5f + layoutDx(9);
    float top = gHeight - dp(4) - size * 1.08f + layoutDy(9);
    bool sel = index == selected;
    float raise = sel ? dp(3) : 0.0f;
    float grow = sel ? size * 0.04f : 0.0f;
    return {startX + index * size - grow, top - raise - grow,
            size + grow * 2, size * 1.08f + grow * 2};
}

// ---- minimap (v0.9.0) -------------------------------------------------------
// Square map under the top-right buttons. Mode: 0 off, 1 small, 2 large.
// Colours are sampled by Kotlin (throttled) as a 65x65 grid centred on the
// player; C++ only draws them, so the 144fps path stays cheap.
int gMinimapMode = 1;

RectF minimapRect() {
    float size = (gMinimapMode == 2) ? dp(190) : dp(108);
    return {(float) gWidth - dp(10) - size, dp(64), size, size};
}

// Durability bar: green -> yellow -> red as the fraction drops.

// Original pixel survival icons (v6.80.0): compact
// 185dp-wide heart/drumstick rows, full/half/empty.
// Layout learned from classic statbars; artwork is
// drawn here from these original pixel maps.
void drawPixelIcon(float x, float y, float px,
                   const char *rows[8], int points,
                   uint32_t fill, uint32_t light) {
    for (int r = 0; r < 8; r++) {
        for (int c = 0; c < 9; c++) {
            char ch = rows[r][c];
            if (ch == '.') continue;
            uint32_t col = 0xFF23232B; // empty silhouette
            if (ch == '#') col = 0xFF141419; // outline
            else if (points >= 2 || (points == 1 && (c < 5 || ch == 'b'))) {
                col = (ch == 'o') ? light : (ch == 'b' ? 0xFFF2EDE0 : fill);
            }
            rect(x + c * px, y + r * px, px + 0.6f,
                 px + 0.6f, argb(col));
        }
    }
}
void drawPixelHeart(float x, float y, float px, int points) {
    static const char *rows[8] = {
        ".##...##.", "#oo#.#rr#", "#ooorrrrr", "#orrrrrr#",
        ".rrrrrr#.", "..rrrr#..", "...rr#...", "....#...."
    };
    drawPixelIcon(x, y, px, rows, points,
                  0xFFE63A3A, 0xFFFFB3B3);
}
void drawPixelDrumstick(float x, float y, float px, int points) {
    static const char *rows[8] = {
        ".#####...", "#ooorrr#.", "#oorrrrr#", "#rrrrrr#.",
        ".rrrr#...", "..rr#bb..", "...#b#b..", "....#bb.."
    };
    // Bone pixels stay pale while any meat remains.
    drawPixelIcon(x, y, px, rows, points,
                  0xFFB5651D, 0xFFE0A458);
}
double hudNowSeconds() {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec + ts.tv_nsec / 1e9;
}

void durabilityBar(float x, float y, float w, float frac) {
    if (frac < 0.0f) return;
    if (frac > 1.0f) frac = 1.0f;
    rect(x, y, w, dp(4), argb(0xAA0A1620));
    uint32_t c = frac > 0.45f ? 0xFF57B84A
                 : frac > 0.18f ? 0xFFF2C230 : 0xFFE63A3A;
    rect(x + dp(0.5f), y + dp(0.5f), (w - dp(1)) * frac, dp(3), argb(c));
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
    if (gMinimapMode != 0 && minimapRect().contains(x, y)) return 200;
    const int roles[] = {ROLE_JUMP, ROLE_DIG, ROLE_PLACE, ROLE_DOWN,
                         ROLE_CRAFT, ROLE_BAG, ROLE_FLY, ROLE_PAUSE};
    for (int role : roles) {
        if (buttonRect(role).contains(x, y)) return role;
    }
    for (int i = 0; i < gHotbarCount; i++) {
        if (hotbarRect(i, gSelectedForHit).contains(x, y)) {
            // Last cell is the backpack key (v6.82.0).
            if (i == gHotbarCount - 1 && gHotbarCount == 11) {
                return ROLE_BAG;
            }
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
    gDynBatch.clear();
}

// Optional scissor clip for the panel content area (screen px, y from top).
bool gClipOn = false;
float gClipX = 0, gClipY = 0, gClipW = 0, gClipH = 0;

void endUi() {
    // Client-array attribute state belongs to VAO 0
    // (v1.78.0): never write UI pointers into a world
    // band VAO left bound by an earlier draw.
    glBindVertexArray(0);
    if (!ensureProgram()) {
        gAtlasBatch.clear();
        gLabelBatch.clear();
        gDynBatch.clear();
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
    if (gClipOn) {
        glEnable(GL_SCISSOR_TEST);
        glScissor((int) gClipX, (int) (gHeight - gClipY - gClipH),
                  (int) gClipW, (int) gClipH);
    }
    flushBatch(gAtlasBatch, gAtlasTex);
    flushBatch(gLabelBatch, gLabelTex);
    flushBatch(gDynBatch, gDynTex);
    if (gClipOn) glDisable(GL_SCISSOR_TEST);
    glUseProgram(0);
    glBindTexture(GL_TEXTURE_2D, 0);
    glDisable(GL_BLEND);
    glDepthMask(GL_TRUE);
    glEnable(GL_DEPTH_TEST);
}

// ---- HUD drawing -----------------------------------------------------------

void drawIcon(int role, float cx, float cy, float s) {
    // v1.1.0: clean line icons, one stroke width, one colour.
    Color white = argb(0xFFFFFFFF, 0.92f);
    float t = dp(3);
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
                white);
            break;
        }
        case ROLE_PLACE: {
            float hw = s * 0.3f, hh = s * 0.15f;
            seg(cx, cy - hh * 2, cx + hw, cy - hh, t, white);
            seg(cx + hw, cy - hh, cx + hw, cy + hh, t, white);
            seg(cx + hw, cy + hh, cx, cy + hh * 2, t, white);
            seg(cx, cy + hh * 2, cx - hw, cy + hh, t, white);
            seg(cx - hw, cy + hh, cx - hw, cy - hh, t, white);
            seg(cx - hw, cy - hh, cx, cy - hh * 2, t, white);
            seg(cx - hw, cy - hh, cx, cy, t, white);
            seg(cx + hw, cy - hh, cx, cy, t, white);
            seg(cx, cy, cx, cy + hh * 2, t, white);
            break;
        }
        case ROLE_FLY: {
            // Two clean wing arcs + body line.
            seg(cx, cy - s * 0.30f, cx, cy + s * 0.32f, t, white);
            seg(cx, cy - s * 0.12f, cx - s * 0.40f, cy - s * 0.34f, t, white);
            seg(cx - s * 0.40f, cy - s * 0.34f, cx - s * 0.34f,
                cy + s * 0.10f, t, white);
            seg(cx, cy - s * 0.12f, cx + s * 0.40f, cy - s * 0.34f, t, white);
            seg(cx + s * 0.40f, cy - s * 0.34f, cx + s * 0.34f,
                cy + s * 0.10f, t, white);
            break;
        }
        case ROLE_PAUSE:
            rect(cx - s * 0.22f, cy - s * 0.28f, s * 0.15f, s * 0.56f, white);
            rect(cx + s * 0.07f, cy - s * 0.28f, s * 0.15f, s * 0.56f, white);
            break;
        case ROLE_BAG:
            frame(cx - s * 0.26f, cy - s * 0.18f, s * 0.52f, s * 0.48f,
                  t, white);
            seg(cx - s * 0.14f, cy - s * 0.18f, cx - s * 0.14f,
                cy - s * 0.34f, t, white);
            seg(cx + s * 0.14f, cy - s * 0.18f, cx + s * 0.14f,
                cy - s * 0.34f, t, white);
            seg(cx - s * 0.14f, cy - s * 0.34f, cx + s * 0.14f,
                cy - s * 0.34f, t, white);
            break;
        case ROLE_CRAFT:
            seg(cx - s * 0.3f, cy + s * 0.32f, cx + s * 0.14f,
                cy - s * 0.12f, t, white);
            seg(cx - s * 0.08f, cy - s * 0.34f, cx + s * 0.34f,
                cy - s * 0.08f, t * 1.6f, white);
            break;
        default:
            break;
    }
}

void drawButton(int role, int labelIndex, uint32_t fill, bool pressed,
                float alphaScale = 1.0f) {
    // Pixel square button (v6.93.0): bevel face matching
    // menus/backpack; joystick stays round (analog).
    RectF r = buttonRect(role);
    float cx = r.x + r.w * 0.5f, cy = r.y + r.h * 0.5f;
    float off = pressed ? dp(2) : 0.0f;
    bevel(r.x, r.y, r.w, r.h,
          argb(fill, (pressed ? 0.78f : 0.58f) * alphaScale), pressed);
    drawIcon(role, cx, cy - r.h * 0.10f + off, std::min(r.w, r.h) * 0.92f);
    label(labelIndex, cx, cy + r.h * 0.34f + off, dp(14),
          argb(0xFFFFFFFF, 0.92f));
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

// ---- generic native panel --------------------------------------------------
// Settings / save list / inventory / crafting / pause share one panel:
// title, optional dynamic subtitle, scrollable rows, footer buttons.
// Row types and flags mirror NativeUi.kt. Kotlin owns the data and the
// actions; C++ owns drawing, scrolling and hit-testing.

struct PanelRow {
    int type = 0;
    int item = 0;
    int count = 0;
    int label = -1;
    int dyn1 = -1;
    int dyn2 = -1;
    float value = 0.0f;
    int flags = 1;
};

enum PanelKind {
    PANEL_SETTINGS = 1, PANEL_SAVES = 2, PANEL_INVENTORY = 3,
    PANEL_CRAFT = 4, PANEL_PAUSE = 5
};
enum RowType {
    ROW_BUTTON = 0, ROW_SLIDER = 1, ROW_TOGGLE = 2, ROW_ITEM = 3,
    ROW_RECIPE = 4, ROW_SAVE = 5, ROW_TEXT = 6, ROW_CYCLE = 7,
    // v1.17.0 inventory: category tabs, character preview, hotbar.
    ROW_TABS = 8, ROW_PREVIEW = 9, ROW_HOTBAR = 10
};

int gPanelKind = 0;
int gPanelTitle = -1;
int gPanelSubtitleDyn = -1;
int gPanelTotalRows = 0;
int gPanelWindowStart = 0;
int gPanelFooter[2] = {-1, -1};
std::vector<PanelRow> gPanelRows;
float gPanelScroll = 0.0f;
int gPanelPressedRow = -1;     // absolute row index
int gPanelPressedFooter = -1;
int gPanelSliderRow = -1;      // absolute row index being dragged
int gPanelSliderCandidate = -1; // slider touched, direction unknown
float gPanelSliderValue = 0.0f;
float gPanelTouchStartX = 0.0f;
float gPanelTouchStartY = 0.0f;
float gPanelTouchLastY = 0.0f;
bool gPanelTouchDown = false;
bool gPanelScrolled = false;
// Fling (v3.8.0, mirrors PanelFling in PanelLogic.kt):
// release velocity from recent drag samples, exponential
// decay in drawPanel, stops on touch-down or at an end.
float gPanelFlingVel = 0.0f;      // px/s, + scrolls up
double gPanelFlingLastMs = 0.0;
float gPanelSampleY = 0.0f;
double gPanelSampleMs = 0.0;
float gPanelPrevSampleY = 0.0f;
double gPanelPrevSampleMs = 0.0;
double panelNowMs() {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * 1000.0 + ts.tv_nsec / 1000000.0;
}

struct PanelLayout {
    float x, y, w, h;
    float contentX, contentY, contentW, contentH;
    float footerY;
};

PanelLayout panelLayout() {
    PanelLayout L;
    if (gPanelKind == PANEL_INVENTORY) {
        // One-screen bag (v1.24.0): use nearly the whole display
        // so the item array never needs a scrolling page.
        L.w = std::min(dp(920), gWidth - dp(12));
        L.h = std::min(dp(640), gHeight - dp(8));
    } else {
        L.w = std::min(dp(760), gWidth - dp(20));
        L.h = std::min(dp(540), gHeight - dp(16));
    }
    L.x = (gWidth - L.w) * 0.5f;
    L.y = (gHeight - L.h) * 0.5f;
    if (gPanelKind == PANEL_SAVES) {
        // Leave room at the top for the Kotlin search box.
        L.h -= dp(58);
        L.y += dp(52);
    }
    float titleH = gPanelKind == PANEL_INVENTORY ? dp(60) : dp(58);
    float subH = gPanelSubtitleDyn >= 0 ? dp(30) : 0.0f;
    float footerH = (gPanelFooter[0] >= 0 || gPanelFooter[1] >= 0)
                        ? (gPanelKind == PANEL_INVENTORY ? dp(56) : dp(72))
                        : dp(14);
    L.contentX = L.x + dp(18);
    L.contentW = L.w - dp(36);
    L.contentY = L.y + titleH + subH;
    L.contentH = L.h - titleH - subH - footerH;
    L.footerY = L.y + L.h - footerH + dp(8);
    return L;
}

int inventoryCountOf(int type) {
    int n = 0;
    for (const PanelRow &row : gPanelRows) {
        if (row.type == type) n++;
    }
    return n;
}

// Inventory four-zone layout (v1.73.0), mirroring BagLayout
// in PanelLogic.kt exactly (dp units): mode + tabs fixed,
// item array the only scrolling region, info line fixed,
// hotbar fixed. No zone overlaps the title band or footer.
float bagTextScale() {
    float fs = gFontScale;
    if (fs < 0.8f) fs = 0.8f;
    if (fs > 1.6f) fs = 1.6f;
    return 1.0f + (fs - 1.0f) * 0.7f;
}
float bagPanelHDp() {
    float h = gHeight / gDensity - 8.0f;
    return h < 640.0f ? h : 640.0f;
}
// Compact zones on short panels (v1.74.0, mirrors
// BagLayout.compact): below 560dp the fixed zones shrink
// proportionally so they never overlap the array viewport.
float bagCompact() {
    float c = bagPanelHDp() / 560.0f;
    if (c < 0.55f) c = 0.55f;
    if (c > 1.0f) c = 1.0f;
    return c;
}
float bagModeH() { return 38.0f * bagTextScale() * bagCompact(); }
float bagTabsH() { return 40.0f * bagTextScale() * bagCompact(); }
float bagInfoH() { return 38.0f * bagTextScale() * bagCompact(); }
float bagHotbarH() {
    return (50.0f + 6.0f * (bagTextScale() - 1.0f)) * bagCompact();
}
float bagModeY() { return 64.0f; }
float bagTabsY() { return bagModeY() + bagModeH() + 6.0f; }
float bagGridY() { return bagTabsY() + bagTabsH() + 8.0f; }
float bagHotbarY() {
    return bagPanelHDp() - 56.0f - 6.0f - bagHotbarH();
}
float bagInfoY() { return bagHotbarY() - 6.0f - bagInfoH(); }
float bagGridH() {
    float h = bagInfoY() - 8.0f - bagGridY();
    return h < 48.0f ? 48.0f : h;
}
float bagContentWDp() {
    float w = gWidth / gDensity - 12.0f;
    if (w > 920.0f) w = 920.0f;
    return w - 36.0f;
}

int inventoryItemCols() {
    // Classic storage grid (v6.81.0): 9 columns.
    return 9;
}

// Square cell pitch (px): cell + gap, same across and down.
float inventoryCellPitch(const PanelLayout &L) {
    return L.contentW / inventoryItemCols();
}

float inventoryGridContentH(const PanelLayout &L) {
    int n = inventoryCountOf(ROW_ITEM);
    if (n <= 0) return 0.0f;
    int cols = inventoryItemCols();
    int lines = (n + cols - 1) / cols;
    return lines * inventoryCellPitch(L) - dp(6);
}

float panelRowHeight(const PanelRow &row) {
    if (gPanelKind == PANEL_INVENTORY) {
        switch (row.type) {
            case ROW_ITEM: {
                PanelLayout L = panelLayout();
                return inventoryCellPitch(L) - dp(6);
            }
            case ROW_HOTBAR: return dp(bagHotbarH());
            case ROW_TABS: return dp(bagTabsH());
            case ROW_TEXT: return dp(bagInfoH());
            default: return dp(bagModeH());
        }
    }
    float textScale = 1.0f + (gFontScale - 1.0f) * 0.7f;
    switch (row.type) {
        // v1.87.0: taller rows = bigger whole-row touch
        // targets (mirrors SettingsLayout in ChestLogic.kt).
        case ROW_SLIDER: return dp(78) * textScale;
        case ROW_TOGGLE: return dp(60) * textScale;
        case ROW_RECIPE: return dp(80) * textScale;
        case ROW_SAVE: return dp(74);
        case ROW_TEXT: return dp(46) * textScale;
        case ROW_ITEM: return dp(108);
        case ROW_TABS: return dp(56) * textScale;
        case ROW_PREVIEW: return dp(150);
        case ROW_HOTBAR: return dp(96);
        default: return dp(62) * textScale;
    }
}

int panelGridCols() { return 6; }

int panelGridColsFor(const PanelRow &row) {
    if (gPanelKind == PANEL_INVENTORY) {
        return row.type == ROW_HOTBAR ? 10 : inventoryItemCols();
    }
    return panelGridCols();
}

bool isGridRow(const PanelRow &row) {
    return row.type == ROW_ITEM || row.type == ROW_HOTBAR;
}

float panelContentHeight() {
    if (gPanelKind == PANEL_INVENTORY) {
        // Only the array scrolls (v1.73.0).
        PanelLayout L = panelLayout();
        return inventoryGridContentH(L);
    }
    // Rows outside the sent window use the height of a typical row.
    float typical = dp(58);
    if (!gPanelRows.empty()) typical = panelRowHeight(gPanelRows[0]);
    float h = 0.0f;
    for (int i = 0; i < gPanelTotalRows; i++) {
        int local = i - gPanelWindowStart;
        if (local >= 0 && local < (int) gPanelRows.size()) {
            h += panelRowHeight(gPanelRows[local]);
        } else {
            h += typical;
        }
        h += dp(6);
    }
    // Bottom padding (v1.87.0): the last row can scroll
    // fully above the footer instead of hiding behind it.
    return h + dp(44);
}

float panelMaxScroll(const PanelLayout &L) {
    if (gPanelKind == PANEL_INVENTORY) {
        float m = inventoryGridContentH(L) - dp(bagGridH());
        return m > 0.0f ? m : 0.0f;
    }
    float m = panelContentHeight() - L.contentH;
    return m > 0.0f ? m : 0.0f;
}

// Index of a row among rows of the same type (array cell /
// hotbar slot), counting from the start of the panel data.
int inventoryIndexOf(int absRow, int type) {
    int idx = 0;
    for (int i = 0; i < absRow && i < (int) gPanelRows.size(); i++) {
        if (gPanelRows[i].type == type) idx++;
    }
    return idx;
}

// Y offset (content space, before scroll) of an absolute row.
float panelRowOffsetY(int absRow) {
    if (gPanelKind == PANEL_INVENTORY) {
        // Fixed zones report their zone Y; array cells report
        // their grid Y. panelRowRect is authoritative.
        if (absRow < 0 || absRow >= (int) gPanelRows.size()) return 0.0f;
        const PanelRow &row = gPanelRows[absRow];
        switch (row.type) {
            case ROW_TABS: return dp(bagTabsY() - 60.0f);
            case ROW_TEXT: return dp(bagInfoY() - 60.0f);
            case ROW_HOTBAR: return dp(bagHotbarY() - 60.0f);
            case ROW_ITEM: {
                PanelLayout L = panelLayout();
                int idx = inventoryIndexOf(absRow, ROW_ITEM);
                int line = idx / inventoryItemCols();
                return dp(bagGridY() - 60.0f) +
                       line * inventoryCellPitch(L);
            }
            default: return dp(bagModeY() - 60.0f);
        }
    }
    float typical = dp(58);
    if (!gPanelRows.empty()) typical = panelRowHeight(gPanelRows[0]);
    float y = 0.0f;
    for (int i = 0; i < absRow; i++) {
        int local = i - gPanelWindowStart;
        if (local >= 0 && local < (int) gPanelRows.size()) {
            y += panelRowHeight(gPanelRows[local]);
        } else {
            y += typical;
        }
        y += dp(6);
    }
    return y;
}

RectF panelRowRect(const PanelLayout &L, int absRow, const PanelRow &row) {
    if (gPanelKind == PANEL_INVENTORY) {
        switch (row.type) {
            case ROW_TABS:
                return {L.contentX, L.y + dp(bagTabsY()),
                        L.contentW, dp(bagTabsH())};
            case ROW_TEXT:
                return {L.contentX, L.y + dp(bagInfoY()),
                        L.contentW, dp(bagInfoH())};
            case ROW_ITEM: {
                int idx = inventoryIndexOf(absRow, ROW_ITEM);
                int cols = inventoryItemCols();
                float pitch = inventoryCellPitch(L);
                int col = idx % cols;
                int line = idx / cols;
                return {L.contentX + col * pitch + dp(3),
                        L.y + dp(bagGridY()) + line * pitch + dp(3) -
                            gPanelScroll,
                        pitch - dp(6), pitch - dp(6)};
            }
            case ROW_HOTBAR: {
                int slot = inventoryIndexOf(absRow, ROW_HOTBAR);
                float pitch = L.contentW / 10.0f;
                return {L.contentX + slot * pitch + dp(3),
                        L.y + dp(bagHotbarY()),
                        pitch - dp(6), dp(bagHotbarH())};
            }
            default:
                return {L.contentX, L.y + dp(bagModeY()),
                        L.contentW, dp(bagModeH())};
        }
    }
    float y = L.contentY + panelRowOffsetY(absRow) - gPanelScroll;
    return {L.contentX, y, L.contentW, panelRowHeight(row)};
}

RectF panelFooterRect(const PanelLayout &L, int index) {
    int count = (gPanelFooter[0] >= 0 ? 1 : 0) + (gPanelFooter[1] >= 0 ? 1 : 0);
    if (count == 0) return {0, 0, 0, 0};
    float btnW = dp(280);
    float gap = dp(14);
    float total = btnW * count + gap * (count - 1);
    float startX = L.x + (L.w - total) * 0.5f;
    int slot = (index == 1 && gPanelFooter[0] >= 0) ? 1 : 0;
    return {startX + slot * (btnW + gap), L.footerY, btnW, dp(58)};
}

// Number drawing with digit labels; supports one decimal and percent.
void drawNumber(float value, int decimals, bool percent,
                float rightX, float cy, float heightPx, Color tint) {
    char buf[24];
    if (decimals > 0) {
        int scaled = (int) std::lround(value * 10.0f);
        int whole = scaled / 10;
        int frac = scaled < 0 ? -(scaled % 10) : scaled % 10;
        if (whole < 0 && scaled > -10) {
            // -0.x
            buf[0] = '-'; buf[1] = '0'; buf[2] = '.';
            buf[3] = (char) ('0' + frac); buf[4] = 0;
        } else {
            int n = 0;
            char rev[12]; int r = 0;
            int w = whole < 0 ? -whole : whole;
            if (w == 0) rev[r++] = '0';
            while (w > 0) { rev[r++] = (char) ('0' + w % 10); w /= 10; }
            if (whole < 0) buf[n++] = '-';
            while (r > 0) buf[n++] = rev[--r];
            buf[n++] = '.';
            buf[n++] = (char) ('0' + frac);
            buf[n] = 0;
        }
    } else {
        int v = (int) std::lround(value);
        int n = 0;
        char rev[12]; int r = 0;
        int w = v < 0 ? -v : v;
        if (w == 0) rev[r++] = '0';
        while (w > 0) { rev[r++] = (char) ('0' + w % 10); w /= 10; }
        if (v < 0) buf[n++] = '-';
        while (r > 0) buf[n++] = rev[--r];
        buf[n] = 0;
    }
    float digitW = heightPx * 0.62f;
    int len = 0;
    while (buf[len]) len++;
    float totalW = digitW * len + (percent ? digitW * 1.1f : 0.0f);
    float x = rightX - totalW;
    for (int i = 0; i < len; i++) {
        float cx = x + digitW * (i + 0.5f);
        if (buf[i] >= '0' && buf[i] <= '9') {
            label(L_DIGIT_BASE + (buf[i] - '0'), cx, cy, heightPx, tint);
        } else if (buf[i] == '.') {
            circle(cx, cy + heightPx * 0.32f, heightPx * 0.09f, tint, 10);
        } else if (buf[i] == '-') {
            rect(cx - digitW * 0.3f, cy - dp(1.5f), digitW * 0.6f, dp(3), tint);
        }
    }
    if (percent) {
        float px = x + digitW * len + digitW * 0.55f;
        ring(px - digitW * 0.22f, cy - heightPx * 0.22f, heightPx * 0.16f,
             dp(2), tint, 14);
        ring(px + digitW * 0.22f, cy + heightPx * 0.22f, heightPx * 0.16f,
             dp(2), tint, 14);
        seg(px + digitW * 0.3f, cy - heightPx * 0.38f,
            px - digitW * 0.3f, cy + heightPx * 0.38f, dp(2.5f), tint);
    }
}

void drawPanelRow(const PanelLayout &L, int absRow, const PanelRow &row) {
    RectF r = panelRowRect(L, absRow, row);
    if (gPanelKind == PANEL_INVENTORY && row.type == ROW_ITEM) {
        float gy = L.y + dp(bagGridY());
        if (r.y + r.h < gy - dp(4) ||
            r.y > gy + dp(bagGridH()) + dp(4)) return;
    } else if (r.y + r.h < L.contentY - dp(4) ||
               r.y > L.contentY + L.contentH + dp(4)) return;
    bool enabled = (row.flags & 1) != 0;
    bool primary = (row.flags & 2) != 0;
    bool pressed = gPanelPressedRow == absRow;
    float alpha = enabled ? 1.0f : 0.5f;
    Color white = argb(0xFFFFFFFF, alpha);
    Color pale = argb(0xFFBFE3F2, alpha);
    switch (row.type) {
        case ROW_BUTTON: {
            bevel(r.x, r.y, r.w, r.h,
                  argb(primary ? 0xFF2E7A3E : 0xFF16262E, alpha), pressed);
            float off = pressed ? dp(2) : 0.0f;
            if (row.dyn1 >= 0) {
                dynTextCenter(row.dyn1, r.x + r.w * 0.5f, r.y + off + r.h * 0.5f,
                              dp(30), white);
            } else if (row.label >= 0) {
                label(row.label, r.x + r.w * 0.5f, r.y + off + r.h * 0.5f,
                      dp(30), white);
            }
            break;
        }
        case ROW_TEXT: {
            if (gPanelKind == PANEL_INVENTORY) {
                bevel(r.x, r.y, r.w, r.h, argb(0xCC16262E), false);
            }
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(10), r.y + r.h * 0.5f,
                        dp(gPanelKind == PANEL_INVENTORY ? 22 : 26),
                        pale);
            } else if (row.label >= 0) {
                label(row.label, r.x + r.w * 0.5f, r.y + r.h * 0.5f, dp(24), pale);
            }
            break;
        }
        case ROW_SLIDER: {
            // item = min*10, count = max*10; flags: 8=percent 16=one decimal.
            float minV = row.item / 10.0f;
            float maxV = row.count / 10.0f;
            float frac = (gPanelSliderRow == absRow) ? gPanelSliderValue : row.value;
            float display = minV + (maxV - minV) * frac;
            if (row.dyn1 >= 0) dynText(row.dyn1, r.x + dp(4), r.y + dp(18), dp(28), white);
            drawNumber(display, (row.flags & 16) ? 1 : 0, (row.flags & 8) != 0,
                       r.x + r.w - dp(6), r.y + dp(18), dp(26),
                       argb(0xFFFFD98A, alpha));
            float trackX = r.x + dp(8);
            float trackW = r.w - dp(16);
            float trackY = r.y + dp(50);
            bevel(trackX, trackY, trackW, dp(16), argb(0xAA0A1620, alpha), false);
            rect(trackX + dp(2), trackY + dp(2), (trackW - dp(4)) * frac,
                 dp(12), argb(0xFF57B84A, alpha));
            // Grey zone past the cap (flag 32, dyn2 = cap
            // permille): render distance may not pass the view
            // distance (v1.27.0). Drawn over the fill so dragging
            // into it visibly enters dead territory.
            if ((row.flags & 32) != 0 && row.dyn2 >= 0 &&
                row.dyn2 < 1000) {
                float capFrac = row.dyn2 / 1000.0f;
                float capX = trackX + trackW * capFrac;
                rect(capX, trackY + dp(1), trackX + trackW - capX,
                     dp(14), argb(0xD9555555, alpha));
                // Hatch marks so it reads as disabled, not empty.
                for (float hx = capX + dp(10);
                     hx < trackX + trackW - dp(4); hx += dp(18)) {
                    seg(hx, trackY + dp(14), hx + dp(7),
                        trackY + dp(2), dp(2.5f),
                        argb(0xFF8A8A8A, alpha));
                }
                rect(capX - dp(2), trackY - dp(5), dp(4), dp(26),
                     argb(0xFFC8C8C8, alpha));
            }
            float knobX = trackX + trackW * frac;
            bevel(knobX - dp(18), trackY - dp(10), dp(36), dp(36),
                  argb(0xE62E5A3E, alpha), gPanelSliderRow == absRow);
            // Pixel grip stripes on the slider knob (v6.94.0).
            for (int gi = -1; gi <= 1; gi++) {
                rect(knobX + gi * dp(8) - dp(1.5f), trackY - dp(2),
                     dp(3), dp(20), argb(0x99FFFFFF, alpha));
            }
            break;
        }
        case ROW_TOGGLE: {
            bevel(r.x, r.y, r.w, r.h, argb(pressed ? 0x993E7A4E : 0x663A4A3E, alpha), pressed);
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(16), r.y + r.h * 0.5f, dp(30), white);
            }
            bool on = (row.flags & 4) != 0;
            float pillW = dp(104), pillH = dp(44);
            float pillX = r.x + r.w - pillW - dp(14);
            float pillY = r.y + (r.h - pillH) * 0.5f;
            // Pixel toggle track + square knob (v6.94.0):
            // knob right = on, left = off, word opposite.
            bevel(pillX, pillY, pillW, pillH,
                  argb(on ? 0xFF2E7A3E : 0xAA33424E, alpha), false);
            float knobW = dp(40), knobH = dp(36);
            float knobX = on ? pillX + pillW - knobW - dp(4)
                             : pillX + dp(4);
            bevel(knobX, pillY + dp(4), knobW, knobH,
                  argb(on ? 0xFFBFE8C8 : 0xFF8A9BA8, alpha), pressed);
            label(on ? L_ON : L_OFF,
                  on ? pillX + dp(28) : pillX + pillW - dp(28),
                  pillY + pillH * 0.5f, dp(24), white);
            break;
        }
        case ROW_CYCLE: {
            bevel(r.x, r.y, r.w, r.h, argb(pressed ? 0x993E7A4E : 0x663A4A3E, alpha), pressed);
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(16), r.y + r.h * 0.5f, dp(30), white);
            }
            if (row.dyn2 >= 0) {
                float w = dynTextWidth(row.dyn2, dp(30));
                // Pixel value chip behind cycle value (v6.94.0).
                bevel(r.x + r.w - dp(52) - w, r.y + dp(8),
                      w + dp(44), r.h - dp(16),
                      argb(0xCC0A1620, alpha), false);
                dynText(row.dyn2, r.x + r.w - dp(44) - w, r.y + r.h * 0.5f,
                        dp(30), argb(0xFFFFD98A, alpha));
            }
            // Cycle arrows on the right edge.
            float ax = r.x + r.w - dp(26);
            float ay = r.y + r.h * 0.5f;
            seg(ax - dp(7), ay - dp(12), ax + dp(3), ay - dp(2), dp(3.5f), white);
            seg(ax + dp(3), ay - dp(2), ax - dp(7), ay + dp(8), dp(3.5f), white);
            break;
        }
        case ROW_ITEM: {
            // Compact one-screen cell (v1.24.0): icon + count only,
            // the name/description lives in the info row below.
            bool picked = (row.flags & 4) != 0;
            float cellAlpha = alpha * (row.count == 0 ? 0.58f : 1.0f);
            slot(r.x, r.y, r.w, r.h, picked || pressed,
                 cellAlpha);
            float icon = std::min(r.w, r.h) *
                         (picked ? 0.96f : 0.92f);
            if (row.item > 0) {
                drawCube(r.x + r.w * 0.5f, r.y + r.h * 0.50f, icon,
                         row.item, cellAlpha);
            }
            if (row.item >= 1000) {
                enchantDiamonds(r.x + dp(10), r.y + dp(10), dp(6),
                                row.item, cellAlpha);
            }
            if (row.value >= 0.0f) {
                durabilityBar(r.x + dp(5), r.y + r.h - dp(7),
                              r.w - dp(10), row.value);
            }
            if (row.count != 0) {
                // Count badge bottom-right with its own backing
                // so it stays readable over the enlarged icon
                // (v1.87.0: bigger, white on dark).
                rect(r.x + r.w - dp(36), r.y + r.h - dp(25),
                     dp(34), dp(23), argb(0xCC0A1620, cellAlpha));
            }
            if (row.count < 0) {
                label(L_INFINITY, r.x + r.w - dp(19),
                      r.y + r.h - dp(13), dp(20),
                      argb(0xFFFFFFFF, cellAlpha));
            } else if (row.count > 0) {
                drawNumber((float) row.count, 0, false,
                           r.x + r.w - dp(6), r.y + r.h - dp(13),
                           dp(20), argb(0xFFFFFFFF, cellAlpha));
            }
            break;
        }
        case ROW_TABS: {
            // Four category tabs; row.item = selected, dyn1 = first
            // of four consecutive category texts.
            float tabW = r.w / 4.0f;
            for (int t = 0; t < 4; t++) {
                bool sel = row.item == t;
                RectF tr{r.x + tabW * t + dp(3), r.y + dp(4),
                         tabW - dp(6), r.h - dp(8)};
                bevel(tr.x, tr.y, tr.w, tr.h,
                      argb(sel ? 0xFF2E7A3E : 0xFF16262E), pressed && sel);
                if (row.dyn1 >= 0) {
                    float th = 24.0f;
                    float fit = (bagContentWDp() / 4.0f * 0.16f) /
                                gFontScale;
                    if (th > fit) th = fit;
                    dynTextCenter(row.dyn1 + t, tr.x + tr.w * 0.5f,
                                  tr.y + tr.h * 0.5f, dp(th),
                                  argb(0xFFFFFFFF));
                }
            }
            break;
        }
        case ROW_PREVIEW: {
            // Selected-item info only (v6.117.0): the
            // player figure is gone. dyn1 = held name,
            // dyn2 = mode/count line.
            bevel(r.x, r.y, r.w, r.h, argb(0x593E5A44), false);
            if (row.item > 0) {
                slot(r.x + dp(18), r.y + dp(18),
                     r.h - dp(36), r.h - dp(36), false, alpha);
                drawCube(r.x + dp(18) + (r.h - dp(36)) * 0.5f,
                         r.y + r.h * 0.5f,
                         (r.h - dp(36)) * 0.8f, row.item, 1.0f);
            }
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(170), r.y + dp(52),
                        dp(34), white);
            }
            if (row.dyn2 >= 0) {
                dynText(row.dyn2, r.x + dp(170), r.y + dp(100),
                        dp(28), pale);
            }
            break;
        }
        case ROW_HOTBAR: {
                int slot = inventoryIndexOf(absRow, ROW_HOTBAR);
                float pitch = L.contentW / 10.0f;
                return {L.contentX + slot * pitch + dp(3),
                        L.y + dp(bagHotbarY()),
                        pitch - dp(6), dp(bagHotbarH())};
            }
            default:
                return {L.contentX, L.y + dp(bagModeY()),
                        L.contentW, dp(bagModeH())};
        }
    }
    float y = L.contentY + panelRowOffsetY(absRow) - gPanelScroll;
    return {L.contentX, y, L.contentW, panelRowHeight(row)};
}

RectF panelFooterRect(const PanelLayout &L, int index) {
    int count = (gPanelFooter[0] >= 0 ? 1 : 0) + (gPanelFooter[1] >= 0 ? 1 : 0);
    if (count == 0) return {0, 0, 0, 0};
    float btnW = dp(280);
    float gap = dp(14);
    float total = btnW * count + gap * (count - 1);
    float startX = L.x + (L.w - total) * 0.5f;
    int slot = (index == 1 && gPanelFooter[0] >= 0) ? 1 : 0;
    return {startX + slot * (btnW + gap), L.footerY, btnW, dp(58)};
}

// Number drawing with digit labels; supports one decimal and percent.
void drawNumber(float value, int decimals, bool percent,
                float rightX, float cy, float heightPx, Color tint) {
    char buf[24];
    if (decimals > 0) {
        int scaled = (int) std::lround(value * 10.0f);
        int whole = scaled / 10;
        int frac = scaled < 0 ? -(scaled % 10) : scaled % 10;
        if (whole < 0 && scaled > -10) {
            // -0.x
            buf[0] = '-'; buf[1] = '0'; buf[2] = '.';
            buf[3] = (char) ('0' + frac); buf[4] = 0;
        } else {
            int n = 0;
            char rev[12]; int r = 0;
            int w = whole < 0 ? -whole : whole;
            if (w == 0) rev[r++] = '0';
            while (w > 0) { rev[r++] = (char) ('0' + w % 10); w /= 10; }
            if (whole < 0) buf[n++] = '-';
            while (r > 0) buf[n++] = rev[--r];
            buf[n++] = '.';
            buf[n++] = (char) ('0' + frac);
            buf[n] = 0;
        }
    } else {
        int v = (int) std::lround(value);
        int n = 0;
        char rev[12]; int r = 0;
        int w = v < 0 ? -v : v;
        if (w == 0) rev[r++] = '0';
        while (w > 0) { rev[r++] = (char) ('0' + w % 10); w /= 10; }
        if (v < 0) buf[n++] = '-';
        while (r > 0) buf[n++] = rev[--r];
        buf[n] = 0;
    }
    float digitW = heightPx * 0.62f;
    int len = 0;
    while (buf[len]) len++;
    float totalW = digitW * len + (percent ? digitW * 1.1f : 0.0f);
    float x = rightX - totalW;
    for (int i = 0; i < len; i++) {
        float cx = x + digitW * (i + 0.5f);
        if (buf[i] >= '0' && buf[i] <= '9') {
            label(L_DIGIT_BASE + (buf[i] - '0'), cx, cy, heightPx, tint);
        } else if (buf[i] == '.') {
            circle(cx, cy + heightPx * 0.32f, heightPx * 0.09f, tint, 10);
        } else if (buf[i] == '-') {
            rect(cx - digitW * 0.3f, cy - dp(1.5f), digitW * 0.6f, dp(3), tint);
        }
    }
    if (percent) {
        float px = x + digitW * len + digitW * 0.55f;
        ring(px - digitW * 0.22f, cy - heightPx * 0.22f, heightPx * 0.16f,
             dp(2), tint, 14);
        ring(px + digitW * 0.22f, cy + heightPx * 0.22f, heightPx * 0.16f,
             dp(2), tint, 14);
        seg(px + digitW * 0.3f, cy - heightPx * 0.38f,
            px - digitW * 0.3f, cy + heightPx * 0.38f, dp(2.5f), tint);
    }
}

void drawPanelRow(const PanelLayout &L, int absRow, const PanelRow &row) {
    RectF r = panelRowRect(L, absRow, row);
    if (gPanelKind == PANEL_INVENTORY && row.type == ROW_ITEM) {
        float gy = L.y + dp(bagGridY());
        if (r.y + r.h < gy - dp(4) ||
            r.y > gy + dp(bagGridH()) + dp(4)) return;
    } else if (r.y + r.h < L.contentY - dp(4) ||
               r.y > L.contentY + L.contentH + dp(4)) return;
    bool enabled = (row.flags & 1) != 0;
    bool primary = (row.flags & 2) != 0;
    bool pressed = gPanelPressedRow == absRow;
    float alpha = enabled ? 1.0f : 0.5f;
    Color white = argb(0xFFFFFFFF, alpha);
    Color pale = argb(0xFFBFE3F2, alpha);
    switch (row.type) {
        case ROW_BUTTON: {
            bevel(r.x, r.y, r.w, r.h,
                  argb(primary ? 0xFF2E7A3E : 0xFF16262E, alpha), pressed);
            float off = pressed ? dp(2) : 0.0f;
            if (row.dyn1 >= 0) {
                dynTextCenter(row.dyn1, r.x + r.w * 0.5f, r.y + off + r.h * 0.5f,
                              dp(30), white);
            } else if (row.label >= 0) {
                label(row.label, r.x + r.w * 0.5f, r.y + off + r.h * 0.5f,
                      dp(30), white);
            }
            break;
        }
        case ROW_TEXT: {
            if (gPanelKind == PANEL_INVENTORY) {
                bevel(r.x, r.y, r.w, r.h, argb(0xCC16262E), false);
            }
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(10), r.y + r.h * 0.5f,
                        dp(gPanelKind == PANEL_INVENTORY ? 22 : 26),
                        pale);
            } else if (row.label >= 0) {
                label(row.label, r.x + r.w * 0.5f, r.y + r.h * 0.5f, dp(24), pale);
            }
            break;
        }
        case ROW_SLIDER: {
            // item = min*10, count = max*10; flags: 8=percent 16=one decimal.
            float minV = row.item / 10.0f;
            float maxV = row.count / 10.0f;
            float frac = (gPanelSliderRow == absRow) ? gPanelSliderValue : row.value;
            float display = minV + (maxV - minV) * frac;
            if (row.dyn1 >= 0) dynText(row.dyn1, r.x + dp(4), r.y + dp(18), dp(28), white);
            drawNumber(display, (row.flags & 16) ? 1 : 0, (row.flags & 8) != 0,
                       r.x + r.w - dp(6), r.y + dp(18), dp(26),
                       argb(0xFFFFD98A, alpha));
            float trackX = r.x + dp(8);
            float trackW = r.w - dp(16);
            float trackY = r.y + dp(50);
            bevel(trackX, trackY, trackW, dp(16), argb(0xAA0A1620, alpha), false);
            rect(trackX + dp(2), trackY + dp(2), (trackW - dp(4)) * frac,
                 dp(12), argb(0xFF57B84A, alpha));
            // Grey zone past the cap (flag 32, dyn2 = cap
            // permille): render distance may not pass the view
            // distance (v1.27.0). Drawn over the fill so dragging
            // into it visibly enters dead territory.
            if ((row.flags & 32) != 0 && row.dyn2 >= 0 &&
                row.dyn2 < 1000) {
                float capFrac = row.dyn2 / 1000.0f;
                float capX = trackX + trackW * capFrac;
                rect(capX, trackY + dp(1), trackX + trackW - capX,
                     dp(14), argb(0xD9555555, alpha));
                // Hatch marks so it reads as disabled, not empty.
                for (float hx = capX + dp(10);
                     hx < trackX + trackW - dp(4); hx += dp(18)) {
                    seg(hx, trackY + dp(14), hx + dp(7),
                        trackY + dp(2), dp(2.5f),
                        argb(0xFF8A8A8A, alpha));
                }
                rect(capX - dp(2), trackY - dp(5), dp(4), dp(26),
                     argb(0xFFC8C8C8, alpha));
            }
            float knobX = trackX + trackW * frac;
            bevel(knobX - dp(18), trackY - dp(10), dp(36), dp(36),
                  argb(0xE62E5A3E, alpha), gPanelSliderRow == absRow);
            // Pixel grip stripes on the slider knob (v6.94.0).
            for (int gi = -1; gi <= 1; gi++) {
                rect(knobX + gi * dp(8) - dp(1.5f), trackY - dp(2),
                     dp(3), dp(20), argb(0x99FFFFFF, alpha));
            }
            break;
        }
        case ROW_TOGGLE: {
            bevel(r.x, r.y, r.w, r.h, argb(pressed ? 0x993E7A4E : 0x663A4A3E, alpha), pressed);
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(16), r.y + r.h * 0.5f, dp(30), white);
            }
            bool on = (row.flags & 4) != 0;
            float pillW = dp(104), pillH = dp(44);
            float pillX = r.x + r.w - pillW - dp(14);
            float pillY = r.y + (r.h - pillH) * 0.5f;
            // Pixel toggle track + square knob (v6.94.0):
            // knob right = on, left = off, word opposite.
            bevel(pillX, pillY, pillW, pillH,
                  argb(on ? 0xFF2E7A3E : 0xAA33424E, alpha), false);
            float knobW = dp(40), knobH = dp(36);
            float knobX = on ? pillX + pillW - knobW - dp(4)
                             : pillX + dp(4);
            bevel(knobX, pillY + dp(4), knobW, knobH,
                  argb(on ? 0xFFBFE8C8 : 0xFF8A9BA8, alpha), pressed);
            label(on ? L_ON : L_OFF,
                  on ? pillX + dp(28) : pillX + pillW - dp(28),
                  pillY + pillH * 0.5f, dp(24), white);
            break;
        }
        case ROW_CYCLE: {
            bevel(r.x, r.y, r.w, r.h, argb(pressed ? 0x993E7A4E : 0x663A4A3E, alpha), pressed);
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(16), r.y + r.h * 0.5f, dp(30), white);
            }
            if (row.dyn2 >= 0) {
                float w = dynTextWidth(row.dyn2, dp(30));
                // Pixel value chip behind cycle value (v6.94.0).
                bevel(r.x + r.w - dp(52) - w, r.y + dp(8),
                      w + dp(44), r.h - dp(16),
                      argb(0xCC0A1620, alpha), false);
                dynText(row.dyn2, r.x + r.w - dp(44) - w, r.y + r.h * 0.5f,
                        dp(30), argb(0xFFFFD98A, alpha));
            }
            // Cycle arrows on the right edge.
            float ax = r.x + r.w - dp(26);
            float ay = r.y + r.h * 0.5f;
            seg(ax - dp(7), ay - dp(12), ax + dp(3), ay - dp(2), dp(3.5f), white);
            seg(ax + dp(3), ay - dp(2), ax - dp(7), ay + dp(8), dp(3.5f), white);
            break;
        }
        case ROW_ITEM: {
            // Compact one-screen cell (v1.24.0): icon + count only,
            // the name/description lives in the info row below.
            bool picked = (row.flags & 4) != 0;
            float cellAlpha = alpha * (row.count == 0 ? 0.58f : 1.0f);
            slot(r.x, r.y, r.w, r.h, picked || pressed,
                 cellAlpha);
            float icon = std::min(r.w, r.h) *
                         (picked ? 0.96f : 0.92f);
            if (row.item > 0) {
                drawCube(r.x + r.w * 0.5f, r.y + r.h * 0.50f, icon,
                         row.item, cellAlpha);
            }
            if (row.item >= 1000) {
                enchantDiamonds(r.x + dp(10), r.y + dp(10), dp(6),
                                row.item, cellAlpha);
            }
            if (row.value >= 0.0f) {
                durabilityBar(r.x + dp(5), r.y + r.h - dp(7),
                              r.w - dp(10), row.value);
            }
            if (row.count != 0) {
                // Count badge bottom-right with its own backing
                // so it stays readable over the enlarged icon
                // (v1.87.0: bigger, white on dark).
                rect(r.x + r.w - dp(36), r.y + r.h - dp(25),
                     dp(34), dp(23), argb(0xCC0A1620, cellAlpha));
            }
            if (row.count < 0) {
                label(L_INFINITY, r.x + r.w - dp(19),
                      r.y + r.h - dp(13), dp(20),
                      argb(0xFFFFFFFF, cellAlpha));
            } else if (row.count > 0) {
                drawNumber((float) row.count, 0, false,
                           r.x + r.w - dp(6), r.y + r.h - dp(13),
                           dp(20), argb(0xFFFFFFFF, cellAlpha));
            }
            break;
        }
        case ROW_TABS: {
            // Four category tabs; row.item = selected, dyn1 = first
            // of four consecutive category texts.
            float tabW = r.w / 4.0f;
            for (int t = 0; t < 4; t++) {
                bool sel = row.item == t;
                RectF tr{r.x + tabW * t + dp(3), r.y + dp(4),
                         tabW - dp(6), r.h - dp(8)};
                bevel(tr.x, tr.y, tr.w, tr.h,
                      argb(sel ? 0xFF2E7A3E : 0xFF16262E), pressed && sel);
                if (row.dyn1 >= 0) {
                    float th = 24.0f;
                    float fit = (bagContentWDp() / 4.0f * 0.16f) /
                                gFontScale;
                    if (th > fit) th = fit;
                    dynTextCenter(row.dyn1 + t, tr.x + tr.w * 0.5f,
                                  tr.y + tr.h * 0.5f, dp(th),
                                  argb(0xFFFFFFFF));
                }
            }
            break;
        }
        case ROW_PREVIEW: {
            // Original pixel character preview holding the selected
            // item; dyn1 = held name, dyn2 = mode/count line.
            bevel(r.x, r.y, r.w, r.h, argb(0x593E5A44), false);
            float cx = r.x + dp(86);
            float top = r.y + dp(16);
            float u = dp(11);
            rect(cx - u, top, u * 2, u * 2, argb(0xFFF2C894));       // head
            rect(cx - u, top, u * 2, u * 0.7f, argb(0xFF4A3220));    // hair
            rect(cx - u * 0.45f, top + u * 0.95f, u * 0.3f, u * 0.3f,
                 argb(0xFF202020));
            rect(cx + u * 0.2f, top + u * 0.95f, u * 0.3f, u * 0.3f,
                 argb(0xFF202020));
            rect(cx - u * 1.1f, top + u * 2.1f, u * 2.2f, u * 3.0f,
                 argb(0xFF2E7A3E));                                   // torso
            rect(cx - u * 1.9f, top + u * 2.1f, u * 0.8f, u * 2.8f,
                 argb(0xFF2E7A3E));                                   // arms
            rect(cx + u * 1.1f, top + u * 2.1f, u * 0.8f, u * 2.8f,
                 argb(0xFF2E7A3E));
            rect(cx - u * 1.05f, top + u * 5.2f, u * 0.95f, u * 3.4f,
                 argb(0xFF33506E));                                   // legs
            rect(cx + u * 0.1f, top + u * 5.2f, u * 0.95f, u * 3.4f,
                 argb(0xFF33506E));
            if (row.item > 0) {
                drawCube(cx + u * 2.6f, top + u * 4.6f, dp(44), row.item, 1.0f);
            }
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(190), r.y + dp(44), dp(32), white);
            }
            if (row.dyn2 >= 0) {
                dynText(row.dyn2, r.x + dp(190), r.y + dp(88), dp(26), pale);
            }
            break;
        }
        case ROW_HOTBAR: {
            // Same look as the in-game hotbar (v1.24.0): dark slot,
            // gold frame on the selected slot, icon, small name,
            // count corner and durability bar.
            bool sel = (row.flags & 4) != 0;
            slot(r.x, r.y, r.w, r.h, sel, alpha);
            if (row.item > 0) {
                float slot = std::min(r.w, r.h);
                drawCube(r.x + r.w * 0.5f, r.y + r.h * 0.40f,
                         slot * 0.82f, row.item, alpha);
                if (row.item >= 1000) {
                    enchantDiamonds(r.x + dp(9), r.y + dp(9), dp(5),
                                    row.item, alpha);
                }
                {
                    // Name comes from Kotlin per slot (dyn1)
                    // so it always matches this slot's item;
                    // height fits the slot at any font scale.
                    float nh = 13.0f;
                    float fit = (bagContentWDp() / 10.0f * 0.24f) /
                                gFontScale;
                    if (nh > fit) nh = fit;
                    if (row.dyn1 >= 0) {
                        dynTextCenter(row.dyn1, r.x + r.w * 0.5f,
                                      r.y + r.h * 0.88f, dp(nh),
                                      argb(0xFF333340, alpha));
                    } else {
                        label(itemLabel(row.item), r.x + r.w * 0.5f,
                              r.y + r.h * 0.88f, dp(nh),
                              argb(0xFF333340, alpha));
                    }
                }
                if (row.count != 0) {
                    rect(r.x + r.w - dp(38), r.y + dp(3),
                         dp(35), dp(20),
                         argb(0xCC0A1620, alpha));
                }
                if (row.count < 0) {
                    label(L_INFINITY, r.x + r.w - dp(11), r.y + dp(11),
                          dp(18), argb(0xFFFFD54A, alpha));
                } else if (row.count > 0) {
                    drawNumber((float) row.count, 0, false,
                               r.x + r.w - dp(4), r.y + dp(11), dp(18),
                               argb(0xFFFFD98A, alpha));
                }
                if (row.value >= 0.0f) {
                    durabilityBar(r.x + dp(4), r.y + r.h - dp(6),
                                  r.w - dp(8), row.value);
                }
            }
            break;
        }
        case ROW_RECIPE: {
            bevel(r.x, r.y, r.w, r.h,
                  argb(pressed ? 0xAA3E7A4E : 0x593E5A44, alpha), pressed);
            if (enabled) {
                frame(r.x + dp(2), r.y + dp(2), r.w - dp(4), r.h - dp(4),
                      dp(1.5f), argb(0x6657B84A, alpha));
            }
            drawCube(r.x + dp(42), r.y + r.h * 0.5f, dp(58), row.item, alpha);
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(86), r.y + dp(24), dp(30), white);
            }
            if (row.dyn2 >= 0) {
                dynText(row.dyn2, r.x + dp(86), r.y + dp(56), dp(26),
                        enabled ? argb(0xFF9FE8A8) : argb(0xFFFF9A8A));
            }
            float btnW = dp(118), btnH = dp(46);
            float btnX = r.x + r.w - btnW - dp(14);
            float btnY = r.y + (r.h - btnH) * 0.5f;
            bevel(btnX, btnY, btnW, btnH,
                  argb(enabled ? 0xFF2E7A3E : 0x88666666), pressed && enabled);
            label(enabled ? (gPanelKind == 6 ? L_ENCHANT : L_CRAFT_FULL)
                          : L_NOT_ENOUGH,
                  btnX + btnW * 0.5f, btnY + btnH * 0.5f, dp(24), white);
            break;
        }
        case ROW_SAVE: {
            bevel(r.x, r.y, r.w, r.h,
                  argb(pressed ? 0xAA3E7A4E : 0x593E5A44, alpha), pressed);
            if (row.dyn1 >= 0) {
                dynText(row.dyn1, r.x + dp(16), r.y + dp(24), dp(32), white);
            }
            if (row.dyn2 >= 0) {
                dynText(row.dyn2, r.x + dp(16), r.y + dp(54), dp(25), pale);
            }
            float btnW = dp(92), btnH = dp(48);
            float delX = r.x + r.w - btnW - dp(12);
            float renX = delX - btnW - dp(10);
            float btnY = r.y + (r.h - btnH) * 0.5f;
            bevel(renX, btnY, btnW, btnH, argb(0xFF16262E), false);
            label(L_RENAME, renX + btnW * 0.5f, btnY + btnH * 0.5f, dp(24), white);
            bevel(delX, btnY, btnW, btnH, argb(0xCC8A3324), false);
            label(L_DELETE, delX + btnW * 0.5f, btnY + btnH * 0.5f, dp(24), white);
            break;
        }
        default:
            break;
    }
}

void drawPanel() {
    if (gPanelKind == 0 || gWidth == 0) return;
    PanelLayout L = panelLayout();
    float maxScroll = panelMaxScroll(L);
    if (gPanelFlingVel != 0.0f && !gPanelTouchDown) {
        double now = panelNowMs();
        float dt = (float) ((now - gPanelFlingLastMs) / 1000.0);
        gPanelFlingLastMs = now;
        if (dt > 0.0f && dt < 0.25f) {
            gPanelScroll += gPanelFlingVel * dt;
            gPanelFlingVel *= std::exp(-3.2f * dt);
            if (std::fabs(gPanelFlingVel) < 24.0f) {
                gPanelFlingVel = 0.0f;
            }
            if (gPanelScroll <= 0.0f ||
                gPanelScroll >= maxScroll) {
                gPanelFlingVel = 0.0f;
            }
        } else if (dt >= 0.25f) {
            gPanelFlingVel = 0.0f;
        }
    }
    if (gPanelScroll > maxScroll) gPanelScroll = maxScroll;
    if (gPanelScroll < 0.0f) gPanelScroll = 0.0f;

    // Phase 1: dim + panel chrome + title/subtitle.
    beginUi();
    rect(0, 0, (float) gWidth, (float) gHeight, argb(0x99000000));
    bevel(L.x, L.y, L.w, L.h, argb(0xF01C2B22), false);
    // Grass-green title band + gold accent line (v1.11.0 pixel style).
    rect(L.x + dp(3), L.y + dp(3), L.w - dp(6), dp(52), argb(0xFF2E5A3E));
    rect(L.x + dp(3), L.y + dp(55), L.w - dp(6), dp(3), argb(0xFFE3B84A));
    if (gPanelTitle >= 0) {
        label(gPanelTitle, L.x + L.w * 0.5f, L.y + dp(30), dp(40),
              argb(0xFFFFFFFF));
    }
    if (gPanelSubtitleDyn >= 0) {
        dynTextCenter(gPanelSubtitleDyn, L.x + L.w * 0.5f, L.y + dp(72),
                      dp(26), argb(0xFFBFE3F2));
    }
    endUi();

    // Phase 2: rows. Inventory (v1.73.0): fixed zones first,
    // then the array clipped to its own viewport so cells
    // never paint over tabs, info line or hotbar while
    // scrolling; other panels clip to the content area.
    if (gPanelKind == PANEL_INVENTORY) {
        beginUi();
        for (int i = 0; i < (int) gPanelRows.size(); i++) {
            if (gPanelRows[i].type == ROW_ITEM) continue;
            drawPanelRow(L, gPanelWindowStart + i, gPanelRows[i]);
        }
        gClipOn = true;
        gClipX = L.contentX - dp(4);
        gClipY = L.contentY;
        gClipW = L.contentW + dp(8);
        gClipH = L.contentH;
        endUi();
        gClipOn = false;
        beginUi();
        for (int i = 0; i < (int) gPanelRows.size(); i++) {
            if (gPanelRows[i].type != ROW_ITEM) continue;
            drawPanelRow(L, gPanelWindowStart + i, gPanelRows[i]);
        }
        if (maxScroll > 0.0f) {
            float trackH = dp(bagGridH());
            float thumbH = trackH * trackH / (trackH + maxScroll);
            if (thumbH < dp(36)) thumbH = dp(36);
            float thumbY = L.y + dp(bagGridY()) +
                (trackH - thumbH) * (gPanelScroll / maxScroll);
            rect(L.x + L.w - dp(12), L.y + dp(bagGridY()), dp(5),
                 trackH, argb(0x44FFFFFF));
            rect(L.x + L.w - dp(13), thumbY, dp(7), thumbH,
                 argb(0xCC57B84A));
        }
        gClipOn = true;
        gClipX = L.contentX - dp(4);
        gClipY = L.y + dp(bagGridY());
        gClipW = L.contentW + dp(8);
        gClipH = dp(bagGridH());
        endUi();
        gClipOn = false;
    } else {
        beginUi();
        for (int i = 0; i < (int) gPanelRows.size(); i++) {
            drawPanelRow(L, gPanelWindowStart + i, gPanelRows[i]);
        }
        // Scrollbar.
        if (maxScroll > 0.0f) {
            float trackH = L.contentH;
            float thumbH = trackH * L.contentH / (L.contentH + maxScroll);
            if (thumbH < dp(36)) thumbH = dp(36);
            float thumbY = L.contentY +
                (trackH - thumbH) * (gPanelScroll / maxScroll);
            rect(L.x + L.w - dp(12), L.contentY, dp(5), trackH,
                 argb(0x44FFFFFF));
            rect(L.x + L.w - dp(13), thumbY, dp(7), thumbH,
                 argb(0xCC57B84A));
        }
        gClipOn = true;
        gClipX = L.contentX - dp(4);
        gClipY = L.contentY;
        gClipW = L.contentW + dp(8);
        gClipH = L.contentH;
        endUi();
        gClipOn = false;
    }

    // Phase 3: footer buttons.
    beginUi();
    for (int i = 0; i < 2; i++) {
        if (gPanelFooter[i] < 0) continue;
        RectF r = panelFooterRect(L, i);
        bool pressed = gPanelPressedFooter == i;
        bevel(r.x, r.y, r.w, r.h,
              argb(i == 0 ? 0xFF2E7A3E : 0xFF16262E), pressed);
        float off = pressed ? dp(2) : 0.0f;
        label(gPanelFooter[i], r.x + r.w * 0.5f, r.y + off + r.h * 0.5f,
              dp(28), argb(0xFFFFFFFF));
    }
    endUi();
}

// Hit test: returns absolute row, or -1; sets subAction for save buttons
// (1=rename 2=delete) and sliderHit for slider rows.
int panelHitRow(const PanelLayout &L, float x, float y,
                int &subAction, bool &sliderHit) {
    subAction = 0;
    sliderHit = false;
    if (x < L.contentX || x > L.contentX + L.contentW ||
        y < L.contentY || y > L.contentY + L.contentH) return -1;
    for (int i = 0; i < (int) gPanelRows.size(); i++) {
        int absRow = gPanelWindowStart + i;
        const PanelRow &row = gPanelRows[i];
        RectF r = panelRowRect(L, absRow, row);
        if (!r.contains(x, y)) continue;
        if (gPanelKind == PANEL_INVENTORY &&
            row.type == ROW_ITEM) {
            float gy = L.y + dp(bagGridY());
            if (y < gy || y > gy + dp(bagGridH())) continue;
        }
        if (row.type == ROW_SAVE) {
            float btnW = dp(92), btnH = dp(48);
            float delX = r.x + r.w - btnW - dp(12);
            float renX = delX - btnW - dp(10);
            float btnY = r.y + (r.h - btnH) * 0.5f;
            RectF ren{renX, btnY, btnW, btnH};
            RectF del{delX, btnY, btnW, btnH};
            if (ren.contains(x, y)) subAction = 1;
            else if (del.contains(x, y)) subAction = 2;
        }
        if (row.type == ROW_TABS) {
            int tab = (int) ((x - r.x) / (r.w / 4.0f));
            if (tab < 0) tab = 0;
            if (tab > 3) tab = 3;
            subAction = 10 + tab;
        }
        if (row.type == ROW_SLIDER) sliderHit = true;
        return absRow;
    }
    return -1;
}

float panelSliderFraction(const PanelLayout &L, int absRow, float x) {
    int local = absRow - gPanelWindowStart;
    if (local < 0 || local >= (int) gPanelRows.size()) return 0.0f;
    RectF r = panelRowRect(L, absRow, gPanelRows[local]);
    float trackX = r.x + dp(8);
    float trackW = r.w - dp(16);
    float frac = (x - trackX) / trackW;
    if (frac < 0.0f) frac = 0.0f;
    if (frac > 1.0f) frac = 1.0f;
    return frac;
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
    gDynTex = 0;  // Stale across contexts; panel re-sets it.
    gProgram = 0;  // GL context may be new; rebuild lazily.
    gSizeLoc = -1;  // Uniform locations die with the program.
    gTexLoc = -1;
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
Java_com_tuxunworld_android_NativeUi_nativeSetFontScale(
        JNIEnv *, jobject, jfloat scale) {
    if (scale >= 0.8f && scale <= 1.6f) gFontScale = scale;
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativeDrawHud(
        JNIEnv *env, jobject, jboolean fly, jint selected, jboolean creative,
        jfloat joyX, jfloat joyForward, jboolean sprint, jint pressedMask,
        jfloat joyScale, jfloat joyAlpha, jintArray items, jintArray counts,
        jint health, jfloat air, jfloat hurtFlash,
        jfloatArray durability, jintArray minimapColors, jint minimapMode,
        jfloat yaw, jfloat markerDx, jfloat markerDz, jfloat sleepFade,
        jint hunger, jfloat buttonScale, jfloat hotbarAlpha,
        jfloatArray layout, jint xpLevel, jfloat xpFraction) {
    if (gWidth == 0 || gHeight == 0) return;
    gJoyScale = joyScale;
    gJoyAlpha = joyAlpha;
    gSelectedForHit = selected;
    jsize count = env->GetArrayLength(items);
    gHotbarCount = count;
    std::vector<jint> itemVec(count), countVec(count);
    env->GetIntArrayRegion(items, 0, count, itemVec.data());
    env->GetIntArrayRegion(counts, 0, count, countVec.data());
    std::vector<jfloat> durVec(count, -1.0f);
    if (durability != nullptr &&
        env->GetArrayLength(durability) >= count) {
        env->GetFloatArrayRegion(durability, 0, count, durVec.data());
    }
    gMinimapMode = minimapMode;
    gButtonScale = buttonScale;
    gHotbarAlpha = hotbarAlpha;
    if (layout != nullptr && env->GetArrayLength(layout) >= 20) {
        env->GetFloatArrayRegion(layout, 0, 20, gLayout);
    }

    beginUi();

    // Joystick (v1.1.0 minimal): thin ring + small round knob, no decor.
    float jr = joyRadius(), jcx = joyCenterX(), jcy = joyCenterY();
    circle(jcx, jcy, jr, argb(0xFF10222E, 0.12f * gJoyAlpha), 48);
    ring(jcx, jcy, jr, dp(2),
         sprint ? argb(0xFFFF8A3C, 0.8f * gJoyAlpha)
                : argb(0xFFFFFFFF, 0.35f * gJoyAlpha), 48);
    float knobR = jr * 0.30f;
    float kx = jcx + joyX * jr * 0.62f;
    float ky = jcy - joyForward * jr * 0.62f;
    circle(kx, ky, knobR,
           sprint ? argb(0xFFFF8A3C, 0.55f * gJoyAlpha)
                  : argb(0xFFFFFFFF, 0.45f * gJoyAlpha), 36);
    ring(kx, ky, knobR, dp(1.5f), argb(0xFFFFFFFF, 0.35f * gJoyAlpha), 36);
    if (sprint) {
        label(L_SPRINT, jcx, jcy - jr - dp(16), dp(20), argb(0xFFFFB74D));
    }

    // Action buttons.
    drawButton(ROLE_JUMP, L_JUMP, 0xFF2E5A3E, (pressedMask & 1) != 0);
    drawButton(ROLE_DIG, L_DIG, 0xFF5A4028, (pressedMask & 2) != 0);
    drawButton(ROLE_PLACE, L_PLACE, 0xFF24486E, (pressedMask & 4) != 0);
    drawButton(ROLE_DOWN, L_DOWN, 0xFF16262E, (pressedMask & 8) != 0);
    drawButton(ROLE_CRAFT, L_CRAFT_FULL, 0xFF1E4A44, false);
    drawButton(ROLE_BAG, L_BAG_FULL, 0xFF5A4028, false);
    // Survival cannot fly (v1.17.0): button visibly dimmed.
    drawButton(ROLE_FLY, fly ? L_FLY_ON : L_FLY,
               fly ? 0xFF2E7A3E : 0xFF16262E, false,
               creative ? 1.0f : 0.35f);
    drawButton(ROLE_PAUSE, L_PAUSE_FULL, 0xFF16262E, false);

    // Hotbar backing + slots.
    float slot = hotbarSlotSize();
    float total = slot * count;
    float startX = (gWidth - total) * 0.5f + layoutDx(9);
    float top = gHeight - dp(4) - slot * 1.08f + layoutDy(9);
    float ha = gHotbarAlpha;
    rect(startX - dp(4), top - dp(4), total + dp(8), slot * 1.08f + dp(8),
         argb(0xFF0A1620, 0.25f * ha));
    for (int i = 0; i < count; i++) {
        RectF r = hotbarRect(i, selected);
        bool sel = i == selected;
        slot(r.x, r.y, r.w, r.h, sel, ha);
        int item = itemVec[i];
        int cnt = countVec[i];
        float alpha = ((!creative && cnt == 0 && item > 0)
                           ? 0.35f : 1.0f) * ha;
        if (item == -2) {
            // Backpack key cell (v6.82.0), original icon.
            float cx = r.x + r.w * 0.5f;
            float cy = r.y + r.h * 0.42f;
            float s = slot * 0.34f;
            bevel(cx - s, cy - s * 0.75f, s * 2, s * 1.7f,
                  argb(0xFF8A5A33, ha), false);
            rect(cx - s * 0.62f, cy - s * 0.15f, s * 1.24f,
                 s * 0.72f, argb(0xFF6E4525, ha));
            frame(cx - s * 0.62f, cy - s * 0.15f, s * 1.24f,
                  s * 0.72f, dp(2), argb(0xFFE3B84A, ha));
            seg(cx - s * 0.45f, cy - s * 0.75f,
                cx - s * 0.45f, cy - s * 1.05f, dp(3),
                argb(0xFF5A3A1E, ha));
            seg(cx + s * 0.45f, cy - s * 0.75f,
                cx + s * 0.45f, cy - s * 1.05f, dp(3),
                argb(0xFF5A3A1E, ha));
            seg(cx - s * 0.45f, cy - s * 1.05f,
                cx + s * 0.45f, cy - s * 1.05f, dp(3),
                argb(0xFF5A3A1E, ha));
            label(L_BAG, cx, r.y + r.h * 0.88f, dp(11),
                  argb(0xFF333340, ha));
            continue;
        }
        if (item > 0) {
            drawCube(r.x + r.w * 0.5f, r.y + r.h * 0.42f,
                     slot * 0.74f, item, alpha);
            label(itemLabel(item), r.x + r.w * 0.5f,
                  r.y + r.h * 0.88f, dp(11),
                  argb(0xFF333340, alpha));
        }
        if (item >= 1000) {
            enchantDiamonds(r.x + dp(11), r.y + dp(11), dp(6),
                            item, alpha);
        }
        if (item > 0) drawCount(cnt, creative, r.x + r.w - dp(2), r.y + dp(2), slot);
        if (!creative) {
            durabilityBar(r.x + dp(4), r.y + r.h - dp(6), r.w - dp(8),
                          durVec[i]);
        }
    }

    // Experience bar (v1.19.0): above the hotbar, level number over
    // its centre; hidden in creative (xpLevel < 0 from Kotlin).
    if (!creative && xpLevel >= 0) {
        float barH = dp(7);
        float barY = top - dp(16);
        rect(startX, barY, total, barH, argb(0xCC101820, ha));
        float frac = xpFraction < 0.0f ? 0.0f
                     : (xpFraction > 1.0f ? 1.0f : xpFraction);
        if (frac > 0.0f) {
            rect(startX + dp(1), barY + dp(1),
                 (total - dp(2)) * frac, barH - dp(2),
                 argb(0xFF57E84A, ha));
        }
        frame(startX, barY, total, barH, dp(1), argb(0xAAFFFFFF, ha));
        drawNumber((float) xpLevel, 0, false,
                   startX + total * 0.5f + dp(14), barY - dp(2), dp(20),
                   argb(0xFF9FE8A8, ha));
    }

    // Hearts + drumsticks (v6.80.0): original pixel
    // icons, two compact rows about 185dp wide at the
    // top-left; low health pulses, hurt shakes, low
    // hunger jitters. Air bubbles sit above the hearts.
    if (!creative && (health >= 0 || hunger >= 0)) {
        double now = hudNowSeconds();
        float baseX = dp(10);
        float pitch = dp(17.5f);
        float px = dp(1.8f); // 9px icon = 16.2dp
        if (!creative && health >= 0) {
            float pulse = health <= 6
                ? 1.0f + 0.10f * (float) std::sin(now * 6.0)
                : 1.0f;
            float shake = hurtFlash > 0.01f
                ? (float) std::sin(now * 42.0) * dp(2.5f) * hurtFlash
                : 0.0f;
            for (int i = 0; i < 10; i++) {
                int points = health - i * 2;
                float cx = baseX + i * pitch + shake;
                float cy = dp(52);
                float s = px * pulse;
                drawPixelHeart(cx - (s - px) * 4.5f,
                               cy - (s - px) * 4.0f, s, points);
            }
            if (air < 0.999f) {
                int bubbles = (int) std::ceil(air * 10.0f);
                for (int i = 0; i < 10; i++) {
                    float cx = baseX + i * pitch + dp(8);
                    float cy = dp(40);
                    if (i < bubbles) {
                        circle(cx, cy, dp(6), argb(0xCC7FD4F2), 14);
                        circle(cx - dp(2), cy - dp(2), dp(2),
                               argb(0xFFFFFFFF), 8);
                    } else {
                        ring(cx, cy, dp(6), dp(1.6f),
                             argb(0x667FD4F2), 14);
                    }
                }
            }
        }
        if (!creative && hunger >= 0) {
            for (int i = 0; i < 10; i++) {
                int points = hunger - i * 2;
                float jitter = hunger <= 6
                    ? (float) std::sin(now * 9.0 + i * 1.7) * dp(1.6f)
                    : 0.0f;
                drawPixelDrumstick(baseX + i * pitch,
                                   dp(74) + jitter, px, points);
            }
        }
    }
    if (hurtFlash > 0.01f) {
        rect(0, 0, (float) gWidth, (float) gHeight,
             argb(0xFFC81E1E, hurtFlash * 0.32f));
    }

    // Minimap: sampled block colours, player arrow, home flag, north label.
    if (minimapMode != 0 && minimapColors != nullptr) {
        const int kSize = 65;
        jsize mapCount = env->GetArrayLength(minimapColors);
        if (mapCount >= kSize * kSize) {
            std::vector<jint> cells(kSize * kSize);
            env->GetIntArrayRegion(minimapColors, 0, kSize * kSize,
                                   cells.data());
            RectF m = minimapRect();
            bevel(m.x - dp(4), m.y - dp(4), m.w + dp(8), m.h + dp(8),
                  argb(0xCC10222E), false);
            float cell = m.w / kSize;
            for (int row = 0; row < kSize; row++) {
                for (int col = 0; col < kSize; col++) {
                    uint32_t c = (uint32_t) cells[row * kSize + col];
                    rect(m.x + col * cell, m.y + row * cell,
                         cell + 0.6f, cell + 0.6f, argb(c, 0.92f));
                }
            }
            // Home / bed flag (clamped to the map edge).
            // Minimap cells span 3 blocks each (v1.24.0).
            float fx = m.x + (markerDx / 3.0f + 32.5f) / 65.0f * m.w;
            float fy = m.y + (markerDz / 3.0f + 32.5f) / 65.0f * m.h;
            fx = std::max(m.x + dp(5), std::min(m.x + m.w - dp(5), fx));
            fy = std::max(m.y + dp(5), std::min(m.y + m.h - dp(5), fy));
            seg(fx, fy - dp(9), fx, fy + dp(5), dp(2.5f),
                argb(0xFFFFFFFF));
            pushTri(gAtlasBatch, fx, fy - dp(9), -1, -1,
                    fx + dp(10), fy - dp(5.5f), -1, -1,
                    fx, fy - dp(2), -1, -1, argb(0xFFFFD54A));
            // Player arrow at the centre, rotated by yaw (0 = north/up).
            float cx = m.x + m.w * 0.5f, cy = m.y + m.h * 0.5f;
            float s = std::sin(yaw), co = std::cos(yaw);
            auto rot = [&](float lx, float ly, float &ox, float &oy) {
                ox = cx + lx * co + ly * s;
                oy = cy + lx * s - ly * co;
            };
            float ax, ay, bx, by, px2, py2;
            rot(0, dp(11), ax, ay);          // tip (forward)
            rot(-dp(7), -dp(8), bx, by);     // back-left
            rot(dp(7), -dp(8), px2, py2);    // back-right
            pushTri(gAtlasBatch, ax, ay, -1, -1, bx, by, -1, -1,
                    cx, cy, -1, -1, argb(0xFFFFFFFF));
            pushTri(gAtlasBatch, ax, ay, -1, -1, cx, cy, -1, -1,
                    px2, py2, -1, -1, argb(0xFFBFE3F2));
            frame(m.x - dp(4), m.y - dp(4), m.w + dp(8), m.h + dp(8),
                  dp(2), argb(0xAA0A1620));
            label(L_NORTH, m.x + dp(12), m.y + dp(11), dp(15),
                  argb(0xFFFFFFFF));
        }
    }
    if (sleepFade > 0.01f) {
        float a = sleepFade > 1.0f ? 1.0f : sleepFade;
        rect(0, 0, (float) gWidth, (float) gHeight, argb(0xFF000000, a));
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
        uint32_t fill = i == 0 ? 0xFF2E7A3E : 0xFF16262E;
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
        int role = it->second.role;
        // Hold-and-slide: action buttons held + finger move = look,
        // without interrupting the held action (v1.1.0).
        if (role == ROLE_LOOK || role == ROLE_JUMP || role == ROLE_DIG ||
            role == ROLE_PLACE || role == ROLE_DOWN) {
            gLookDX += x - it->second.lastX;
            gLookDY += y - it->second.lastY;
            it->second.lastX = x;
            it->second.lastY = y;
        } else if (role == ROLE_JOYSTICK) {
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

// ---- native panel JNI ------------------------------------------------------

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativePanelSetDynTex(JNIEnv *, jobject,
                                                          jint tex) {
    gDynTex = (GLuint) tex;
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativePanelSet(
        JNIEnv *env, jobject, jint kind, jint titleLabel, jint subtitleDyn,
        jint totalRows, jint windowStart, jint footer0, jint footer1,
        jintArray types, jintArray items, jintArray counts,
        jintArray labels, jintArray dyn1, jintArray dyn2,
        jfloatArray values, jintArray flags,
        jfloatArray dynWidths, jfloat restoreScroll) {
    bool kindChanged = gPanelKind != kind;
    gPanelKind = kind;
    gPanelTitle = titleLabel;
    gPanelSubtitleDyn = subtitleDyn;
    gPanelTotalRows = totalRows;
    gPanelWindowStart = windowStart;
    gPanelFooter[0] = footer0;
    gPanelFooter[1] = footer1;
    jsize n = env->GetArrayLength(types);
    std::vector<jint> t(n), it(n), c(n), l(n), d1(n), d2(n), f(n);
    std::vector<jfloat> v(n);
    if (n > 0) {
        env->GetIntArrayRegion(types, 0, n, t.data());
        env->GetIntArrayRegion(items, 0, n, it.data());
        env->GetIntArrayRegion(counts, 0, n, c.data());
        env->GetIntArrayRegion(labels, 0, n, l.data());
        env->GetIntArrayRegion(dyn1, 0, n, d1.data());
        env->GetIntArrayRegion(dyn2, 0, n, d2.data());
        env->GetFloatArrayRegion(values, 0, n, v.data());
        env->GetIntArrayRegion(flags, 0, n, f.data());
    }
    gPanelRows.clear();
    for (jsize i = 0; i < n; i++) {
        PanelRow row;
        row.type = t[i];
        row.item = it[i];
        row.count = c[i];
        row.label = l[i];
        row.dyn1 = d1[i];
        row.dyn2 = d2[i];
        row.value = v[i];
        row.flags = f[i];
        gPanelRows.push_back(row);
    }
    jsize wn = env->GetArrayLength(dynWidths);
    gDynWidths.assign(wn, 1.0f);
    if (wn > 0) env->GetFloatArrayRegion(dynWidths, 0, wn, gDynWidths.data());
    if (restoreScroll >= 0.0f) {
        gPanelScroll = restoreScroll;
    } else if (kindChanged) {
        gPanelScroll = 0.0f;
    }
    gPanelPressedRow = -1;
    gPanelPressedFooter = -1;
    gPanelSliderRow = -1;
    if (kindChanged) gPanelFlingVel = 0.0f;
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativePanelDraw(JNIEnv *, jobject) {
    drawPanel();
}

JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativePanelClose(JNIEnv *, jobject) {
    gPanelKind = 0;
    gPanelRows.clear();
    gPanelPressedRow = -1;
    gPanelPressedFooter = -1;
    gPanelSliderRow = -1;
    gPanelTouchDown = false;
    gPanelFlingVel = 0.0f;
}

// action: 0=down 1=move 2=up 3=cancel.
// Returns: 900+footer, 1000+row click, 2000+row rename, 3000+row delete,
// 4000+row slider moving, 5000+row slider released, else 0.
JNIEXPORT jint JNICALL
Java_com_tuxunworld_android_NativeUi_nativePanelTouch(JNIEnv *, jobject,
                                                      jint action,
                                                      jfloat x, jfloat y) {
    if (gPanelKind == 0) return 0;
    PanelLayout L = panelLayout();
    if (action == 3) {
        gPanelTouchDown = false;
        gPanelPressedRow = -1;
        gPanelPressedFooter = -1;
        gPanelSliderRow = -1;
        gPanelSliderCandidate = -1;
        return 0;
    }
    if (action == 0) {
        gPanelTouchDown = true;
        gPanelScrolled = false;
        gPanelFlingVel = 0.0f;
        gPanelSampleY = y;
        gPanelPrevSampleY = y;
        gPanelSampleMs = panelNowMs();
        gPanelPrevSampleMs = gPanelSampleMs;
        gPanelTouchStartX = x;
        gPanelTouchStartY = y;
        gPanelTouchLastY = y;
        gPanelPressedRow = -1;
        gPanelPressedFooter = -1;
        gPanelSliderRow = -1;
        gPanelSliderCandidate = -1;
        for (int i = 0; i < 2; i++) {
            if (gPanelFooter[i] >= 0 && panelFooterRect(L, i).contains(x, y)) {
                gPanelPressedFooter = i;
                return 0;
            }
        }
        int sub = 0;
        bool slider = false;
        int row = panelHitRow(L, x, y, sub, slider);
        if (row >= 0) {
            gPanelPressedRow = row;
            if (gPanelKind == PANEL_INVENTORY) {
                int local = row - gPanelWindowStart;
                if (local >= 0 && local < (int) gPanelRows.size() &&
                    gPanelRows[local].type == ROW_ITEM) {
                    // Kotlin times the long press (drop a stack).
                    return 8000 + row;
                }
            }
            if (slider) {
                // Do not change the value yet (v1.16.0): direction
                // decides slider drag vs page scroll on move, so
                // scrolling down the settings page over a slider
                // no longer grabs and changes it.
                gPanelSliderCandidate = row;
            }
        }
        return 0;
    }
    if (!gPanelTouchDown) return 0;
    if (action == 1) {
        float dy = y - gPanelTouchLastY;
        gPanelTouchLastY = y;
        {
            double now = panelNowMs();
            if (now - gPanelSampleMs >= 24.0) {
                gPanelPrevSampleY = gPanelSampleY;
                gPanelPrevSampleMs = gPanelSampleMs;
                gPanelSampleY = y;
                gPanelSampleMs = now;
            }
        }
        if (gPanelSliderCandidate >= 0 && gPanelSliderRow < 0 &&
            !gPanelScrolled) {
            int intent = tuxun_gesture::decide(
                x - gPanelTouchStartX, y - gPanelTouchStartY, dp(10));
            if (intent == tuxun_gesture::kSlider) {
                gPanelSliderRow = gPanelSliderCandidate;
                gPanelSliderCandidate = -1;
            } else if (intent == tuxun_gesture::kScroll) {
                gPanelSliderCandidate = -1;
                gPanelScrolled = true;
                // Apply the whole vertical travel so far: the page
                // follows the finger from where it started.
                float maxScroll = panelMaxScroll(L);
                gPanelScroll -= (y - gPanelTouchStartY);
                if (gPanelScroll < 0.0f) gPanelScroll = 0.0f;
                if (gPanelScroll > maxScroll) gPanelScroll = maxScroll;
                return 6000;
            } else {
                return 0;  // still undecided: change nothing
            }
        }
        if (gPanelSliderRow >= 0) {
            gPanelSliderValue = panelSliderFraction(L, gPanelSliderRow, x);
            int local = gPanelSliderRow - gPanelWindowStart;
            if (local >= 0 && local < (int) gPanelRows.size()) {
                gPanelRows[local].value = gPanelSliderValue;
            }
            return 4000 + gPanelSliderRow;
        }
        if (std::fabs(y - gPanelTouchStartY) > dp(10)) gPanelScrolled = true;
        if (gPanelScrolled) {
            float maxScroll = panelMaxScroll(L);
            gPanelScroll -= dy;
            if (gPanelScroll < 0.0f) gPanelScroll = 0.0f;
            if (gPanelScroll > maxScroll) gPanelScroll = maxScroll;
            return 6000;  // scrolled: Kotlin may refill the window
        }
        return 0;
    }
    if (action == 2) {
        gPanelTouchDown = false;
        if (gPanelScrolled && gPanelSliderRow < 0) {
            double dtMs = panelNowMs() - gPanelPrevSampleMs;
            if (dtMs > 0.0 && dtMs < 220.0) {
                float v = -(y - gPanelPrevSampleY) * 1000.0f /
                          (float) dtMs;
                if (std::fabs(v) >= 140.0f) {
                    if (v > 4200.0f) v = 4200.0f;
                    if (v < -4200.0f) v = -4200.0f;
                    gPanelFlingVel = v;
                    gPanelFlingLastMs = panelNowMs();
                }
            }
        }
        int sliderRow = gPanelSliderRow;
        gPanelSliderRow = -1;
        if (sliderRow < 0 && gPanelSliderCandidate >= 0 &&
            !gPanelScrolled) {
            // A tap on the track still sets the value.
            sliderRow = gPanelSliderCandidate;
            gPanelSliderValue = panelSliderFraction(L, sliderRow, x);
            int local = sliderRow - gPanelWindowStart;
            if (local >= 0 && local < (int) gPanelRows.size()) {
                gPanelRows[local].value = gPanelSliderValue;
            }
        }
        gPanelSliderCandidate = -1;
        if (sliderRow >= 0) {
            gPanelPressedRow = -1;
            return 5000 + sliderRow;
        }
        int footer = gPanelPressedFooter;
        gPanelPressedFooter = -1;
        if (footer >= 0 && !gPanelScrolled &&
            panelFooterRect(L, footer).contains(x, y)) {
            return 900 + footer;
        }
        int pressed = gPanelPressedRow;
        gPanelPressedRow = -1;
        if (pressed < 0 || gPanelScrolled) return 0;
        int sub = 0;
        bool slider = false;
        int row = panelHitRow(L, x, y, sub, slider);
        if (row != pressed) return 0;
        int local = row - gPanelWindowStart;
        if (local >= 0 && local < (int) gPanelRows.size() &&
            (gPanelRows[local].flags & 1) == 0 &&
            gPanelRows[local].type != ROW_RECIPE) {
            return 0;  // disabled rows do not fire (recipes toast instead)
        }
        if (sub >= 10) return 7000 + (sub - 10);
        if (sub == 1) return 2000 + row;
        if (sub == 2) return 3000 + row;
        return 1000 + row;
    }
    return 0;
}

// out: [scrollPx, sliderValue, rowHeightPx, contentHeightPx, viewportPx]
JNIEXPORT void JNICALL
Java_com_tuxunworld_android_NativeUi_nativePanelState(JNIEnv *env, jobject,
                                                      jfloatArray out) {
    PanelLayout L = panelLayout();
    float rowH = dp(58);
    if (gPanelKind == PANEL_SAVES) rowH = dp(80);
    if (gPanelKind == PANEL_INVENTORY) rowH = dp(108);
    jfloat values[5] = {gPanelScroll, gPanelSliderValue, rowH,
                        panelContentHeight(), L.contentH};
    env->SetFloatArrayRegion(out, 0, 5, values);
}


}  // extern "C"
