from html.parser import HTMLParser
from pathlib import Path
import re
import unittest
from urllib.parse import urlsplit


SITE = Path(__file__).resolve().parents[2] / "site"


class References(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links = []
        self.ids = set()

    def handle_starttag(self, tag, attrs):
        for name, value in attrs:
            if name in ("src", "href"):
                self.links.append(value)
            if name == "id":
                self.ids.add(value)


class ProjectPageTest(unittest.TestCase):
    def test_page_links_resolve_under_the_project_subpath(self):
        for page in (SITE / "index.html", SITE / "legal/privacy.html"):
            refs = References()
            refs.feed(page.read_text(encoding="utf-8"))
            for link in refs.links:
                with self.subTest(page=page.name, link=link):
                    url = urlsplit(link)
                    self.assertNotIn(Path(url.path).suffix, {".apk", ".aab"})
                    if url.scheme:
                        self.assertIn(url.scheme, {"https", "mailto"})
                    elif url.path:
                        file = (page.parent / url.path).resolve()
                        self.assertTrue(file.is_relative_to(SITE) and file.is_file())
                    else:
                        self.assertIn(url.fragment, refs.ids)
        for asset in re.findall(r'url\("([^"]+)"\)', (SITE / "style.css").read_text()):
            self.assertTrue((SITE / asset).is_file())

    def test_shared_notice_and_public_assets(self):
        self.assertEqual({"privacy.html"}, {p.name for p in (SITE / "legal").iterdir()})
        notice = (SITE / "legal/privacy.html").read_text(encoding="utf-8")
        self.assertIn("<h1>Privacy policy</h1>", notice)
        self.assertIn("Storage and deletion", notice)
        for item in SITE.rglob("*"):
            self.assertFalse(item.is_symlink())
            if item.is_file():
                self.assertIn(item.suffix, {".html", ".css", ".md", ".png", ".webp", ".woff2", ".txt"})
