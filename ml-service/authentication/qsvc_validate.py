"""Task 2.4b: tune ZZ kernel settings and SVM C on VALIDATION only, across several users."""
import itertools
import time
import numpy as np
from sklearn.svm import SVC
from sklearn.metrics import roc_curve, roc_auc_score

from preprocessing import load_cmu, feature_columns, make_split
from quantum_encoding_demo import build_encoder
from qkernel import ExactZZKernel

N_USERS = 5
ALPHAS, REPS, CS = (0.25, 0.5, 1.0, 2.0), (1, 2), (0.1, 1.0, 10.0)


def eer(y, score):
    fpr, tpr, _ = roc_curve(y, score)
    fnr = 1 - tpr
    i = np.argmin(np.abs(fnr - fpr))
    return float((fpr[i] + fnr[i]) / 2)


df = load_cmu()
cols = feature_columns(df)
users = sorted(df["subject"].unique())[:N_USERS]
results = {}   # (alpha, reps, C) -> list of (eer, auc, acc) per user

t0 = time.time()
for u in users:
    sp = make_split(df, u)
    encode, _ = build_encoder(sp["train"][cols].to_numpy())
    Xtr, ytr = encode(sp["train"][cols].to_numpy()), sp["train"].label.to_numpy()
    Xva, yva = encode(sp["val"][cols].to_numpy()), sp["val"].label.to_numpy()
    for a, r in itertools.product(ALPHAS, REPS):
        k = ExactZZKernel(reps=r, alpha=a)
        Ktr, Kva = k.matrix(Xtr), k.matrix(Xva, Xtr)
        for c in CS:
            m = SVC(kernel="precomputed", C=c).fit(Ktr, ytr)
            s = m.decision_function(Kva)
            results.setdefault((a, r, c), []).append(
                (eer(yva, s), roc_auc_score(yva, s), float((m.predict(Kva) == yva).mean())))
    print(f"user {u} done ({time.time() - t0:.0f}s)")

print(f"\nMean over {N_USERS} users (VALIDATION):   alpha reps    C |   EER    AUC    acc")
for key, v in sorted(results.items(), key=lambda kv: np.mean([x[0] for x in kv[1]])):
    e, auc, acc = np.mean(v, axis=0)
    print(f"{key[0]:>34} {key[1]:>4} {key[2]:>4} | {e:.3f}  {auc:.3f}  {acc:.3f}")