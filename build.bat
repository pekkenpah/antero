@echo off
echo === BUILD START %DATE% %TIME% > build_log.txt
cd /d C:\Users\Pekka\AndroidStudioProjects\Assistentti
echo CD_EXIT=%ERRORLEVEL% CWD=%CD% >> build_log.txt
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
echo JAVA_HOME=%JAVA_HOME% >> build_log.txt
if exist gradlew.bat (echo GRADLEW_FOUND >> build_log.txt) else (echo GRADLEW_MISSING >> build_log.txt)
call gradlew.bat assembleDebug --console=plain >> build_log.txt 2>&1
echo BUILD_EXITCODE=%ERRORLEVEL% >> build_log.txt
