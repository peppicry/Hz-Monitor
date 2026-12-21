#!/usr/bin/env python3
"""Sign a release APK with the user's dedicated key, then verify its certificate.

Required environment: HZ_KEYSTORE_PATH, HZ_KEY_ALIAS, HZ_STORE_PASSWORD,
HZ_KEY_PASSWORD. Use apksigner from PATH, or set HZ_APKSIGNER_JAR.
Passwords are passed as environment references and are never printed.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory

EXPECTED_CERT = '36a12db0f9b51603968cfdf76c238f08c2a0f32837cb5d9d829ea079718c50e1'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('input_apk', type=Path)
    parser.add_argument('output_apk', type=Path)
    args = parser.parse_args()
    for name in ('HZ_KEYSTORE_PATH', 'HZ_KEY_ALIAS', 'HZ_STORE_PASSWORD', 'HZ_KEY_PASSWORD'):
        if not os.environ.get(name):
            raise SystemExit(f'Missing required environment variable: {name}')
    if args.input_apk.resolve() == args.output_apk.resolve():
        raise SystemExit('Use a separate output file.')
    if args.output_apk.exists():
        raise SystemExit('The output APK already exists. Choose a different path.')
    tool = ['java', '-jar', os.environ['HZ_APKSIGNER_JAR']] if os.environ.get('HZ_APKSIGNER_JAR') else ['apksigner']
    args.output_apk.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix='.hz-sign-', dir=args.output_apk.parent) as directory:
        candidate = Path(directory) / args.output_apk.name
        signed = subprocess.run(tool + ['sign', '--ks', os.environ['HZ_KEYSTORE_PATH'],
                                 '--ks-key-alias', os.environ['HZ_KEY_ALIAS'],
                                 '--ks-pass', 'env:HZ_STORE_PASSWORD', '--key-pass', 'env:HZ_KEY_PASSWORD',
                                 '--v4-signing-enabled', 'false', '--out', str(candidate), str(args.input_apk)],
                                text=True, capture_output=True)
        if signed.returncode != 0:
            raise SystemExit('APK signing failed. Verify the configured keystore and credentials.')
        result = subprocess.run(tool + ['verify', '--verbose', '--print-certs', str(candidate)],
                                text=True, capture_output=True)
        if result.returncode != 0:
            raise SystemExit('APK signature verification failed.')
        fingerprints = re.findall(r'Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)', result.stdout)
        if [value.lower() for value in fingerprints] != [EXPECTED_CERT]:
            raise SystemExit('Certificate mismatch.')
        digest = hashlib.sha256(candidate.read_bytes()).hexdigest()
        try:
            # Publish without replacing an output created during signing.
            if os.name == 'nt':
                candidate.rename(args.output_apk)
            else:
                os.link(candidate, args.output_apk)
        except FileExistsError:
            raise SystemExit('The output APK already exists. Choose a different path.') from None
    print(f'Verified dedicated signing certificate: {EXPECTED_CERT}')
    print(f'APK SHA-256: {digest}')


if __name__ == '__main__':
    main()
