"""Case vocabulary for K3. No expected outcomes or recovery logic."""

from dataclasses import dataclass
from scripts.k1.book import RECEIVER

LOT = "ford"
UNITS = tuple(range(16))


@dataclass(frozen=True)
class Request:
    key: str
    units: tuple[int, ...]
    revision: int = 0
    access: int = 1
    terminal: int = 1
    lot: str = LOT
    beneficiary: str = RECEIVER


def request(record):
    """A JSON object has a key and a sorted list of exact unit numbers, plus optional bindings."""
    return Request(**{**record, "units": tuple(record["units"])})
