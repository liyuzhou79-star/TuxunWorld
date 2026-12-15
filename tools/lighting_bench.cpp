// Host benchmark for the v4.0.0 dual-channel lighting
// core, mirroring Lighting.kt (sky seeding + block
// seeding + six-way flood fill over an 18 x (topY+3) x 18
// region). Not shipped in the APK; it exists to decide
// with numbers whether the propagation should move to
// C++ behind JNI. Build: g++ -O2 -std=c++17
// tools/lighting_bench.cpp -o /tmp/lighting_bench

#include <chrono>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <vector>

namespace {

constexpr int REGION = 18;
constexpr int TOP_Y = 90;
constexpr int HEIGHT = TOP_Y + 3;
constexpr int CELLS = REGION * HEIGHT * REGION;

// Block ids used by the fixture: 0 air, 1 grass,
// 3 stone, 6 leaves, 10 water, 31 torch.
int opacity(int b) {
    if (b == 6 || b == 10) return 2;
    if (b == 0 || b == 31) return 1;
    return 15;
}

int emission(int b) { return b == 31 ? 14 : 0; }

inline int index(int lx, int y, int lz) {
    return ((y + 1) * REGION + (lz + 1)) * REGION + (lx + 1);
}

void propagate(const std::vector<uint8_t>& opacities,
               std::vector<uint8_t>& channel,
               std::vector<int>& queue) {
    queue.clear();
    // Boundary seeds only, mirroring Lighting.kt: a lit
    // cell enters the queue only if it can improve a
    // neighbour.
    for (int y = -1; y <= TOP_Y + 1; y++) {
        for (int lz = -1; lz <= 16; lz++) {
            int idx = index(-1, y, lz);
            for (int lx = -1; lx <= 16; lx++, idx++) {
                int cur = channel[idx];
                if (cur <= 1) continue;
                bool improves =
                    (lx > -1 &&
                     cur - opacities[idx - 1] > channel[idx - 1]) ||
                    (lx < 16 &&
                     cur - opacities[idx + 1] > channel[idx + 1]) ||
                    (lz > -1 && cur - opacities[idx - REGION] >
                                    channel[idx - REGION]) ||
                    (lz < 16 && cur - opacities[idx + REGION] >
                                    channel[idx + REGION]) ||
                    (y > -1 &&
                     cur - opacities[idx - REGION * REGION] >
                         channel[idx - REGION * REGION]) ||
                    (y < TOP_Y + 1 &&
                     cur - opacities[idx + REGION * REGION] >
                         channel[idx + REGION * REGION]);
                if (improves) {
                    queue.push_back((lx + 1) | ((y + 1) << 5) |
                                    ((lz + 1) << 15));
                }
            }
        }
    }
    size_t head = 0;
    while (head < queue.size()) {
        int packed = queue[head++];
        int lx = (packed & 31) - 1;
        int y = ((packed >> 5) & 1023) - 1;
        int lz = (packed >> 15) - 1;
        int idx = index(lx, y, lz);
        int cur = channel[idx];
        if (cur <= 1) continue;
        auto relax = [&](int n, int np) {
            int want = cur - opacities[n];
            if (want > channel[n]) {
                channel[n] = static_cast<uint8_t>(want);
                queue.push_back(np);
            }
        };
        if (lx > -1) relax(idx - 1, packed - 1);
        if (lx < 16) relax(idx + 1, packed + 1);
        if (lz > -1) relax(idx - REGION, packed - (1 << 15));
        if (lz < 16) relax(idx + REGION, packed + (1 << 15));
        if (y > -1) relax(idx - REGION * REGION, packed - (1 << 5));
        if (y < TOP_Y + 1) {
            relax(idx + REGION * REGION, packed + (1 << 5));
        }
    }
}

}  // namespace

int main() {
    // Synthetic terrain: rolling surface around y=62,
    // a cave room, leaf canopy patches, two torches.
    std::vector<int16_t> blocks(CELLS, 0);
    for (int lz = -1; lz <= 16; lz++) {
        for (int lx = -1; lx <= 16; lx++) {
            int h = 62 + ((lx * 7 + lz * 13) % 9) - 4;
            for (int y = -1; y <= TOP_Y + 1; y++) {
                int b = 0;
                if (y < h) b = 3;
                else if (y == h) b = 1;
                blocks[index(lx, y, lz)] =
                    static_cast<int16_t>(b);
            }
            if ((lx + lz) % 5 == 0) {
                blocks[index(lx, h + 4, lz)] = 6;
                blocks[index(lx, h + 5, lz)] = 6;
            }
        }
    }
    for (int y = 40; y <= 44; y++) {
        for (int lz = 5; lz <= 10; lz++) {
            for (int lx = 5; lx <= 10; lx++) {
                blocks[index(lx, y, lz)] = 0;
            }
        }
    }
    blocks[index(6, 41, 6)] = 31;
    blocks[index(12, 66, 12)] = 31;

    std::vector<uint8_t> sky(CELLS), block(CELLS);
    std::vector<uint8_t> opacities(CELLS);
    for (int i = 0; i < CELLS; i++) {
        opacities[i] = static_cast<uint8_t>(opacity(blocks[i]));
    }
    std::vector<int> queue;
    queue.reserve(16384);
    auto runOnce = [&]() {
        std::memset(sky.data(), 0, CELLS);
        std::memset(block.data(), 0, CELLS);
        for (int lz = -1; lz <= 16; lz++) {
            for (int lx = -1; lx <= 16; lx++) {
                int level = 15;
                for (int y = TOP_Y + 1; y >= -1; y--) {
                    int idx = index(lx, y, lz);
                    int op = opacity(blocks[idx]);
                    if (op >= 15) break;
                    if (op > 1) {
                        level = level - (op - 1);
                        if (level < 0) level = 0;
                    }
                    if (level > 0) {
                        sky[idx] = static_cast<uint8_t>(level);
                    }
                    if (level == 0) break;
                }
            }
        }
        for (int i = 0; i < CELLS; i++) {
            int e = emission(blocks[i]);
            if (e > block[i]) block[i] = static_cast<uint8_t>(e);
        }
        propagate(opacities, sky, queue);
        propagate(opacities, block, queue);
    };
    runOnce();
    long checksum = 0;
    for (int i = 0; i < CELLS; i++) checksum += sky[i] + block[i];
    std::printf("lighting bench checksum=%ld skyCave=%d "
                "blockTorch=%d\n",
                checksum, sky[index(8, 42, 8)],
                block[index(7, 41, 6)]);
    const int iters = 2000;
    auto t0 = std::chrono::steady_clock::now();
    for (int i = 0; i < iters; i++) runOnce();
    auto t1 = std::chrono::steady_clock::now();
    double ms = std::chrono::duration<double, std::milli>(
                    t1 - t0)
                    .count() /
                iters;
    std::printf("lighting bench C++ %.4f ms/chunk "
                "(topY=%d, %d cells)\n",
                ms, TOP_Y, CELLS);
    return 0;
}
