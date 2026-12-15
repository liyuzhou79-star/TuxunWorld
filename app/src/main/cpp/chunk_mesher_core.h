#pragma once

// Pure chunk meshing core (v1.16.0).
//
// This header has no Android/JNI dependency: it turns an immutable
// voxel snapshot into the exact same vertex arrays the Kotlin
// ChunkMesher produced (same y->z->x scan, direction order, face
// corners, shading, leaf tint, torch boost, shape-box emission and,
// since v1.29.0, greedy coplanar merging of opaque full-cube faces
// with uniform corner shade). Block rules arrive as tables built by
// Kotlin from the existing Blocks/Textures definitions, so the
// rules keep a single source of truth and this file only owns the
// hot loop.
//
// Vertex format (v1.29.0): 7 floats — position xyz, tile-local UV
// in tile units (merged faces span several tiles; the chunk shader
// wraps it back into the one atlas tile), shade, atlas tile index.
//
// Snapshot layout: width/depth 18 (centre 16 plus a one-block border
// on every side), height topY+3 (y = -1 .. topY+1), index
// ((y+1)*18 + (z+1))*18 + (x+1) in chunk-local coordinates.

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <vector>

namespace tuxun_mesher {

constexpr int kChunk = 16;
constexpr int kBorder = 18;
constexpr int kMaxTopY = 1023;

// Per-block flag bits, built by Kotlin (see ChunkMesher.nativeTables).
constexpr uint8_t kFlagTransparent = 1;
constexpr uint8_t kFlagShape = 2;
constexpr uint8_t kFlagWater = 4;
constexpr uint8_t kFlagGlass = 8;
constexpr uint8_t kFlagLeavesDark = 16;
constexpr uint8_t kFlagLeavesLight = 32;
constexpr uint8_t kFlagEmissive = 64;  // torch / campfire self-glow
constexpr uint8_t kFlagLava = 128;     // lava fluid (v3.7.0)

struct Tables {
    // tileFor[block * 6 + dir]
    const int32_t* tiles = nullptr;
    size_t tileCount = 0;
    // flags[block]
    const uint8_t* flags = nullptr;
    size_t flagCount = 0;
    // shapeOffsets[block]..shapeOffsets[block+1] indexes shapeBoxes
    // in units of one box (6 floats: minX,minY,minZ,maxX,maxY,maxZ).
    const int32_t* shapeOffsets = nullptr;
    size_t shapeOffsetCount = 0;
    const float* shapeBoxes = nullptr;
    size_t shapeBoxFloats = 0;
    // uv[tile * 4 + 0..3] = u0,v0,u1,v1
    const float* uv = nullptr;
    size_t uvCount = 0;  // number of tiles
};

struct Result {
    std::vector<float> opaque;
    std::vector<float> trans;
};

// Word-parallel validation helpers (v1.48.0): build() runs
// these checks for every chunk, and the scalar forms read
// more cells than the meshing scan itself (18x18x(topY+3)
// block ids plus 1024x6 tiles plus every shape/uv float).
// Each helper rejects exactly what the scalar loop rejected;
// non-power-of-two bounds keep the scalar path.

// True when every value is < bound (bound a power of two):
// a value is out of range iff any bit above the bound is set,
// negatives included, so four uint16 lanes OR into one mask.
inline bool allBelowPow2(const uint16_t* values, size_t count,
                         size_t bound) {
    const uint64_t laneMask =
        static_cast<uint64_t>(~(bound - 1)) & 0xFFFFu;
    const uint64_t mask = laneMask | (laneMask << 16) |
                          (laneMask << 32) | (laneMask << 48);
    uint64_t acc = 0;
    size_t i = 0;
    for (; i + 4 <= count; i += 4) {
        uint64_t word;
        std::memcpy(&word, values + i, sizeof(word));
        acc |= word & mask;
    }
    if (acc != 0) return false;
    for (; i < count; i++) {
        if (values[i] >= bound) return false;
    }
    return true;
}

// Same check for int32 lanes (tile indices), two per word.
inline bool allBelowPow2(const int32_t* values, size_t count,
                         size_t bound) {
    const uint64_t laneMask =
        static_cast<uint64_t>(
            static_cast<uint32_t>(~(bound - 1)));
    const uint64_t mask = laneMask | (laneMask << 32);
    uint64_t acc = 0;
    size_t i = 0;
    for (; i + 2 <= count; i += 2) {
        uint64_t word;
        std::memcpy(&word, values + i, sizeof(word));
        acc |= word & mask;
    }
    if (acc != 0) return false;
    for (; i < count; i++) {
        if (values[i] < 0 ||
            static_cast<size_t>(values[i]) >= bound) {
            return false;
        }
    }
    return true;
}

// True when every float is finite: NaN/Inf are exactly the
// values whose exponent field is all ones. Adding one
// exponent step carries that case into the sign bit; the low
// lane cannot carry into the high lane (its masked value plus
// the step stays below 2^32).
inline bool allFinite(const float* values, size_t count) {
    constexpr uint64_t kExpMask = 0x7F8000007F800000ull;
    constexpr uint64_t kExpStep = 0x0080000000800000ull;
    constexpr uint64_t kSignMask = 0x8000000080000000ull;
    size_t i = 0;
    for (; i + 2 <= count; i += 2) {
        uint64_t word;
        std::memcpy(&word, values + i, sizeof(word));
        if (((word & kExpMask) + kExpStep) & kSignMask) {
            return false;
        }
    }
    for (; i < count; i++) {
        if (!std::isfinite(values[i])) return false;
    }
    return true;
}

inline bool isPow2(size_t v) { return v != 0 && (v & (v - 1)) == 0; }

// [prevalidated] (v1.54.0): the caller declares these are
// the exact rule tables it built once and never mutates
// (Kotlin's cached nativeTables, identity-checked there),
// so the per-chunk revalidation loops — shape-offset
// monotonicity over 1024 ids, tile range over 6144
// entries, finite checks over every shape/uv float —
// are skipped. Pointer/count sanity still runs, block-id
// range validation in build() still runs per chunk, and
// every other caller keeps the full checks by default.
inline bool tablesValid(const Tables& t,
                        bool prevalidated = false) {
    if (t.tiles == nullptr || t.flags == nullptr ||
        t.shapeOffsets == nullptr || t.uv == nullptr) {
        return false;
    }
    // Id count comes from the tables themselves (v1.47.0:
    // widened past 256 ids); every table must agree on it.
    const size_t ids = t.flagCount;
    if (ids < 256 || ids > 4096 || t.tileCount < ids * 6 ||
        t.shapeOffsetCount < ids + 1 || t.uvCount == 0) {
        return false;
    }
    if (t.shapeOffsets[0] != 0) return false;
    if (prevalidated) return true;
    for (size_t i = 0; i < ids; i++) {
        if (t.shapeOffsets[i + 1] < t.shapeOffsets[i]) return false;
    }
    if (isPow2(t.uvCount)) {
        if (!allBelowPow2(t.tiles, ids * 6, t.uvCount)) {
            return false;
        }
    } else {
        for (size_t i = 0; i < ids * 6; i++) {
            const int32_t tile = t.tiles[i];
            if (tile < 0 ||
                static_cast<size_t>(tile) >= t.uvCount) {
                return false;
            }
        }
    }
    const size_t boxes =
        static_cast<size_t>(t.shapeOffsets[ids]);
    if (boxes * 6 != t.shapeBoxFloats) return false;
    if (!allFinite(t.shapeBoxes, t.shapeBoxFloats)) return false;
    if (!allFinite(t.uv, t.uvCount * 4)) return false;
    return true;
}

inline float torchBoost(float dist) {
    return dist >= 7.0f ? 0.0f : (1.0f - dist / 7.0f) * 1.05f;
}

// [blockFlags] is the caller's already-read flags[block]
// (v1.62.0): the scan read it once per block, and this
// used to re-read it for every one of the six faces.
// [neighborFlags] is the caller's already-read
// flags[neighbor] (v1.98.0): the scan reads each
// neighbour and its flag byte once for the buried
// check, the face loop and the water top together.
inline bool faceVisible(uint8_t blockFlags, uint16_t neighbor,
                        uint8_t neighborFlags) {
    if (neighbor == 0) return true;  // air
    const bool neighborTransparent =
        (neighborFlags & kFlagTransparent) != 0;
    // Same fluid hides the shared face; the opposite
    // fluid keeps it until the meeting solidifies.
    if ((blockFlags & kFlagWater) != 0) {
        return (neighborFlags & kFlagWater) == 0 &&
               neighborTransparent;
    }
    if ((blockFlags & kFlagLava) != 0) {
        return (neighborFlags & kFlagLava) == 0 &&
               neighborTransparent;
    }
    if ((blockFlags & kFlagGlass) != 0) {
        return (neighborFlags & kFlagGlass) == 0 &&
               neighborTransparent;
    }
    return neighborTransparent;
}

/**
 * Build both mesh passes. Returns false (and leaves [out] untouched
 * in spirit: callers must fall back) when any input is malformed.
 * [blocks] uses the snapshot layout documented at the top;
 * [torches] holds (x, y, z, scale) quadruples in world coordinates.
 */
inline bool build(int cx, int cz, int topY,
                  const uint16_t* blocks, size_t blockCount,
                  const float* torches, size_t torchFloats,
                  const Tables& tables, Result& out,
                  float aoStrength = 0.0f, bool greedy = true,
                  bool tablesPrevalidated = false) {
    if (blocks == nullptr || topY < -1 || topY > kMaxTopY) {
        return false;
    }
    const size_t height = static_cast<size_t>(topY + 3);
    if (blockCount != height * kBorder * kBorder) return false;
    if (torchFloats % 4 != 0) return false;
    if (torchFloats > 0 && torches == nullptr) return false;
    // Word-parallel finite check (v1.62.0), same
    // rejection as the scalar loop it replaces.
    if (!allFinite(torches, torchFloats)) return false;
    if (!tablesValid(tables, tablesPrevalidated)) return false;
    // Every cell must name a table row (v1.47.0): a malformed
    // snapshot rejects whole instead of reading past the tables.
    // Word-parallel when the table size allows (v1.48.0, the
    // production 1024 always does); same rejection either way.
    if (isPow2(tables.flagCount)) {
        if (!allBelowPow2(blocks, blockCount, tables.flagCount)) {
            return false;
        }
    } else {
        for (size_t i = 0; i < blockCount; i++) {
            if (blocks[i] >= tables.flagCount) return false;
        }
    }

    static const float kFaces[6][4][3] = {
        {{1, 0, 1}, {1, 0, 0}, {1, 1, 0}, {1, 1, 1}},
        {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
        {{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}},
        {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}},
        {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}},
        {{1, 0, 0}, {0, 0, 0}, {0, 1, 0}, {1, 1, 0}},
    };
    static const float kShades[6] = {0.82f, 0.82f, 1.0f,
                                     0.55f, 0.92f, 0.70f};
    static const int kOrder[6] = {0, 1, 2, 0, 2, 3};

