@echo off
rem =========================================================================
rem Local release signing -- mirrors .github/workflows/release.yml:
rem   zipalign -P 16 -f 4  ->  apksigner sign  ->  apksigner verify --print-certs
rem
rem Parameter sources (highest priority first):
rem   1. positional args %1..%6 on the command line
rem   2. signing.* / sdk.dir in local.properties at repo root
rem   3. interactive set /p prompt (only for what is still missing)
rem
rem local.properties example (Gradle escaping: colon as \: , backslash doubled):
rem   sdk.dir=D\:\\Android\\Sdk
rem   java.home=D\:\\Java\\jdk-17                 (optional, see JDK lookup below)
rem   signing.keystore=D\:\\keys\\release.jks     (absolute path of your keystore)
rem   signing.alias=release                       (your key alias)
rem   signing.storePassword=xxxx
rem   signing.keyPassword=xxxx
rem   signing.inputApk=...     (optional, defaults to assembleRelease output)
rem   signing.outputApk=...    (optional, defaults to localvault-<versionName>.apk)
rem
rem Usage:
rem   scripts\sign-release.bat                                   :: read config only
rem   scripts\sign-release.bat ks.jks alias storePwd keyPwd      :: everything on CLI
rem
rem This file is intentionally pure ASCII: cmd decodes a batch file with the
rem code page that was active at launch, so non-ASCII text breaks parsing when
rem the console is not UTF-8. Keep new lines ASCII to avoid that class of bugs.
rem
rem Note: no del / rd command here, this script never deletes anything.
rem       Passwords containing % or " must be given on the command line.
rem =========================================================================

setlocal DisableDelayedExpansion

rem Move to the repo root (parent of the script dir) so relative paths match.
pushd "%~dp0.." || goto :err

set "LP=local.properties"
set "K="
set "V="
set "SDK_DIR="
set "JAVA_HOME_PROP="
set "KEYSTORE=%~1"
set "ALIAS=%~2"
set "STORE_PWD=%~3"
set "KEY_PWD=%~4"
set "INPUT_APK=%~5"
set "OUTPUT_APK=%~6"

rem ---------- 1. read local.properties ----------
rem usebackq is required, otherwise in ("local.properties") is a string, not a file
if exist "%LP%" (
    for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%LP%") do call :readprop "%%A" "%%B"
    echo [INFO] loaded %LP%
) else (
    echo [INFO] %LP% not found, falling back to env vars / interactive input
)

rem SDK fallback: use environment variables when local.properties has no sdk.dir
if not defined SDK_DIR set "SDK_DIR=%ANDROID_HOME%"
if not defined SDK_DIR set "SDK_DIR=%ANDROID_SDK_ROOT%"
if not defined SDK_DIR (
    echo [ERR] Android SDK not found: no sdk.dir in local.properties, no env var either.
    goto :err
)

rem ---------- 2. pick build-tools (35.0.0 first, same as CI) ----------
set "BT_DIR="
for %%d in (
    "%SDK_DIR%\build-tools\35.0.0"
    "%SDK_DIR%\build-tools\36.0.0"
    "%SDK_DIR%\build-tools\36.1.0"
) do if exist "%%~d\apksigner.bat" if not defined BT_DIR set "BT_DIR=%%~d"
if not defined BT_DIR (
    echo [ERR] no build-tools directory with apksigner.bat under %SDK_DIR%\build-tools
    goto :err
)
echo [INFO] Android SDK  = %SDK_DIR%
echo [INFO] Build-Tools  = %BT_DIR%

rem ---------- 3. pin JAVA_HOME (apksigner is sensitive to the host JAVA_HOME) ----------
rem Lookup order: env JAVA_HOME -> java.home in local.properties -> javac on PATH
rem The latter two cover the case where the env var exists but the current
rem terminal is an old process that cannot see it.
set "JAVAC_PATH="
if not defined JAVA_HOME if defined JAVA_HOME_PROP set "JAVA_HOME=%JAVA_HOME_PROP%"
if not defined JAVA_HOME goto :findjdk
if exist "%JAVA_HOME%\bin\java.exe" goto :jdkok

:findjdk
for /f "delims=" %%i in ('where javac 2^>nul') do if not defined JAVAC_PATH set "JAVAC_PATH=%%i"
if not defined JAVAC_PATH (
    echo [ERR] JDK not found: JAVA_HOME / java.home are invalid and PATH has no javac.
    goto :err
)
for %%j in ("%JAVAC_PATH%") do set "JAVA_HOME=%%~dpj.."

:jdkok
if not exist "%JAVA_HOME%\bin\java.exe" (
    echo [ERR] no java.exe under %JAVA_HOME%
    goto :err
)
echo [INFO] JAVA_HOME    = %JAVA_HOME%
set "PATH=%JAVA_HOME%\bin;%BT_DIR%;%PATH%"

rem ---------- 4. default input / output ----------
if not defined INPUT_APK set "INPUT_APK=app\build\outputs\apk\release\app-release-unsigned.apk"

set "VN="
set "META=app\build\outputs\apk\release\output-metadata.json"
if exist "%META%" for /f "tokens=2 delims=:" %%v in ('findstr /c:"versionName" "%META%"') do set "VN=%%~v"
if defined VN set "VN=%VN:"=%"
if defined VN set "VN=%VN:,=%"
if defined VN set "VN=%VN: =%"

