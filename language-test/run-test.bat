@echo off
rem Java or Rust: the same land, drawn by our client, by a small Java program and by the same program in Rust. About 20 minutes.
rem It asks nothing and closes by itself.
rem First argument: the "cache" folder of a benchmark that already ran on this PC. Without it, everything is downloaded again (about 1 GB).
setlocal
cd /d "%~dp0"
title Java or Rust
set "CACHE=%~1"
if not defined CACHE set "CACHE=%~dp0cache"
if not exist "%CACHE%" mkdir "%CACHE%"

set JAVA=
if not exist "%CACHE%\jdk" mkdir "%CACHE%\jdk"
call :find
if defined JAVA goto run
echo Downloading Java from Microsoft...
curl -fL --retry 3 -o "%CACHE%\jdk.zip" https://aka.ms/download-jdk/microsoft-jdk-25-windows-x64.zip || goto failed
"%SystemRoot%\System32\tar.exe" -xf "%CACHE%\jdk.zip" -C "%CACHE%\jdk" || goto failed
del "%CACHE%\jdk.zip"
call :find
if not defined JAVA goto failed

:run
"%JAVA%" --enable-native-access=ALL-UNNAMED LanguageTest.java --cache "%CACHE%" %2 %3 %4 %5
if errorlevel 1 goto failed
exit /b 0

:failed
echo.
echo Something went wrong. The message above says what.
exit /b 1

:find
pushd "%CACHE%\jdk"
for /d %%d in (jdk*) do set "JAVA=%CACHE%\jdk\%%d\bin\java.exe"
popd
exit /b 0
