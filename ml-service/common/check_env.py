"""Environment check: prints installed versions and runs a tiny quantum job."""
import importlib.metadata as md

packages = [
    "qiskit", "qiskit-aer", "qiskit-machine-learning",
    "scikit-learn", "numpy", "pandas", "joblib",
    "fastapi", "uvicorn", "pydantic",
]
print("=== Installed versions ===")
for name in packages:
    print(f"{name:28s} {md.version(name)}")

print("\n=== Qiskit Aer simulation (Bell state) ===")
from qiskit import QuantumCircuit
from qiskit_aer import AerSimulator

qc = QuantumCircuit(2, 2)
qc.h(0)          # Hadamard: puts qubit 0 into an equal superposition of 0 and 1
qc.cx(0, 1)      # CNOT: entangles qubit 1 with qubit 0
qc.measure([0, 1], [0, 1])

result = AerSimulator().run(qc, shots=1000).result()
print("Counts:", result.get_counts())

print("\n=== Feature map and QSVC imports ===")
try:
    from qiskit.circuit.library import zz_feature_map as fm
    print("Feature map API: zz_feature_map (function)")
except ImportError:
    from qiskit.circuit.library import ZZFeatureMap as fm
    print("Feature map API: ZZFeatureMap (class)")

from qiskit_machine_learning.algorithms import QSVC
from qiskit_machine_learning.kernels import FidelityQuantumKernel
print("QSVC and FidelityQuantumKernel imported OK")
print("\nAll checks passed.")