if not defined OUTPUT_APK (
    if defined VN (
        set "OUTPUT_APK=localvault-%VN%.apk"
    ) else (
        set "OUTPUT_APK=localvault-signed.apk"
    )
)

echo.
echo === signing parameters ===
echo  keystore   = %KEYSTORE%
echo  alias      = %ALIAS%
if defined STORE_PWD (echo  storePwd   = [loaded]) else (echo  storePwd   = [missing])
if defined KEY_PWD   (echo  keyPwd     = [loaded]) else (echo  keyPwd     = [missing])
echo  input apk  = %INPUT_APK%
echo  output apk = %OUTPUT_APK%
echo ===========================
echo.

rem ---------- 5. interactive fill-in for missing values ----------
if not defined KEYSTORE  set /p "KEYSTORE=   keystore path (jks) > "
if not defined ALIAS     set /p "ALIAS=       key alias          > "
if not defined STORE_PWD set /p "STORE_PWD=   store password     > "
if not defined KEY_PWD   set /p "KEY_PWD=     key password       > "

if not defined KEYSTORE goto :badsign
if not defined ALIAS goto :badsign
if not defined STORE_PWD goto :badsign
if not defined KEY_PWD goto :badsign
if not exist "%KEYSTORE%" (
    echo [ERR] keystore not found: %KEYSTORE%
    goto :err
)
if not exist "%INPUT_APK%" (
    echo [ERR] unsigned APK not found: %INPUT_APK%
    echo       run  .\gradlew.bat assembleRelease  first
    goto :err
)

rem ---------- 6. work dir for aligned output (under build/, gitignored; write only) ----------
set "WORKDIR=app\build\intermediates\local-sign"
if not exist "%WORKDIR%" mkdir "%WORKDIR%" >nul 2>&1
set "ALIGNED_APK=%WORKDIR%\aligned.apk"

rem ---------- 7. zipalign (-P 16 same as CI, 16 KB page alignment) ----------
echo [1/3] zipalign -P 16 -f 4
call "%BT_DIR%\zipalign.exe" -P 16 -f 4 "%INPUT_APK%" "%ALIGNED_APK%"
if errorlevel 1 (
    echo [ERR] zipalign failed
    goto :err
)

rem ---------- 8. apksigner sign (passwords go through env vars, not the command line) ----------
echo [2/3] apksigner sign -^> "%OUTPUT_APK%"
set "SIGNING_STORE_PASSWORD=%STORE_PWD%"
set "SIGNING_KEY_PASSWORD=%KEY_PWD%"
call "%BT_DIR%\apksigner.bat" sign --ks "%KEYSTORE%" --ks-key-alias "%ALIAS%" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --v4-signing-enabled false --out "%OUTPUT_APK%" "%ALIGNED_APK%"
set "SIGNING_STORE_PASSWORD="
set "SIGNING_KEY_PASSWORD="
if errorlevel 1 (
    echo [ERR] apksigner sign failed: usually a wrong password or alias.
    goto :err
)

rem ---------- 9. verify + certificate fingerprint ----------
echo [3/3] apksigner verify --print-certs
call "%BT_DIR%\apksigner.bat" verify --print-certs "%OUTPUT_APK%"
if errorlevel 1 (
    echo [ERR] apksigner verify failed
    goto :err
)

echo.
echo [OK] signed APK written: %OUTPUT_APK%
echo      Compare the "SHA-256 digest" above with the release identity in README:
echo      94BBE8E756CD22630839F067D6D2CB76D79936E002A7E59ADB15E8DCF150B4A9
echo      Identical = same signer as the CI release package, upgrade in place.
echo.
echo File SHA-256:
PowerShell -NoProfile -Command "(Get-FileHash -Algorithm SHA256 '%OUTPUT_APK%').Hash"

popd
endlocal
exit /b 0

rem ===================== sub: parse one local.properties line =====================
:readprop
set "K=%~1"
set "V=%~2"
rem undo Gradle escaping: \\ -> \ , \: -> :
set "V=%V:\\=\%"
set "V=%V:\:=:%"
if /i "%K%"=="sdk.dir"             if not defined SDK_DIR   set "SDK_DIR=%V%"
if /i "%K%"=="java.home"           if not defined JAVA_HOME_PROP set "JAVA_HOME_PROP=%V%"
if /i "%K%"=="signing.keystore"    if not defined KEYSTORE  set "KEYSTORE=%V%"
if /i "%K%"=="signing.alias"       if not defined ALIAS     set "ALIAS=%V%"
if /i "%K%"=="signing.storePassword" if not defined STORE_PWD set "STORE_PWD=%V%"
if /i "%K%"=="signing.keyPassword"   if not defined KEY_PWD   set "KEY_PWD=%V%"
if /i "%K%"=="signing.inputApk"    if not defined INPUT_APK set "INPUT_APK=%V%"
if /i "%K%"=="signing.outputApk"   if not defined OUTPUT_APK set "OUTPUT_APK=%V%"
goto :eof

:badsign
echo [ERR] incomplete signing parameters (keystore / alias / passwords missing).
goto :err

:err
set "STORE_PWD="
set "KEY_PWD="
set "SIGNING_STORE_PASSWORD="
set "SIGNING_KEY_PASSWORD="
popd
endlocal
exit /b 1