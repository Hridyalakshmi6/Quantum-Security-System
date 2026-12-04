"""Task 6.1: inspect the CICIDS2017 CSVs (read-only). Nothing is trained here."""
from pathlib import Path

import numpy as np
import pandas as pd

ROOT = Path(__file__).resolve().parents[2]
FOLDER = ROOT / "datasets" / "network"
ENC = "latin-1"   # never fails to decode; odd label characters are cleaned up later

files = sorted(FOLDER.rglob("*.csv"))
if not files:
    raise SystemExit("No CSV files found under datasets/network")

first_cols, total, labels = None, 0, {}
print(f"{'file':48s}{'MB':>7}{'rows':>10}{'cols':>6}  same  inf  NaN  text-cols")
for f in files:
    cols = [c.strip() for c in pd.read_csv(f, nrows=0, encoding=ENC).columns]
    first_cols = first_cols or cols
    li = next((i for i, c in enumerate(cols) if c.lower() == "label"), None)
    if li is None:
        print(f"{f.name:48s}  NO 'Label' COLUMN FOUND")
        continue
    rows = 0
    for chunk in pd.read_csv(f, usecols=[li], chunksize=200_000, encoding=ENC):
        rows += len(chunk)
        for k, v in chunk.iloc[:, 0].astype(str).str.strip().value_counts().items():
            labels[k] = labels.get(k, 0) + int(v)
    total += rows
    sample = pd.read_csv(f, nrows=20_000, encoding=ENC)
    sample.columns = cols
    num = sample.select_dtypes("number")
    text = [c for c in sample.columns if c.lower() != "label" and c not in num.columns]
    print(f"{f.name[:47]:48s}{f.stat().st_size / 1e6:7.0f}{rows:10d}{len(cols):6d}  "
          f"{str(cols == first_cols):5s}{int(np.isinf(num).sum().sum()):4d}"
          f"{int(num.isna().sum().sum()):5d}  {text}")

print(f"\nTotal rows: {total}")
print("\nLabel counts over all files:")
for k, v in sorted(labels.items(), key=lambda kv: -kv[1]):
    print(f"  {v:9d}  {k!r}")
print(f"\nFirst file's columns ({len(first_cols)}):")
print(first_cols)
