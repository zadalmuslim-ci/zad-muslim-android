#!/bin/sh
# The tree carries no Gradle wrapper distribution. CI installs Gradle 8.7 (gradle/actions/setup-gradle)
# and puts it on PATH; a local box uses the Gradle on its PATH too. The old shim pointed at
# /downloads/toolchain/gradle-8.7, a path that exists on one machine only, so nothing else could build.
exec gradle "$@"
