// Host-side test + benchmark for the pure C++ chunk mesher and the
// panel gesture rule (v1.16.0). Built and run in CI with plain g++;
// the golden fixture mirrors V116Test.kt so both sides must agree on
// vertex counts and position/shade checksums.

#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <algorithm>
#include <array>
#include <cstring>
#include <vector>

#include "../app/src/main/cpp/chunk_mesher_core.h"
#include "../app/src/main/cpp/panel_gesture.h"

namespace {

int failures = 0;

void check(bool ok, const char* what) {
    if (!ok) {
        std::printf("FAIL: %s\n", what);
        failures++;
    }
}

// Synthetic rule tables for the fixture block ids:
// 1 grass, 2 dirt, 3 stone, 5 log, 8 glass, 10 water,
// 26 stairs (shape, 2 boxes), 31 torch (shape, 2 boxes, emissive),
// 67 dark leaves, 68 light leaves, 256 blue-pattern brick
// (opaque full cube past the old byte ceiling, v1.47.0).
// Tables carry 1024 ids like production (Blocks.MAX_ID + 1).
struct FixtureTables {
    std::vector<int32_t> tiles = std::vector<int32_t>(1024 * 6, 0);
    std::vector<uint8_t> flags = std::vector<uint8_t>(1024, 0);
    std::vector<int32_t> offsets = std::vector<int32_t>(1025, 0);
    std::vector<float> boxes;
    std::vector<float> uv = {0.0f, 0.0f, 1.0f, 1.0f};

    FixtureTables() {
        using namespace tuxun_mesher;
        flags[8] = kFlagTransparent | kFlagGlass;
        flags[10] = kFlagTransparent | kFlagWater;
        flags[26] = kFlagTransparent | kFlagShape;
        flags[31] = kFlagTransparent | kFlagShape | kFlagEmissive;
        flags[67] = kFlagLeavesDark;
        flags[68] = kFlagLeavesLight;
        // Stairs boxes then torch boxes (same as Blocks.shapeBoxes).
        boxes = {
            0, 0, 0, 1, 0.5f, 1, 0, 0.5f, 0.5f, 1, 1, 1,
            0.44f, 0, 0.44f, 0.56f, 0.42f, 0.56f,
            0.40f, 0.42f, 0.40f, 0.60f, 0.62f, 0.60f,
        };
        for (int i = 0; i <= 1024; i++) {
            offsets[i] = i <= 26 ? 0 : (i <= 31 ? 2 : 4);
        }
    }

    tuxun_mesher::Tables get() {
        tuxun_mesher::Tables t;
        t.tiles = tiles.data();
        t.tileCount = tiles.size();
        t.flags = flags.data();
        t.flagCount = flags.size();
        t.shapeOffsets = offsets.data();
        t.shapeOffsetCount = offsets.size();
        t.shapeBoxes = boxes.data();
        t.shapeBoxFloats = boxes.size();
        t.uv = uv.data();
        t.uvCount = 1;
        return t;
    }
};

void setBlock(std::vector<uint16_t>& flat, int topY, int lx, int y,
              int lz, uint16_t b) {
    (void)topY;
    flat[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)] = b;
}

// Golden fixture, mirrored in V116Test.kt.
std::vector<uint16_t> goldenFlat() {
    const int topY = 3;
    std::vector<uint16_t> flat(18 * (topY + 3) * 18, 0);
    for (int z = 0; z < 16; z++) {
        for (int x = 0; x < 16; x++) {
            setBlock(flat, topY, x, 0, z, 3);  // stone
            setBlock(flat, topY, x, 1, z,
                     (x + z) % 3 == 0 ? 2 : 1);  // dirt / grass
        }
        setBlock(flat, topY, -1, 1, z, 3);  // west border stone
        setBlock(flat, topY, z, 1, -1, 2);  // north border dirt
    }
    for (int z = 0; z < 16; z++) {
        for (int x = 0; x < 4; x++) {
            setBlock(flat, topY, x, 2, z, 10);  // water
        }
    }
    for (int z = 0; z < 4; z++) {
        for (int x = 4; x < 6; x++) {
            setBlock(flat, topY, x, 2, z, 8);  // glass
        }
    }
    setBlock(flat, topY, 8, 2, 8, 67);   // dark leaves
    setBlock(flat, topY, 9, 2, 8, 68);   // light leaves
    setBlock(flat, topY, 10, 2, 10, 26); // stairs
    setBlock(flat, topY, 11, 2, 11, 31); // torch
    setBlock(flat, topY, 8, 3, 8, 5);    // log
    return flat;
}

