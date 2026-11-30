"""Task 2.2: leak-free splits and preprocessing for the CMU keystroke data."""
from pathlib import Path
import numpy as np
import pandas as pd
from sklearn.preprocessing import RobustScaler

ROOT = Path(__file__).resolve().parents[2]
CSV = ROOT / "datasets" / "keystroke" / "DSL-StrongPasswordData.csv"

TRAIN_SESSIONS = (1, 2, 3, 4, 5)
VAL_SESSIONS = (6,)
TEST_SESSIONS = (7, 8)
KEYS = ["period", "t", "i", "e", "five", "Shift.r", "o", "a", "n", "l", "Return"]


def load_cmu() -> pd.DataFrame:
    return pd.read_csv(CSV)


def feature_columns(df: pd.DataFrame, drop_dd: bool = True) -> list[str]:
    """H (hold) and UD (flight) columns; DD is dropped because DD = H + UD."""
    prefixes = ("H.", "UD.") if drop_dd else ("H.", "DD.", "UD.")
    return [c for c in df.columns if c.startswith(prefixes)]


def check_dd_identity(df: pd.DataFrame) -> float:
    """Largest |DD(a->b) - (H(a) + UD(a->b))| over all rows and key pairs."""
    worst = 0.0
    for a, b in zip(KEYS[:-1], KEYS[1:]):
        diff = df[f"DD.{a}.{b}"] - (df[f"H.{a}"] + df[f"UD.{a}.{b}"])
        worst = max(worst, float(diff.abs().max()))
    return worst


def make_split(df, target, seed=0, n_train_imp=20, n_val_imp=10,
               max_test_imp=200):
    """Return {'train','val','test'} DataFrames with a 'label' column (1 = genuine)."""
    rng = np.random.default_rng(seed)
    others = sorted(set(df["subject"]) - {target})
    rng.shuffle(others)
    n_test_imp = len(others) - n_train_imp - n_val_imp
    imp = {
        "train": others[:n_train_imp],
        "val": others[n_train_imp:n_train_imp + n_val_imp],
        "test": others[n_train_imp + n_val_imp:],
    }
    sessions = {"train": TRAIN_SESSIONS, "val": VAL_SESSIONS, "test": TEST_SESSIONS}

    out = {}
    for name in ("train", "val", "test"):
        in_sess = df["sessionIndex"].isin(sessions[name])
        gen = df[(df["subject"] == target) & in_sess].copy()
        gen["label"] = 1
        pool = df[df["subject"].isin(imp[name]) & in_sess].copy()
        pool["label"] = 0
        # Balance train/val; cap test impostors to keep QSVC kernel cost manageable.
        n = len(gen) if name != "test" else min(max_test_imp, len(pool))
        pool = pool.sample(n=n, random_state=seed)
        out[name] = pd.concat([gen, pool]).reset_index(drop=True)
    return out


class Preprocessor:
    """Clip to training 1st/99th percentiles, then robust-scale. Fit on TRAIN only."""

    def fit(self, X: np.ndarray):
        self.lo = np.percentile(X, 1, axis=0)
        self.hi = np.percentile(X, 99, axis=0)
        self.scaler = RobustScaler().fit(np.clip(X, self.lo, self.hi))
        return self

    def transform(self, X: np.ndarray) -> np.ndarray:
        return self.scaler.transform(np.clip(X, self.lo, self.hi))


if __name__ == "__main__":
    df = load_cmu()
    print("DD = H + UD max error:", check_dd_identity(df))
    cols = feature_columns(df)
    print("Features used:", len(cols))
    target = sorted(df["subject"].unique())[0]
    sp = make_split(df, target)
    for name, part in sp.items():
        print(f"{name:5s} rows={len(part):4d} genuine={int(part.label.sum()):3d} "
              f"impostor_subjects={part[part.label == 0].subject.nunique()}")