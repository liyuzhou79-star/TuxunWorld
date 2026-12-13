// Host-side test + benchmark for the pure C++ chunk mesher and the
// panel gesture rule (v1.16.0). Built and run in CI with plain g++;
// the golden fixture mirrors V116Test.kt so both sides must agree on
// vertex counts and position/shade checksums.

#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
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
// 67 dark leaves, 68 light leaves.
struct FixtureTables {
    std::vector<int32_t> tiles = std::vector<int32_t>(256 * 6, 0);
    std::vector<uint8_t> flags = std::vector<uint8_t>(256, 0);
    std::vector<int32_t> offsets = std::vector<int32_t>(257, 0);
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
        for (int i = 0; i <= 256; i++) {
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

void setBlock(std::vector<uint8_t>& flat, int topY, int lx, int y,
              int lz, uint8_t b) {
    (void)topY;
    flat[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)] = b;
}

// Golden fixture, mirrored in V116Test.kt.
std::vector<uint8_t> goldenFlat() {
    const int topY = 3;
    std::vector<uint8_t> flat(18 * (topY + 3) * 18, 0);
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
    for (size_t i = 0; i + 5 < v.size(); i += 6) {
        sum += v[i] + v[i + 1] * 3.0 + v[i + 2] * 7.0 + v[i + 5] * 11.0;
    }
    return sum;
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
    check(result.opaque.size() % 36 == 0, "opaque whole faces");
    check(result.trans.size() % 36 == 0, "trans whole faces");
    check(!result.opaque.empty() && !result.trans.empty(),
          "both passes non-empty");

    // Empty torch list is legal.
    tuxun_mesher::Result noTorch;
    check(tuxun_mesher::build(0, 0, 3, flat.data(), flat.size(),
                              nullptr, 0, tables, noTorch),
          "empty torches accepted");
    check(noTorch.opaque.size() == result.opaque.size(),
          "torch light changes shade only");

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

    // Benchmark: 16x64x16 heightfield chunk, mirrored in V116Test.
    const int topY = 63;
    std::vector<uint8_t> big(18 * (topY + 3) * 18, 0);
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
