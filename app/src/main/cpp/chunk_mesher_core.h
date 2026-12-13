#pragma once

// Pure chunk meshing core (v1.16.0).
//
// This header has no Android/JNI dependency: it turns an immutable
// voxel snapshot into the exact same vertex arrays the Kotlin
// ChunkMesher produced (same y->z->x scan, direction order, face
// corners, UV order, shading, leaf tint, torch boost and shape-box
// emission). Block rules arrive as tables built by Kotlin from the
// existing Blocks/Textures definitions, so the rules keep a single
// source of truth and this file only owns the hot loop.
//
// Snapshot layout: width/depth 18 (centre 16 plus a one-block border
// on every side), height topY+3 (y = -1 .. topY+1), index
// ((y+1)*18 + (z+1))*18 + (x+1) in chunk-local coordinates.

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>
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

inline bool tablesValid(const Tables& t) {
    if (t.tiles == nullptr || t.flags == nullptr ||
        t.shapeOffsets == nullptr || t.uv == nullptr) {
        return false;
    }
    if (t.tileCount < 256 * 6 || t.flagCount < 256 ||
        t.shapeOffsetCount < 257 || t.uvCount == 0) {
        return false;
    }
    if (t.shapeOffsets[0] != 0) return false;
    for (int i = 0; i < 256; i++) {
        if (t.shapeOffsets[i + 1] < t.shapeOffsets[i]) return false;
        for (int dir = 0; dir < 6; dir++) {
            const int32_t tile = t.tiles[i * 6 + dir];
            if (tile < 0 || static_cast<size_t>(tile) >= t.uvCount) {
                return false;
            }
        }
    }
    const size_t boxes =
        static_cast<size_t>(t.shapeOffsets[256]);
    if (boxes * 6 != t.shapeBoxFloats) return false;
    for (size_t i = 0; i < t.shapeBoxFloats; i++) {
        if (!std::isfinite(t.shapeBoxes[i])) return false;
    }
    for (size_t i = 0; i < t.uvCount * 4; i++) {
        if (!std::isfinite(t.uv[i])) return false;
    }
    return true;
}

inline float torchBoost(float dist) {
    return dist >= 7.0f ? 0.0f : (1.0f - dist / 7.0f) * 1.05f;
}

inline bool faceVisible(uint8_t block, uint8_t neighbor,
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
                  const uint8_t* blocks, size_t blockCount,
                  const float* torches, size_t torchFloats,
                  const Tables& tables, Result& out,
                  float aoStrength = 0.0f) {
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
    if (!tablesValid(tables)) return false;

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
    auto at = [&](int lx, int y, int lz) -> uint8_t {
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
    auto emitFace = [&](std::vector<float>& dst, int x, int y, int z,
                        int dir, int32_t tile, float shade,
                        float topH = 1.0f,
                        const float* ao = nullptr,
                        float glow = 0.0f) {
        const float* uv = tables.uv + static_cast<size_t>(tile) * 4;
        const float uvs[4][2] = {
            {uv[0], uv[3]}, {uv[2], uv[3]},
            {uv[2], uv[1]}, {uv[0], uv[1]},
        };
        for (int oi = 0; oi < 6; oi++) {
            const int i = kOrder[oi];
            const float* c = kFaces[dir][i];
            dst.push_back(x + c[0]);
            dst.push_back(y + (c[1] > 0.5f ? topH : c[1]));
            dst.push_back(z + c[2]);
            dst.push_back(uvs[i][0]);
            dst.push_back(uvs[i][1]);
            dst.push_back(shade * (ao != nullptr ? ao[i] : 1.0f) +
                          glow);
        }
    };

    for (int y = 0; y <= topY; y++) {
        for (int lz = 0; lz < kChunk; lz++) {
            const int z = z0 + lz;
            for (int lx = 0; lx < kChunk; lx++) {
                const int x = x0 + lx;
                const uint8_t b = at(lx, y, lz);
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
                    for (int32_t bi = begin; bi < end; bi++) {
                        const float* box = tables.shapeBoxes +
                            static_cast<size_t>(bi) * 6;
                        for (int dir = 0; dir < 6; dir++) {
                            const int32_t tile =
                                tables.tiles[b * 6 + dir];
                            const float* uv = tables.uv +
                                static_cast<size_t>(tile) * 4;
                            float shade =
                                std::min(2.0f, kShades[dir] + light) +
                                ((flags & kFlagEmissive) != 0
                                     ? 0.9f
                                     : 0.0f);
                            const float uvs[4][2] = {
                                {uv[0], uv[3]}, {uv[2], uv[3]},
                                {uv[2], uv[1]}, {uv[0], uv[1]},
                            };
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
                                target.push_back(uvs[i][0]);
                                target.push_back(uvs[i][1]);
                                target.push_back(shade);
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
                    const uint8_t nb = at(lx + kDirs[dir][0],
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
                            uint8_t ob = at(lx + dx, y + dy, lz + dz);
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
                    emitFace(target, x, y, z, dir,
                             tables.tiles[b * 6 + dir], shade, topH,
                             useAo ? ao : nullptr, glow);
                }
            }
        }
    }
    return true;
}

}  // namespace tuxun_mesher
