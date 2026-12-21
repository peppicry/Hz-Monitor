#!/usr/bin/env python3
"""Prepare a fresh CI emulator before installing the app; keep boot evidence.

Cold boot on a shared runner can leave a stale System UI startup ANR dialog.
Only that pre-install dialog may be acknowledged once with Wait. Test-time
ANRs and obstructed captures still fail validation. Never runs on a real phone.
"""
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET


def adb(*args):
    return subprocess.run(['adb', *args], check=True, capture_output=True,
                          text=True, timeout=35).stdout


reports = Path('app/build/reports/emulator-boot')
reports.mkdir(parents=True, exist_ok=True)
if adb('shell', 'getprop', 'ro.kernel.qemu').strip() != '1':
    raise SystemExit('Device preparation is restricted to a fresh CI emulator.')
if 'package:' in adb('shell', 'pm', 'list', 'packages', 'dev.rodrigo.hzmonitor'):
    raise SystemExit('Expected a fresh emulator before the app is installed.')

# sys.boot_completed precedes completion of first-boot services and shader work.
time.sleep(40)
for buffer in ('events', 'crash'):
    (reports / f'{buffer}.txt').write_text(adb('logcat', '-b', buffer, '-d'))
(reports / 'last-anr.txt').write_text(adb('shell', 'dumpsys', 'activity', 'lastanr'))


def window(name):
    adb('shell', 'uiautomator', 'dump', '/sdcard/hz-boot-window.xml')
    xml = adb('shell', 'cat', '/sdcard/hz-boot-window.xml')
    (reports / f'{name}.xml').write_text(xml)
    return ET.fromstring(xml)


root = window('before')
wait = next((n for n in root.iter('node')
             if n.get('resource-id') == 'android:id/aerr_wait'), None)
if wait is not None:
    if not any('System UI' in n.get('text', '') for n in root.iter('node')):
        raise SystemExit('Unexpected boot error dialog; see emulator-boot reports.')
    bounds = re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', wait.get('bounds', ''))
    if bounds is None:
        raise SystemExit('Cannot locate the System UI Wait button.')
    x1, y1, x2, y2 = map(int, bounds.groups())
    adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
    print('Acknowledged one System UI startup ANR before app installation; boot evidence retained.')
    time.sleep(8)

root = window('ready')
if any(n.get('resource-id', '').startswith('android:id/aerr_') for n in root.iter('node')):
    raise SystemExit('Emulator still has an error dialog; tests were not started.')

# The saved files retain startup events; the following buffers cover the test period.
for buffer in ('events', 'crash'):
    adb('logcat', '-b', buffer, '-c')
print('Emulator ready for app installation and unobstructed UI tests.')