double checksum(const std::vector<float>& v) {
    double sum = 0.0;
    for (size_t i = 0; i + 6 < v.size(); i += 7) {
        sum += v[i] + v[i + 1] * 3.0 + v[i + 2] * 7.0 + v[i + 5] * 11.0;
    }
    return sum;
}


// Expand a mesh to sorted unit-face keys (v1.29.0): merged
// rectangles and unmerged faces must cover identical cells
// with identical tile and corner shades.
std::vector<std::array<int, 10>> expandKeys(
    const std::vector<float>& data) {
    std::vector<std::array<int, 10>> out;
    const int cornerIdx[4] = {0, 1, 2, 5};
    for (size_t at = 0; at + 42 <= data.size(); at += 42) {
        float pos[4][3];
        int shades[4];
        for (int c = 0; c < 4; c++) {
            const size_t base = at + cornerIdx[c] * 7;
            pos[c][0] = data[base];
            pos[c][1] = data[base + 1];
            pos[c][2] = data[base + 2];
            std::memcpy(&shades[c], &data[base + 5], 4);
        }
        const int tile = static_cast<int>(data[at + 6] + 0.5f);
        int planeAxis = -1;
        for (int axis = 0; axis < 3; axis++) {
            bool same = true;
            for (int c = 1; c < 4; c++) {
                if (pos[c][axis] != pos[0][axis]) same = false;
            }
            if (same) planeAxis = axis;
        }
        if (planeAxis < 0) continue;  // scenes are cube-only
        int others[2];
        int oi = 0;
        for (int axis = 0; axis < 3; axis++) {
            if (axis != planeAxis) others[oi++] = axis;
        }
        float e1[3], e2[3];
        for (int i = 0; i < 3; i++) {
            e1[i] = pos[1][i] - pos[0][i];
            e2[i] = pos[2][i] - pos[0][i];
        }
        const float normal[3] = {
            e1[1] * e2[2] - e1[2] * e2[1],
            e1[2] * e2[0] - e1[0] * e2[2],
            e1[0] * e2[1] - e1[1] * e2[0]};
        const int dirCode =
            planeAxis * 2 + (normal[planeAxis] > 0 ? 0 : 1);
        int lo[2] = {1000000, 1000000};
        int hi[2] = {-1000000, -1000000};
        for (int c = 0; c < 4; c++) {
            for (int k = 0; k < 2; k++) {
                const int v = static_cast<int>(pos[c][others[k]]);
                lo[k] = std::min(lo[k], v);
                hi[k] = std::max(hi[k], v);
            }
        }
        for (int a = lo[0]; a < hi[0]; a++) {
            for (int b = lo[1]; b < hi[1]; b++) {
                out.push_back({dirCode,
                               static_cast<int>(pos[0][planeAxis]),
                               a, b, tile, shades[0], shades[1],
                               shades[2], shades[3], 0});
            }
        }
    }
    std::sort(out.begin(), out.end());
    return out;
}

void sceneCheck(const char* name, int topY,
                const std::vector<uint16_t>& flat,
                const tuxun_mesher::Tables& tables) {
    tuxun_mesher::Result merged, reference;
    const float torches[] = {4.5f, 20.5f, 4.5f, 1.0f};
    bool okM = tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), torches, 4, tables,
                                   merged, 0.55f, true);
    bool okR = tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), torches, 4, tables,
                                   reference, 0.55f, false);
    check(okM && okR, "scene builds succeed");
    check(expandKeys(merged.opaque) == expandKeys(reference.opaque),
          "merged opaque expands to reference coverage");
    check(merged.trans == reference.trans,
          "trans pass byte-identical");
    std::printf("GREEDY %s faces %zu -> %zu\n", name,
                (reference.opaque.size() + reference.trans.size()) /
                    42,
                (merged.opaque.size() + merged.trans.size()) / 42);
}

}  // namespace

