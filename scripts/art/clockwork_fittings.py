"""Small enamel indexes and a cast bearing face for the clockwork machines."""
from project_table import Pixels


def fittings():
    for name, color in (("index_forward", "a94e3b"), ("index_inverse", "55b2aa")):
        plate = Pixels(16, 16, "644431")
        plate.box(1, 1, 14, 13, "ad7a4b")
        plate.box(2, 2, 13, 11, "4f493e")
        plate.box(3, 3, 12, 10, color)
        plate.box(4, 3, 9, 4, "c4c2a2")
        plate.save(f"block/{name}.png")

    seat = Pixels(16, 16, "50585b")
    seat.box(0, 0, 15, 0, "99a1a0")
    seat.box(0, 1, 0, 15, "788483")
    seat.box(1, 15, 15, 15, "333a3b")
    seat.box(15, 1, 15, 14, "43494b")
    seat.box(2, 3, 13, 12, "393737")
    seat.box(3, 2, 12, 13, "393737")
    seat.box(3, 4, 12, 11, "252829")
    seat.box(4, 3, 11, 12, "252829")
    for x in (1, 13):
        for y in (1, 13):
            seat.dot(x, y, "bdaca0")
            seat.dot(x + 1, y + 1, "454646")
    seat.save("block/clockwork_bearing.png")


if __name__ == "__main__":
    fittings()
