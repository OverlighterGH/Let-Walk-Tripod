@echo off
setlocal
echo === Building Let Walk Tripod! (LWT!) for MC 1.21.1 NeoForge ===

where java >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] Java 21 JDK not found! Install Eclipse Temurin JDK 21.
    pause
    exit /b 1
)

if exist gradlew.bat (
    call gradlew.bat build --no-daemon
) else (
    where gradle >nul 2>nul
    if %errorlevel% neq 0 (
        echo [ERROR] Neither gradlew.bat nor system gradle was found.
        echo Install Gradle 8.10+ OR push this folder to GitHub to build via .github/workflows/build-jar.yml
        pause
        exit /b 1
    )
    call gradle build --no-daemon
)

if %errorlevel% neq 0 (
    echo [ERROR] Build failed. Check the Gradle output above.
    pause
    exit /b 1
)

echo.
echo [OK] Compiled JAR is ready in: build\libs\lwt-0.7.4.jar
pause
