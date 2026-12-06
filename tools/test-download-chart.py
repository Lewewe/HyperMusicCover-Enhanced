import importlib.util
import unittest
from xml.etree import ElementTree

spec = importlib.util.spec_from_file_location("chart", __file__.replace("test-download-chart.py", "download-chart.py"))
chart = importlib.util.module_from_spec(spec)
spec.loader.exec_module(chart)


class DownloadChartTest(unittest.TestCase):
    def test_counts_apks_only(self):
        self.assertEqual(chart.apk_total([
            {"name": "app.apk", "download_count": 25},
            {"name": "app.APK", "download_count": 3},
            {"name": "SHA256SUMS", "download_count": 9},
            {"name": "app.apk.sha256", "download_count": 7},
        ]), 28)

    def test_chart_escapes_labels_and_handles_zero(self):
        svg = chart.render([("A & B", "repo", "#fff", 0)], "2026-12-06")
        ElementTree.fromstring(svg)
        self.assertIn("A &amp; B", svg)
        self.assertIn('width="0.00"', svg)
        self.assertIn("0 total", svg)


if __name__ == "__main__":
    unittest.main()
