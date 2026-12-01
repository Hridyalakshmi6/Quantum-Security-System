"""Task 2.6b: FROZEN final evaluation on the held-out TEST set (sessions 7-8).
Configs were chosen on validation (tasks 2.4b-2.6a). Do not re-tune after running this."""
import json
import time
import numpy as np
import pandas as pd
from scipy.stats import wilcoxon
from sklearn.svm import SVC
from sklearn.ensemble import RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_curve, roc_auc_score

from preprocessing import load_cmu, feature_columns, make_split, Preprocessor, ROOT
from quantum_encoding_demo import build_encoder
from qkernel import ExactZZKernel

N_TUNING_USERS, N_USERS = 5, 20   # evaluate users 6..25; users 1..5 were used for tuning

FROZEN = {
    4:  {"QSVC": dict(alpha=1.0, C=10.0), "SVM-RBF": dict(C=1, gamma=0.1),
         "RandomForest": dict(n_estimators=100, max_depth=8), "LogReg": dict(C=0.1)},
    6:  {"QSVC": dict(alpha=0.5, C=1.0), "SVM-RBF": dict(C=10, gamma=0.1),
         "RandomForest": dict(n_estimators=200, max_depth=None), "LogReg": dict(C=10.0)},
    8:  {"QSVC": dict(alpha=0.1, C=1.0), "SVM-RBF": dict(C=1, gamma=0.1),
         "RandomForest": dict(n_estimators=200, max_depth=8), "LogReg": dict(C=1.0)},
    21: {"SVM-RBF": dict(C=10, gamma="scale"),
         "RandomForest": dict(n_estimators=200, max_depth=None), "LogReg": dict(C=10.0)},
}
REPS = 2


def make_classical(name, p):
    if name == "SVM-RBF":
        return SVC(kernel="rbf", **p)
    if name == "RandomForest":
        return RandomForestClassifier(random_state=0, n_jobs=1, **p)
    return LogisticRegression(max_iter=2000, **p)


def score_of(m, X):
    return m.decision_function(X) if hasattr(m, "decision_function") else m.predict_proba(X)[:, 1]


def eer_and_threshold(y, s):
    fpr, tpr, thr = roc_curve(y, s)
    i = int(np.argmin(np.abs((1 - tpr) - fpr)))
    return float((fpr[i] + (1 - tpr[i])) / 2), float(thr[i])


def run_classical(name, p, Xtr, ytr, Xva, Xte):
    t = time.perf_counter()
    m = make_classical(name, p).fit(Xtr, ytr)
    t_train = time.perf_counter() - t
    s_va = score_of(m, Xva)
    t = time.perf_counter()
    s_te = score_of(m, Xte)
    return s_va, s_te, t_train, (time.perf_counter() - t) / len(Xte)


def run_qsvc(q, p, Xtr, ytr, Xva, Xte):
    k = ExactZZKernel(n_qubits=q, reps=REPS, alpha=p["alpha"])
    t = time.perf_counter()
    Str = k.states(Xtr)                      # training includes simulating train states
    m = SVC(kernel="precomputed", C=p["C"]).fit(k.gram(Str, Str), ytr)
    t_train = time.perf_counter() - t
    s_va = m.decision_function(k.gram(k.states(Xva), Str))
    t = time.perf_counter()
    s_te = m.decision_function(k.gram(k.states(Xte), Str))
    return s_va, s_te, t_train, (time.perf_counter() - t) / len(Xte)


df = load_cmu()
cols = feature_columns(df)
users = sorted(df["subject"].unique())[N_TUNING_USERS:N_TUNING_USERS + N_USERS]
rows = []
t0 = time.time()

for u in users:
    sp = make_split(df, u)
    tr, va, te = (sp[k][cols].to_numpy() for k in ("train", "val", "test"))
    ytr, yva, yte = (sp[k].label.to_numpy() for k in ("train", "val", "test"))
    pre = Preprocessor().fit(tr)

    for n_feat, models in FROZEN.items():
        if n_feat == 21:
            Xtr, Xva, Xte = pre.transform(tr), pre.transform(va), pre.transform(te)
        else:
            enc, _ = build_encoder(tr, n_components=n_feat)
            Xtr, Xva, Xte = enc(tr), enc(va), enc(te)
        for name, p in models.items():
            if name == "QSVC":
                s_va, s_te, t_train, t_inf = run_qsvc(n_feat, p, Xtr, ytr, Xva, Xte)
            else:
                s_va, s_te, t_train, t_inf = run_classical(name, p, Xtr, ytr, Xva, Xte)
            _, thr = eer_and_threshold(yva, s_va)            # threshold from VALIDATION only
            pred = (s_te >= thr).astype(int)
            tp = int(((pred == 1) & (yte == 1)).sum()); fn = int(((pred == 0) & (yte == 1)).sum())
            fp = int(((pred == 1) & (yte == 0)).sum()); tn = int(((pred == 0) & (yte == 0)).sum())
            rows.append(dict(user=u, features=f"{n_feat}-PCA" if n_feat != 21 else "21-feat",
                             model=name, n_feat=n_feat,
                             test_eer=eer_and_threshold(yte, s_te)[0],
                             auc=float(roc_auc_score(yte, s_te)),
                             far=fp / (fp + tn), frr=fn / (fn + tp),
                             tp=tp, fn=fn, fp=fp, tn=tn,
                             train_s=t_train, infer_ms=t_inf * 1000))
    print(f"user {u} done ({time.time() - t0:.0f}s)", flush=True)

res = pd.DataFrame(rows)
out_dir = ROOT / "documentation" / "research"
out_dir.mkdir(parents=True, exist_ok=True)
res.to_csv(out_dir / "auth_test_results.csv", index=False)
(out_dir / "auth_frozen_configs.json").write_text(json.dumps(
    {"frozen": {str(k): v for k, v in FROZEN.items()}, "zz_reps": REPS,
     "users": list(users), "protocol": "train s1-5, val s6, test s7-8; threshold=EER on val"},
    indent=2))

g = res.groupby(["n_feat", "features", "model"])
summary = g.agg(EER=("test_eer", "mean"), EER_sd=("test_eer", "std"),
                AUC=("auc", "mean"), FAR=("far", "mean"), FRR=("frr", "mean"),
                train_s=("train_s", "mean"), infer_ms=("infer_ms", "mean"))
print(f"\nTEST results, mean over {len(users)} users (sd of EER across users)")
print(summary.round(3).to_string())

print("\nConfusion matrices summed over users (val-fixed threshold):")
cm = g[["tp", "fn", "fp", "tn"]].sum()
print(cm.to_string())

print("\nPaired EER difference per user: QSVC minus classical (negative = QSVC better)")
for q in (4, 6, 8):
    sub = res[res.n_feat == q].pivot(index="user", columns="model", values="test_eer")
    for other in ("SVM-RBF", "RandomForest"):
        d = (sub["QSVC"] - sub[other]).to_numpy()
        p = wilcoxon(d).pvalue if np.any(d != 0) else float("nan")
        print(f"{q} qubits vs {other:13}: mean diff {d.mean():+.3f}  wilcoxon p={p:.3f}")