int main() {
    FixtureTables fixture;
    auto tables = fixture.get();
    auto flat = goldenFlat();
    float torches[] = {11.5f, 2.5f, 11.5f, 1.0f};
    tuxun_mesher::Result result;
    bool ok = tuxun_mesher::build(0, 0, 3, flat.data(), flat.size(),
                                  torches, 4, tables, result);
    check(ok, "golden build succeeds");
    std::printf("GOLDEN opaque=%zu trans=%zu checksum=%.4f\n",
                result.opaque.size(), result.trans.size(),
                checksum(result.opaque) + checksum(result.trans));
    check(result.opaque.size() % 42 == 0, "opaque whole faces");
    check(result.trans.size() % 42 == 0, "trans whole faces");
    check(!result.opaque.empty() && !result.trans.empty(),
          "both passes non-empty");

    // Empty torch list is legal.
    tuxun_mesher::Result noTorch;
    check(tuxun_mesher::build(0, 0, 3, flat.data(), flat.size(),
                              nullptr, 0, tables, noTorch),
          "empty torches accepted");
    // Torch light changes shade, hence mergeability and the
    // opaque face count (v1.29.0); the transparent pass, never
    // merged, keeps its exact face count.
    check(noTorch.trans.size() == result.trans.size(),
          "torch light leaves trans faces unchanged");

    // Prevalidated-tables path (v1.54.0): identical output
    // to the fully validated build on the same tables.
    tuxun_mesher::Result prevalidated;
    check(tuxun_mesher::build(0, 0, 3, flat.data(), flat.size(),
                              torches, 4, tables, prevalidated,
                              0.0f, true, true),
          "prevalidated build succeeds");
    check(prevalidated.opaque == result.opaque &&
              prevalidated.trans == result.trans,
          "prevalidated output identical");

    // Malformed input is rejected, never crashes.
    tuxun_mesher::Result bad;
    check(!tuxun_mesher::build(0, 0, 3, flat.data(), flat.size() - 1,
                               torches, 4, tables, bad),
          "short snapshot rejected");
    float nanTorch[] = {0.0f, NAN, 0.0f, 1.0f};
    check(!tuxun_mesher::build(0, 0, 3, flat.data(), flat.size(),
                               nanTorch, 4, tables, bad),
          "NaN torch rejected");
    check(!tuxun_mesher::build(0, 0, 9999, flat.data(), flat.size(),
                               torches, 4, tables, bad),
          "bad topY rejected");

    // Gesture rule mirrors GestureLogic.kt.
    check(tuxun_gesture::decide(2, 2, 10) == tuxun_gesture::kUndecided,
          "small move undecided");
    check(tuxun_gesture::decide(40, 5, 10) == tuxun_gesture::kSlider,
          "horizontal drags slider");
    check(tuxun_gesture::decide(5, 40, 10) == tuxun_gesture::kScroll,
          "vertical scrolls");
    check(tuxun_gesture::decide(20, 20, 10) == tuxun_gesture::kScroll,
          "diagonal scrolls (slider needs 1.4x)");


    // Greedy-merge equivalence scenes (v1.29.0): plain, hills,
    // peak, cave. Cube blocks only (shape/water/glass coverage
    // is pinned by the Kotlin V129Test expansion).
    {
        auto makeFlat = [](int topY) {
            return std::vector<uint16_t>(
                static_cast<size_t>(18 * (topY + 3) * 18), 0);
        };
        {
            const int topY = 2;
            auto flat = makeFlat(topY);
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    setBlock(flat, topY, x, 0, z, 3);
                    setBlock(flat, topY, x, 1, z, 1);
                }
            sceneCheck("plain", topY, flat, tables);
        }
        {
            const int topY = 31;
            auto flat = makeFlat(topY);
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    const int h = 10 + ((x * 3 + z * 5) % 7) +
                                  ((x + z) % 3);
                    for (int y = 0; y < h - 2; y++)
                        setBlock(flat, topY, x, y, z, 3);
                    for (int y = h - 2; y < h; y++)
                        setBlock(flat, topY, x, y, z, 2);
                    setBlock(flat, topY, x, h, z, 1);
                }
            sceneCheck("hills", topY, flat, tables);
        }
        {
            const int topY = 79;
            auto flat = makeFlat(topY);
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    const int d = std::abs(x - 8) + std::abs(z - 8);
                    const int h = 72 - d * 6;
                    for (int y = 0; y < h; y++)
                        setBlock(flat, topY, x, y, z, 3);
                    if (h >= 0) setBlock(flat, topY, x, h, z, 1);
                }
            sceneCheck("peak", topY, flat, tables);
        }
        {
            const int topY = 31;
            auto flat = makeFlat(topY);
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++)
                    for (int y = 0; y <= 28; y++) {
                        const bool tunnel =
                            std::abs(y - (12 + (x * 2 + z) % 9)) <=
                                1 &&
                            z >= 4 && z <= 11;
                        const bool shaft =
                            x == 8 && z == 8 && y >= 8;
                        if (!tunnel && !shaft)
                            setBlock(flat, topY, x, y, z, 3);
                    }
            sceneCheck("cave", topY, flat, tables);
        }
    }

    // Wide id past the old byte ceiling (v1.47.0): a floor of
    // 256 merges greedily and expands to the reference coverage;
    // an id past the tables rejects whole, never reads OOB.
    {
        const int topY = 2;
        std::vector<uint16_t> flat(
            static_cast<size_t>(18 * (topY + 3) * 18), 0);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                setBlock(flat, topY, x, 0, z, 256);
                setBlock(flat, topY, x, 1, z,
                         (x + z) % 2 == 0 ? 256 : 3);
            }
        }
        sceneCheck("wide256", topY, flat, tables);
        flat[0] = 1024;
        tuxun_mesher::Result badWide;
        check(!tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), nullptr, 0,
                                   tables, badWide),
              "id past tables rejected");
    }

    // Word-parallel validation rejects exactly what the scalar
    // checks rejected (v1.48.0): bad id in every lane position
    // and at the tail, tile past the atlas (and negative),
    // NaN shape box, Inf uv.
    {
        const int topY = 2;
        std::vector<uint16_t> flat(
            static_cast<size_t>(18 * (topY + 3) * 18), 3);
        tuxun_mesher::Result r;
        for (size_t at : {size_t{1}, size_t{2}, size_t{3},
                          flat.size() - 1}) {
            std::vector<uint16_t> badFlat = flat;
            badFlat[at] = 1024;
            check(!tuxun_mesher::build(0, 0, topY, badFlat.data(),
                                       badFlat.size(), nullptr, 0,
                                       tables, r),
                  "bad id lane rejected");
        }
        FixtureTables badTile;
        badTile.tiles[5000] = 1;  // fixture uvCount is 1
        check(!tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), nullptr, 0,
                                   badTile.get(), r),
              "tile past atlas rejected");
        FixtureTables negTile;
        negTile.tiles[5001] = -1;
        check(!tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), nullptr, 0,
                                   negTile.get(), r),
              "negative tile rejected");
        FixtureTables nanBox;
        nanBox.boxes[0] = NAN;
        check(!tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), nullptr, 0,
                                   nanBox.get(), r),
              "NaN shape box rejected");
        FixtureTables infUv;
        infUv.uv[1] = INFINITY;
        check(!tuxun_mesher::build(0, 0, topY, flat.data(),
                                   flat.size(), nullptr, 0,
                                   infUv.get(), r),
              "Inf uv rejected");
        // Largest finite floats still pass the finite check.
        FixtureTables bigUv;
        bigUv.uv[0] = 3.0e38f;
        check(tuxun_mesher::build(0, 0, topY, flat.data(),
                                  flat.size(), nullptr, 0,
                                  bigUv.get(), r),
              "large finite uv accepted");
    }

    // Benchmark: 16x64x16 heightfield chunk, mirrored in V116Test.
    const int topY = 63;
    std::vector<uint16_t> big(18 * (topY + 3) * 18, 0);
    for (int z = 0; z < 16; z++) {
        for (int x = 0; x < 16; x++) {
            int h = 20 + ((x * 7 + z * 13) % 17);
            for (int y = 0; y < h - 2; y++) {
                setBlock(big, topY, x, y, z, 3);
            }
            setBlock(big, topY, x, h - 2, z, 2);
            setBlock(big, topY, x, h - 1, z, 2);
            setBlock(big, topY, x, h, z, 1);
            if (h < 24) setBlock(big, topY, x, 24, z, 10);
            if ((x + z) % 11 == 0) {
                setBlock(big, topY, x, h + 1, z, 67);
            }
            if ((x * z) % 37 == 0 && x > 0 && z > 0) {
                setBlock(big, topY, x, h + 1, z, 26);
            }
        }
    }
    float bigTorches[] = {4.5f, 30.5f, 4.5f, 1.0f,
                          12.5f, 30.5f, 12.5f, 1.0f};
    tuxun_mesher::Result bigResult;
    check(tuxun_mesher::build(2, -3, topY, big.data(), big.size(),
                              bigTorches, 8, tables, bigResult),
          "big build succeeds");
    std::printf("BIG opaque=%zu trans=%zu checksum=%.4f\n",
                bigResult.opaque.size(), bigResult.trans.size(),
                checksum(bigResult.opaque) + checksum(bigResult.trans));
    const int iterations = 200;
    auto start = std::chrono::steady_clock::now();
    for (int i = 0; i < iterations; i++) {
        tuxun_mesher::Result r;
        tuxun_mesher::build(2, -3, topY, big.data(), big.size(),
                            bigTorches, 8, tables, r);
    }
    auto end = std::chrono::steady_clock::now();
    double ms = std::chrono::duration<double, std::milli>(end - start)
                    .count() /
                iterations;
    std::printf("MESH_BENCH_NATIVE_MS=%.4f per chunk (%d iterations)\n",
                ms, iterations);

    if (failures > 0) {
        std::printf("%d failures\n", failures);
        return 1;
    }
    std::printf("native mesher host test OK\n");
    return 0;
}
