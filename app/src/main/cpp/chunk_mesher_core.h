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
constexpr int kMaxTopY = 511;

// Per-block flag bits, built by Kotlin (see ChunkMesher.nativeTables).
constexpr uint8_t kFlagTransparent = 1;
constexpr uint8_t kFlagShape = 2;
constexpr uint8_t kFlagWater = 4;
constexpr uint8_t kFlagGlass = 8;
constexpr uint8_t kFlagLeavesDark = 16;
constexpr uint8_t kFlagLeavesLight = 32;
constexpr uint8_t kFlagEmissive = 64;  // torch / campfire self-glow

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

inline bool faceVisible(uint16_t block, uint16_t neighbor,
                        const Tables& t) {
    if (neighbor == 0) return true;  // air
    const bool neighborTransparent =
        (t.flags[neighbor] & kFlagTransparent) != 0;
    if ((t.flags[block] & kFlagWater) != 0) {
        return (t.flags[neighbor] & kFlagWater) == 0 &&
               neighborTransparent;
    }
    if ((t.flags[block] & kFlagGlass) != 0) {
        return (t.flags[neighbor] & kFlagGlass) == 0 &&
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
    for (size_t i = 0; i < torchFloats; i++) {
        if (!std::isfinite(torches[i])) return false;
    }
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

    static const int kDirs[6][3] = {
        {1, 0, 0}, {-1, 0, 0}, {0, 1, 0},
        {0, -1, 0}, {0, 0, 1}, {0, 0, -1},
    };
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
    auto at = [&](int lx, int y, int lz) -> uint16_t {
        // lx/lz are chunk-local (-1..16), y is world height.
        const size_t index =
            (static_cast<size_t>(y + 1) * kBorder +
             static_cast<size_t>(lz + 1)) * kBorder +
            static_cast<size_t>(lx + 1);
        return blocks[index];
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
                        float glow = 0.0f) {
        for (int oi = 0; oi < 6; oi++) {
            const int i = kOrder[oi];
            const float* c = kFaces[dir][i];
            dst.push_back(x + c[0]);
            dst.push_back(y + (c[1] > 0.5f ? topH : c[1]));
            dst.push_back(z + c[2]);
            dst.push_back((i == 0 || i == 3) ? 0.0f
                                             : 1.0f - kUvEps);
            dst.push_back(i < 2 ? 1.0f - kUvEps : 0.0f);
            dst.push_back(shade * (ao != nullptr ? ao[i] : 1.0f) +
                          glow);
            dst.push_back(static_cast<float>(tile));
        }
    };

    // Greedy-merge records (v1.29.0, mirrors ChunkMesher.kt):
    // packed position + key (shade bits | block | tile). Thread
    // local so repeated builds reuse capacity.
    struct Record {
        int32_t pos;
        int64_t key;
    };
    thread_local std::vector<Record> records;
    records.clear();

    for (int y = 0; y <= topY; y++) {
        for (int lz = 0; lz < kChunk; lz++) {
            const int z = z0 + lz;
            for (int lx = 0; lx < kChunk; lx++) {
                const int x = x0 + lx;
                const uint16_t b = at(lx, y, lz);
                if (b == 0) continue;
                const uint8_t flags = tables.flags[b];
                std::vector<float>& target =
                    (flags & (kFlagWater | kFlagGlass)) != 0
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
                        for (int dir = 0; dir < 6; dir++) {
                            const int32_t tile = shapeTiles[dir];
                            const float shade = shapeShades[dir];
                            for (int oi = 0; oi < 6; oi++) {
                                const int i = kOrder[oi];
                                const float* c = kFaces[dir][i];
                                target.push_back(
                                    x + box[0] +
                                    c[0] * (box[3] - box[0]));
                                target.push_back(
                                    y + box[1] +
                                    c[1] * (box[4] - box[1]));
                                target.push_back(
                                    z + box[2] +
                                    c[2] * (box[5] - box[2]));
                                target.push_back(
                                    (i == 0 || i == 3)
                                        ? 0.0f
                                        : 1.0f - kUvEps);
                                target.push_back(
                                    i < 2 ? 1.0f - kUvEps : 0.0f);
                                target.push_back(shade);
                                target.push_back(
                                    static_cast<float>(tile));
                            }
                        }
                    }
                    continue;
                }
                const float tint =
                    (flags & kFlagLeavesDark) != 0
                        ? 0.68f
                        : (flags & kFlagLeavesLight) != 0 ? 1.22f
                                                           : 1.0f;
                for (int dir = 0; dir < 6; dir++) {
                    const uint16_t nb = at(lx + kDirs[dir][0],
                                          y + kDirs[dir][1],
                                          lz + kDirs[dir][2]);
                    if (!faceVisible(b, nb, tables)) continue;
                    if (light < 0.0f) light = lightAt(x, y, z);
                    const float shade =
                        std::min(2.0f, kShades[dir] + light) * tint;
                    const float glow =
                        (flags & kFlagEmissive) != 0 ? 0.9f : 0.0f;
                    // Corner ambient occlusion (v1.24.0), mirrors
                    // ChunkMesher.faceAo/aoFactor exactly.
                    float ao[4] = {1.0f, 1.0f, 1.0f, 1.0f};
                    const bool useAo =
                        aoStrength > 0.0f &&
                        (flags & kFlagTransparent) == 0;
                    if (useAo) {
                        const int axis = kDirs[dir][0] != 0
                                             ? 0
                                             : kDirs[dir][1] != 0 ? 1 : 2;
                        const int t1 = (axis + 1) % 3;
                        const int t2 = (axis + 2) % 3;
                        auto occludes = [&](int dx, int dy,
                                            int dz) -> bool {
                            uint16_t ob = at(lx + dx, y + dy, lz + dz);
                            if (ob == 0) return false;
                            uint8_t of = tables.flags[ob];
                            return (of & kFlagTransparent) == 0 &&
                                   (of & kFlagShape) == 0;
                        };
                        for (int i = 0; i < 4; i++) {
                            const float* c = kFaces[dir][i];
                            int s1 = c[t1] > 0.5f ? 1 : -1;
                            int s2 = c[t2] > 0.5f ? 1 : -1;
                            int o1[3] = {0, 0, 0};
                            int o2[3] = {0, 0, 0};
                            int oc[3] = {0, 0, 0};
                            o1[axis] = kDirs[dir][axis]; o1[t1] = s1;
                            o2[axis] = kDirs[dir][axis]; o2[t2] = s2;
                            oc[axis] = kDirs[dir][axis];
                            oc[t1] = s1; oc[t2] = s2;
                            bool side1 = occludes(o1[0], o1[1], o1[2]);
                            bool side2 = occludes(o2[0], o2[1], o2[2]);
                            bool corner = occludes(oc[0], oc[1], oc[2]);
                            int level = (side1 && side2)
                                            ? 0
                                            : 3 - ((side1 ? 1 : 0) +
                                                   (side2 ? 1 : 0) +
                                                   (corner ? 1 : 0));
                            ao[i] = 1.0f -
                                    aoStrength * 0.16f * (3 - level);
                        }
                    }
                    // Water surface below block top, lower for
                    // weaker flow (v1.24.0, mirrors ChunkMesher.kt;
                    // ids: 10/85 source, 106..112 flow levels 1..7).
                    float topH = 1.0f;
                    if ((flags & kFlagWater) != 0 &&
                        (tables.flags[at(lx, y + 1, lz)] &
                         kFlagWater) == 0) {
                        int level = 8;
                        if (b >= 106 && b <= 112) level = b - 105;
                        if (b == 10 || b == 85) {
                            topH = 0.88f;
                        } else if (level < 8) {
                            topH = level / 8.0f * 0.88f;
                        }
                    }
                    const int32_t tile = tables.tiles[b * 6 + dir];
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
                        records.push_back(Record{
                            (dir << 24) | (plane << 15) | (a << 11) |
                                (bb << 2),
                            (static_cast<int64_t>(shadeBits) << 20) |
                                (static_cast<int64_t>(b) << 8) |
                                static_cast<int64_t>(tile)});
                    } else {
                        emitFace(target, x, y, z, dir, tile, shade,
                                 topH, useAo ? ao : nullptr, glow);
                    }
                }
            }
        }
    }
    if (!records.empty()) {
        // Merge registered faces into rectangles (v1.29.0),
        // emitted after scan faces in direction, plane, row,
        // column order; ChunkMesher.kt mirrors this exactly.
        // Side-face rectangles never cross a 32-block band
        // boundary, or band culling could hide their top half.
        static const int kPlaneAxis[6] = {0, 0, 1, 1, 2, 2};
        static const int kPlaneOff[6] = {1, 0, 1, 0, 1, 0};
        static const int kAAxis[6] = {2, 2, 0, 0, 0, 0};
        static const int kASign[6] = {-1, 1, 1, 1, 1, -1};
        static const int kBAxis[6] = {1, 1, 2, 2, 1, 1};
        static const int kBSign[6] = {-1, -1, 1, -1, -1, -1};
        auto bucketOf = [&](int32_t pos) {
            const int dir = static_cast<uint32_t>(pos) >> 24;
            const int plane = (pos >> 15) & 0x1FF;
            switch (dir) {
                case 0: return plane;
                case 1: return 16 + plane;
                case 2: return 32 + plane;
                case 3: return 32 + (topY + 1) + plane;
                case 4: return 32 + 2 * (topY + 1) + plane;
                default: return 48 + 2 * (topY + 1) + plane;
            }
        };
        const int bucketCount = 64 + 2 * (topY + 1);
        thread_local std::vector<int> counts;
        thread_local std::vector<int> order;
        thread_local std::vector<int> grid;
        counts.assign(static_cast<size_t>(bucketCount), 0);
        order.resize(records.size());
        if (grid.size() < static_cast<size_t>(16 * 512)) {
            grid.assign(16 * 512, -1);
        }
        for (const Record& r : records) counts[bucketOf(r.pos)]++;
        int sum = 0;
        for (int i = 0; i < bucketCount; i++) {
            const int c = counts[i];
            counts[i] = sum;
            sum += c;
        }
        for (size_t i = 0; i < records.size(); i++) {
            order[counts[bucketOf(records[i].pos)]++] =
                static_cast<int>(i);
        }
        int bucketStart = 0;
        for (int bucket = 0; bucket < bucketCount; bucket++) {
            const int bucketEnd = counts[bucket];
            if (bucketEnd > bucketStart) {
                const int32_t firstPos =
                    records[order[bucketStart]].pos;
                const int dir =
                    static_cast<uint32_t>(firstPos) >> 24;
                const int plane = (firstPos >> 15) & 0x1FF;
                const int aSize = kChunk;
                const int bSize = (dir == 2 || dir == 3)
                                      ? kChunk
                                      : topY + 1;
                int bMin = bSize;
                int bMax = -1;
                for (int oi = bucketStart; oi < bucketEnd; oi++) {
                    const int32_t pos = records[order[oi]].pos;
                    const int a = (pos >> 11) & 0xF;
                    const int b = (pos >> 2) & 0x1FF;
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
                                            (b / 32 + 1) * 32)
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
                            out.opaque.push_back(
                                static_cast<float>(coords[0] + x0));
                            out.opaque.push_back(
                                static_cast<float>(coords[1]));
                            out.opaque.push_back(
                                static_cast<float>(coords[2] + z0));
                            out.opaque.push_back(
                                lu == 0 ? 0.0f : w - kUvEps);
                            out.opaque.push_back(
                                lv == 0 ? 0.0f : h - kUvEps);
                            out.opaque.push_back(shade);
                            out.opaque.push_back(
                                static_cast<float>(tile));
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
