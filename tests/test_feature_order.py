import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from authentication.preprocessing import load_cmu, feature_columns


def test_browser_feature_order_matches_model():
    js = (ROOT / "frontend" / "src" / "typing" / "keystrokeCapture.js").read_text()
    block = re.search(r"FEATURE_NAMES\s*=\s*\[(.*?)\]", js, re.S).group(1)
    assert re.findall(r"'([^']+)'", block) == feature_columns(load_cmu())
