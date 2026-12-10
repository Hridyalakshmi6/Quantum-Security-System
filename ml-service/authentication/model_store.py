"""Task 2.7a: train, save, load and score a per-user authenticator (Random Forest, 21 features)."""
import datetime
import json
import re
import sys
from pathlib import Path

import joblib
import numpy as np
import sklearn
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import roc_curve

from authentication.preprocessing import (
    Preprocessor, ROOT, load_cmu, feature_columns, make_split)

MODEL_DIR = ROOT / "models" / "authentication" / "v1"
# Real enrolments (Task 2.9) live in v2 so the CMU stand-in models in v1 are kept for the demo.
ENROLLED_DIR = ROOT / "models" / "authentication" / "v2"
ID_RE = re.compile(r"^[A-Za-z0-9_-]{1,64}$")


def safe_id(user_id: str) -> str:
    # Blocks path traversal such as "../../x": ids become folder names.
    if not ID_RE.fullmatch(user_id):
        raise ValueError("invalid user id")
    return user_id


def eer_threshold(y, s) -> float:
    fpr, tpr, thr = roc_curve(y, s)
    return float(thr[int(np.argmin(np.abs((1 - tpr) - fpr)))])


def train_and_save(user_id, Xtr, ytr, Xva, yva, feature_names, source, model_dir=MODEL_DIR,
                   extra=None):
    safe_id(user_id)
    pre = Preprocessor().fit(Xtr)
    clf = RandomForestClassifier(n_estimators=200, max_depth=None,
                                 random_state=0, n_jobs=1).fit(pre.transform(Xtr), ytr)
    thr = eer_threshold(yva, clf.predict_proba(pre.transform(Xva))[:, 1])
    folder = model_dir / user_id
    folder.mkdir(parents=True, exist_ok=True)
    joblib.dump({"pre": pre, "clf": clf}, folder / "model.joblib")
    meta = {
        "user_id": user_id, "model": "RandomForest(200 trees) on 21 features",
        "feature_names": list(feature_names), "threshold": thr,
        "n_train": int(len(ytr)), "n_val": int(len(yva)), "data_source": source,
        "trained_at": datetime.datetime.now(datetime.UTC).isoformat(),
        "versions": {"python": sys.version.split()[0], "scikit-learn": sklearn.__version__,
                     "numpy": np.__version__},
    }
    if extra:
        meta.update(extra)
    (folder / "metadata.json").write_text(json.dumps(meta, indent=2))
    return meta


def model_folder(user_id, model_dir=None):
    """Real enrolment (v2) takes precedence over the CMU stand-in (v1) when no dir is given."""
    if model_dir is not None:
        return Path(model_dir) / safe_id(user_id)
    enrolled = ENROLLED_DIR / safe_id(user_id)
    return enrolled if enrolled.exists() else MODEL_DIR / safe_id(user_id)


def load_bundle(user_id, model_dir=None):
    folder = model_folder(user_id, model_dir)
    bundle = joblib.load(folder / "model.joblib")
    bundle["meta"] = json.loads((folder / "metadata.json").read_text())
    return bundle


def score(bundle, features) -> dict:
    x = np.asarray(features, dtype=float).reshape(1, -1)
    n = len(bundle["meta"]["feature_names"])
    if x.shape[1] != n or not np.isfinite(x).all():
        raise ValueError(f"expected {n} finite features")
    s = float(bundle["clf"].predict_proba(bundle["pre"].transform(x))[0, 1])
    thr = bundle["meta"]["threshold"]
    return {"score": s, "threshold": thr, "match": s >= thr}


if __name__ == "__main__":
    # Demo only: trains CMU subject given on the command line as a stand-in user.
    uid = sys.argv[1]
    df = load_cmu()
    cols = feature_columns(df)
    sp = make_split(df, uid)
    m = train_and_save(uid, sp["train"][cols].to_numpy(), sp["train"].label.to_numpy(),
                       sp["val"][cols].to_numpy(), sp["val"].label.to_numpy(),
                       cols, source="CMU benchmark (demo user, NOT a real enrolment)")
    print("saved model for", uid, "| threshold", round(m["threshold"], 3))