    out.opaque.clear();
    out.trans.clear();
    out.opaque.reserve(32768);
    out.trans.reserve(4096);

    const int x0 = cx * kChunk;
    const int z0 = cz * kChunk;
    // Neighbour offsets in the snapshot (v1.62.0): the
    // scan walks rows sequentially, and every neighbour /
    // AO occluder sits at a constant offset from the
    // centre cell (+-1, +-18, +-324 and combinations).
    // The old at(lx, y, lz) recomputed the full index
    // with two multiplies for the centre, each of the
    // six neighbours and each of the twelve AO reads,
    // buried blocks included. Same cells, same order.
    static const int kNeighborOffset[6] = {
        1, -1, kBorder * kBorder, -kBorder * kBorder,
        kBorder, -kBorder,
    };
    // AO occluder cells (v1.64.0): a face's four corners
    // read side1/side2/corner each — twelve reads of only
    // eight distinct cells (the 3x3 ring in the neighbour
    // plane; each edge cell serves two corners). Read the
    // eight once per face and map corners onto them.
    // Order per direction: tangent1 -/+, tangent2 -/+,
    // then the four diagonal corners (-,-), (-,+), (+,-),
    // (+,+) in (tangent1, tangent2) signs, where the
    // tangents are (axis+1)%3 and (axis+2)%3 as before.
    // Offsets are snapshot units (dx + dz*18 + dy*324)
    // from the centre cell, neighbour step included.
    // ChunkMesher.kt derives the same tables from its
    // DIRS/FACES; the host test pins every entry against
    // the old twelve-read formula.
    static const int kAoOffset[6][8] = {
        {-323, 325, -17, 19, -341, -305, 307, 343},
        {-325, 323, -19, 17, -343, -307, 305, 341},
        {306, 342, 323, 325, 305, 307, 341, 343},
        {-342, -306, -325, -323, -343, -341, -307, -305},
        {17, 19, -306, 342, -307, 341, -305, 343},
        {-19, -17, -342, 306, -343, 305, -341, 307},
    };
    // Per corner: indices into the eight cells above for
    // (side1, side2, corner), corner order as kFaces.
    static const int kAoCorner[6][4][3] = {
        {{0, 3, 5}, {0, 2, 4}, {1, 2, 6}, {1, 3, 7}},
        {{0, 2, 4}, {0, 3, 5}, {1, 3, 7}, {1, 2, 6}},
        {{1, 2, 6}, {1, 3, 7}, {0, 3, 5}, {0, 2, 4}},
        {{0, 2, 4}, {0, 3, 5}, {1, 3, 7}, {1, 2, 6}},
        {{0, 2, 4}, {1, 2, 6}, {1, 3, 7}, {0, 3, 5}},
        {{1, 2, 6}, {0, 2, 4}, {0, 3, 5}, {1, 3, 7}},
    };
    auto lightAt = [&](int x, int y, int z) -> float {
        float best = 0.0f;
        for (size_t i = 0; i + 3 < torchFloats; i += 4) {
            const float ddx = torches[i] - (x + 0.5f);
            const float ddy = torches[i + 1] - (y + 0.5f);
            const float ddz = torches[i + 2] - (z + 0.5f);
            // Component early-out (v1.28.0, mirrors Kotlin):
            // distance >= any component and boost is zero at
            // 7*scale, so only exact zeros are skipped.
            const float reach = 7.0f * torches[i + 3];
            if (ddx >= reach || ddx <= -reach ||
                ddy >= reach || ddy <= -reach ||
                ddz >= reach || ddz <= -reach) {
                continue;
            }
            const float dist =
                std::sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
            const float boost = torchBoost(dist / torches[i + 3]);
            if (boost > best) best = boost;
        }
        return best;
    };
    // Tile-local UV ceiling shave (v1.29.0, mirrors Kotlin
    // UV_EPS): the shader fract() wrap must never land exactly
    // on the tile's far edge.
    constexpr float kUvEps = 1.0f / 512.0f;
    auto emitFace = [&](std::vector<float>& dst, int x, int y, int z,
                        int dir, int32_t tile, float shade,
                        float topH = 1.0f,
                        const float* ao = nullptr,
                        float glow = 0.0f,
                        const float* corners = nullptr) {
        // No-AO shade is one value for all six vertices
        // (v1.62.0): shade * 1.0f + glow, computed once.
        const float flatShade = shade + glow;
        const float tileF = static_cast<float>(tile);
        // Bulk direct write (v1.68.0, mirrors the Kotlin
        // FloatList ensure+cursor form): one resize for
        // the face's 42 floats, then raw pointer stores,
        // instead of 42 push_back capacity checks. The
        // floats written, and their order, are unchanged.
        const size_t base = dst.size();
        dst.resize(base + 42);
        float* w = dst.data() + base;
        for (int oi = 0; oi < 6; oi++) {
            const int i = kOrder[oi];
            const float* c = kFaces[dir][i];
            *w++ = x + c[0];
            // Smoothed fluid corners (v3.7.0), order
            // (0,0) (1,0) (1,1) (0,1); mirrors Kotlin.
            *w++ = y + (c[1] > 0.5f
                            ? (corners != nullptr
                                   ? corners[c[2] < 0.5f
                                                 ? static_cast<int>(c[0])
                                                 : 3 - static_cast<int>(c[0])]
                                   : topH)
                            : c[1]);
            *w++ = z + c[2];
            *w++ = (i == 0 || i == 3) ? 0.0f : 1.0f - kUvEps;
            *w++ = i < 2 ? 1.0f - kUvEps : 0.0f;
            *w++ = ao != nullptr ? shade * ao[i] + glow
                                 : flatShade;
            *w++ = tileF;
        }
    };

