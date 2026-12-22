@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

rem HiSchedule 一键构建 + 装机脚本（Windows）
rem 用法：双击本文件，或在命令行执行 build-install.bat [设备序列号]
rem 不传序列号时安装到当前唯一连接的设备（多台设备请先看 adb devices 再传序列号）。

set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not exist "%ADB%" set "ADB=adb"

set "DEVICE=%~1"

rem Gradle 需要 JDK 17。优先用已配置的 JAVA_HOME，否则尝试 Android Studio 自带的 JBR。
if not defined JAVA_HOME (
    if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" (
        set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
    ) else if exist "%LOCALAPPDATA%\Programs\Android Studio\jbr\bin\java.exe" (
        set "JAVA_HOME=%LOCALAPPDATA%\Programs\Android Studio\jbr"
    )
)

echo [1/3] 构建 debug APK...
call gradlew.bat :app:assembleDebug --console=plain
if errorlevel 1 (
    echo.
    echo 构建失败。请确认 JDK 17 和 Android SDK 已安装。
    pause
    exit /b 1
)

set "APK=app\build\outputs\apk\debug\app-debug.apk"
if not exist "%APK%" (
    echo.
    echo 没有找到 %APK%
    pause
    exit /b 1
)

echo.
echo [2/3] 检查设备...
"%ADB%" devices
echo.
echo [3/3] 安装到手机...
if defined DEVICE (
    "%ADB%" -s "%DEVICE%" install -r "%APK%"
) else (
    "%ADB%" install -r "%APK%"
)
if errorlevel 1 (
    echo.
    echo 安装失败。请确认手机已开启 USB 调试并授权本电脑；连接了多台设备时请传入序列号：build-install.bat ^<序列号^>
    pause
    exit /b 1
)

echo.
echo 安装完成。
pause
