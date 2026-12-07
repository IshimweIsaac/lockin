#!/bin/bash
# Small UI driver for testing Lock In on an EMULATOR (adb -s emulator-5560). Not for real phones.
#   tools/ui.sh texts | tap "Button text" [wait] | top | shot file.png
E="adb -s ${LOCKIN_DEVICE:-emulator-5560}"
dump() { $E shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; $E shell cat /sdcard/ui.xml; }
tap() {
  local xml; xml=$(dump)
  local b; b=$(python3 -I -c '
import sys,re,html
xml=sys.stdin.read(); want=sys.argv[1]
for n in re.findall(r"<node [^>]*>", xml):
    t=html.unescape((re.search(r" text=\"([^\"]*)\"",n) or [None,""])[1])
    d=html.unescape((re.search(r" content-desc=\"([^\"]*)\"",n) or [None,""])[1])
    if t==want or d==want or (want.endswith("*") and t.startswith(want[:-1])):
        x1,y1,x2,y2=map(int,re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"",n).groups())
        print((x1+x2)//2,(y1+y2)//2); break
' "$1" <<<"$xml")
  if [ -z "$b" ]; then echo "NOT FOUND: $1"; return 1; fi
  $E shell input tap $b; sleep "${2:-3}"
}
texts() { dump | python3 -I -c '
import sys,re,html
for t in re.findall(r" text=\"([^\"]+)\"", sys.stdin.read()): print(html.unescape(t))'; }
top() { $E shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | sed "s/.*{//; s/}.*//" | awk '{print $3}'; }
shot() { $E exec-out screencap -p > "$1"; }
"$@"