    // Greedy-merge records (v1.29.0, mirrors ChunkMesher.kt):
    // packed position + key (shade bits | block | tile). Thread
    // local so repeated builds reuse capacity.
    struct Record {
        int32_t pos;
        // Bucket computed once at registration (v1.62.0):
        // the counting sort used to derive it twice per
        // record. It rides in the padding before [key],
        // so the record size is unchanged.
        int32_t bucket;
        int64_t key;
    };
    thread_local std::vector<Record> records;
    records.clear();

    for (int y = 0; y <= topY; y++) {
        for (int lz = 0; lz < kChunk; lz++) {
            const int z = z0 + lz;
            // Row start in the snapshot (v1.62.0): centre
            // cells advance one step per lx from here.
            const uint16_t* row =
                blocks +
                (static_cast<size_t>(y + 1) * kBorder +
                 static_cast<size_t>(lz + 1)) *
                    kBorder +
                1;
            for (int lx = 0; lx < kChunk; lx++) {
                const int x = x0 + lx;
                const uint16_t* cell = row + lx;
                const uint16_t b = *cell;
                if (b == 0) continue;
                const uint8_t flags = tables.flags[b];
                std::vector<float>& target =
                    (flags & (kFlagWater | kFlagLava |
                              kFlagGlass)) != 0
                        ? out.trans
                        : out.opaque;
                // Lazy torch light (v1.28.0, mirrors Kotlin):
                // buried blocks emit no face and skip the scan.
                float light = -1.0f;
                if ((flags & kFlagShape) != 0) {
                    light = lightAt(x, y, z);
                    const int32_t begin = tables.shapeOffsets[b];
                    const int32_t end = tables.shapeOffsets[b + 1];
                    // Per-face tile/shade once per block
                    // (v1.39.0, mirrors Kotlin): multi-box
                    // shapes recomputed both per box. Output
                    // order is unchanged.
                    int32_t shapeTiles[6];
                    float shapeShades[6];
                    for (int dir = 0; dir < 6; dir++) {
                        shapeTiles[dir] = tables.tiles[b * 6 + dir];
                        shapeShades[dir] =
                            std::min(2.0f, kShades[dir] + light) +
                            ((flags & kFlagEmissive) != 0 ? 0.9f
                                                          : 0.0f);
                    }
                    for (int32_t bi = begin; bi < end; bi++) {
                        const float* box = tables.shapeBoxes +
                            static_cast<size_t>(bi) * 6;
                        // Box origin/size once per box
                        // (v1.62.0): the same subtractions
                        // ran for every vertex of every
                        // face. Same expressions, same
                        // association, bit-identical.
                        // Chunk-local vertices (v1.81.0,
                        // mirrors ChunkMesher.kt): emit
                        // 0..16 so half-block offsets stay
                        // exact at +/-10M.
                        const float boxOx = lx + box[0];
                        const float boxOy = y + box[1];
                        const float boxOz = lz + box[2];
                        const float boxW = box[3] - box[0];
                        const float boxH = box[4] - box[1];
                        const float boxD = box[5] - box[2];
                        // Bulk direct write per box (v1.68.0):
                        // one resize for 6 faces x 42 floats,
                        // then raw pointer stores instead of
                        // 252 push_back capacity checks. The
                        // floats and their order are unchanged.
                        const size_t boxBase = target.size();
                        target.resize(boxBase + 252);
                        float* bw = target.data() + boxBase;
                        for (int dir = 0; dir < 6; dir++) {
                            const float tileF =
                                static_cast<float>(
                                    shapeTiles[dir]);
                            const float shade = shapeShades[dir];
                            for (int oi = 0; oi < 6; oi++) {
                                const int i = kOrder[oi];
                                const float* c = kFaces[dir][i];
                                *bw++ = boxOx + c[0] * boxW;
                                *bw++ = boxOy + c[1] * boxH;
                                *bw++ = boxOz + c[2] * boxD;
                                *bw++ = (i == 0 || i == 3)
                                            ? 0.0f
                                            : 1.0f - kUvEps;
                                *bw++ = i < 2 ? 1.0f - kUvEps
                                              : 0.0f;
                                *bw++ = shade;
                                *bw++ = tileF;
                            }
                        }
                    }
                    continue;
                }
                // Buried ordinary block early-out (v1.70.0,
                // mirrors ChunkMesher.kt): underground most
                // cells are ordinary blocks whose six
                // neighbours are all opaque, so every face
                // is invisible. One OR of the six neighbour
                // flag bytes decides it instead of the
                // six-face loop plus tint/light setup. A
                // cell next to air never skips (faceVisible
                // special-cases air whether or not its
                // table row carries the transparent flag);
                // water/glass take their own visibility
                // rules and shapes returned above, so
                // neither is skipped.
                // Neighbours read once (v1.98.0,
                // mirrors ChunkMesher.kt): the buried
                // check read all six cells and flag
                // bytes, the face loop read the same
                // six again (faceVisible re-read each
                // flag byte) and the water top read
                // the upper neighbour a third time.
                // Same cells, same DIRS order, same
                // faces; buried blocks read exactly
                // what they read before.
                uint16_t nb[6];
                uint8_t nbFlags[6];
                for (int dir = 0; dir < 6; dir++) {
                    nb[dir] = cell[kNeighborOffset[dir]];
                    nbFlags[dir] = tables.flags[nb[dir]];
                }
                if ((flags & (kFlagWater | kFlagLava |
                              kFlagGlass)) == 0 &&
                    nb[0] != 0 && nb[1] != 0 && nb[2] != 0 &&
                    nb[3] != 0 && nb[4] != 0 && nb[5] != 0 &&
                    ((nbFlags[0] | nbFlags[1] | nbFlags[2] |
                      nbFlags[3] | nbFlags[4] | nbFlags[5]) &
                     kFlagTransparent) == 0) {
                    continue;
                }
                // Per-block constants once (v1.98.0):
                // AO gate, glow and tile base were
                // re-judged / recomputed per face.
                const bool useAo =
                    aoStrength > 0.0f &&
                    (flags & kFlagTransparent) == 0;
                const float glow =
                    (flags & kFlagEmissive) != 0 ? 0.9f : 0.0f;
                const int32_t tileBase = b * 6;
                const float tint =
                    (flags & kFlagLeavesDark) != 0
                        ? 0.68f
                        : (flags & kFlagLeavesLight) != 0 ? 1.22f
                                                           : 1.0f;
                // Water top height once per block
                // (v2.0.0, mirrors ChunkMesher.kt): it
                // depends only on the block and its
                // upper neighbour, yet every visible
                // face recomputed it. Water surface
                // below block top, lower for weaker
                // flow (v1.24.0; ids: 10/85 source,
                // 106..112 flow levels 1..7).
                float topH = 1.0f;
                const uint8_t fluidFlag =
                    flags & (kFlagWater | kFlagLava);
                float cornerH[4];
                const float* corners = nullptr;
                if (fluidFlag != 0 &&
                    (nbFlags[2] & fluidFlag) == 0) {
                    // Surface height by level (v3.7.0):
                    // water 8/1..7 over 0.88, lava 4/1..3
                    // (ids 92, 310..312) over 0.92.
                    if ((flags & kFlagLava) != 0) {
                        const int level =
                            b == 92 ? 4 : b - 309;
                        topH = level / 4.0f * 0.92f;
                    } else if (b == 10 || b == 85) {
                        topH = 0.88f;
                    } else {
                        topH = (b - 105) / 8.0f * 0.88f;
                    }
                    // Smoothed corners: equal-weight
                    // average of same-fluid cells touching
                    // each corner
                    // (fluid above counts full height).
                    // Mirrors Fluid.cornerHeights exactly,
                    // arithmetic order included.
                    auto heightAt = [&](int dx, int dz) -> float {
                        const uint16_t* ncell =
                            cell + dx + dz * kBorder;
                        const uint8_t nf =
                            tables.flags[*ncell];
                        if ((nf & fluidFlag) == 0) return -1.0f;
                        const uint16_t above =
                            ncell[kBorder * kBorder];
                        if ((tables.flags[above] &
                             fluidFlag) != 0) {
                            return 1.0f;
                        }
                        const uint16_t nbId = *ncell;
                        if ((flags & kFlagLava) != 0) {
                            const int level =
                                nbId == 92 ? 4 : nbId - 309;
                            return level / 4.0f * 0.92f;
                        }
                        if (nbId == 10 || nbId == 85) {
                            return 0.88f;
                        }
                        return (nbId - 105) / 8.0f * 0.88f;
                    };
                    float grid[9];
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            grid[(dz + 1) * 3 + (dx + 1)] =
                                heightAt(dx, dz);
                        }
                    }
                    // Equal weights in absolute (oz, ox)
                    // order (v4.3.0), mirroring
                    // Fluid.cornerHeights: shared corners
                    // agree exactly, no surface seams.
                    for (int i = 0; i < 4; i++) {
                        const int sx =
                            (i == 1 || i == 2) ? 1 : -1;
                        const int sz = i >= 2 ? 1 : -1;
                        float sum = 0.0f;
                        float weight = 0.0f;
                        const int oz0 = sz < 0 ? -1 : 0;
                        const int oz1 = sz < 0 ? 0 : 1;
                        const int ox0 = sx < 0 ? -1 : 0;
                        const int ox1 = sx < 0 ? 0 : 1;
                        for (int oz = oz0; oz <= oz1; oz++) {
                            for (int ox = ox0; ox <= ox1;
                                 ox++) {
                                const float h =
                                    grid[(oz + 1) * 3 +
                                         (ox + 1)];
                                if (h >= 0.0f) {
                                    sum += h;
                                    weight += 1.0f;
                                }
                            }
                        }
                        cornerH[i] = weight > 0.0f
                            ? sum / weight : 1.0f;
                    }
                    corners = cornerH;
                }
                for (int dir = 0; dir < 6; dir++) {
                    if (!faceVisible(flags, nb[dir],
                                     nbFlags[dir])) {
                        continue;
                    }
                    if (light < 0.0f) light = lightAt(x, y, z);
                    const float shade =
                        std::min(2.0f, kShades[dir] + light) * tint;
                    // Corner ambient occlusion (v1.24.0), mirrors
                    // ChunkMesher.faceAo/aoFactor exactly.
                    float ao[4] = {1.0f, 1.0f, 1.0f, 1.0f};
                    if (useAo) {
                        // Eight occluder reads (v1.64.0)
                        // instead of twelve: see kAoOffset.
                        bool occ[8];
                        for (int i = 0; i < 8; i++) {
                            const uint16_t ob =
                                cell[kAoOffset[dir][i]];
                            if (ob == 0) {
                                occ[i] = false;
                            } else {
                                const uint8_t of =
                                    tables.flags[ob];
                                occ[i] =
                                    (of & kFlagTransparent) ==
                                        0 &&
                                    (of & kFlagShape) == 0;
                            }
                        }
                        for (int i = 0; i < 4; i++) {
                            const bool side1 =
                                occ[kAoCorner[dir][i][0]];
                            const bool side2 =
                                occ[kAoCorner[dir][i][1]];
                            const bool corner =
                                occ[kAoCorner[dir][i][2]];
                            const int level = (side1 && side2)
                                                  ? 0
                                                  : 3 - ((side1 ? 1 : 0) +
                                                         (side2 ? 1 : 0) +
                                                         (corner ? 1 : 0));
                            ao[i] = 1.0f -
                                    aoStrength * 0.16f * (3 - level);
                        }
                    }
                    const int32_t tile =
                        tables.tiles[tileBase + dir];
                    const bool uniformAo =
                        !useAo || (ao[0] == ao[1] && ao[0] == ao[2] &&
                                   ao[0] == ao[3]);
                    if (greedy && &target == &out.opaque &&
                        uniformAo) {
                        const float faceShade =
                            shade * (useAo ? ao[0] : 1.0f) + glow;
                        int32_t plane, a, bb;
                        if (dir == 0 || dir == 1) {
                            plane = lx; a = lz; bb = y;
                        } else if (dir == 2 || dir == 3) {
                            plane = y; a = lx; bb = lz;
                        } else {
                            plane = lz; a = lx; bb = y;
                        }
                        uint32_t shadeBits;
                        std::memcpy(&shadeBits, &faceShade, 4);
                        // Greedy key (v1.47.0): shade bits |
                        // block id (12 bits) | tile (8 bits);
                        // ChunkMesher.kt mirrors this.
                        const int bucket =
                            dir == 0
                                ? plane
                                : dir == 1
                                      ? 16 + plane
                                      : dir == 2
                                            ? 32 + plane
                                            : dir == 3
                                                  ? 32 + (topY + 1) +
                                                        plane
                                                  : dir == 4
                                                        ? 32 +
                                                              2 *
                                                                  (topY +
                                                                   1) +
                                                              plane
                                                        : 48 +
                                                              2 *
                                                                  (topY +
                                                                   1) +
                                                              plane;
                        // Packed pos (v1.75.0): dir 3 bits,
                        // plane/b 10 bits for the 1024-tall
                        // world, a 4 bits; mirrors Kotlin.
                        records.push_back(Record{
                            (dir << 27) | (plane << 17) |
                                (a << 13) | (bb << 3),
                            bucket,
                            (static_cast<int64_t>(shadeBits) << 20) |
                                (static_cast<int64_t>(b) << 8) |
                                static_cast<int64_t>(tile)});
                    } else {
                        emitFace(target, lx, y, lz, dir, tile,
                                 shade, topH,
                                 useAo ? ao : nullptr, glow,
                                 corners);
                    }
                }
            }
        }
    }
    if (!records.empty()) {
        // Merge registered faces into rectangles (v1.29.0),
        // emitted after scan faces in direction, plane, row,
        // column order; ChunkMesher.kt mirrors this exactly.
        // Side-face rectangles never cross a 128-block
        // band boundary (v1.81.0 draw merging, mirrors
        // ChunkMesher.BAND_HEIGHT), or band culling
        // could hide their top half.
        static const int kPlaneAxis[6] = {0, 0, 1, 1, 2, 2};
        static const int kPlaneOff[6] = {1, 0, 1, 0, 1, 0};
        static const int kAAxis[6] = {2, 2, 0, 0, 0, 0};
        static const int kASign[6] = {-1, 1, 1, 1, 1, -1};
        static const int kBAxis[6] = {1, 1, 2, 2, 1, 1};
        static const int kBSign[6] = {-1, -1, 1, -1, -1, -1};
        const int bucketCount = 64 + 2 * (topY + 1);
        thread_local std::vector<int> counts;
        thread_local std::vector<int> order;
        thread_local std::vector<int> grid;
        counts.assign(static_cast<size_t>(bucketCount), 0);
        order.resize(records.size());
        if (grid.size() < static_cast<size_t>(16 * 1024)) {
            grid.assign(16 * 1024, -1);
        }
        for (const Record& r : records) counts[r.bucket]++;
        int sum = 0;
        for (int i = 0; i < bucketCount; i++) {
            const int c = counts[i];
            counts[i] = sum;
            sum += c;
        }
        for (size_t i = 0; i < records.size(); i++) {
            order[counts[records[i].bucket]++] =
                static_cast<int>(i);
        }
        int bucketStart = 0;
        for (int bucket = 0; bucket < bucketCount; bucket++) {
            const int bucketEnd = counts[bucket];
            if (bucketEnd > bucketStart) {
                const int32_t firstPos =
                    records[order[bucketStart]].pos;
                const int dir =
                    static_cast<uint32_t>(firstPos) >> 27;
                const int plane = (firstPos >> 17) & 0x3FF;
                const int aSize = kChunk;
                const int bSize = (dir == 2 || dir == 3)
                                      ? kChunk
                                      : topY + 1;
                int bMin = bSize;
                int bMax = -1;
                for (int oi = bucketStart; oi < bucketEnd; oi++) {
                    const int32_t pos = records[order[oi]].pos;
                    const int a = (pos >> 13) & 0xF;
                    const int b = (pos >> 3) & 0x3FF;
                    grid[b * aSize + a] = order[oi];
                    if (b < bMin) bMin = b;
                    if (b > bMax) bMax = b;
                }
                const bool bIsY = kBAxis[dir] == 1;
                for (int b = bMin; b <= bMax; b++) {
                    int a = 0;
                    while (a < aSize) {
                        const int rec = grid[b * aSize + a];
                        if (rec < 0) {
                            a++;
                            continue;
                        }
                        const int64_t key = records[rec].key;
                        int w = 1;
                        while (a + w < aSize) {
                            const int n = grid[b * aSize + a + w];
                            if (n < 0 || records[n].key != key) {
                                break;
                            }
                            w++;
                        }
                        const int bandLimit =
                            bIsY ? std::min(bMax + 1,
                                            (b / 128 + 1) * 128)
                                 : bMax + 1;
                        int h = 1;
                        bool grow = true;
                        while (grow && b + h < bandLimit) {
                            for (int da = 0; da < w; da++) {
                                const int n =
                                    grid[(b + h) * aSize + a + da];
                                if (n < 0 ||
                                    records[n].key != key) {
                                    grow = false;
                                    break;
                                }
                            }
                            if (grow) h++;
                        }
                        for (int db = 0; db < h; db++) {
                            for (int da = 0; da < w; da++) {
                                grid[(b + db) * aSize + a + da] = -1;
                            }
                        }
                        const int32_t tile =
                            static_cast<int32_t>(key & 0xFF);
                        const uint32_t shadeBits =
                            static_cast<uint32_t>(key >> 20);
                        float shade;
                        std::memcpy(&shade, &shadeBits, 4);
                        const int planeCoord =
                            plane + kPlaneOff[dir];
                        // Bulk direct write (v1.68.0): one
                        // resize for the rectangle's 42
                        // floats, then raw pointer stores
                        // instead of 42 push_back capacity
                        // checks. Floats and order unchanged.
                        const size_t rectBase =
                            out.opaque.size();
                        out.opaque.resize(rectBase + 42);
                        float* rw =
                            out.opaque.data() + rectBase;
                        for (int oi = 0; oi < 6; oi++) {
                            const int i = kOrder[oi];
                            const int lu =
                                (i == 0 || i == 3) ? 0 : 1;
                            const int lv = i < 2 ? 1 : 0;
                            const int aCoord =
                                kASign[dir] > 0
                                    ? a + lu * w
                                    : a + w - lu * w;
                            const int bCoord =
                                kBSign[dir] > 0
                                    ? b + lv * h
                                    : b + h - lv * h;
                            int coords[3] = {0, 0, 0};
                            coords[kPlaneAxis[dir]] = planeCoord;
                            coords[kAAxis[dir]] = aCoord;
                            coords[kBAxis[dir]] = bCoord;
                            // Chunk-local (v1.81.0).
                            *rw++ = static_cast<float>(
                                coords[0]);
                            *rw++ =
                                static_cast<float>(coords[1]);
                            *rw++ = static_cast<float>(
                                coords[2]);
                            *rw++ = lu == 0 ? 0.0f
                                            : w - kUvEps;
                            *rw++ = lv == 0 ? 0.0f
                                            : h - kUvEps;
                            *rw++ = shade;
                            *rw++ =
                                static_cast<float>(tile);
                        }
                        a += w;
                    }
                }
                std::fill(grid.begin() + bMin * aSize,
                          grid.begin() + (bMax + 1) * aSize, -1);
            }
            bucketStart = bucketEnd;
        }
    }
    return true;
}

}  // namespace tuxun_mesher
