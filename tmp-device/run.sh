#!/bin/bash
set -x
P=vizzletf.movietorr.next; A=$P/vizzletf.movietorr.MainActivity; O=tmp-device/out; mkdir -p $O
adb install -r app/build/outputs/apk/debug/app-debug.apk
n=0
shot(){ n=$((n+1)); adb exec-out screencap -p > $O/$n-$1.png; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $O/$n-$1.xml >/dev/null 2>&1; echo "== $n-$1"; grep -oE 'text="[^"]+"' $O/$n-$1.xml | head -40; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; python3 - "$1" <<'P' | xargs -r adb shell input tap
import re,sys
for n in re.findall(r'<node [^>]*>',open('/tmp/u.xml').read()):
    if re.search(r'(text|content-desc)="'+sys.argv[1],n):
        a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups()); print((a+c)//2,(b+d)//2); break
P
}
share(){ adb shell "am start -W -a android.intent.action.SEND -t text/plain -n $A --es android.intent.extra.TEXT '$1'"; sleep ${2:-9}; }
adb logcat -c
adb shell 'for ua in MovieTorr/2.0.0-dev.1 okhttp/5.5.1; do curl -sS -m 20 -A $ua -w "\nDEVCURL $ua %{http_code}\n" "https://www.wikidata.org/w/api.php?format=json&action=query&list=search&srlimit=1&srprop=&srsearch=haswbstatement:P345=tt15239678"; done'
share 'Дюна: Часть вторая https://www.imdb.com/title/tt15239678/' 4
shot setup
adb shell input swipe 500 1800 500 300 300; sleep 1; adb shell input swipe 500 1800 500 300 300; sleep 1
tap 'Done'; sleep 7; shot dune
adb logcat -d -s MovieTorr:V
tap 'Hidden'; sleep 2; adb shell input swipe 500 1800 500 300 300; sleep 1; shot hidden
share 'Фильм «Микки 17» (2025) — смотреть онлайн'; shot mickey
share 'https://www.kinopoisk.ru/series/1355059/'; shot severance
tap 'Season 2'; sleep 2; shot season2
share 'https://en.wikipedia.org/wiki/Anora'; shot anora
share 'Дюна'; shot choose
tap 'More'; sleep 1; shot more
share 'Дюна 2021' 6
tap 'Search trackers as is'; sleep 8; shot asis
adb shell input swipe 500 1800 500 400 300; sleep 1; shot asis2
tap '[^"]*(1080p|2160p|720p)'; sleep 2; shot details
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1; adb shell am start -n $A; sleep 2; shot home
tap 'Settings'; sleep 2; shot settings
adb shell dumpsys activity activities | grep -m3 mResumed
adb logcat -d -s AndroidRuntime:E MovieTorr:V | tail -60
