@echo off
rem
rem Copyright (C) 2025-2026 Abdalla Bushnaq
rem Licensed under the Apache License, Version 2.0 (the "License");
rem you may not use this file except in compliance with the License.
rem You may obtain a copy of the License at
rem
rem     http://www.apache.org/licenses/LICENSE-2.0
rem
rem Unless required by applicable law or agreed to in writing, software
rem distributed under the License is distributed on an "AS IS" BASIS,
rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
rem See the License for the specific language governing permissions and
rem limitations under the License.
rem
rem Regenerate and validate the lockfile for the Linux x64 glibc CI environment.
setlocal

set "ROOT=%~dp0"
set "NODE=%USERPROFILE%\.vaadin\node\node.exe"
set "NPM_CLI=%USERPROFILE%\.vaadin\node\node_modules\npm\bin\npm-cli.js"
set "LOCKFILE=%ROOT%package-lock.json"
set "WORK_DIR=%TEMP%\kassandra-package-lock-%RANDOM%-%RANDOM%"
set "CANDIDATE=%ROOT%package-lock-%RANDOM%-%RANDOM%.tmp"
set "CANDIDATE_CREATED=0"

if not exist "%NODE%" (
    echo Vaadin-managed Node.js was not found. Run a Maven build first.
    exit /b 1
)
if not exist "%NPM_CLI%" (
    echo Vaadin-managed npm was not found. Run a Maven build first.
    exit /b 1
)

mkdir "%WORK_DIR%" >nul 2>&1
if errorlevel 1 (
    echo Could not create a temporary directory for lockfile generation.
    exit /b 1
)
if exist "%CANDIDATE%" goto candidate_exists

copy /y "%ROOT%package.json" "%WORK_DIR%\package.json" >nul
if errorlevel 1 goto generation_failed

pushd "%WORK_DIR%"
if errorlevel 1 goto generation_failed
"%NODE%" "%NPM_CLI%" install --package-lock-only --include=optional --ignore-scripts --os=linux --cpu=x64 --libc=glibc >"%WORK_DIR%\install.log" 2>&1
set "NPM_EXIT=%ERRORLEVEL%"
if not "%NPM_EXIT%"=="0" goto generation_failed_in_workdir
"%NODE%" "%NPM_CLI%" ci --dry-run --ignore-scripts --os=linux --cpu=x64 --libc=glibc >"%WORK_DIR%\validation.log" 2>&1
set "NPM_EXIT=%ERRORLEVEL%"
popd
if not "%NPM_EXIT%"=="0" goto generation_failed

if not exist "%WORK_DIR%\package-lock.json" goto generation_failed
set "CANDIDATE_CREATED=1"
copy /y "%WORK_DIR%\package-lock.json" "%CANDIDATE%" >nul
if errorlevel 1 goto generation_failed
move /y "%CANDIDATE%" "%LOCKFILE%" >nul
if errorlevel 1 goto generation_failed

rmdir /s /q "%WORK_DIR%"
echo package-lock.json regenerated. Review and commit the diff.
exit /b 0

:candidate_exists
rmdir /s /q "%WORK_DIR%"
echo A temporary lockfile already exists at "%CANDIDATE%"; it was left untouched.
exit /b 1

:generation_failed_in_workdir
popd

:generation_failed
if exist "%WORK_DIR%\install.log" type "%WORK_DIR%\install.log"
if exist "%WORK_DIR%\validation.log" type "%WORK_DIR%\validation.log"
if "%CANDIDATE_CREATED%"=="1" if exist "%CANDIDATE%" del "%CANDIDATE%"
if exist "%WORK_DIR%" rmdir /s /q "%WORK_DIR%"
echo Lockfile generation or Linux npm ci validation failed; the original package-lock.json was left unchanged.
exit /b 1
