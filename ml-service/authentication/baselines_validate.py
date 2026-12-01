"""Task 2.5: classical baselines on VALIDATION, same splits as QSVC."""
import itertools
import time
import numpy as np
from sklearn.svm import SVC
from sklearn.ensemble import RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_curve, roc_auc_score

from preprocessing import load_cmu, feature_columns, make_split, Preprocessor
from quantum_encoding_demo import build_encoder

N_USERS = 5
GRIDS = {
    "SVM-RBF": (lambda p: SVC(kernel="rbf", C=p[0], gamma=p[1]),
                list(itertools.product((0.1, 1, 10), ("scale", 0.1, 1.0)))),
    "RandomForest": (lambda p: RandomForestClassifier(
        n_estimators=p[0], max_depth=p[1], random_state=0, n_jobs=1),
        list(itertools.product((100, 200), (4, 8, None)))),
    "LogReg": (lambda p: LogisticRegression(C=p[0], max_iter=2000),
               [(0.1,), (1.0,), (10.0,)]),
}


def score_of(m, X):
    return m.decision_function(X) if hasattr(m, "decision_function") else m.predict_proba(X)[:, 1]


def eer(y, s):
    fpr, tpr, _ = roc_curve(y, s)
    fnr = 1 - tpr
    i = np.argmin(np.abs(fnr - fpr))
    return float((fpr[i] + fnr[i]) / 2)


df = load_cmu()
cols = feature_columns(df)
users = sorted(df["subject"].unique())[:N_USERS]
res = {}   # (featureset, model, params) -> list of (eer, auc, acc)

t0 = time.time()
for u in users:
    sp = make_split(df, u)
    tr_raw, va_raw = sp["train"][cols].to_numpy(), sp["val"][cols].to_numpy()
    ytr, yva = sp["train"].label.to_numpy(), sp["val"].label.to_numpy()

    encode, _ = build_encoder(tr_raw)
    pre = Preprocessor().fit(tr_raw)
    sets = {
        "A:4-PCA": (encode(tr_raw), encode(va_raw)),
        "B:21-feat": (pre.transform(tr_raw), pre.transform(va_raw)),
    }
    for fs, (Xtr, Xva) in sets.items():
        for name, (make, grid) in GRIDS.items():
            for p in grid:
                m = make(p).fit(Xtr, ytr)
                s = score_of(m, Xva)
                res.setdefault((fs, name, p), []).append(
                    (eer(yva, s), roc_auc_score(yva, s), float((m.predict(Xva) == yva).mean())))
    print(f"user {u} done ({time.time() - t0:.0f}s)")

print("\nBest config per (feature set, model) on VALIDATION, mean over users")
print(f"{'features':10} {'model':13} {'params':18} |  EER    AUC    acc")
best = {}
for (fs, name, p), v in res.items():
    e = np.mean([x[0] for x in v])
    if (fs, name) not in best or e < best[(fs, name)][0]:
        best[(fs, name)] = (e, p, np.mean(v, axis=0))
for (fs, name), (e, p, m) in sorted(best.items()):
    print(f"{fs:10} {name:13} {str(p):18} | {m[0]:.3f}  {m[1]:.3f}  {m[2]:.3f}")
print(f"{'A:4-PCA':10} {'QSVC (ref)':13} {'a=1,r=2,C=10':18} | 0.164  0.889  0.826")