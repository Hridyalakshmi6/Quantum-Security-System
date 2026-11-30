import sys
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from authentication.preprocessing import (
    load_cmu, feature_columns, make_split, Preprocessor,
    TRAIN_SESSIONS, VAL_SESSIONS, TEST_SESSIONS,
)

df = load_cmu()
TARGET = sorted(df["subject"].unique())[0]
SP = make_split(df, TARGET)


def test_sessions_are_separated():
    assert set(SP["train"].sessionIndex) <= set(TRAIN_SESSIONS)
    assert set(SP["val"].sessionIndex) <= set(VAL_SESSIONS)
    assert set(SP["test"].sessionIndex) <= set(TEST_SESSIONS)


def test_impostor_subjects_are_disjoint():
    imp = {k: set(v[v.label == 0].subject) for k, v in SP.items()}
    assert not imp["train"] & imp["val"]
    assert not imp["train"] & imp["test"]
    assert not imp["val"] & imp["test"]
    assert all(TARGET not in s for s in imp.values())


def test_genuine_rows_belong_to_target():
    for part in SP.values():
        assert set(part[part.label == 1].subject) == {TARGET}


def test_train_is_balanced():
    assert SP["train"].label.mean() == 0.5


def test_preprocessor_fit_on_train_only():
    cols = feature_columns(df)
    pre = Preprocessor().fit(SP["train"][cols].to_numpy())
    z = pre.transform(SP["train"][cols].to_numpy())
    assert np.allclose(np.median(z, axis=0), 0, atol=0.5)
    assert np.isfinite(pre.transform(SP["test"][cols].to_numpy())).all()