"""Task 9.1: train a DEMO authenticator for an app user from a CMU subject.
A stand-in for wiring tests only: NOT a real enrolment of that user."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from authentication.model_store import train_and_save
from authentication.preprocessing import feature_columns, load_cmu, make_split


def main(app_user, subject):
    df = load_cmu()
    cols = feature_columns(df)
    if subject not in set(df["subject"]):
        raise SystemExit(f"unknown CMU subject {subject}")
    sp = make_split(df, subject)
    meta = train_and_save(
        app_user.lower(),
        sp["train"][cols].to_numpy(), sp["train"].label.to_numpy(),
        sp["val"][cols].to_numpy(), sp["val"].label.to_numpy(),
        cols, source=f"CMU benchmark subject {subject} (DEMO stand-in for app user {app_user}; NOT a real enrolment)")
    print(f"saved demo model for {app_user.lower()} | threshold {meta['threshold']:.3f}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: train_demo_user.py <app_username> <cmu_subject>")
    main(sys.argv[1], sys.argv[2])
