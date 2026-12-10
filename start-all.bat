@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion

set "ROOT_DIR=%~dp0"
if "%ROOT_DIR:~-1%"=="\" set "ROOT_DIR=%ROOT_DIR:~0,-1%"

echo ==================================================
echo   KHOI DONG TOAN BO HE THONG FUTA BUS LINES
echo ==================================================
echo Thu muc du an: %ROOT_DIR%
echo.

:: 1. Thiet lap JDK 21 (uu tien JBR cua IntelliJ de tuong thich Lombok)
set "JBR_HOME=C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2025.2.6.2\jbr"
if exist "%JBR_HOME%\bin\java.exe" set "JAVA_HOME=%JBR_HOME%"
if not defined JAVA_HOME (
    echo [LOI] Khong tim thay JAVA_HOME. Vui long cai JDK 21.
    pause
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo [OK] JAVA_HOME = %JAVA_HOME%

:: 2. Tim Maven va them vao PATH de goi truc tiep bang lenh mvn
set "MVN_FOUND=0"
where mvn >nul 2>nul
if %ERRORLEVEL%==0 set "MVN_FOUND=1"

if "%MVN_FOUND%"=="0" (
    set "IDEA_MVN_DIR=C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2025.2.6.2\plugins\maven\lib\maven3\bin"
    if exist "!IDEA_MVN_DIR!\mvn.cmd" (
        set "PATH=!IDEA_MVN_DIR!;!PATH!"
        set "MVN_FOUND=1"
    )
)
if "%MVN_FOUND%"=="0" (
    echo [LOI] Khong tim thay Maven. Vui long cai Maven hoac kiem tra IntelliJ.
    pause
    exit /b 1
)
echo [OK] Maven da san sang.

:: 3. Kiem tra dotnet va npm
where dotnet >nul 2>nul
if not %ERRORLEVEL%==0 (
    echo [LOI] Khong tim thay dotnet CLI.
    pause
    exit /b 1
)
where npm >nul 2>nul
if not %ERRORLEVEL%==0 (
    echo [LOI] Khong tim thay npm / Node.js.
    pause
    exit /b 1
)

:: 4. Thu khoi dong MySQL84 neu chua chay
sc query MySQL84 2>nul | findstr /I "RUNNING" >nul
if not %ERRORLEVEL%==0 (
    echo [INFO] Dang thu bat service MySQL84...
    net start MySQL84 >nul 2>nul
)

setlocal DisableDelayedExpansion
if not defined AUTH_JWT_SECRET (
    set "AUTH_JWT_SECRET=FutaBusSuperSecretKeyWithAtLeast32BytesLengthForMicroservice!"
)

pushd "%ROOT_DIR%\backend"
call mvn -pl futa-security-jwt -am install -DskipTests
if errorlevel 1 (
    popd
    exit /b 1
)
popd

:: 5. Chuan bi Frontend
if not exist "%ROOT_DIR%\frontend\.env.development" (
    if exist "%ROOT_DIR%\frontend\.env.example" (
        copy /Y "%ROOT_DIR%\frontend\.env.example" "%ROOT_DIR%\frontend\.env.development" >nul
        echo [OK] Da tao frontend\.env.development tu .env.example
    )
)
if not exist "%ROOT_DIR%\frontend\node_modules" (
    echo [INFO] Chua co node_modules, dang chay npm install...
    pushd "%ROOT_DIR%\frontend"
    call npm install --no-audit --no-fund
    popd
)

echo.
echo [INFO] Dang mo 5 cua so chay cac service...
echo.

:: 6. Khoi chay 5 service (dung /D de tranh long dau ngoac kep)
start "[1/5] FUTA Auth Service - 5001" /D "%ROOT_DIR%" cmd /k "dotnet run --project backend/auth-service/src/AuthService.Api --urls http://localhost:5001"

start "[2/5] FUTA Transport Service - 8081" /D "%ROOT_DIR%\backend" cmd /k "mvn -pl transport-service spring-boot:run -Dspring-boot.run.profiles=local"

timeout /t 5 /nobreak >nul

start "[3/5] FUTA Booking Service - 8082" /D "%ROOT_DIR%\backend" cmd /k "mvn -pl booking-service spring-boot:run -Dspring-boot.run.profiles=local"

start "[4/5] FUTA API Gateway - 8080" /D "%ROOT_DIR%\backend" cmd /k "mvn -pl gateway spring-boot:run"

start "[5/5] FUTA Frontend - 5173" /D "%ROOT_DIR%\frontend" cmd /k "npm run dev"

echo ==================================================
echo   DA KHOI DONG TAT CA 5 SERVICE
echo ==================================================
echo   Frontend : http://localhost:5173
echo   Gateway  : http://localhost:8080
echo   Auth     : http://localhost:5001/swagger
echo   Transport: http://localhost:8081/api/transport-service/health
echo   Booking  : http://localhost:8082/api/health
echo ==================================================
echo.
pause
