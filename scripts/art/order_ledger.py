"""Draw the Order Ledger item (#169): a brass-spined leather order book with a cog emblem and a copper ribbon.

Run with Python 3 from anywhere: py -3 scripts/art/order_ledger.py
"""
from field_kit import sprite

COLORS = ("k:2b1d15 r:7a5a22 b:c79c42 B:efd17c L:8a5530 l:6e3f22 d:4f2b17 "
          "p:eadfc4 P:c7b896 c:d98950 C:9c5634")

ROWS = (
    "................",
    ".kkkkkkkkkkkkkk.",
    ".krBLLLLLLLbBpk.",
    ".krbLlllllllbPk.",
    ".krbLllllllldpk.",
    ".krbLlblblbldPk.",
    ".krbLllbBblldpk.",
    ".krbLlbBkBbldPk.",
    ".krbLllbBblldpk.",
    ".krbLlblblbldPk.",
    ".krbLlpppppldpk.",
    ".krbLlPPPPPldPk.",
    ".krbLllllllbbpk.",
    ".krBdddddddbBPk.",
    ".kkkkkkkkckkkkk.",
    ".........C......",
)


def order_ledger():
    assert all(len(row) == 16 for row in ROWS), [len(row) for row in ROWS]
    sprite("order_ledger", COLORS, list(ROWS))


if __name__ == "__main__":
    order_ledger()
