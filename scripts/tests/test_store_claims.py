from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[2]
# Capabilities the app does not have. Android gives ordinary apps no way to establish them.
CLAIMS = re.compile(
    r"imsi|stingray|spyware|malware|stalk|jamm(?:er|ing)|interceptor|evil.twin|dns.?block|"
    r"(?:rogue|fake)[ _-](?:cell|tower|base|bts|transceiver)|"
    r"military|undetectable|100 ?%|unhackable|anti-?spy",
    re.IGNORECASE,
)
# Internal identifiers that never reach the screen or the store.
INTERNAL = re.compile(r"dnsSpywareC2Enabled|dnsMalwareEnabled|EVIL_TWIN_\w+|\w+_evil_twin_|The app has no DNS blocker")


class StoreClaimsTest(unittest.TestCase):
    def assert_no_claims(self, paths):
        paths = list(paths)
        self.assertTrue(paths)
        for path in paths:
            for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                with self.subTest(file=str(path.relative_to(ROOT)), line=number):
                    self.assertIsNone(CLAIMS.search(INTERNAL.sub("", line)), line.strip())

    def test_app_sources(self):
        source = ROOT / "app/src/main"
        self.assert_no_claims([*source.rglob("*.kt"), *source.glob("res/values/*.xml"), source / "AndroidManifest.xml"])

    def test_store_listing(self):
        self.assert_no_claims((ROOT / "release").glob("*/play/**/*.txt"))
