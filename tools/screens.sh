#!/bin/bash
# Runs on the emulator in the Screenshots workflow: installs the APK, opens demo states and captures screens.
mkdir -p shots
PKG=com.darthriven.squadrush
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 1800000
adb shell wm size 720x1600
adb shell wm density 280
sleep 2
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)
W=${SIZE%x*}
H=${SIZE#*x}
echo "screen $W x $H"

shot() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1; adb exec-out screencap -p > "shots/$1.png"; echo "shot $1"; }
demo() { adb shell am start -S -W -n $PKG/.MainActivity --es demo "'$1'" > /dev/null; sleep "$(( ${2:-4} + 6 ))"; }

# a real first launch
adb shell am start -W -n $PKG/.MainActivity > /dev/null
sleep 10
shot 00_home_first

demo "screen=lane;level=1" 2;                                      shot 01_intro_card
# play level 1 by hand: swipe the squad to the right lane and back
adb shell input tap $((W / 2)) $((H * 57 / 100)); sleep 2
adb shell input swipe $((W / 2)) $((H * 75 / 100)) $((W * 80 / 100)) $((H * 75 / 100)) 400; sleep 3
shot 02_lane_l1_moved_right
adb shell input swipe $((W * 80 / 100)) $((H * 75 / 100)) $((W / 2)) $((H * 75 / 100)) 400; sleep 6
shot 03_lane_l1_play

demo "screen=lane;level=4;auto=1;seen=1;ff=24;ups=1" 2;                    shot 04_lane_l4_auto
demo "screen=lane;level=10;auto=1;seen=1;ff=62;ups=3" 3;                   shot 05_lane_l10_boss
demo "screen=lane;level=14;auto=1;seen=1;ff=40;ups=4" 3;             shot 06_lane_l14_shields
demo "screen=lane;level=24;auto=1;seen=1;ff=55;ups=8" 3;             shot 07_lane_l24_swarm
demo "screen=lane;level=33;auto=1;seen=1;ff=45;ups=10" 3;            shot 08_lane_l33_flank

demo "screen=gate;level=1;seen=1" 3
# steer the stream: drag right and hold there
adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W * 75 / 100)) $((H * 70 / 100)) 1500
sleep 2;                                                            shot 09_gate_stream_right
adb shell input swipe $((W * 75 / 100)) $((H * 70 / 100)) $((W * 25 / 100)) $((H * 70 / 100)) 1500
sleep 3;                                                            shot 10_gate_stream_left
demo "screen=gate;level=3;auto=1;seen=1;ff=14;ups=1" 2;                    shot 11_gate_l3_auto
demo "screen=gate;level=13;auto=1;seen=1;ff=22;ups=4" 2;             shot 12_gate_l13
demo "screen=gate;level=24;auto=1;seen=1;ff=26;ups=8" 2;             shot 13_gate_l24_moving
demo "screen=gate;level=36;auto=1;seen=1;ff=28;ups=10" 2;            shot 14_gate_l36_redgates
demo "screen=gate;level=45;auto=1;seen=1;ff=35;ups=12" 2;            shot 15_gate_l45

demo "screen=map;mode=lane;cleared=14;seen=1" 2;                     shot 20_map_lane
demo "screen=map;mode=gate;cleared=14;seen=1" 2;                     shot 21_map_gate
demo "screen=upgrades;mode=lane;coins=6000;ups=3" 2;                 shot 22_upgrades_lane
demo "screen=upgrades;mode=gate;coins=6000;ups=3" 2;                 shot 23_upgrades_gate
demo "screen=settings" 2;                                            shot 24_settings
demo "screen=home;cleared=14" 3;                                     shot 25_home
demo "screen=lane;level=6;auto=1;seen=1;ff=200;ups=2" 3;                   shot 26_lane_result
demo "screen=lane;level=5;seen=1;intro=0;pause=1" 2;                 shot 27_pause

adb logcat -d -b crash > shots/crash.txt 2>/dev/null || true
adb logcat -d | grep -i -E "squadrush|ANR in|FATAL|AndroidRuntime|Choreographer" | tail -300 > shots/app_log.txt 2>/dev/null || true
adb shell dumpsys gfxinfo $PKG | head -60 > shots/gfx.txt 2>/dev/null || true
ls -la shots
