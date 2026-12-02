"""Task 5.1: synthetic host-activity windows (one row = one user over a 5-minute window).
SYNTHETIC DEMO DATA: scores on it measure recovery of this generator's rules, not real detection."""
from pathlib import Path

import numpy as np
import pandas as pd

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "datasets" / "host" / "host_events_synthetic.csv"

FEATURES = ["failed_logins", "denied_file_access", "restricted_resource_hits",
            "process_launches", "suspicious_processes", "config_change_attempts",
            "off_hours", "distinct_resources"]
ATTACKS = ["brute_force", "file_snooping", "suspicious_process", "config_tamper", "privilege_probe"]


def _make(rng, n, kind, user_scale):
    users = rng.integers(0, len(user_scale), n)
    scale = user_scale[users]
    df = pd.DataFrame({
        "failed_logins": rng.poisson(0.3, n),               # typos happen
        "denied_file_access": rng.poisson(0.15, n),
        "restricted_resource_hits": rng.poisson(0.1, n),
        "process_launches": rng.poisson(6 * scale),
        "suspicious_processes": rng.binomial(1, 0.02, n),   # rare false-looking activity
        "config_change_attempts": rng.binomial(1, 0.03, n),
        "off_hours": rng.binomial(1, 0.12, n),
        "distinct_resources": rng.poisson(8 * scale) + 1,
    })
    strength = rng.uniform(0.3, 1.0, n)   # weak attacks overlap with benign behaviour
    if kind == "brute_force":
        df["failed_logins"] += rng.poisson(1 + 12 * strength)
    elif kind == "file_snooping":
        df["denied_file_access"] += rng.poisson(1 + 6 * strength)
        df["distinct_resources"] += rng.poisson(2 + 10 * strength)
    elif kind == "suspicious_process":
        df["suspicious_processes"] += rng.poisson(0.5 + 3 * strength)
        df["process_launches"] += rng.poisson(4 * strength)
    elif kind == "config_tamper":
        df["config_change_attempts"] += rng.poisson(0.5 + 3 * strength)
        df["off_hours"] = rng.binomial(1, 0.5, n)
    elif kind == "privilege_probe":
        df["restricted_resource_hits"] += rng.poisson(1 + 6 * strength)
        df["denied_file_access"] += rng.poisson(2 * strength)
    df["user_id"] = users
    df["label"] = 0 if kind is None else 1
    df["attack_type"] = "none" if kind is None else kind
    return df


def generate(seed=0, n_benign=8000, n_per_attack=400, n_users=60):
    rng = np.random.default_rng(seed)
    user_scale = np.exp(rng.normal(0, 0.3, n_users))   # each user has their own activity level
    parts = [_make(rng, n_benign, None, user_scale)]
    parts += [_make(rng, n_per_attack, k, user_scale) for k in ATTACKS]
    df = pd.concat(parts).sample(frac=1, random_state=seed).reset_index(drop=True)
    df.insert(0, "window_id", range(len(df)))
    return df


if __name__ == "__main__":
    df = generate()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    df.to_csv(OUT, index=False)
    print("rows:", len(df), "| saved to", OUT)
    print(df.attack_type.value_counts().to_string())
    print("\nMean of each feature per class:")
    print(df.groupby("attack_type")[FEATURES].mean().round(2).to_string())
    q = df[df.label == 0][FEATURES].quantile(0.95)
    hidden = (df[df.label == 1][FEATURES] <= q).all(axis=1).mean()
    print(f"\nAttack windows with every feature inside the benign 95th percentile: {hidden:.1%}")
