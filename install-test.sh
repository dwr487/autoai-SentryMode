#!/bin/bash
# 水印测试APK安装脚本

echo "=== 水印测试APK安装脚本 ==="
echo ""

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

# 检查APK是否存在
if [ ! -f "$APK_PATH" ]; then
    echo "❌ APK文件不存在: $APK_PATH"
    echo "请先运行: ./gradlew assembleDebug"
    exit 1
fi

echo "✅ APK文件: $APK_PATH ($(du -h $APK_PATH | cut -f1))"
echo ""

# 检查adb
if ! command -v adb &> /dev/null; then
    echo "❌ adb命令未找到"
    echo "请安装Android SDK Platform Tools"
    exit 1
fi

# 检查设备连接
DEVICES=$(adb devices | grep -v "List" | grep "device$" | wc -l)
if [ $DEVICES -eq 0 ]; then
    echo "❌ 没有检测到Android设备"
    echo "请连接设备或启动模拟器"
    exit 1
fi

echo "✅ 检测到 $DEVICES 个设备"
echo ""

# 安装APK
echo "📦 正在安装APK..."
adb install -r "$APK_PATH"

if [ $? -eq 0 ]; then
    echo ""
    echo "✅ 安装成功!"
    echo ""
    echo "启动应用:"
    echo "  adb shell am start -n com.autoai.sentrymode/.ui.MainActivity"
    echo ""
    echo "查看日志:"
    echo "  adb logcat | grep -E 'Watermark|MainActivity'"
else
    echo ""
    echo "❌ 安装失败"
    exit 1
fi
