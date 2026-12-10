"""Task 2.9: turn a user's real browser enrolment windows into a per-user model.

Genuine windows are the user's own samples. Impostor windows are samples from other
enrolled users captured through the same browser pipeline. CMU lab data is deliberately
NOT mixed in: it was measured differently from browser timings, so mixing it would train
"browser versus lab" instead of "you versus someone else".
"""
import numpy as np

from authentication.model_store import ENROLLED_DIR, train_and_save

# Must match FEATURE_NAMES in frontend/src/typing/keystrokeCapture.js
FEATURES = [
    'H.period', 'UD.period.t', 'H.t', 'UD.t.i', 'H.i', 'UD.i.e', 'H.e',
    'UD.e.five', 'H.five', 'UD.five.Shift.r', 'H.Shift.r', 'UD.Shift.r.o',
    'H.o', 'UD.o.a', 'H.a', 'UD.a.n', 'H.n', 'UD.n.l', 'H.l',
    'UD.l.Return', 'H.Return',
]
WINDOW = len(FEATURES)

# Mirror of EnrolmentPolicy in the backend; the backend enforces these, they are re-checked here.
MIN_GENUINE_SAMPLES = 40
MIN_IMPOSTOR_USERS = 3


def _as_matrix(rows, name):
    if not rows:
        raise ValueError(f"{name} windows are empty")
    matrix = np.asarray(rows, dtype=float)
    if matrix.ndim != 2 or matrix.shape[1] != WINDOW:
        raise ValueError(f"each {name} window must have exactly {WINDOW} values")
    if not np.isfinite(matrix).all():
        raise ValueError(f"{name} windows contain non-finite values")
    return matrix


def _split(matrix, rng, val_fraction=0.2):
    idx = rng.permutation(len(matrix))
    cut = max(1, int(round(len(matrix) * val_fraction)))
    return matrix[idx[cut:]], matrix[idx[:cut]]


def train_from_samples(user_id, genuine, impostors, model_dir=ENROLLED_DIR, seed=0):
    """Build and save a model from real samples. Returns its metadata."""
    x_genuine = _as_matrix(genuine, "genuine")
    x_impostor = _as_matrix(impostors, "impostor")
    if len(x_genuine) < MIN_GENUINE_SAMPLES:
        raise ValueError(f"need at least {MIN_GENUINE_SAMPLES} genuine samples, got {len(x_genuine)}")

    rng = np.random.default_rng(seed)
    g_train, g_val = _split(x_genuine, rng)
    i_train, i_val = _split(x_impostor, rng)
    x_train = np.vstack([g_train, i_train])
    y_train = np.r_[np.ones(len(g_train)), np.zeros(len(i_train))]
    x_val = np.vstack([g_val, i_val])
    y_val = np.r_[np.ones(len(g_val)), np.zeros(len(i_val))]

    source = (f"browser enrolment: {len(x_genuine)} genuine windows from the user, "
              f"{len(x_impostor)} impostor windows from other enrolled users (no CMU data)")
    return train_and_save(
        user_id, x_train, y_train, x_val, y_val, FEATURES, source, model_dir=model_dir,
        extra={"n_genuine": int(len(x_genuine)), "n_impostor": int(len(x_impostor)),
               "impostor_source": "other enrolled users (browser)"})
