import json
from pathlib import Path
from struct import unpack
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[2]
VERSION = json.loads((ROOT / "metadata.json").read_text())["version"]
PLAY = ROOT / "release" / VERSION / "play"


class PlayListingTest(unittest.TestCase):
    def test_localized_listing_and_changelog_lengths(self):
        self.assertIn(f"sentinelVersion={VERSION}", (ROOT / "gradle.properties").read_text().splitlines())
        code = subprocess.check_output(
            ["bash", ROOT / "scripts/android-version-code.sh", VERSION], text=True
        ).strip()
        limits = {"title.txt": 30, "short_description.txt": 80,
                  "full_description.txt": 4000, f"changelogs/{code}.txt": 500}
        for locale in ("en-US", "hr"):
            for name, limit in limits.items():
                with self.subTest(locale=locale, file=name):
                    text = (PLAY / locale / name).read_text(encoding="utf-8").strip()
                    self.assertTrue(text)
                    self.assertLessEqual(len(text), limit)

    def test_store_graphics(self):
        def png_header(path):
            with path.open("rb") as image:
                self.assertEqual(image.read(8), b"\x89PNG\r\n\x1a\n")
                image.seek(16)
                return unpack(">IIBB", image.read(10))

        images = PLAY / "en-US/images"
        self.assertEqual((512, 512, 8, 6), png_header(images / "icon.png"))
        self.assertLessEqual((images / "icon.png").stat().st_size, 1024 * 1024)
        self.assertEqual((1024, 500, 8, 2), png_header(images / "featureGraphic.png"))
        shots = list((images / "phoneScreenshots").glob("*.png"))
        self.assertIn(len(shots), range(2, 9))
        for path in shots:
            w, h, depth, color = png_header(path)
            self.assertEqual((depth, color), (8, 2))
            self.assertTrue(320 <= min(w, h) <= max(w, h) <= 3840)
            self.assertLessEqual(max(w, h), 2.3 * min(w, h))
            self.assertLessEqual(path.stat().st_size, 8 * 1024 * 1024)
