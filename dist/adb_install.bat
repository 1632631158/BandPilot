@echo off
setlocal enabledelayedexpansion
chcp 437 >nul

rem ============================================================
rem  BandPilot - diagnose "not enough space" and install over USB
rem  Usage:  adb_install.bat  [path\to\app.apk]
rem  Default apk: same folder as this script, BandPilot-1.1.0-glass-android14plus.apk
rem ============================================================

set "ADB=D:\buildenv\android-sdk\platform-tools\adb.exe"
if not exist "%ADB%" set "ADB=adb"

set "APK=%~dp0BandPilot-1.1.0-glass-android14plus.apk"
if not "%~1"=="" set "APK=%~1"

echo.
echo [1/5] adb devices
"%ADB%" devices
echo.

echo [2/5] free space on /data  (look at "Avail")
"%ADB%" shell df -h /data
echo.

echo [3/5] top space consumers under /data (root only, may fail)
"%ADB%" shell "su -c 'du -sh /data/app /data/data /data/media/0/DCIM /data/local/tmp 2>/dev/null'" 2>nul
echo.

echo [4/5] trimming package caches (usually frees a few hundred MB)
"%ADB%" shell pm trim-caches 8G
echo.

echo [5/5] installing %APK%
"%ADB%" install -r -d "%APK%"
if errorlevel 1 (
  echo.
  echo Direct install failed. Retrying as root with pm install ...
  "%ADB%" push "%APK%" /data/local/tmp/bandpilot.apk
  "%ADB%" shell "su -c 'pm install -r -d /data/local/tmp/bandpilot.apk'"
  "%ADB%" shell "rm -f /data/local/tmp/bandpilot.apk"
)

echo.
echo Done. If it still fails, free up at least 1 GB on internal storage first:
echo   Settings - Storage, or uninstall unused apps, or move photos/videos off the phone.
endlocal
pause
