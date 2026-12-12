#!/usr/bin/env python3
"""G174: deny camera and microphone permissions/features in a merged Android manifest."""
import argparse
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ANDROID_NAME = '{http://schemas.android.com/apk/res/android}name'
PERMISSIONS = {'android.permission.CAMERA', 'android.permission.RECORD_AUDIO'}


def violations(root):
    if root.tag != 'manifest':
        raise ValueError('expected a manifest root element')
    bad = []
    for node in root:
        name = node.get(ANDROID_NAME, '')
        permission = node.tag == 'uses-permission' or node.tag.startswith('uses-permission-sdk-')
        feature = node.tag == 'uses-feature' and (
            name == 'android.hardware.microphone' or name.startswith('android.hardware.camera'))
        if (permission and name in PERMISSIONS) or feature:
            bad.append((node.tag, name))
    return bad


def selftest():
    def parse(element):
        return ET.fromstring('<manifest xmlns:android="http://schemas.android.com/apk/res/android">'
                             + element + '</manifest>')
    cases = [('', []), ('<uses-permission android:name="android.permission.CAMERA"/>',
                         [('uses-permission', 'android.permission.CAMERA')]),
             ('<uses-permission-sdk-23 android:name="android.permission.RECORD_AUDIO"/>',
              [('uses-permission-sdk-23', 'android.permission.RECORD_AUDIO')]),
             ('<uses-feature android:name="android.hardware.camera.front"/>'
              '<uses-feature android:name="android.hardware.microphone"/>',
              [('uses-feature', 'android.hardware.camera.front'), ('uses-feature', 'android.hardware.microphone')])]
    for element, expected in cases:
        assert violations(parse(element)) == expected
        print('G174 selftest: %s -> %s' % (expected or 'clean', 'FAIL as expected' if expected else 'PASS'))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifests', nargs='*', type=Path)
    parser.add_argument('--selftest', action='store_true')
    opts = parser.parse_args()
    if opts.selftest:
        selftest()
    if not opts.manifests:
        return 0 if opts.selftest else parser.error('at least one merged manifest is required')
    failed = False
    for path in opts.manifests:
        try:
            bad = violations(ET.parse(path).getroot())
        except (OSError, ValueError, ET.ParseError) as exc:
            failed = True
            print(f'G174 FAIL {path}: {exc}')
            continue
        failed = failed or bool(bad)
        print(f'G174 {"FAIL" if bad else "PASS"} {path}: blocked declarations={len(bad)} {bad}')
    return int(failed)


if __name__ == '__main__':
    sys.exit(main())
