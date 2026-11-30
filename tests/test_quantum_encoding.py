import sys
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service" / "authentication"))
from qiskit.circuit.library import zz_feature_map
from quantum_encoding_demo import fidelity

FM = zz_feature_map(4, reps=2, entanglement="full")
RNG = np.random.default_rng(0)
A, B = RNG.uniform(0, np.pi, 4), RNG.uniform(0, np.pi, 4)


def test_self_fidelity_is_one():
    assert abs(fidelity(FM, A, A) - 1.0) < 1e-9


def test_fidelity_is_symmetric_and_bounded():
    f_ab, f_ba = fidelity(FM, A, B), fidelity(FM, B, A)
    assert abs(f_ab - f_ba) < 1e-9
    assert 0.0 <= f_ab <= 1.0