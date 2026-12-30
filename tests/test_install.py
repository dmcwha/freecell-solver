"""Runs install.sh in a temporary home folder."""

import os
import subprocess
from configparser import RawConfigParser
from pathlib import Path
from xml.etree import ElementTree

import pytest

ROOT = Path(__file__).parent.parent
APP_ID = "io.github.dmcwha.FreeCell"


class Home:
    def __init__(self, path):
        self.path = path
        self.python = path / "python"  # stands in for one that has GTK
        self.use_python("exit 0")
        self.program = path / ".local/lib/freecell-solver"
        self.launcher = path / ".local/bin/freecell"
        self.entry = path / f".local/share/applications/{APP_ID}.desktop"
        self.icon = path / f".local/share/icons/hicolor/scalable/apps/{APP_ID}.svg"
        self.saves = path / ".local/share/freecell-solver"

    def use_python(self, script):
        self.python.write_text(f"#!/bin/sh\n{script}\n")
        self.python.chmod(0o755)

    def run(self, *args, cwd="/"):
        env = {"HOME": str(self.path), "PATH": os.environ["PATH"],
               "FREECELL_PYTHON": str(self.python)}
        return subprocess.run([ROOT / "install.sh", *args], cwd=cwd, env=env,
                              capture_output=True, text=True)

    def files(self):
        return {p.relative_to(self.path) for p in self.path.rglob("*") if p.is_file()}


@pytest.fixture(params=["home", "home with spaces"])
def home(tmp_path, request):
    path = tmp_path / request.param
    path.mkdir()
    return Home(path)


def test_installs_everything(home):
    result = home.run()
    assert result.returncode == 0, result.stderr
    assert (home.program / "freecell_gtk/decks/fomin/KS.svg").exists()
    assert (home.program / "freecell/solver.py").exists()
    assert (home.program / "LICENSE").exists()
    assert not list(home.program.rglob("__pycache__"))
    assert os.access(home.launcher, os.X_OK)
    ElementTree.parse(home.icon)


def test_the_app_list_entry(home):
    home.run()
    entry = RawConfigParser(delimiters="=", interpolation=None)
    entry.optionxform = str
    entry.read(home.entry)
    fields = entry["Desktop Entry"]
    assert fields["Name"] == "FreeCell" and fields["Type"] == "Application"
    assert fields["Icon"] == APP_ID
    assert fields["Exec"] == f'"{home.launcher}"'
    assert "CardGame" in fields["Categories"]


def test_the_launcher_starts_the_installed_copy(home):
    home.run()
    home.use_python('echo "$PYTHONPATH|$*"')
    result = subprocess.run([home.launcher, "--help"], capture_output=True, text=True)
    assert result.stdout.strip() == f"{home.program}|-P -m freecell_gtk --help"


def test_updating_replaces_old_files(home):
    home.run()
    (home.program / "freecell/old.py").write_text("")
    assert home.run().returncode == 0
    assert not (home.program / "freecell/old.py").exists()
    assert not list(home.program.parent.glob("freecell-solver.*"))


def test_uninstalling_keeps_saved_games(home):
    before = home.files()
    home.run()
    home.saves.mkdir(parents=True)
    (home.saves / "statistics.json").write_text("{}")
    result = home.run("--uninstall")
    assert result.returncode == 0
    assert home.files() - before == {
        Path(".local/share/freecell-solver/statistics.json")}
    assert str(home.saves) in result.stdout
    assert home.run("--uninstall").returncode == 0  # harmless a second time


def test_missing_packages_stop_it_before_anything_changes(home):
    home.use_python("exit 1")
    before = home.files()
    result = home.run()
    assert result.returncode == 1
    assert "sudo dnf install" in result.stderr
    assert home.files() == before


@pytest.mark.parametrize("args", [[], ["--uninstall"]])
def test_someone_elses_program_is_left_alone(home, args):
    home.launcher.parent.mkdir(parents=True)
    home.launcher.write_text("#!/bin/sh\necho mine\n")
    result = home.run(*args)
    assert home.launcher.read_text() == "#!/bin/sh\necho mine\n"
    if not args:
        assert result.returncode == 1 and str(home.launcher) in result.stderr
        assert not home.program.exists()


def test_unknown_options_are_refused(home):
    before = home.files()
    assert home.run("--remove").returncode == 2
    assert home.files() == before


def test_the_licence():
    text = (ROOT / "LICENSE").read_text()
    assert "GNU GENERAL PUBLIC LICENSE" in text and "Version 3, 29 June 2007" in text
    assert 'license = "GPL-3.0-or-later"' in (ROOT / "pyproject.toml").read_text()
