"""Task 2.5b: does QSVC improve with more qubits? VALIDATION only."""
import numpy as np
from sklearn.svm import SVC
from sklearn.metrics import roc_curve, roc_auc_score
from preprocessing import load_cmu, feature_columns, make_split
from quantum_encoding_demo import build_encoder
from qkernel import ExactZZKernel

QUBITS, ALPHAS, CS = (4, 6, 8), (0.1, 0.25, 0.5, 1.0), (1.0, 10.0)
N_USERS = 5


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
    for q in QUBITS:
        enc, _ = build_encoder(tr, n_components=q)
        Xtr, Xva = enc(tr), enc(va)
        for a in ALPHAS:
            k = ExactZZKernel(n_qubits=q, reps=2, alpha=a)
            Ktr, Kva = k.matrix(Xtr), k.matrix(Xva, Xtr)
            for c in CS:
                s = SVC(kernel="precomputed", C=c).fit(Ktr, ytr).decision_function(Kva)
                res.setdefault((q, a, c), []).append((eer(yva, s), roc_auc_score(yva, s)))
    print("user", u, "done")

best = {}
for (q, a, c), v in res.items():
    e = np.mean([x[0] for x in v])
    if q not in best or e < best[q][0]:
        best[q] = (e, a, c, np.mean([x[1] for x in v]))
print("\nBest per qubit count (VALIDATION, mean of 5 users)")
for q, (e, a, c, auc) in sorted(best.items()):
    print(f"{q} qubits  alpha={a} C={c} | EER {e:.3f} AUC {auc:.3f}")