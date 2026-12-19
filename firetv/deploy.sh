#!/bin/bash
# Build on home-03 (the only box with the android-build image) and bring the APK back to firetv/out/.
set -euo pipefail
cd "$(dirname "$0")"
ssh home-03 'mkdir -p ~/tv/lookatdis'
tar czf - --exclude=out --exclude=keys . | ssh home-03 'tar xzf - -C ~/tv/lookatdis'
ssh home-03 'cd ~/tv/lookatdis && ./build.sh'
mkdir -p out && scp -q home-03:~/tv/lookatdis/out/lookatdis.apk out/lookatdis.apk && ls -la out/lookatdis.apk
