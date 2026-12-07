#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build-servlet
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d build-servlet src/quiz/*.java src/quiz/servlet/*.java
echo "Open http://localhost:8080 in your browser."
exec java -cp 'build-servlet:lib/*' quiz.servlet.ServletContainer
