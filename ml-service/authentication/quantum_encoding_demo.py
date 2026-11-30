"""Task 2.3: PCA -> angles -> ZZ feature map -> state -> fidelity (kernel entry)."""
import numpy as np
from sklearn.decomposition import PCA
from sklearn.preprocessing import MinMaxScaler
from qiskit.circuit.library import zz_feature_map
from qiskit.quantum_info import Statevector

from preprocessing import load_cmu, feature_columns, make_split, Preprocessor

N_QUBITS = 4


def build_encoder(train_X: np.ndarray, n_components: int = N_QUBITS):
    """Fit scale -> PCA -> angle-scale on TRAIN only. Returns a transform function."""
    pre = Preprocessor().fit(train_X)
    pca = PCA(n_components=n_components, random_state=0).fit(pre.transform(train_X))
    angle = MinMaxScaler(feature_range=(0, np.pi)).fit(pca.transform(pre.transform(train_X)))

    def encode(X: np.ndarray) -> np.ndarray:
        z = angle.transform(pca.transform(pre.transform(X)))
        return np.clip(z, 0, np.pi)  # unseen data may fall outside the train range

    return encode, pca


def state(circuit, x):
    return Statevector(circuit.assign_parameters(x))


def fidelity(circuit, x, y) -> float:
    return float(abs(state(circuit, x).inner(state(circuit, y))) ** 2)


if __name__ == "__main__":
    df = load_cmu()
    cols = feature_columns(df)
    target = sorted(df["subject"].unique())[0]
    sp = make_split(df, target)

    encode, pca = build_encoder(sp["train"][cols].to_numpy())
    print("Explained variance per component:", np.round(pca.explained_variance_ratio_, 3))
    print("Total explained by 4 components:", round(pca.explained_variance_ratio_.sum(), 3))

    fm = zz_feature_map(N_QUBITS, reps=2, entanglement="full")
    print("\nCircuit (decomposed):")
    print(fm.decompose().draw(output="text"))
    flat = fm.decompose(reps=3)
    print("Depth:", flat.depth(), "| gate counts:", dict(flat.count_ops()))

    tr = sp["train"]
    Z = encode(tr[cols].to_numpy())
    gen, imp = Z[tr.label.to_numpy() == 1][:20], Z[tr.label.to_numpy() == 0][:20]

    print("\nFidelity of a sample with itself:", round(fidelity(fm, gen[0], gen[0]), 6))
    gg = [fidelity(fm, a, b) for i, a in enumerate(gen) for b in gen[i + 1:]]
    gi = [fidelity(fm, a, b) for a in gen for b in imp]
    print(f"Mean kernel, genuine vs genuine : {np.mean(gg):.4f}  (n={len(gg)})")
    print(f"Mean kernel, genuine vs impostor: {np.mean(gi):.4f}  (n={len(gi)})")
