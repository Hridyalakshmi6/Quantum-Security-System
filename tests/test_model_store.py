import sys
from pathlib import Path
import numpy as np
import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from authentication.model_store import train_and_save, load_bundle, score, safe_id
from authentication.preprocessing import load_cmu, feature_columns, make_split

DF = load_cmu()
COLS = feature_columns(DF)
SP = make_split(DF, sorted(DF["subject"].unique())[0])


def test_roundtrip_and_score(tmp_path):
    g = lambda k: (SP[k][COLS].to_numpy(), SP[k].label.to_numpy())
    train_and_save("u1", *g("train"), *g("val"), COLS, "test", model_dir=tmp_path)
    b = load_bundle("u1", model_dir=tmp_path)
    out = score(b, SP["test"][COLS].to_numpy()[0])
    assert 0.0 <= out["score"] <= 1.0 and isinstance(out["match"], bool)


def test_rejects_bad_ids_and_inputs(tmp_path):
    for bad in ("../x", "a/b", "", "x" * 65):
        with pytest.raises(ValueError):
            safe_id(bad)
    g = lambda k: (SP[k][COLS].to_numpy(), SP[k].label.to_numpy())
    train_and_save("u2", *g("train"), *g("val"), COLS, "test", model_dir=tmp_path)
    b = load_bundle("u2", model_dir=tmp_path)
    with pytest.raises(ValueError):
        score(b, [0.1] * 5)
    with pytest.raises(ValueError):
        score(b, [float("nan")] * 21)