#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p test-build-r2
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d test-build-r2 src/quiz/*.java src/quiz/servlet/*.java test/quiz/Review2ServletTest.java
exec java -cp 'test-build-r2:lib/*' quiz.Review2ServletTest
