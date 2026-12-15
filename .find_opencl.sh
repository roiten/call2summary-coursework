#!/system/bin/sh
# Ищет на устройстве настоящий OpenCL-драйвер (с символом clGetPlatformIDs).
for f in /vendor/lib64/*.so /system/lib64/*.so /system/lib64/*.so; do
  if [ -f "$f" ] && grep -qa clGetPlatformIDs "$f" 2>/dev/null; then
    echo "FOUND $f"
  fi
done
echo "--- также проверим EGL/GLES-совместимые драйверы:"
ls -1 /vendor/lib64/egl 2>/dev/null | head -20
echo "--- vulkan:"
ls -1 /vendor/lib64/hw 2>/dev/null | grep -i vulkan | head
