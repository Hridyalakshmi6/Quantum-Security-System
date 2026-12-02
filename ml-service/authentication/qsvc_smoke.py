"""Task 2.4a: QSVC API check, kernel accuracy check, and runtime estimate."""
import time
import numpy as np
from qiskit.circuit.library import zz_feature_map
from qiskit.quantum_info import Statevector
from qiskit_machine_learning.kernels import FidelityQuantumKernel
from qiskit_machine_learning.algorithms import QSVC

from preprocessing import load_cmu, feature_columns, make_split
from quantum_encoding_demo import build_encoder, N_QUBITS

N_SUB = 30  # samples per class in the smoke test

df = load_cmu()
cols = feature_columns(df)
sp = make_split(df, sorted(df["subject"].unique())[0])
encode, _ = build_encoder(sp["train"][cols].to_numpy())

tr, va = sp["train"], sp["val"]
Xtr_all, ytr_all = encode(tr[cols].to_numpy()), tr.label.to_numpy()
sub = np.r_[np.where(ytr_all == 1)[0][:N_SUB], np.where(ytr_all == 0)[0][:N_SUB]]
Xtr, ytr = Xtr_all[sub], ytr_all[sub]
Xva, yva = encode(va[cols].to_numpy()), va.label.to_numpy()

fm = zz_feature_map(N_QUBITS, reps=2, entanglement="full")
kernel = FidelityQuantumKernel(feature_map=fm)

t = time.time()
K = kernel.evaluate(Xtr, Xtr)
t_kernel = time.time() - t
print(f"Qiskit kernel {K.shape} in {t_kernel:.1f}s")

# Exact reference: |<phi(x)|phi(y)>|^2 from statevectors
S = np.array([Statevector(fm.assign_parameters(x)).data for x in Xtr])
K_exact = np.abs(S @ S.conj().T) ** 2
print("Max |Qiskit - exact| :", float(np.abs(K - K_exact).max()))
print("Mean |Qiskit - exact|:", float(np.abs(K - K_exact).mean()))

t = time.time()
qsvc = QSVC(quantum_kernel=kernel)
qsvc.fit(Xtr, ytr)
t_fit = time.time() - t
t = time.time()
acc = qsvc.score(Xva, yva)
t_pred = time.time() - t
print(f"QSVC fit {t_fit:.1f}s | validation accuracy {acc:.3f} (n={len(yva)}, "
      f"smoke test only, {2 * N_SUB} training samples)")
print(f"Score on {len(yva)} val samples took {t_pred:.1f}s")

n_pairs_small = (2 * N_SUB) ** 2
n_pairs_full = 500 ** 2
print(f"Estimated full 500x500 training kernel: "
      f"{t_kernel * n_pairs_full / n_pairs_small / 60:.1f} min")