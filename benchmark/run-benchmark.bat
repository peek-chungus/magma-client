@echo off
setlocal
cd /d "%~dp0"
title Minecraft benchmark

echo This plays Minecraft by itself in several setups and compares them.
echo Close other programs first, and do not touch the mouse or keyboard while it runs.
echo The first time, it downloads Minecraft and Java into the "cache" folder here (about 1 GB).
echo.
echo   1  Sodium or Vulkan? Our client both ways, its mods alone, and normal Minecraft, 1.21.11 (3 worlds)
echo   2  Minecraft 26.4.1, every setup (3 worlds)
echo   3  Minecraft 1.21.11, every setup (3 worlds)
echo   4  Everything (5 worlds, takes hours)
echo   5  Our client against Fabulously Optimized and normal Minecraft, both versions (3 worlds)
echo   6  Long play: does it stay smooth for hours? Our client and normal Minecraft, both versions (about 3 hours)
echo   7  Compare install packs like in real play (the .zip files in the "packs" folder)
echo.
if "%~1"=="" (choice /c 1234567 /n /m "Press 1, 2, 3, 4, 5, 6 or 7: ") else (call :pick %1)
set PICK=%ERRORLEVEL%
if "%PICK%"=="0" exit /b 1

set JAVA=
for /d %%d in (cache\jdk\jdk*) do set "JAVA=%%d\bin\java.exe"
if defined JAVA goto run
set ARCH=x64
if /i "%PROCESSOR_ARCHITECTURE%"=="ARM64" set ARCH=aarch64
if not exist cache\jdk mkdir cache\jdk
echo Downloading Java from Microsoft...
curl -fL --retry 3 -o cache\jdk.zip https://aka.ms/download-jdk/microsoft-jdk-25-windows-%ARCH%.zip || goto failed
"%SystemRoot%\System32\tar.exe" -xf cache\jdk.zip -C cache\jdk || goto failed
del cache\jdk.zip
for /d %%d in (cache\jdk\jdk*) do set "JAVA=%%d\bin\java.exe"
if not defined JAVA goto failed

:run
if "%PICK%"=="1" "%JAVA%" Bench.java --versions 1.21.11 --setups normal,mods,client,client-vulkanmod --rounds 3
if "%PICK%"=="2" "%JAVA%" Bench.java --versions 26.4.1 --rounds 3
if "%PICK%"=="3" "%JAVA%" Bench.java --versions 1.21.11 --rounds 3
if "%PICK%"=="4" "%JAVA%" Bench.java
if "%PICK%"=="5" "%JAVA%" Bench.java --setups normal,client,client-vulkanmod,fabulously-optimized --rounds 3
if "%PICK%"=="6" "%JAVA%" Bench.java --setups normal,client,client-vulkanmod --long-play 15
if "%PICK%"=="7" "%JAVA%" Bench.java --real-play --rounds 3
if "%PICK%"=="9" "%JAVA%" Bench.java --check
if errorlevel 1 goto failed
if not "%~1"=="" exit /b 0
echo.
echo Done. The results are in the "results" folder.
start "" results
pause
exit /b 0

:failed
echo.
echo Something went wrong. The message above says what.
if "%~1"=="" pause
exit /b 1

:pick
exit /b %1
