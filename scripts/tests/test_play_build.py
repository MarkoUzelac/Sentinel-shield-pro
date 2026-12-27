from io import BytesIO
import os
from pathlib import Path
import runpy
import subprocess
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
from zipfile import ZipFile


SCRIPTS = Path(__file__).resolve().parents[1]
verify = runpy.run_path(str(SCRIPTS / "verify-play-build.py"))
android = verify["ANDROID"]


class PlayBuildTest(unittest.TestCase):
    def setUp(self):
        self.manifest = ET.fromstring("""
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="com.uzylabs.sentinelshield.prosec" android:versionName="1.0.6" android:versionCode="10006">
                <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="36" />
                <application android:allowBackup="false" android:usesCleartextTraffic="false">
                    <service android:name="com.wireguard.android.backend.GoBackend$VpnService"
                        android:permission="android.permission.BIND_VPN_SERVICE" android:exported="false" />
                </application>
            </manifest>""")

    def check(self):
        return verify["check_manifest"](self.manifest, "1.0.6", "10006")

    def test_release_identity(self):
        self.assertEqual([], self.check())
        self.manifest.set(android + "versionCode", "1006")
        with self.assertRaisesRegex(SystemExit, "identity"):
            self.check()

    def test_apk_and_aab_must_come_from_the_same_revision(self):
        def archive(prefix, revision):
            stream = BytesIO()
            with ZipFile(stream, "w") as package:
                package.writestr(prefix + "META-INF/version-control-info.textproto", f'revision: "{revision}"')
            return stream

        revision = "a" * 40
        apk = archive("", revision)
        self.assertEqual(revision, verify["source_revision"](apk, archive("base/root/", revision)))
        with self.assertRaisesRegex(SystemExit, "revisions differ"):
            verify["source_revision"](apk, archive("base/root/", "b" * 40))

    def test_reject_debug_and_unsafe_application_defaults(self):
        for name in ("debuggable", "allowBackup", "usesCleartextTraffic"):
            with self.subTest(name=name):
                app = self.manifest.find("application")
                app.set(android + name, "true")
                with self.assertRaises(SystemExit):
                    self.check()
                app.set(android + name, "false")

    def test_require_vpn_permission(self):
        self.manifest.find("application/service").attrib.pop(android + "permission")
        with self.assertRaisesRegex(SystemExit, "VPN service"):
            self.check()

    def test_missing_pin_stops_signed_verification(self):
        with patch.dict(os.environ, {"EXPECTED_CERT_SHA256": ""}):
            with self.assertRaisesRegex(SystemExit, "EXPECTED_CERT_SHA256"):
                verify["check_signing"]("candidate.apk", "candidate.aab", Path("."), True)

    def test_legacy_publication_paths_cannot_distribute_paid_binaries(self):
        for action in ("deploy", "all"):
            result = subprocess.run(
                ["bash", SCRIPTS / "runner/sentinel-ci.sh", action, "1.0.6"],
                capture_output=True, text=True, cwd=SCRIPTS.parent, env={"PATH": os.environ["PATH"]},
            )
            self.assertNotEqual(0, result.returncode)
            self.assertIn("Direct binary publication is disabled", result.stderr)
