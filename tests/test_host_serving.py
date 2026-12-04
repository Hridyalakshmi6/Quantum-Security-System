import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from host_detection.event_generator import generate, FEATURES
from host_detection.train_host import split_by_user, fit_models
from host_detection.serving import host_score

BENIGN = dict(failed_logins=0, denied_file_access=0, restricted_resource_hits=0, process_launches=6,
              suspicious_processes=0, config_change_attempts=0, off_hours=0, distinct_resources=9)


def _bundle():
    df = generate(seed=0, n_benign=2000, n_per_attack=100)
    rf, _ = fit_models(split_by_user(df)["train"])
    return {"clf": rf, "features": FEATURES, "threshold": 0.5}


def test_benign_window_is_not_flagged_and_brute_force_is():
    b = _bundle()
    assert not host_score(BENIGN, b)["flagged"]
    assert host_score({**BENIGN, "failed_logins": 12}, b)["flagged"]


def test_missing_feature_is_rejected():
    b = _bundle()
    bad = {k: v for k, v in BENIGN.items() if k != "off_hours"}
    with pytest.raises(ValueError):
        host_score(bad, b)
