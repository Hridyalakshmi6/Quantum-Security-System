"""Task 5.2: host intrusion detection models on SYNTHETIC data.
Results measure recovery of the generator's rules, not real-world detection."""
import datetime
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import joblib
import numpy as np
import sklearn
from sklearn.ensemble import IsolationForest, RandomForestClassifier
from sklearn.metrics import roc_auc_score

from host_detection.event_generator import ATTACKS, FEATURES, ROOT, generate

MODEL_DIR = ROOT / "models" / "host" / "v1"
RESULTS = ROOT / "documentation" / "research" / "host_synthetic_results.json"
TARGET_FAR = 0.01


def split_by_user(df, n_train=40, n_val=10):
    """Disjoint user groups: the test users' baselines are never seen in training."""
    users = sorted(df["user_id"].unique())
    groups = {"train": users[:n_train],
              "val": users[n_train:n_train + n_val],
              "test": users[n_train + n_val:]}
    return {k: df[df["user_id"].isin(v)].reset_index(drop=True) for k, v in groups.items()}


def fit_models(train):
    X = train[FEATURES].to_numpy(float)
    y = train["label"].to_numpy()
    rf = RandomForestClassifier(n_estimators=200, min_samples_leaf=3, class_weight="balanced",
                                random_state=0, n_jobs=1).fit(X, y)
    iso = IsolationForest(n_estimators=200, random_state=0).fit(X[y == 0])   # benign only
    return rf, iso


def scores(rf, iso, X):
    """Higher = more suspicious, for both models."""
    return {"RandomForest": rf.predict_proba(X)[:, 1],
            "IsolationForest": -iso.score_samples(X)}


def pick_threshold(benign_scores, far=TARGET_FAR):
    return float(np.quantile(benign_scores, 1 - far))


def evaluate(score, thr, test):
    y = test["label"].to_numpy()
    flag = score > thr
    tp = int((flag & (y == 1)).sum())
    fn = int((~flag & (y == 1)).sum())
    fp = int((flag & (y == 0)).sum())
    tn = int((~flag & (y == 0)).sum())
    precision = tp / (tp + fp) if tp + fp else 0.0
    recall = tp / (tp + fn)
    out = {"auc": float(roc_auc_score(y, score)), "false_alarm_rate": fp / (fp + tn),
           "recall": recall, "precision": precision,
           "f1": 2 * precision * recall / (precision + recall) if precision + recall else 0.0,
           "tp": tp, "fn": fn, "fp": fp, "tn": tn}
    benign = (test["attack_type"] == "none").to_numpy()
    per = {}
    for kind in ATTACKS:
        m = (test["attack_type"] == kind).to_numpy()
        labels = np.r_[np.zeros(int(benign.sum())), np.ones(int(m.sum()))]
        per[kind] = {"n": int(m.sum()), "recall": float(flag[m].mean()),
                     "auc": float(roc_auc_score(labels, np.r_[score[benign], score[m]]))}
    out["per_attack"] = per
    return out


if __name__ == "__main__":
    df = generate(seed=0)
    sp = split_by_user(df)
    for k, v in sp.items():
        print(f"{k:5s} rows={len(v):5d} users={v.user_id.nunique():2d} attacks={int(v.label.sum())}")

    rf, iso = fit_models(sp["train"])
    Xva, Xte = (sp[k][FEATURES].to_numpy(float) for k in ("val", "test"))
    val_s, te_s = scores(rf, iso, Xva), scores(rf, iso, Xte)
    benign_val = (sp["val"]["label"] == 0).to_numpy()

    thresholds, results = {}, {}
    for name in val_s:
        thresholds[name] = pick_threshold(val_s[name][benign_val])
        results[name] = evaluate(te_s[name], thresholds[name], sp["test"])

    print(f"\nSYNTHETIC DEMO RESULTS (test users only; threshold = {TARGET_FAR:.0%} false alarms on validation)")
    for name, r in results.items():
        print(f"\n{name}: AUC {r['auc']:.3f} | false alarms {r['false_alarm_rate']:.3f} | "
              f"recall {r['recall']:.3f} | precision {r['precision']:.3f} | F1 {r['f1']:.3f}")
        print(f"  confusion: TP {r['tp']}  FN {r['fn']}  FP {r['fp']}  TN {r['tn']}")
        for kind, p in r["per_attack"].items():
            print(f"  {kind:20s} n={p['n']:3d}  recall {p['recall']:.3f}  AUC {p['auc']:.3f}")
    print("\nRandom Forest feature importance:",
          dict(zip(FEATURES, np.round(rf.feature_importances_, 3))))

    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    joblib.dump({"clf": rf, "features": FEATURES, "threshold": thresholds["RandomForest"]},
                MODEL_DIR / "random_forest.joblib")
    joblib.dump({"clf": iso, "features": FEATURES, "threshold": thresholds["IsolationForest"],
                 "score": "-score_samples (higher = more anomalous)"},
                MODEL_DIR / "isolation_forest.joblib")
    meta = {"data_source": "SYNTHETIC (host_detection/event_generator.py, seed=0)",
            "features": FEATURES, "thresholds": thresholds, "target_false_alarm_rate": TARGET_FAR,
            "trained_at": datetime.datetime.now(datetime.UTC).isoformat(),
            "versions": {"python": sys.version.split()[0], "scikit-learn": sklearn.__version__,
                         "numpy": np.__version__}}
    (MODEL_DIR / "metadata.json").write_text(json.dumps(meta, indent=2))
    RESULTS.parent.mkdir(parents=True, exist_ok=True)
    RESULTS.write_text(json.dumps({"synthetic_demo": True, "protocol":
                                   "train users 0-39, validation 40-49, test 50-59; fixed hyperparameters",
                                   "results": results}, indent=2))
    print("\nsaved:", MODEL_DIR, "and", RESULTS)
