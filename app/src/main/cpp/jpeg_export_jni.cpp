#include <algorithm>
#include <android/bitmap.h>
#include <android/log.h>
#include <array>
#include <chrono>
#include <cstring>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <csetjmp>
#include <jpeglib.h>
#include <exception>
#include <jni.h>
#include <memory>
#include <string>
#include <turbojpeg.h>
#include <vector>

#include "jpeg_r_encoder.h"

#define LOG_TAG "JpegExportNative"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

namespace {

using Clock = std::chrono::steady_clock;

long long elapsedMs(Clock::time_point start) {
  return std::chrono::duration_cast<std::chrono::milliseconds>(Clock::now() - start).count();
}

class ScopedBitmapPixels {
public:
  ScopedBitmapPixels(JNIEnv *env, jobject bitmap) : env_(env), bitmap_(bitmap) {
    locked_ = AndroidBitmap_lockPixels(env_, bitmap_, &data_) ==
              ANDROID_BITMAP_RESULT_SUCCESS;
  }

  ~ScopedBitmapPixels() {
    if (locked_) {
      AndroidBitmap_unlockPixels(env_, bitmap_);
    }
  }

  const unsigned char *get() const {
    return locked_ ? static_cast<const unsigned char *>(data_) : nullptr;
  }

private:
  JNIEnv *env_;
  jobject bitmap_;
  void *data_ = nullptr;
  bool locked_ = false;
};

struct TurboJpegDeleter {
  bool libjpeg = false;
  void operator()(unsigned char *data) const { if (libjpeg) std::free(data); else tj3Free(data); }
};

using TurboJpegBuffer = std::unique_ptr<unsigned char, TurboJpegDeleter>;
using TurboJpegEncoder = std::unique_ptr<void, decltype(&tj3Destroy)>;

struct EncodedJpeg {
  TurboJpegBuffer data;
  size_t size = 0;
};

EncodedJpeg encodeJpeg(JNIEnv *env, jobject bitmap, jint quality,
                       jbyteArray icc_profile, bool is_gainmap, bool use444 = true) {
  const char *label = is_gainmap ? "Gain map JPEG" : "Base JPEG";
  AndroidBitmapInfo info{};
  if (!bitmap ||
      AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
      info.width == 0 || info.height == 0 ||
      (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 &&
       (!is_gainmap || info.format != ANDROID_BITMAP_FORMAT_A_8))) {
    LOGE("%s encode received an unsupported bitmap", label);
    return {};
  }

  const ScopedBitmapPixels pixels(env, bitmap);
  if (!pixels.get()) {
    LOGE("%s encode failed to lock bitmap pixels", label);
    return {};
  }

  TurboJpegEncoder encoder(tj3Init(TJINIT_COMPRESS), tj3Destroy);
  if (!encoder) {
    LOGE("%s encode failed to initialize libjpeg-turbo: %s", label,
         tj3GetErrorStr(nullptr));
    return {};
  }

  const bool grayscale = info.format == ANDROID_BITMAP_FORMAT_A_8;
  const int subsampling = grayscale ? TJSAMP_GRAY : (use444 ? TJSAMP_444 : TJSAMP_420);
  if (tj3Set(encoder.get(), TJPARAM_QUALITY,
             std::clamp(static_cast<int>(quality), 1, 100)) < 0 ||
      tj3Set(encoder.get(), TJPARAM_SUBSAMP, subsampling) < 0 ||
      tj3Set(encoder.get(), TJPARAM_OPTIMIZE, 1) < 0) {
    LOGE("%s encode failed to configure libjpeg-turbo: %s", label,
         tj3GetErrorStr(encoder.get()));
    return {};
  }

  if (icc_profile) {
    const jsize icc_size = env->GetArrayLength(icc_profile);
    if (icc_size <= 0) {
      LOGE("%s encode received an empty ICC profile", label);
      return {};
    }
    std::vector<unsigned char> icc_bytes(static_cast<size_t>(icc_size));
    env->GetByteArrayRegion(icc_profile, 0, icc_size,
                            reinterpret_cast<jbyte *>(icc_bytes.data()));
    if (env->ExceptionCheck() ||
        tj3SetICCProfile(encoder.get(), icc_bytes.data(), icc_bytes.size()) < 0) {
      LOGE("%s encode failed to attach ICC profile: %s", label,
           tj3GetErrorStr(encoder.get()));
      return {};
    }
  }

  unsigned char *jpeg_buffer = nullptr;
  size_t jpeg_size = 0;
  const int result = tj3Compress8(
      encoder.get(), pixels.get(), static_cast<int>(info.width),
      static_cast<int>(info.stride), static_cast<int>(info.height),
      grayscale ? TJPF_GRAY : TJPF_RGBA, &jpeg_buffer, &jpeg_size);
  EncodedJpeg encoded{TurboJpegBuffer(jpeg_buffer), jpeg_size};
  if (result < 0 || !encoded.data || encoded.size == 0) {
    LOGE("%s encode failed: %s", label, tj3GetErrorStr(encoder.get()));
    return {};
  }
  return encoded;
}

// Resample from the native RGBA source one JPEG scanline at a time.
// A four-row bicubic cache and a baseline non-optimized encoder avoid the
// enlarged bitmap and the full-image coefficient buffer of optimized JPEG.
struct CubicSample {
  std::array<int, 4> index{};
  std::array<int, 4> weight{};
};

std::vector<CubicSample> makeCubicSamples(int source, int target) {
  std::vector<CubicSample> samples(static_cast<size_t>(target));
  constexpr int q = 4096;
  for (int x = 0; x < target; ++x) {
    const double position = (x + 0.5) * source / target - 0.5;
    const int center = static_cast<int>(std::floor(position));
    const double t = position - center, t2 = t * t, t3 = t2 * t;
    const double w[4] = {-0.5*t + t2 - 0.5*t3, 1.0-2.5*t2+1.5*t3,
                         0.5*t+2.0*t2-1.5*t3, -0.5*t2+0.5*t3};
    int sum = 0;
    for (int k = 0; k < 4; ++k) {
      samples[x].index[k] = std::clamp(center + k - 1, 0, source - 1);
      samples[x].weight[k] = static_cast<int>(std::lround(w[k] * q));
      sum += samples[x].weight[k];
    }
    samples[x].weight[1] += q - sum;
  }
  return samples;
}

struct ScanlineError {
  jpeg_error_mgr manager;
  std::jmp_buf jump;
  char message[JMSG_LENGTH_MAX]{};
};
void scanlineErrorExit(j_common_ptr jpeg) {
  auto *error = reinterpret_cast<ScanlineError *>(jpeg->err);
  (*jpeg->err->format_message)(jpeg, error->message);
  std::longjmp(error->jump, 1);
}
struct ScanlineState {
  jpeg_compress_struct jpeg{};
  ScanlineError error{};
  unsigned char *output = nullptr;
  unsigned long size = 0;
  bool created = false;
  ~ScanlineState() {
    if (created) jpeg_destroy_compress(&jpeg);
    std::free(output);
  }
};

EncodedJpeg encodeScaledJpeg(JNIEnv *env, jobject bitmap, jint quality,
                             jbyteArray icc_profile, int width, int height,
                             bool use444) {
  AndroidBitmapInfo info{};
  if (!bitmap || AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
      info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || !info.width || !info.height ||
      width <= 0 || height <= 0 || width > JPEG_MAX_DIMENSION || height > JPEG_MAX_DIMENSION) {
    LOGE("Scaled JPEG input/target invalid");
    return {};
  }
  const ScopedBitmapPixels pixels(env, bitmap);
  if (!pixels.get()) return {};
  const auto xs = makeCubicSamples(static_cast<int>(info.width), width);
  const auto ys = makeCubicSamples(static_cast<int>(info.height), height);
  const size_t rowBytes = static_cast<size_t>(width) * 3;
  std::array<std::vector<unsigned char>, 4> rows;
  for (auto &row : rows) row.resize(rowBytes);
  std::array<int, 4> cached{{-1,-1,-1,-1}};
  std::vector<unsigned char> outputRow(rowBytes);
  std::vector<unsigned char> icc;
  if (icc_profile) {
    const jsize size = env->GetArrayLength(icc_profile);
    if (size <= 0) return {};
    icc.resize(static_cast<size_t>(size));
    env->GetByteArrayRegion(icc_profile, 0, size, reinterpret_cast<jbyte *>(icc.data()));
    if (env->ExceptionCheck()) return {};
  }
  // All C++ owners exist before setjmp. The libjpeg state is heap-owned so
  // it remains valid after the C library's error callback jumps here.
  auto state = std::make_unique<ScanlineState>();
  auto &jpeg = state->jpeg;
  jpeg.err = jpeg_std_error(&state->error.manager);
  state->error.manager.error_exit = scanlineErrorExit;
  if (setjmp(state->error.jump)) {
    LOGE("Scaled JPEG scanline encode failed: %s", state->error.message);
    return {};
  }
  jpeg_create_compress(&jpeg);
  state->created = true;
  jpeg_mem_dest(&jpeg, &state->output, &state->size);
  jpeg.image_width = static_cast<JDIMENSION>(width);
  jpeg.image_height = static_cast<JDIMENSION>(height);
  jpeg.input_components = 3;
  jpeg.in_color_space = JCS_RGB;
  jpeg_set_defaults(&jpeg);
  jpeg.comp_info[0].h_samp_factor = use444 ? 1 : 2;
  jpeg.comp_info[0].v_samp_factor = use444 ? 1 : 2;
  jpeg.comp_info[1].h_samp_factor = jpeg.comp_info[1].v_samp_factor = 1;
  jpeg.comp_info[2].h_samp_factor = jpeg.comp_info[2].v_samp_factor = 1;
  jpeg_set_quality(&jpeg, std::clamp(static_cast<int>(quality), 1, 100), TRUE);
  jpeg.optimize_coding = FALSE;
  jpeg_start_compress(&jpeg, TRUE);
  if (!icc.empty()) jpeg_write_icc_profile(&jpeg, icc.data(), static_cast<unsigned int>(icc.size()));
  for (int y = 0; y < height; ++y) {
    const auto &sy = ys[y];
    const unsigned char *r[4]{};
    for (int k = 0; k < 4; ++k) {
      const int sourceY = sy.index[k];
      const int slot = sourceY & 3;
      auto &row = rows[slot];
      if (cached[slot] != sourceY) {
        const auto *input = pixels.get() + static_cast<size_t>(sourceY) * info.stride;
        for (int x = 0; x < width; ++x) {
          const auto &sx = xs[x];
          const auto *a = input + 4*sx.index[0];
          const auto *b = input + 4*sx.index[1];
          const auto *c = input + 4*sx.index[2];
          const auto *d = input + 4*sx.index[3];
          for (int channel = 0; channel < 3; ++channel) {
            const int value = a[channel]*sx.weight[0] + b[channel]*sx.weight[1] +
                c[channel]*sx.weight[2] + d[channel]*sx.weight[3];
            row[3*x+channel] = static_cast<unsigned char>(std::clamp((value+2048)/4096, 0, 255));
          }
        }
        cached[slot] = sourceY;
      }
      r[k] = row.data();
    }
    for (size_t x = 0; x < rowBytes; ++x) {
      const int value = r[0][x]*sy.weight[0] + r[1][x]*sy.weight[1] +
          r[2][x]*sy.weight[2] + r[3][x]*sy.weight[3];
      outputRow[x] = static_cast<unsigned char>(std::clamp((value+2048)/4096, 0, 255));
    }
    JSAMPROW row = outputRow.data();
    if (jpeg_write_scanlines(&jpeg, &row, 1) != 1) return {};
  }
  jpeg_finish_compress(&jpeg);
  EncodedJpeg result{TurboJpegBuffer(state->output, TurboJpegDeleter{true}), state->size};
  state->output = nullptr;
  LOGD("Row-streamed JPEG %ux%u -> %dx%d: %zu bytes", info.width, info.height, width, height, result.size);
  return result;
}

EncodedJpeg encodeBaseJpeg(JNIEnv *env, jobject bitmap, jint quality,
                           jbyteArray icc, bool use444, int width, int height) {
  AndroidBitmapInfo info{};
  if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return {};
  if (width != static_cast<int>(info.width) || height != static_cast<int>(info.height)) {
    return encodeScaledJpeg(env, bitmap, quality, icc, width, height, use444);
  }
  return encodeJpeg(env, bitmap, quality, icc, false, use444);
}

// ExifWriter supplies the APP1 payload. Keeping the marker before packaging
// lets libultrahdr account for it when it writes container offsets.
bool buildExifPrefix(JNIEnv *env, jbyteArray exif, const EncodedJpeg &jpeg,
                     std::vector<unsigned char> *prefix) {
  if (!exif) {
    return true;
  }

  const jsize exif_size = env->GetArrayLength(exif);
  if (exif_size <= 0 || exif_size > 65533 || jpeg.size < 2 ||
      jpeg.data.get()[0] != 0xff || jpeg.data.get()[1] != 0xd8) {
    LOGE("JPEG export received an invalid EXIF payload or JPEG header");
    return false;
  }

  const int marker_length = exif_size + 2;
  *prefix = {0xff, 0xd8, 0xff, 0xe1,
             static_cast<unsigned char>(marker_length >> 8),
             static_cast<unsigned char>(marker_length & 0xff)};
  const size_t payload_offset = prefix->size();
  prefix->resize(payload_offset + static_cast<size_t>(exif_size));
  env->GetByteArrayRegion(exif, 0, exif_size,
                          reinterpret_cast<jbyte *>(prefix->data() + payload_offset));
  return !env->ExceptionCheck();
}

bool copyFloat3(JNIEnv *env, jfloatArray source,
                std::array<float, 3> *destination) {
  if (!source || env->GetArrayLength(source) != 3) {
    return false;
  }
  env->GetFloatArrayRegion(source, 0, 3, destination->data());
  return !env->ExceptionCheck();
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_hinnka_mycamera_gallery_Jpeg444ExportEncoder_writeNative(
    JNIEnv *env, jobject /* this */, jobject bitmap, jint output_fd,
    jint quality, jbyteArray icc_profile, jbyteArray exif,
    jint width, jint height, jboolean use444) {
  try {
    if (output_fd < 0) {
      return 0;
    }
    const auto encode_start = Clock::now();
    const auto jpeg = encodeBaseJpeg(env, bitmap, quality, icc_profile, use444 == JNI_TRUE, width, height);
    if (!jpeg.data) {
      return 0;
    }
    const auto encode_ms = elapsedMs(encode_start);

    const auto write_start = Clock::now();
    std::vector<unsigned char> prefix;
    if (!buildExifPrefix(env, exif, jpeg, &prefix)) {
      return 0;
    }
    const size_t jpeg_offset = prefix.empty() ? 0 : 2;
    if ((!prefix.empty() && !photon::writeJpegToFd(output_fd, prefix.data(), prefix.size())) ||
        !photon::writeJpegToFd(output_fd, jpeg.data.get() + jpeg_offset,
                                jpeg.size - jpeg_offset)) {
      LOGE("JPEG 4:4:4 failed to write to output");
      return 0;
    }
    LOGD("JPEG 4:4:4 timing baseEncodeMs=%lld writeMs=%lld", encode_ms,
         elapsedMs(write_start));
    return static_cast<jlong>(prefix.size() + jpeg.size - jpeg_offset);
  } catch (const std::exception &error) {
    LOGE("JPEG 4:4:4 export failed: %s", error.what());
    return 0;
  }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_hinnka_mycamera_gallery_Jpeg444ExportEncoder_writeJpegRNative(
    JNIEnv *env, jobject /* this */, jobject base_bitmap, jobject gainmap_bitmap,
    jint output_fd, jint quality, jint gainmap_quality, jbyteArray icc_profile,
    jbyteArray exif, jint base_color_gamut, jfloatArray ratio_min,
    jfloatArray ratio_max, jfloatArray gamma, jfloatArray epsilon_sdr,
    jfloatArray epsilon_hdr, jfloat display_ratio_sdr,
    jfloat display_ratio_hdr, jboolean use_base_color_space, jboolean use444_base,
    jint width, jint height) {
  try {
    photon::JpegRGainmapMetadata metadata;
    if (output_fd < 0 ||
        !copyFloat3(env, ratio_min, &metadata.ratio_min) ||
        !copyFloat3(env, ratio_max, &metadata.ratio_max) ||
        !copyFloat3(env, gamma, &metadata.gamma) ||
        !copyFloat3(env, epsilon_sdr, &metadata.epsilon_sdr) ||
        !copyFloat3(env, epsilon_hdr, &metadata.epsilon_hdr)) {
      LOGE("JPEG_R packaging received an invalid output or gain map metadata");
      return 0;
    }
    metadata.display_ratio_sdr = display_ratio_sdr;
    metadata.display_ratio_hdr = display_ratio_hdr;
    metadata.use_base_color_space = use_base_color_space == JNI_TRUE;

    const auto base_start = Clock::now();
    auto base = encodeBaseJpeg(env, base_bitmap, quality, icc_profile, use444_base == JNI_TRUE, width, height);
    if (!base.data) {
      return 0;
    }
    const auto base_ms = elapsedMs(base_start);

    const auto gainmap_start = Clock::now();
    const auto gainmap = encodeJpeg(env, gainmap_bitmap, gainmap_quality, nullptr, true);
    if (!gainmap.data) {
      return 0;
    }
    const auto gainmap_ms = elapsedMs(gainmap_start);

    const auto package_start = Clock::now();
    std::vector<unsigned char> prefix;
    if (!buildExifPrefix(env, exif, base, &prefix)) {
      return 0;
    }
    unsigned char *base_data = base.data.get();
    size_t base_size = base.size;
    std::unique_ptr<unsigned char[]> base_with_exif;
    if (!prefix.empty()) {
      base_size = prefix.size() + base.size - 2;
      base_with_exif.reset(new unsigned char[base_size]);
      std::memcpy(base_with_exif.get(), prefix.data(), prefix.size());
      std::memcpy(base_with_exif.get() + prefix.size(), base_data + 2, base.size - 2);
      base_data = base_with_exif.get();
      base.data.reset();
    }

    std::string error;
    const size_t bytes = photon::packageJpegR(
        base_data, base_size, gainmap.data.get(), gainmap.size, output_fd,
        base_color_gamut, metadata, &error);
    if (bytes == 0) {
      LOGE("JPEG_R packaging failed: %s", error.c_str());
      return 0;
    }
    LOGD("JPEG_R timing baseEncodeMs=%lld gainmapEncodeMs=%lld packageAndWriteMs=%lld",
         base_ms, gainmap_ms, elapsedMs(package_start));
    return static_cast<jlong>(bytes);
  } catch (const std::exception &error) {
    LOGE("JPEG_R export failed: %s", error.what());
    return 0;
  }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_hinnka_mycamera_gallery_Jpeg444ExportEncoder_isJpegRNative(
    JNIEnv *env, jobject /* this */, jstring path) {
  if (!path) {
    return JNI_FALSE;
  }
  const char *file_path = env->GetStringUTFChars(path, nullptr);
  if (!file_path) {
    return JNI_FALSE;
  }
  bool jpeg_r = false;
  try {
    jpeg_r = photon::isJpegRFile(file_path);
  } catch (const std::exception &error) {
    LOGE("JPEG_R validation failed: %s", error.what());
  }
  env->ReleaseStringUTFChars(path, file_path);
  return jpeg_r ? JNI_TRUE : JNI_FALSE;
}
