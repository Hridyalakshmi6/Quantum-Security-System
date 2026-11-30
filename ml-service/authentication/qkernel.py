"""Exact statevector ZZ quantum kernel (same numbers as FidelityQuantumKernel, much faster)."""
import numpy as np
from qiskit.circuit.library import zz_feature_map
from qiskit.quantum_info import Statevector


class ExactZZKernel:
    def __init__(self, n_qubits=4, reps=2, alpha=2.0, entanglement="full"):
        self.fm = zz_feature_map(n_qubits, reps=reps, entanglement=entanglement, alpha=alpha)

    def states(self, X):
        return np.array([Statevector(self.fm.assign_parameters(x)).data for x in X])

    @staticmethod
    def gram(SA, SB):
        """|<a|b>|^2 for every pair, from precomputed statevectors."""
        return np.abs(SA.conj() @ SB.T) ** 2

    def matrix(self, A, B=None):
        SA = self.states(A)
        SB = SA if B is None else self.states(B)
        return self.gram(SA, SB)