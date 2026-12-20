@echo off
chcp 65001 >nul
cd /d "%~dp0"

echo ============================================
echo   MuMu Player Release Build Script
echo ============================================
echo.

echo [Clean] Removing old build cache...
call gradlew.bat clean 2>nul
echo.

echo [Build] Building Release APK...
call gradlew.bat assembleRelease
if %errorlevel% neq 0 (
    echo.
    echo ============================================
    echo   Build FAILED! Check the errors above.
    echo ============================================
    pause
    exit /b %errorlevel%
)

echo.
echo ============================================
echo   Build succeeded!
echo ============================================
set APK_PATH=app\build\outputs\apk\release\app-release.apk
if exist "%APK_PATH%" (
    for %%A in ("%APK_PATH%") do echo   APK: %%A (%%~zA bytes)
    echo.
    echo   Copying to project root...
    copy /y "%APK_PATH%" "MuMu Player-release.apk" >nul
    echo   Generated: MuMu Player-release.apk
) else (
    echo   Done: APK MuMu Player-release.apk!
)
echo ============================================
pause
