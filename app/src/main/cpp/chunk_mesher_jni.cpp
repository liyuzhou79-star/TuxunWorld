// JNI bridge for the pure chunk meshing core (v1.16.0).
//
// The bridge only validates and moves arrays; all meshing rules live
// in chunk_mesher_core.h. Any malformed input returns null so the
// Kotlin side rebuilds the same chunk with the Kotlin mesher.
// Arrays are read with Get*ArrayElements, never critical sections:
// several arrays are held at once and empty arrays are legal.

#include <jni.h>

#include <cstddef>
#include <cstdint>

#include "chunk_mesher_core.h"

namespace {

template <typename T, typename ArrayType,
          T* (JNIEnv::*Get)(ArrayType, jboolean*),
          void (JNIEnv::*Release)(ArrayType, T*, jint)>
struct JavaArray {
    JNIEnv* env;
    ArrayType array;
    T* data;
    jsize length;

    JavaArray(JNIEnv* e, ArrayType a)
        : env(e), array(a), data(nullptr), length(0) {
        if (array != nullptr) {
            length = env->GetArrayLength(array);
            // Empty arrays are legal (e.g. no torches): data stays
            // null and the core checks counts before reading.
            if (length > 0) data = (env->*Get)(array, nullptr);
        }
    }
    ~JavaArray() {
        if (data != nullptr) (env->*Release)(array, data, JNI_ABORT);
    }
    bool valid() const { return length == 0 || data != nullptr; }
    JavaArray(const JavaArray&) = delete;
    JavaArray& operator=(const JavaArray&) = delete;
};

using ByteArray = JavaArray<jbyte, jbyteArray,
                            &JNIEnv::GetByteArrayElements,
                            &JNIEnv::ReleaseByteArrayElements>;
using ShortArray = JavaArray<jshort, jshortArray,
                             &JNIEnv::GetShortArrayElements,
                             &JNIEnv::ReleaseShortArrayElements>;
using IntArray = JavaArray<jint, jintArray, &JNIEnv::GetIntArrayElements,
                           &JNIEnv::ReleaseIntArrayElements>;
using FloatArray = JavaArray<jfloat, jfloatArray,
                             &JNIEnv::GetFloatArrayElements,
                             &JNIEnv::ReleaseFloatArrayElements>;

jfloatArray toJavaFloatArray(JNIEnv* env,
                             const std::vector<float>& values) {
    jfloatArray out =
        env->NewFloatArray(static_cast<jsize>(values.size()));
    if (out == nullptr) return nullptr;
    if (!values.empty()) {
        env->SetFloatArrayRegion(out, 0,
                                 static_cast<jsize>(values.size()),
                                 values.data());
    }
    return out;
}

}  // namespace

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_tuxunworld_android_NativeMesher_nativeBuildMesh(
    JNIEnv* env, jobject, jint cx, jint cz, jint topY,
    jshortArray blocks, jfloatArray torches, jintArray tiles,
    jbyteArray flags, jintArray shapeOffsets, jfloatArray shapeBoxes,
    jfloatArray uv, jfloat aoStrength,
    jboolean tablesPrevalidated) {
    if (blocks == nullptr || torches == nullptr || tiles == nullptr ||
        flags == nullptr || shapeOffsets == nullptr ||
        shapeBoxes == nullptr || uv == nullptr) {
        return nullptr;
    }
    // Thread-local result (v1.28.0): vector capacity survives
    // between chunks on the same worker, so a peak chunk's
    // ~1M floats are not reallocated/copied on every build.
    // build() clears both vectors before filling them.
    thread_local tuxun_mesher::Result result;
    bool ok = false;
    {
        ShortArray blockData(env, blocks);
        FloatArray torchData(env, torches);
        IntArray tileData(env, tiles);
        ByteArray flagData(env, flags);
        IntArray offsetData(env, shapeOffsets);
        FloatArray boxData(env, shapeBoxes);
        FloatArray uvData(env, uv);
        if (!blockData.valid() || !torchData.valid() ||
            !tileData.valid() || !flagData.valid() ||
            !offsetData.valid() || !boxData.valid() ||
            !uvData.valid()) {
            return nullptr;
        }
        tuxun_mesher::Tables tables;
        tables.tiles = tileData.data;
        tables.tileCount = static_cast<size_t>(tileData.length);
        tables.flags =
            reinterpret_cast<const uint8_t*>(flagData.data);
        tables.flagCount = static_cast<size_t>(flagData.length);
        tables.shapeOffsets = offsetData.data;
        tables.shapeOffsetCount =
            static_cast<size_t>(offsetData.length);
        tables.shapeBoxes = boxData.data;
        tables.shapeBoxFloats = static_cast<size_t>(boxData.length);
        tables.uv = uvData.data;
        tables.uvCount =
            static_cast<size_t>(uvData.length) / 4;
        // Allocation failure inside the core must
        // never escape as a C++ exception across JNI
        // (v1.85.0 large-radius crash hardening): an
        // uncaught bad_alloc terminates the process,
        // while returning null lets Kotlin rebuild
        // the chunk and the gate retry with delay.
        try {
            ok = tuxun_mesher::build(
                cx, cz, topY,
                reinterpret_cast<const uint16_t*>(blockData.data),
                static_cast<size_t>(blockData.length),
                torchData.data,
                static_cast<size_t>(torchData.length), tables,
                result, aoStrength, true,
                tablesPrevalidated == JNI_TRUE);
        } catch (...) {
            ok = false;
        }
    }
    if (!ok) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jclass floatArrayClass = env->FindClass("[F");
    if (floatArrayClass == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jobjectArray out = env->NewObjectArray(2, floatArrayClass, nullptr);
    if (out == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jfloatArray opaque = toJavaFloatArray(env, result.opaque);
    jfloatArray trans = toJavaFloatArray(env, result.trans);
    if (opaque == nullptr || trans == nullptr) {
        // Heap OOM while copying out: clear the
        // pending exception so the Kotlin fallback
        // decides, instead of the VM raising it at
        // an arbitrary later JNI call.
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    env->SetObjectArrayElement(out, 0, opaque);
    env->SetObjectArrayElement(out, 1, trans);
    return out;
}
