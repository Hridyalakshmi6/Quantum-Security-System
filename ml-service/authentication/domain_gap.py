"""Task 2.8: where do browser timings fall among the 51 CMU subjects? (diagnostic, not a test)"""
import json
import sys
from pathlib import Path
import numpy as np
from preprocessing import ROOT, load_cmu, feature_columns

path = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "datasets" / "keystroke" / "browser_samples.json"
data = json.loads(path.read_text())
df = load_cmu()
cols = feature_columns(df)
assert data["feature_names"] == cols, "feature order differs from the model"

B = np.asarray(data["samples"], dtype=float)
subj_med = df.groupby("subject")[cols].median()
print(f"{len(B)} browser samples | {data.get('user_agent', '?')}\n")
print(f"{'feature':18}{'browser':>10}{'CMU typical':>13}{'percentile':>12}")
extreme = 0
for j, c in enumerate(cols):
    med = float(np.median(B[:, j]))
    pct = float((subj_med[c] < med).mean() * 100)
    flag = " *" if pct < 5 or pct > 95 else ""
    extreme += bool(flag)
    print(f"{c:18}{med:10.4f}{subj_med[c].median():13.4f}{pct:11.0f}%{flag}")
print(f"\nFeatures outside the 5-95th percentile of CMU subjects: {extreme} of 21")

holds = np.unique(np.round(B[:, ::2].ravel() * 1000, 4))   # H features are the even columns
steps = np.diff(holds)
print(f"Smallest gap between distinct hold times: {steps[steps > 0].min():.3f} ms "
      f"({len(holds)} distinct values)")
print(f"Negative flight times: {(B[:, 1::2] < 0).mean() * 100:.1f}% (CMU: about 11%)")