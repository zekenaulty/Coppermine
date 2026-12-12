#!/usr/bin/env python3
"""Render the actual Minecraft-baked cuboids exported by ClockworkModelExport.

This is a geometry inspection plate, not an in-game screenshot. Run the Java
exporter with the demo runtime classpath first, then pass its JSON and output PNG.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.colors import to_rgb
from mpl_toolkits.mplot3d.art3d import Poly3DCollection
import numpy as np

FACES = ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1),
         (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3))
PAINT = dict(assembly="#d9a441", mixer="#4fb3a9", press="#c0503a",
             artisan="#9a6bd1", gardener="#6db34a")
MATERIALS = dict(body="#e0ddd0", steel="#707d79", tread="#384743",
                 brass="#d4aa5e", eyes="#bdebf1", eye="#bdebf1")
LABELS = dict(assembly="ASSEMBLY\nTool rail + inspection loupe", mixer="MIXER\nVessel + drive spindle",
              press="PRESS\nShoulder yoke + twin rams", artisan="ARTISAN\nTool rack + work dial",
              gardener="GARDENER\nWater tank + seed hopper")


def draw(ax, cubes, role, rear=False):
    polygons, colors = [], []
    light = np.array([-0.5, 0.5, 1.5])
    light /= np.linalg.norm(light)
    for cube in cubes:
        raw = np.asarray(cube["vertices"])
        verts = np.stack((raw[:, 0], -raw[:, 2], raw[:, 1]), axis=1)
        color = PAINT[role] if cube["material"] == "paint" else MATERIALS.get(cube["material"], "#d8d4c5")
        base = np.asarray(to_rgb(color))
        for indices in FACES:
            face = verts[list(indices)]
            normal = np.cross(face[1] - face[0], face[2] - face[0])
            norm = np.linalg.norm(normal)
            shade = 0.66 + 0.32 * abs(np.dot(normal / max(norm, 1e-10), light))
            polygons.append(face)
            colors.append(np.clip(base * shade, 0, 1))
    ax.add_collection3d(Poly3DCollection(polygons, facecolors=colors,
        edgecolors=(0.07, 0.12, 0.11, 0.65), linewidths=0.22, zsort="average"))
    ax.set(xlim=(-0.75, 0.75), ylim=(-0.64, 0.64), zlim=(0.26, 1.75))
    ax.set_box_aspect((1.5, 1.28, 1.49))
    ax.view_init(elev=12, azim=-124 if rear else 56)
    ax.set_proj_type("ortho")
    ax.set_axis_off()
    ax.set_facecolor("#1f2e2a")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("geometry", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    payload = json.loads(args.geometry.read_text())
    fig = plt.figure(figsize=(20, 10), facecolor="#1f2e2a")
    fig.text(.035, .965, "COPPERLINE  /  CLOCKWORK GOLEMS", color="#f0e8d5", fontsize=23, weight="bold")
    fig.text(.035, .929, "Actual Minecraft-baked geometry · diagnostic flat materials · no game lighting or held-item render",
             color="#b9c8bb", fontsize=12)
    for i, (role, cubes) in enumerate(payload["roles"].items()):
        for rear in (False, True):
            ax = fig.add_subplot(2, 5, i + 1 + 5 * int(rear), projection="3d")
            draw(ax, cubes, role, rear)
            if not rear:
                ax.set_title(LABELS[role], color=PAINT[role], fontsize=12, pad=0, weight="bold")
    fig.text(.035, .49, "REAR CLOCKWORK", color="#b9c8bb", fontsize=11, weight="bold")
    fig.text(.035, .035, "Shared silhouette: tracked base, box torso, binocular head, articulated grippers.  Role identity: silhouette + mechanism + paint.",
             color="#c9d3c6", fontsize=12)
    fig.subplots_adjust(left=.005, right=.995, bottom=.065, top=.865, wspace=-.11, hspace=.08)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(args.output, dpi=140, facecolor=fig.get_facecolor())
    plt.close(fig)
    print(f"Wrote {args.output} ({sum(map(len, payload['roles'].values()))} baked cuboids across five roles)")


if __name__ == "__main__":
    main()
