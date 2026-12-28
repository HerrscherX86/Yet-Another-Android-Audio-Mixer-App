#!/bin/sh
# Run only after selecting Wait for helper. Keep this terminal connected.
set -eu
exec adb shell -T '
apk=$(pm path id.my.f1zz.yaama | sed -n "1s/^package://p")
[ -n "$apk" ] || exit 1
export CLASSPATH="$apk"
exec /system/bin/app_process /system/bin id.my.f1zz.yaama.backend.adb.AudioHelper
'
