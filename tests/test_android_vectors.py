import runpy
from pathlib import Path

SCRIPT = Path(__file__).parent.parent / "android/make_vectors.py"


def test_the_files_for_the_android_version_are_up_to_date(tmp_path):
    script = runpy.run_path(str(SCRIPT))
    script["write"](tmp_path)
    for name in ("deals.txt", "games.txt", "solutions.txt"):
        assert (tmp_path / name).read_text() == (script["FOLDER"] / name).read_text(), (
            "run android/make_vectors.py")
