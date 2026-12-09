import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from common.make_results_report import build


def test_report_has_all_models_and_sections():
    text = build()
    for s in ("QSVC", "SVM-RBF", "RandomForest", "LogReg", "IsolationForest", "SYNTHETIC", "Limitations"):
        assert s in text


def test_report_has_one_row_per_model_and_feature_set():
    text = build()
    assert text.count("| 21-feat |") == 3     # SVM-RBF, RandomForest, LogReg
    assert text.count("| QSVC |") == 3        # 4, 6 and 8 qubits
