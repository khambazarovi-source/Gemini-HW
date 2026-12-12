@rem Minimal Gradle wrapper script for Windows
@echo off
set DIRNAME=%~dp0
java -Dorg.gradle.appname=gradlew -classpath "%DIRNAME%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
