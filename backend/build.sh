#!/bin/sh
set -eu
cd "$(dirname "$0")"
mvn clean package
cp target/tea.jar tea.jar
