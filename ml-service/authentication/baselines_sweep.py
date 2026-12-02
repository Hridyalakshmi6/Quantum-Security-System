"""Task 2.6a: classical baselines on 6 and 8 PCA components (VALIDATION only)."""
import itertools
import numpy as np
from sklearn.svm import SVC
from sklearn.ensemble import RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_curve, roc_auc_score
from preprocessing import load_cmu, feature_columns, make_split
from quantum_encoding_demo import build_encoder

COMPONENTS, N_USERS = (6, 8), 5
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
res = {}
for u in users:
    sp = make_split(df, u)
    tr, va = sp["train"][cols].to_numpy(), sp["val"][cols].to_numpy()
    ytr, yva = sp["train"].label.to_numpy(), sp["val"].label.to_numpy()
    for q in COMPONENTS:
        enc, _ = build_encoder(tr, n_components=q)
        Xtr, Xva = enc(tr), enc(va)
        for name, (make, grid) in GRIDS.items():
            for p in grid:
                s = score_of(make(p).fit(Xtr, ytr), Xva)
                res.setdefault((q, name, p), []).append((eer(yva, s), roc_auc_score(yva, s)))
    print("user", u, "done")

best = {}
for (q, name, p), v in res.items():
    e = np.mean([x[0] for x in v])
    if (q, name) not in best or e < best[(q, name)][0]:
        best[(q, name)] = (e, p, np.mean([x[1] for x in v]))
print("\nBest per (PCA components, model), VALIDATION, mean of 5 users")
for (q, name), (e, p, auc) in sorted(best.items()):
    print(f"{q}-PCA  {name:13} {str(p):14} | EER {e:.3f}  AUC {auc:.3f}")