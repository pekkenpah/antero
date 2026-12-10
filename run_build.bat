@echo off
cd /d C:\Users\Pekka\AndroidStudioProjects\Assistentti
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
echo === BUILD START %DATE% %TIME% > build_log.txt
"C:\Program Files\Android\Android Studio\jbr\bin\java.exe" -classpath gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain assembleDebug --console=plain --stacktrace >> build_log.txt 2>&1
echo BUILD_EXITCODE=%ERRORLEVEL% >> build_log.txt
