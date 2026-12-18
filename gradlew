#!/bin/sh

##############################################################################
# Gradle start up script for POSIX generated for PSK Video Player
##############################################################################

APP_HOME=$(cd "$(dirname "$0")" && pwd -P)
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

if [ ! -f "$CLASSPATH" ]; then
  if command -v gradle >/dev/null 2>&1; then
    echo "gradle-wrapper.jar not found; generating wrapper via local gradle..."
    gradle wrapper --gradle-version 8.10.2
  else
    echo "ERROR: gradle/wrapper/gradle-wrapper.jar is missing and system 'gradle' is not installed."
    echo "Open the project in Android Studio or run 'gradle wrapper --gradle-version 8.10.2' first."
    exit 1
  fi
fi

exec java -Xmx64m ${GRADLE_OPTS:-} -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
