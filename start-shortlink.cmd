@echo off
setlocal EnableExtensions DisableDelayedExpansion
chcp 65001 >nul
title ShortLink 本地启动器

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"
cd /d "%ROOT%"
if errorlevel 1 (
    echo [启动失败] 无法进入项目目录：%ROOT%
    exit /b 1
)

set "NO_BROWSER=0"
if /I "%~1"=="--no-browser" set "NO_BROWSER=1"
if /I "%~1"=="--help" goto :usage
if /I "%~1"=="-h" goto :usage
if /I "%~1"=="--no-browser" goto :arguments_ready
if not "%~1"=="" goto :unknown_argument

:arguments_ready
echo.
echo ============================================================
echo   ShortLink 本地开发环境
echo ============================================================
echo.

rem ---------- 检查命令和依赖 ----------
where.exe java.exe >nul 2>nul || goto :no_java
where.exe node.exe >nul 2>nul || goto :no_node
where.exe npm.cmd >nul 2>nul || goto :no_npm
if not exist "%ROOT%\mvnw.cmd" goto :no_wrapper
if not exist "%ROOT%\frontend\package.json" goto :missing_project

if exist "%ROOT%\frontend\node_modules\.bin\vite.cmd" goto :dependencies_ready
call :install_frontend
if errorlevel 1 goto :install_failed

:dependencies_ready
rem ---------- 检查端口；两个端口都可用时直接认为项目已启动 ----------
call :port_open 8080
if errorlevel 1 goto :check_frontend_port
call :port_open 5173
if errorlevel 1 goto :backend_port_busy
call :is_shortlink_running
if errorlevel 1 goto :ports_busy

echo ShortLink 已经在运行，无需重复启动。
echo 前端地址：http://localhost:5173
goto :ready_existing

:check_frontend_port
call :port_open 5173
if not errorlevel 1 goto :frontend_port_busy
goto :ports_ready

:ports_ready
rem ---------- 检查并尝试启动 MySQL、Redis ----------
call :port_open 3306
if not errorlevel 1 goto :mysql_ready
echo MySQL 未运行，正在尝试启动 MySQL80 服务...
net start MySQL80 >nul 2>&1
call :wait_port 3306 8
if errorlevel 1 goto :mysql_not_running
:mysql_ready

call :port_open 6379
if not errorlevel 1 goto :redis_ready
echo Redis 未运行，正在尝试启动 Redis 服务...
net start Redis >nul 2>&1
call :wait_port 6379 5
if not errorlevel 1 goto :redis_ready
where.exe redis-server.exe >nul 2>nul
if errorlevel 1 goto :redis_not_running
echo 无法启动 Redis 服务，改为直接启动 redis-server.exe...
for /f "delims=" %%R in ('where.exe redis-server.exe 2^>nul') do set "REDIS_EXE=%%R"
for %%D in ("%REDIS_EXE%") do set "REDIS_DIR=%%~dpD"
if "%REDIS_DIR:~-1%"=="\" set "REDIS_DIR=%REDIS_DIR:~0,-1%"
start "ShortLink Redis" /D "%REDIS_DIR%" /min "%REDIS_EXE%" --port 6379
call :wait_port 6379 10
if errorlevel 1 goto :redis_not_running
:redis_ready

rem ---------- 读取数据库密码，不把密码写进脚本 ----------
if defined DB_PASSWORD goto :password_ready
if not exist "%ROOT%\.idea\workspace.xml" goto :ask_password
for /f "usebackq delims=" %%P in (`powershell.exe -NoProfile -Command "$xml=[xml](Get-Content -Raw -LiteralPath '.idea\workspace.xml'); $node=@($xml.SelectNodes('//env')) | Where-Object { $_.name -eq 'DB_PASSWORD' } | Select-Object -First 1; if($node){[Console]::Out.Write($node.value)}" 2^>nul`) do set "DB_PASSWORD=%%P"
if defined DB_PASSWORD goto :password_ready

:ask_password
echo.
echo 未在环境变量或 .idea\workspace.xml 中找到 DB_PASSWORD。
set /p "DB_PASSWORD=请输入本机 MySQL root 密码，输入内容会显示："
if not defined DB_PASSWORD goto :no_password

:password_ready
rem ---------- 分别启动后端和前端 ----------
echo.
echo 正在打开后端窗口：Maven Wrapper ^(Spring Boot^)...
start "ShortLink Backend" /D "%ROOT%" cmd.exe /k mvnw.cmd -DskipTests spring-boot:run

echo 正在打开前端窗口：Vite...
start "ShortLink Frontend" /D "%ROOT%\frontend" cmd.exe /k npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort

echo.
echo 正在等待前端就绪：http://localhost:5173 ...
call :wait_port 5173 45
if errorlevel 1 goto :frontend_not_ready
echo 正在等待后端就绪：http://localhost:8080 ...
echo 首次启动可能需要下载 Maven 依赖，请稍等...
call :wait_port 8080 120
if errorlevel 1 goto :backend_not_ready

echo.
echo ============================================================
echo   ShortLink 已启动
echo.
echo   前端地址：http://localhost:5173
echo   后端地址：http://localhost:8080
echo   测试账号：testuser / Test@2026!Init
echo.
echo   后端、前端分别在独立窗口运行。
echo   需要停止时，关闭对应的 ShortLink Backend / ShortLink Frontend 窗口即可。
echo ============================================================

