from pathlib import Path

import freecell


def test_game_logic_never_imports_gtk():
    for path in Path(freecell.__file__).parent.glob("*.py"):
        source = path.read_text()
        assert "import gi" not in source and "from gi" not in source, path.name
