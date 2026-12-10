import sys
from pathlib import Path

import numpy as np
import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from authentication.enrolment_train import (MIN_GENUINE_SAMPLES, WINDOW,
                                            train_from_samples)
from authentication.model_store import load_bundle, score


def _windows(n, mean, seed):
    rng = np.random.default_rng(seed)
    return rng.normal(loc=mean, scale=0.01, size=(n, WINDOW)).tolist()


def test_trains_from_real_samples_and_separates_user(tmp_path):
    genuine = _windows(MIN_GENUINE_SAMPLES + 20, mean=0.10, seed=1)
    impostors = _windows(120, mean=0.30, seed=2)   # a different rhythm
    meta = train_from_samples("real1", genuine, impostors, model_dir=tmp_path)

    assert meta["n_genuine"] == len(genuine)
    assert meta["n_impostor"] == len(impostors)
    assert "browser enrolment" in meta["data_source"]
    assert "no CMU data" in meta["data_source"]

    bundle = load_bundle("real1", model_dir=tmp_path)
    own = score(bundle, _windows(1, mean=0.10, seed=3)[0])
    other = score(bundle, _windows(1, mean=0.30, seed=4)[0])
    assert own["score"] > other["score"]
    assert own["match"] is True and other["match"] is False


def test_refuses_bad_or_insufficient_samples(tmp_path):
    good = _windows(MIN_GENUINE_SAMPLES, mean=0.10, seed=5)
    impostors = _windows(90, mean=0.30, seed=6)

    with pytest.raises(ValueError):
        train_from_samples("real2", good[:-1], impostors, model_dir=tmp_path)   # too few
    with pytest.raises(ValueError):
        train_from_samples("real2", [[0.1] * 5] * len(good), impostors, model_dir=tmp_path)
    with pytest.raises(ValueError):
        bad = [g[:] for g in good]
        bad[0][0] = float("nan")
        train_from_samples("real2", bad, impostors, model_dir=tmp_path)
    with pytest.raises(ValueError):
        train_from_samples("real2", good, [], model_dir=tmp_path)