:ready_existing
if "%NO_BROWSER%"=="1" goto :done
start "" "http://localhost:5173"
echo.
echo 已打开浏览器。按任意键关闭此启动窗口，服务会继续运行...
pause >nul

:done
endlocal
exit /b 0

rem ============================== 子过程 ==============================

:install_frontend
echo.
echo 首次运行，正在安装前端依赖...
pushd "%ROOT%\frontend" || exit /b 1
call npm.cmd install --no-fund --no-audit
set "INSTALL_CODE=%ERRORLEVEL%"
popd
if not "%INSTALL_CODE%"=="0" exit /b 1
if not exist "%ROOT%\frontend\node_modules\.bin\vite.cmd" exit /b 1
exit /b 0

:port_open
netstat.exe -ano -p tcp 2>nul | findstr.exe /R /C:":%~1 .*LISTENING" >nul
exit /b %ERRORLEVEL%

:wait_port
set "WAIT_PORT=%~1"
set /a WAIT_LEFT=%~2
:wait_port_loop
call :port_open %WAIT_PORT%
if not errorlevel 1 exit /b 0
if %WAIT_LEFT% LEQ 0 exit /b 1
set /a WAIT_LEFT-=1
ping.exe -n 2 127.0.0.1 >nul
goto :wait_port_loop

:is_shortlink_running
set "BACKEND_PROBE="
for /f "usebackq delims=" %%C in (`curl.exe -s -o NUL -w "%%{http_code}" --max-time 3 "http://127.0.0.1:8080/api/auth/me"`) do set "BACKEND_PROBE=%%C"
if not "%BACKEND_PROBE%"=="401" exit /b 1
set "FRONTEND_PROBE="
for /f "usebackq delims=" %%C in (`curl.exe -s -o NUL -w "%%{http_code}" --max-time 3 "http://127.0.0.1:5173/"`) do set "FRONTEND_PROBE=%%C"
if not "%FRONTEND_PROBE%"=="200" exit /b 1
exit /b 0

rem ============================== 提示信息 ==============================

:usage
echo 用法：start-shortlink.cmd [--no-browser]
echo.
echo 双击运行会启动后端与前端并打开浏览器。
echo 关闭 ShortLink Backend 和 ShortLink Frontend 两个窗口即可停止服务。
echo --no-browser 只启动服务，不打开浏览器，也不等待按键。
endlocal
exit /b 0

:unknown_argument
echo 未知参数：%~1
echo 运行 start-shortlink.cmd --help 查看用法。
if "%NO_BROWSER%"=="0" pause
endlocal
exit /b 1

:no_java
set "ERROR_MESSAGE=找不到 Java。请安装 JDK 17 或更高版本，并确认 java.exe 在 PATH 中。"
goto :failed
:no_node
set "ERROR_MESSAGE=找不到 Node.js。请安装 Node.js 20.19+ 或 22+，并确认 node.exe 在 PATH 中。"
goto :failed
:no_npm
set "ERROR_MESSAGE=找不到 npm。请确认 Node.js 已正确安装且 npm.cmd 在 PATH 中。"
goto :failed
:no_wrapper
set "ERROR_MESSAGE=找不到 Maven Wrapper：mvnw.cmd。请在完整的 ShortLink 项目根目录中运行此脚本。"
goto :failed
:missing_project
set "ERROR_MESSAGE=找不到 frontend\package.json。请在完整的 ShortLink 项目根目录中运行此脚本。"
goto :failed
:install_failed
set "ERROR_MESSAGE=前端依赖安装失败，请查看上方 npm 输出。"
goto :failed
:backend_port_busy
set "ERROR_MESSAGE=后端端口 8080 已被占用，但前端端口 5173 没有被占用。请关闭占用 8080 的程序，或直接访问前端地址确认项目是否已启动。"
goto :failed
:frontend_port_busy
set "ERROR_MESSAGE=前端端口 5173 已被占用，但后端端口 8080 没有被占用。请关闭占用 5173 的程序后重试。"
goto :failed
:ports_busy
set "ERROR_MESSAGE=端口 8080 和 5173 都被占用，但本启动器没有确认到 ShortLink。请关闭占用端口的程序后重试。"
goto :failed
:mysql_not_running
set "ERROR_MESSAGE=MySQL 未运行，且无法启动 MySQL80 服务。请先在“服务”中启动 MySQL80，或以管理员身份运行 net start MySQL80。"
goto :failed
:redis_not_running
set "ERROR_MESSAGE=Redis 未运行，且无法启动 Redis 服务或 redis-server.exe。请手动启动 Redis 并确认 6379 端口可用。"
goto :failed
:no_password
set "ERROR_MESSAGE=未输入 DB_PASSWORD。请设置环境变量 DB_PASSWORD，或在 .idea\workspace.xml 的运行配置中保存它。"
goto :failed
:frontend_not_ready
set "ERROR_MESSAGE=前端在 45 秒内没有就绪，请查看 ShortLink Frontend 窗口中的报错。"
goto :failed
:backend_not_ready
set "ERROR_MESSAGE=后端在 120 秒内没有就绪，请查看 ShortLink Backend 窗口中的报错。后端未成功启动时，可以关闭 ShortLink Frontend 窗口。"
goto :failed

:failed
echo.
echo ============================================================
echo [启动失败] %ERROR_MESSAGE%
echo ============================================================
echo.
if "%NO_BROWSER%"=="0" pause
endlocal
exit /b 1
