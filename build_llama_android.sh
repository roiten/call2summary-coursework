#!/usr/bin/env bash
# Собирает llama.cpp под Android arm64-v8a (CPU) и раскладывает артефакты в проект.
#
# Запуск из WSL:  bash build_llama_android.sh
#
# Что получится в app/src/main/jniLibs/arm64-v8a/:
#   libllama.so, libggml.so, libggml-base.so, libggml-cpu.so, libc++_shared.so
# и заголовки llama.h/ggml*.h в app/src/main/cpp/llama.cpp/ — по ним Gradle
# собирает JNI-мост (app/src/main/cpp/llama_jni.cpp).
#
# Требуется: NDK r26+, cmake, ninja, ~2 ГБ в $HOME.
# sudo нужен только если чего-то из зависимостей не хватает.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SRC="${LLAMA_SRC:-$HOME/llama.cpp}"
NDK="${ANDROID_NDK:-${ANDROID_HOME:-/mnt/c/Users/$USER/AppData/Local/Android/Sdk}/ndk/android-ndk-r26d}"
BUILD="${LLAMA_BUILD:-$SRC/build-android}"
JNI_OUT="$ROOT/app/src/main/jniLibs/arm64-v8a"
CPP_OUT="$ROOT/app/src/main/cpp/llama.cpp"

echo "== 1/5 зависимости"
MISSING=""
for t in cmake ninja git; do command -v "$t" >/dev/null || MISSING="$MISSING $t"; done
if [ -n "$MISSING" ]; then
  SUDO=""
  if [ -n "${WSL_SUDO_PASS:-}" ]; then SUDO="sudo -S -p ''"
  elif sudo -n true 2>/dev/null; then SUDO="sudo -n"
  else echo "!! для apt нужен sudo: задайте WSL_SUDO_PASS или поставьте вручную:$MISSING"; exit 1; fi
  run_sudo() { if [ -n "${WSL_SUDO_PASS:-}" ]; then echo "$WSL_SUDO_PASS" | eval "$SUDO $*"; else eval "$SUDO $*"; fi; }
  run_sudo apt-get update -qq
  run_sudo apt-get install -y -qq build-essential cmake ninja-build git
fi
[ -x "$NDK/build/cmake/android.toolchain.cmake" ] || { echo "!! нет NDK: $NDK"; exit 1; }

echo "== 2/5 исходники llama.cpp"
if [ ! -d "$SRC/.git" ]; then
  git clone --depth 1 https://github.com/ggml-org/llama.cpp.git "$SRC"
else
  echo "   используем существующий клон: $SRC"
fi
echo "   ревизия: $(git -C "$SRC" log --oneline -1)"

echo "== 3/5 cmake под arm64-v8a (CPU, без GPU-бэкендов)"
# Модель считается на CPU: GPU-бэкенды (Vulkan/OpenCL) сознательно выключены —
# на Huawei/HarmonyOS MLC не смог получить к ним доступ, а CPU-путь работает
# на любом arm64-устройстве.
cmake -S "$SRC" -B "$BUILD" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-24 \
  -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release \
  -DBUILD_SHARED_LIBS=ON \
  -DLLAMA_BUILD_TESTS=OFF \
  -DLLAMA_BUILD_EXAMPLES=OFF \
  -DLLAMA_BUILD_SERVER=OFF \
  -DLLAMA_CURL=OFF \
  -DGGML_NATIVE=OFF \
  -DGGML_CPU_ARM_ARCH="armv8.2-a+dotprod+fp16" \
  -DGGML_OPENMP=OFF \
  -DGGML_VULKAN=OFF \
  > /tmp/llama_cfg.log 2>&1 || { tail -30 /tmp/llama_cfg.log; exit 1; }

echo "== 4/5 сборка"
# Цели перечислены явно: консольный app/ в этой ревизии линкуется отдельной
# целью llama-cli-impl и падает на Android, а нам нужны только библиотеки.
cmake --build "$BUILD" -j"$(nproc)" --target llama ggml ggml-base ggml-cpu > /tmp/llama_build.log 2>&1 \
  || { tail -40 /tmp/llama_build.log; exit 1; }

echo "== 5/5 раскладка артефактов"
mkdir -p "$JNI_OUT" "$CPP_OUT/include" "$CPP_OUT/ggml/include"
for lib in libllama.so libggml.so libggml-base.so libggml-cpu.so; do
  cp -f "$BUILD/bin/$lib" "$JNI_OUT/"
done
# Библиотеки собраны с -DANDROID_STL=c++_shared — кладём его рядом.
cp -f "$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$JNI_OUT/"
cp -f "$SRC/include/llama.h" "$CPP_OUT/include/"
cp -f "$SRC"/ggml/include/*.h "$CPP_OUT/ggml/include/"

echo
echo "Готово:"
ls -lh "$JNI_OUT/libllama.so" "$JNI_OUT/libggml.so" "$JNI_OUT/libggml-base.so" "$JNI_OUT/libggml-cpu.so" "$JNI_OUT/libc++_shared.so"
echo "Дальше: gradlew :app:assembleDebug (JNI-мост соберёт сама Gradle)"
