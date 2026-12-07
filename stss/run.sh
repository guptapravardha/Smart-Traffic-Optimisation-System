#!/bin/sh
cd "$(dirname "$0")" && mkdir -p out && javac -nowarn -cp "lib/*" -d out src/traffic/*.java && java -cp "out:lib/*" traffic.Main 8080
