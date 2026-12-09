"""Task 9.1: pick typing windows for the wiring test. Selection is deliberate (windows the demo model
accepts or rejects) so the PLUMBING test is deterministic. This is NOT an accuracy measurement."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from authentication.model_store import load_bundle, score
from authentication.preprocessing import ROOT, feature_columns, load_cmu, make_split


def main(app_user, subject, n_genuine=8, n_impostor=8):
    df = load_cmu()
    cols = feature_columns(df)
    test = make_split(df, subject)["test"]
    bundle = load_bundle(app_user.lower())
    X = test[cols].to_numpy(float)
    y = test.label.to_numpy()
    match = [score(bundle, x)["match"] for x in X]
    genuine = [x.tolist() for x, l, m in zip(X, y, match) if l == 1 and m]
    impostor = [x.tolist() for x, l, m in zip(X, y, match) if l == 0 and not m]
    print(f"single-window behaviour of this model on held-out windows: "
          f"genuine accepted {len(genuine)}/{int((y == 1).sum())}, "
          f"impostor rejected {len(impostor)}/{int((y == 0).sum())}")
    if len(genuine) < 5 or len(impostor) < 6:
        raise SystemExit("not enough usable windows; try another CMU subject")
    out = ROOT / "datasets" / "keystroke" / "demo_vectors.json"
    out.write_text(json.dumps({"app_user": app_user.lower(), "feature_names": cols,
                               "genuine": genuine[:n_genuine], "impostor": impostor[:n_impostor]}))
    print("wrote", out)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: make_demo_vectors.py <app_username> <cmu_subject>")
    main(sys.argv[1], sys.argv[2])
