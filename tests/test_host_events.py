import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ml-service"))
from host_detection.event_generator import generate, FEATURES, ATTACKS

DF = generate(seed=0)
SIGNATURE = {
    "brute_force": "failed_logins",
    "file_snooping": "denied_file_access",
    "suspicious_process": "suspicious_processes",
    "config_tamper": "config_change_attempts",
    "privilege_probe": "restricted_resource_hits",
}


def test_columns_and_labels():
    assert set(FEATURES) <= set(DF.columns)
    assert set(DF.label.unique()) == {0, 1}
    assert set(DF.attack_type) == {"none", *ATTACKS}
    assert (DF[DF.label == 0].attack_type == "none").all()


def test_class_balance():
    assert 0.15 < DF.label.mean() < 0.25


def test_values_are_non_negative_integers():
    assert (DF[FEATURES] >= 0).all().all()
    assert (DF[FEATURES] == DF[FEATURES].round()).all().all()


def test_each_attack_raises_its_signature_feature():
    base = DF[DF.label == 0]
    for kind, col in SIGNATURE.items():
        assert DF[DF.attack_type == kind][col].mean() > 2 * base[col].mean()


def test_generation_is_reproducible():
    assert generate(seed=0).equals(DF)
    assert not generate(seed=1).equals(DF)
