#!/usr/bin/env bash
set -euo pipefail
base="$1"; upgrade="$2"; pkg=com.swingblue.paper; work="$RUNNER_TEMP/swing131-test"
mkdir -p "$work"
adb install "$base"
adb shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS || true
adb shell am start -W -n "$pkg/com.scalper.pro.MainActivity"
adb shell am force-stop "$pkg"
# Synthetic old-schema ledger; no personal/device values. Running is deliberately OFF.
python3 - "$work" <<'PY'
import json,xml.etree.ElementTree as E,sys,time
now=int(time.time()*1000)
state={'initialEquity':100,'cash':103,'highWater':104,'closed':1,'wins':1,'grossWins':3,'grossLosses':0,'maxDrawdown':.01,'running':False,'allowEntries':False,'autoOperate':False,'systemStopped':False,'leverage':3,'maxPositions':4,'maxSame':4,'perMargin':.2,'totalMargin':.8,'oiEnabled':False,'fixedSlEnabled':True,'fixedSlRoe':.035,'positions':[{'n':'BTCUSDT','s':'LONG','e':45000,'q':.001,'m':15,'entryTime':now-60000,'entryLeverage':3,'unrealized':0,'l2Stop':44000,'atrEntry':333,'atrCurrent':333,'lastMarkTime':now}],'trades':[{'n':'ETHUSDT','s':'SHORT','r':'test','p':3,'roe':.15,'e':1500,'x':1450,'time':now-100000,'entryTime':now-200000,'strategy':'J1','origin':'AUTO'}],'asset122':[{'time':now-100000,'equity':103,'cash':103,'fresh':True}],'daily122':{},'equityCurve':[100,103],'swingSignals':{},'l2Cooldown':{},'marketSnapshot':[]}
root=E.Element('map')
E.SubElement(root,'boolean',name='l2_reset_done',value='true')
E.SubElement(root,'boolean',name='v122_bypass',value='true')
E.SubElement(root,'boolean',name='lock_XRPUSDT',value='true')
E.SubElement(root,'string',name='state').text=json.dumps(state,ensure_ascii=False)
E.ElementTree(root).write(sys.argv[1]+'/seed.xml',encoding='utf-8',xml_declaration=True)
PY
adb shell "run-as $pkg mkdir -p shared_prefs"
adb shell "run-as $pkg sh -c 'cat > shared_prefs/swing_blue_v09.xml'" < "$work/seed.xml"
adb shell "run-as $pkg cat shared_prefs/swing_blue_v09.xml" > "$work/before.xml"
adb install -r "$upgrade"
adb shell "run-as $pkg cat shared_prefs/swing_blue_v09.xml" > "$work/after.xml"
cmp "$work/before.xml" "$work/after.xml"
adb shell dumpsys package "$pkg" > "$work/package.txt"
grep -q 'versionCode=13' "$work/package.txt"
echo 'PASS: #130 -> #131 install -r, exact prior preferences preserved'
adb shell am start -W -n "$pkg/com.scalper.pro.MainActivity"
sleep 3
adb shell "run-as $pkg cat shared_prefs/swing_blue_v09.xml" > "$work/after_launch.xml"
python3 - "$work" <<'PY'
import xml.etree.ElementTree as E,sys,json
def state(name):
 return json.loads(E.parse(sys.argv[1]+'/'+name).find("./string[@name='state']").text)
assert state('before.xml')==state('after_launch.xml')
print('PASS: previous ledger and settings untouched on first #131 launch')
PY
# UI test at normal density: tap text in actual UI hierarchy.
dump(){ adb shell uiautomator dump /sdcard/swing-window.xml >/dev/null; adb pull /sdcard/swing-window.xml "$work/$1.xml" >/dev/null; }
tap_text(){
  local coords
  coords="$(python3 - "$work/$1.xml" "$2" <<'PY'
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).iter('node'):
 if n.get('text')==sys.argv[2]:
  a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
  print((a+c)//2,(b+d)//2);break
else: raise SystemExit('label not found: '+sys.argv[2])
PY
)"
  adb shell input tap $coords
  sleep 1
}
dump home
tap_text home 시장
dump market_auto
python3 - "$work" <<'PY'
import xml.etree.ElementTree as E,sys
nodes=list(E.parse(sys.argv[1]+'/market_auto.xml').iter('node'))
assert any(n.get('text')=='●AUTO' for n in nodes)
manual=[n for n in nodes if n.get('text') in ('Manual Long','Manual Short')]
assert manual and all(n.get('enabled')=='false' for n in manual)
print('PASS: AUTO shown and manual entry buttons disabled')
PY
tap_text market_auto MANUAL
dump market_manual
adb shell "run-as $pkg cat shared_prefs/swing_blue_v09.xml" > "$work/after_mode.xml"
python3 - "$work" <<'PY'
import xml.etree.ElementTree as E,sys,json
def state(name):return json.loads(E.parse(sys.argv[1]+'/'+name).find("./string[@name='state']").text)
a=state('before.xml');b=state('after_mode.xml')
assert b.pop('tradeMode131')=='MANUAL'
assert a==b
print('PASS: MANUAL persisted without forced liquidation or deletion')
PY
adb shell screencap -p /sdcard/swing131.png
adb pull /sdcard/swing131.png "$work/market_manual.png"
