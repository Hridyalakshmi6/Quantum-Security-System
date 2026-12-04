"""Task 5.3: load and score the host model (trained on SYNTHETIC data)."""
import joblib

from host_detection.event_generator import ROOT

MODEL_PATH = ROOT / "models" / "host" / "v1" / "random_forest.joblib"
_cache = {}


def load(path=MODEL_PATH):
    if "bundle" not in _cache:
        _cache["bundle"] = joblib.load(path)
    return _cache["bundle"]


def host_score(values: dict, bundle=None) -> dict:
    b = bundle or load()
    missing = [f for f in b["features"] if f not in values]
    if missing:
        raise ValueError("missing features: " + ", ".join(missing))
    x = [[float(values[f]) for f in b["features"]]]
    s = float(b["clf"].predict_proba(x)[0, 1])
    return {"score": s, "threshold": b["threshold"], "flagged": s > b["threshold"],
            "model": "RandomForest", "trained_on": "synthetic"}
