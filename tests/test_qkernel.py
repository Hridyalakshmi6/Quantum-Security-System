import sys
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service" / "authentication"))
from qiskit_machine_learning.kernels import FidelityQuantumKernel
from qkernel import ExactZZKernel

X = np.random.default_rng(1).uniform(0, np.pi, (8, 4))


def test_matches_qiskit_kernel():
    ek = ExactZZKernel(reps=2, alpha=2.0)
    ref = FidelityQuantumKernel(feature_map=ek.fm).evaluate(X, X)
    assert np.abs(ek.matrix(X) - ref).max() < 1e-8


def test_kernel_properties():
    K = ExactZZKernel().matrix(X)
    assert np.allclose(np.diag(K), 1.0)
    assert np.allclose(K, K.T)
    assert np.linalg.eigvalsh(K).min() > -1e-9   # positive semi-definite