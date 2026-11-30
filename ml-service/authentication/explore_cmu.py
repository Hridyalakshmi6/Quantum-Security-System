"""Task 2.1: inspect the CMU Keystroke Dynamics dataset (read-only, trains nothing)."""
from pathlib import Path
import pandas as pd

PATH = Path(__file__).resolve().parents[2] / "datasets" / "keystroke" / "DSL-StrongPasswordData.csv"
df = pd.read_csv(PATH)

print("Shape:", df.shape)
print("\nColumns:", list(df.columns))
print("\nDtypes summary:\n", df.dtypes.value_counts())

feat = [c for c in df.columns if c.startswith(("H.", "DD.", "UD."))]
print("\nTiming feature count:", len(feat))
print("H:", sum(c.startswith("H.") for c in feat),
      "DD:", sum(c.startswith("DD.") for c in feat),
      "UD:", sum(c.startswith("UD.") for c in feat))

print("\nSubjects:", df["subject"].nunique())
print("Sessions:", sorted(df["sessionIndex"].unique()))
print("Reps per session:", sorted(df["rep"].unique())[:3], "...", df["rep"].max())
print("Rows per subject (min/max):",
      df.groupby("subject").size().min(), df.groupby("subject").size().max())

print("\nMissing values:", int(df[feat].isna().sum().sum()))
print("Negative values per type:",
      {t: int((df[[c for c in feat if c.startswith(t + '.')]] < 0).sum().sum())
       for t in ("H", "DD", "UD")})

print("\nTiming summary (seconds):")
print(df[feat].describe().T[["mean", "std", "min", "max"]].head(8))