import sys
from pathlib import Path

import numpy as np
from sklearn.metrics import roc_auc_score

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from host_detection.event_generator import generate, FEATURES
from host_detection.train_host import split_by_user, fit_models, scores, pick_threshold

DF = generate(seed=0)
SP = split_by_user(DF)


def test_user_split_is_disjoint_and_complete():
    users = [set(SP[k].user_id) for k in ("train", "val", "test")]
    assert not (users[0] & users[1]) and not (users[0] & users[2]) and not (users[1] & users[2])
    assert sum(len(SP[k]) for k in SP) == len(DF)


def test_models_beat_chance_on_unseen_users():
    rf, iso = fit_models(SP["train"])
    X, y = SP["test"][FEATURES].to_numpy(float), SP["test"].label.to_numpy()
    for name, s in scores(rf, iso, X).items():
        assert roc_auc_score(y, s) > 0.7, name   # sanity floor only, not a result


def test_threshold_targets_false_alarm_rate():
    benign = np.random.default_rng(0).normal(size=5000)
    thr = pick_threshold(benign, 0.01)
    assert (benign > thr).mean() <= 0.0101
