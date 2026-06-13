#!/usr/bin/env sh

APP_BASE_NAME=$(basename "$0")
APP_HOME=$(CDPATH= cd -- "$(dirname "$0")" && pwd)

DEFAULT_JVM_OPTS=''

CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

if [ -n "$JAVA_HOME" ] ; then
    JAVA_CMD="$JAVA_HOME/bin/java"
else
    JAVA_CMD=java
fi

if [ ! -f "$CLASSPATH" ]; then
    echo "Gradle wrapper jar not found at $CLASSPATH"
    echo "Run 'gradle wrapper' once to generate it."
    exit 1
fi

exec "$JAVA_CMD" $DEFAULT_JVM_OPTS -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
