"""Task 10.2: build documentation/research/results.md from the saved result files (no numbers retyped)."""
import json
from pathlib import Path

import numpy as np
import pandas as pd
from scipy.stats import wilcoxon

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "documentation" / "research"
ORDER = {"QSVC": 0, "SVM-RBF": 1, "RandomForest": 2, "LogReg": 3}


def md_table(header, rows):
    out = ["| " + " | ".join(header) + " |", "|" + "|".join(["---"] * len(header)) + "|"]
    out += ["| " + " | ".join(str(c) for c in r) + " |" for r in rows]
    return "\n".join(out)


def auth_section():
    df = pd.read_csv(RES / "auth_test_results.csv")
    cfg = json.loads((RES / "auth_frozen_configs.json").read_text())
    n_users = df["user"].nunique()

    groups = sorted(df.groupby(["n_feat", "features", "model"]),
                    key=lambda kv: (kv[0][0], ORDER.get(kv[0][2], 9)))
    rows = []
    for (_, feats, model), g in groups:
        rows.append([feats, model, f"{g.test_eer.mean():.3f} +/- {g.test_eer.std():.3f}",
                     f"{g.auc.mean():.3f}", f"{g.far.mean():.3f}", f"{g.frr.mean():.3f}",
                     f"{g.train_s.mean():.3f}", f"{g.infer_ms.mean():.3f}"])
    main = md_table(["Features", "Model", "Test EER (mean +/- sd over users)", "AUC", "FAR", "FRR",
                     "Train s", "Inference ms"], rows)

    paired, pvals = [], []
    for q in (4, 6, 8):
        sub = df[df.n_feat == q].pivot(index="user", columns="model", values="test_eer")
        for other in ("SVM-RBF", "RandomForest"):
            d = (sub["QSVC"] - sub[other]).to_numpy()
            p = float(wilcoxon(d).pvalue) if np.any(d != 0) else float("nan")
            pvals.append((other, p))
            paired.append([f"{q} qubits", other, f"{d.mean():+.3f}", f"{p:.3f}"])
    table2 = md_table(["QSVC at", "versus", "Mean EER difference (negative = QSVC better)", "Wilcoxon p"], paired)

    alpha = 0.05 / len(pvals)
    svm_p = [p for o, p in pvals if o == "SVM-RBF"]
    below = sum(p < 0.05 for _, p in pvals)
    below_b = sum(p < alpha for _, p in pvals)
    sentence = (f"Against SVM-RBF the smallest paired p-value is {min(svm_p):.3f}. Across all {len(pvals)} "
                f"comparisons, {below} fall below 0.05 and {below_b} below the Bonferroni threshold "
                f"{alpha:.4f} (0.05 divided by {len(pvals)}). These comparisons are exploratory.")

    return f"""## 1. Typing authentication (CMU Keystroke Dynamics Benchmark)

Per-user verification, one genuine user against impostors. Split by session: sessions 1-5 train, 6 validate,
7-8 test; impostor subjects are disjoint across the three splits. The decision threshold is fixed at the
validation equal-error point and applied unchanged to test. Evaluation covers {n_users} users who never
influenced any configuration (`{cfg['protocol']}`). Hyperparameters were chosen on validation only.

FAR and FRR are measured at the validation-fixed threshold; EER is computed from the test scores directly,
so the two are not interchangeable. The quantum model (QSVC) is an exact statevector simulation with a ZZ
feature map; features were reduced by PCA to 4, 6 or 8 components, one per qubit. The classical models
were run on identical inputs, and also on all 21 features, which the quantum model could not use.

{main}

### Paired comparison, QSVC against classical models on the same inputs

{table2}

{sentence}

Lower EER, FAR and FRR are better. Differences between models are small relative to the spread across
users, and the user-to-user standard deviation is as large as most gaps between models.

"""


def host_section():
    h = json.loads((RES / "host_synthetic_results.json").read_text())
    res = h["results"]
    rows = []
    for name, r in res.items():
        rows.append([name, f"{r['auc']:.3f}", f"{r['false_alarm_rate']:.3f}", f"{r['recall']:.3f}",
                     f"{r['precision']:.3f}", f"{r['f1']:.3f}", f"{r['tp']}/{r['fn']}/{r['fp']}/{r['tn']}"])
    main = md_table(["Model", "AUC", "False-alarm rate", "Recall", "Precision", "F1", "TP/FN/FP/TN"], rows)

    names = list(res)
    attacks = list(res[names[0]]["per_attack"])
    arows = []
    for a in attacks:
        r0 = res[names[0]]["per_attack"][a]
        row = [a, r0["n"]]
        for n in names:
            p = res[n]["per_attack"][a]
            row += [f"{p['recall']:.3f}", f"{p['auc']:.3f}"]
        arows.append(row)
    header = ["Attack", "Test windows"]
    for n in names:
        header += [f"{n} recall", f"{n} AUC"]
    table2 = md_table(header, arows)

    return f"""## 2. Host intrusion detection (SYNTHETIC data)

**These results come from a generator written for this project. They measure how well a model recovers
the generator's rules, not real-world detection.** The protocol is: `{h['protocol']}`. Hyperparameters were
fixed. Both models use the same operating point, the 99th percentile of benign validation scores
(a 1% target false-alarm rate); the realised rate on test users is in the table. Random Forest is
supervised. Isolation Forest is trained on benign windows only and never sees an attack label.

{main}

Per attack type (about 46-68 windows each, so per-type numbers are noisy):

{table2}

"""


LIMITS = """## 3. Limitations

- The typing data is fixed-text (one password typed 400 times per subject), not free-text continuous typing.
  Continuous verification is approximated by requiring consecutive failed windows.
- Browser typing differs from the laboratory data (timings were compared for one typist on one device),
  and no real enrolment flow exists. The typing models used by the running application are demo stand-ins
  trained from CMU subjects, so the integration tests show wiring, not accuracy.
- Quantum results are exact classical simulation of 4-8 qubits. Timings say nothing about quantum hardware.
  Only one feature map (ZZ, two repetitions) was evaluated, and the 8-qubit scaling factor sat at the edge
  of its tuning grid.
- Twenty users is a small sample, and the per-user spread is large. The tuning-stage tables used five users
  and were printed to the console, not saved.
- The host detector is trained and evaluated on synthetic data. The network detector (CICIDS2017) was not built.
- Risk values, windows and thresholds are initial design values and have not been calibrated.
"""


def build():
    head = ("# Results\n\nGenerated by `ml-service/common/make_results_report.py` from the files in "
            "`documentation/research`. Do not edit by hand.\n\n")
    return head + auth_section() + host_section() + LIMITS


if __name__ == "__main__":
    out = RES / "results.md"
    out.write_text(build(), encoding="utf-8")
    print("wrote", out, "-", out.stat().st_size, "bytes")
