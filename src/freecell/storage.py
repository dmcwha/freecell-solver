"""Keeps small named records as JSON files in one folder."""

import json
import logging
import os
from pathlib import Path

log = logging.getLogger(__name__)


class Store:
    def __init__(self, folder: Path):
        self._folder = Path(folder)

    def load(self, name: str) -> dict:
        """The record, or an empty one if there is none or it can't be read.

        A damaged file is renamed rather than being overwritten later.
        """
        path = self._path(name)
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                return data
        except (FileNotFoundError, NotADirectoryError):
            return {}
        except OSError as error:
            log.warning("could not read %s: %s", path, error)
            return {}
        except ValueError:
            pass
        log.warning("%s is damaged; keeping it as %s.damaged", path, path.name)
        try:
            path.replace(path.with_name(path.name + ".damaged"))
        except OSError as error:
            log.warning("could not rename it: %s", error)
        return {}

    def save(self, name: str, data: dict) -> bool:
        """Replace the record in one step. False if that wasn't possible."""
        text = json.dumps(data)
        path = self._path(name)
        fresh = path.with_name(path.name + ".new")
        try:
            self._folder.mkdir(parents=True, exist_ok=True)
            fresh.write_text(text, encoding="utf-8")
            os.replace(fresh, path)
        except OSError as error:
            log.warning("could not save %s: %s", path, error)
            return False
        return True

    def remove(self, name: str) -> None:
        try:
            self._path(name).unlink(missing_ok=True)
        except OSError as error:
            log.warning("could not remove %s: %s", self._path(name), error)

    def _path(self, name):
        return self._folder / f"{name}.json"
