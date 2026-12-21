#!/usr/bin/env python3
"""Check the actual table-control coordinates and draw a labelled, non-game layout reconstruction.

Uses only the Python standard library. It reads the Java control bounds rather than maintaining a second list
of button positions. It does not emulate Minecraft, its font, item rendering, narration, or JEI interactions.
Run from anywhere: python scripts/station_layout.py [--render]
"""
from dataclasses import dataclass
from itertools import combinations
from pathlib import Path
import re
import sys
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "coppermine/src/main/java/dev/zythis/coppermine"


@dataclass(frozen=True)
class Box:
    x: int
    y: int
    w: int
    h: int

    def overlaps(self, other):
        return self.x < other.x + other.w and other.x < self.x + self.w and self.y < other.y + other.h and other.y < self.y + self.h


def controls():
    source = (JAVA / "client/ProjectTableScreen.java").read_text()
    pattern = r"(\w+)\s*=\s*addRenderableWidget\(new TableButton\(leftPos\s*\+\s*(\d+),\s*topPos\s*\+\s*(\d+),\s*(\d+),\s*(\d+)"
    result = {name: Box(*map(int, coords)) for name, *coords in re.findall(pattern, source)}
    for name, x, y in re.findall(r"(\w+)\s*=\s*addRenderableWidget\(new PageButton\(leftPos\s*\+\s*(\d+),\s*topPos\s*\+\s*(\d+)", source):
        result[name] = Box(int(x), int(y), 14, 14)
    match = re.search(r"new EditBox\(font,leftPos\+(\d+),topPos\+(\d+),(\d+),(\d+)", source)
    assert match, "Find-field bounds could not be read"
    result["findText"] = Box(*map(int, match.groups()))
    assert set(result) == {"pin", "sort", "prev", "next", "resetSides", "take", "findButton", "findText", "closeFind"}, result
    return result


def slots():
    # These native menu positions are deliberately preserved, including stable off-page/ghost slot IDs.
    source = (JAVA / "ProjectTableMenu.java").read_text()
    normalized = re.sub(r"\s+", "", source)
    for preserved in (
        "newDisplaySlot(result,0,141,34,false)",
        "addPhysical(i,17+18*(i%3),16+18*(i/3))",
        "StationPlayerInventory.playerSlot(inv,9+i,8+18*(i%9),158+18*(i/9),()->playerInventory)",
        "StationPlayerInventory.playerSlot(inv,i,8+18*i,216,()->playerInventory)",
        "DrawerSlot(inti){this(i,i%PAGE);}",
        "ProjectTableEntity.GRID+i,8+18*(cell%9),90+18*(cell/9)",
    ):
        assert preserved in normalized, "Native menu geometry changed; inspect JEI/slot compatibility: " + preserved
    craft = [Box(17 + 18*c, 16 + 18*r, 16, 16) for r in range(3) for c in range(3)]
    result = [Box(141, 34, 16, 16)]
    drawer = [Box(8 + 18*c, 90 + 18*r, 16, 16) for r in range(3) for c in range(9)]
    player = [Box(8 + 18*c, 158 + 18*r, 16, 16) for r in range(3) for c in range(9)]
    player += [Box(8 + 18*c, 216, 16, 16) for c in range(9)]
    return craft, result, drawer, player


def visible_controls(all_controls, side=False, find=False, paged=False, buffer=False):
    names = {"pin"}
    if buffer:
        names.add("take")
    if side:
        names.add("resetSides")
    else:
        names.add("sort")
        if paged:
            names.update(("prev", "next"))
        names.update(("findText", "closeFind") if find else ("findButton",))
    result = {name: all_controls[name] for name in names}
    if side:
        # Reads the shared side editor's physical button dimensions and offsets, not table-specific replacements.
        source = re.sub(r"\s+", "", (JAVA / "client/MachineItemSidePanel.java").read_text())
        assert ".bounds(x+(i%3)*54,y+11+(i/3)*17,52,15)" in source
        assert ".bounds(x+col*cell,y+45+row*17,cell-1,16)" in source
        result.update({f"face{i}": Box(7 + i%3*54, 74 + 11 + i//3*17, 52, 15) for i in range(6)})
        result.update({f"role{i}": Box(7 + i*41, 74 + 45, 40, 16) for i in range(4)})
    return result


def check():
    all_controls = controls()
    craft, output, drawer, player = slots()
    states = 0
    for side in (False, True):
        for find in ((False,) if side else (False, True)):
            for paged in (False, True):
                for buffer in (False, True):
                    buttons = visible_controls(all_controls, side, find, paged, buffer)
                    inventory = craft + output + player + ([] if side else drawer)
                    for a, b in combinations(buttons, 2):
                        assert not buttons[a].overlaps(buttons[b]), f"Overlapping controls in {(side,find,paged,buffer)}: {a}, {b}"
                    for name, box in buttons.items():
                        assert box.x >= 2 and box.y >= 2 and box.x + box.w <= 174 and box.y + box.h <= 238, (name, box)
                        assert not any(box.overlaps(slot) for slot in inventory), f"{name} covers an active inventory slot"
                    states += 1
    source = (JAVA / "client/StationNavigation.java").read_text()
    match = re.search(r"WIDTH\s*=\s*(\d+),\s*GAP\s*=\s*(\d+),\s*ROW\s*=\s*(\d+)", source)
    assert match
    width, gap, row = map(int, match.groups())
    tabs = list(map(int, re.search(r"int\[\] widths=\{([0-9,]+)\}", source).group(1).split(",")))
    assert "List.of(RESERVES,FLUIDS,ENGINES,PRODUCTION)" in source
    assert "List.of(WORKBENCH,SUPPLIES,BELT_SETTINGS,REFINE,SMELT,GRID,GOLEMS)" in source
    for viewport, height in ((320,240), (320,270), (427,267), (640,360), (854,480)):
        anchor = (viewport - 212 - 70 + width + gap)//2
        space = height - 240
        top = max(18, space//2) if space >= 18 else space//2
        for main_width in (176,186):
            left = max(width+gap, min(anchor, viewport-main_width-64))
            x = left-width-gap
            # Bundled FTB toolbar occupies the upper left. JEI pins its buttons at the bottom.
            sidebar = Box(0,0,68,51)
            footer = Box(0,height-30,50,30)
            y = max(top,55) if x < 68 else top
            bottom = min(top+222,height-(30 if x<50 else 2))
            pitch = max(13,min(row,(bottom-y-18-gap-width)//7))
            size = min(width,bottom-y-18-gap-7*pitch)
            art = Box(x+(width-size)//2,bottom-size,size,size)
            header = Box(max(72,x) if top-18 < 51 else x,top-18,sum(tabs)+4,16) if top>=18 and (viewport>=346 or top>=69) else Box(x,y,65,15)
            for rows in range(8):
                rail = Box(x,y+16,width,pitch*rows)
                for first,second in combinations((rail,art,header,sidebar,footer),2):
                    assert not first.overlaps(second), (viewport, height, first, second)
                assert header.x >= 0 and header.x+header.w <= viewport and header.y >= 0
                assert size>=40 and art.y+art.h <= height and left+main_width+64 <= viewport
            card = left+main_width+4
            insert = Box(card+25,top+192,33,17)
            for col in (6,40):
                for i in range(5 if col==6 else 4):
                    assert not insert.overlaps(Box(card+col,top+120+18*i,16,16))
    print(f"PASS: {states} table states, native slots, station tabs, insert and portrait at 5 viewport sizes.")
    return all_controls, (craft, output, drawer, player)


def render(all_controls, groups):
    palette_source = (JAVA / "client/StationUi.java").read_text()
    colors = {name: "#"+value for name, value in re.findall(r"public static final int (\w+)\s*=\s*0xff([0-9a-f]{6})", palette_source)}
    svg = ['<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="1600" height="900" viewBox="0 0 1600 900">',
           '<rect width="1600" height="900" fill="#1f2c29"/>',
           '<style>text{font-family:monospace;font-size:8px} .heading{font-family:sans-serif;font-size:24px;fill:#fff0d3} .note{font-family:sans-serif;font-size:14px;fill:#c4d1bf}</style>',
           '<text x="32" y="36" class="heading">Copperline station interface</text>',
           '<text x="32" y="62" class="note">Layout reconstruction from control bounds · not an in-game capture · item icons and Minecraft font are not simulated</text>']

    def box(b, color, stroke=None):
        svg.append(f'<rect x="{b.x}" y="{b.y}" width="{b.w}" height="{b.h}" fill="{color}"'+(f' stroke="{stroke}" stroke-width="1"' if stroke else '')+'/>')

    def text(x,y,label,color):
        svg.append(f'<text x="{x}" y="{y+7}" fill="{color}">{escape(label)}</text>')

    def plate(w, h, art, portrait=False):
        box(Box(0,0,w,h),colors["EDGE"])
        box(Box(1,1,w-2,h-2),colors["COPPER"])
        box(Box(2,2,w-4,h-4),"#49382c")
        for name, opacity in [(art,1)] + ([] if portrait else [("parchment",.51)]):
            texture=f"../../coppermine/src/main/resources/assets/coppermine/textures/gui/station/{name}.png"
            svg.append(f'<image x="3" y="3" width="{w-6}" height="{h-6}" preserveAspectRatio="xMidYMid slice" opacity="{opacity}" xlink:href="{texture}"/>')
        if not portrait:
            svg.append(f'<rect x="3" y="3" width="{w-6}" height="{h-6}" fill="#fff0cd" opacity=".63"/>')

    for panel, side in enumerate((False,True)):
        svg.append(f'<g transform="translate({36+panel*790},104)">')
        svg.append(f'<text class="note" x="0" y="0">{"Workbench and shared supplies" if not side else "Item sides: secondary controls appear only here"}</text>')
        svg.append('<g transform="translate(0,62) scale(2.65)">')
        art = "ports" if side else "table"
        x = 0
        for label,w in zip(("Station","Reserves","Fluids","Engines","Production"),(51,55,44,51,69)):
            box(Box(x,-18,w,16),"#166357" if not x else "#304e4d",colors["EDGE"])
            text(x+5,-14,label,colors["PANEL_TEXT"])
            x += w+1
        actions = ("Equipment","Item sides","< Tasks") if side else ("Workbench","Refine","Smelt","Craft grid","More...")
        plate(66,18+18*len(actions),"navigation")
        svg.append('<g transform="translate(0,156)">')
        plate(66,66,art,portrait=True)
        svg.append('</g>')
        text(6,5,"More" if side else "Station",colors["INK"])
        for i,label in enumerate(actions):
            selected = i==(1 if side else 0)
            box(Box(2,16+18*i,62,16),"#166357" if selected else "#304e4d",colors["EDGE"])
            if selected:
                box(Box(3,18+18*i,2,12),colors["WARNING"])
            text(7,20+18*i,label,colors["PANEL_TEXT"])
        svg.append('<g transform="translate(70,0)">')
        plate(176,240,art)
        text(8,5,"Item sides" if side else "Advanced Refinery",colors["INK"])
        box(Box(7,14,162,57),colors["PANEL"])
        box(Box(75,14,56,57),colors["PAPER"])
        text(83,18,"Pinned",colors["INK"])
        text(134,19,"Result",colors["PANEL_TEXT"])
        box(Box(80,35,39,3),"#9a9b85")
        box(Box(119,33,3,7),"#9a9b85")
        if not side:
            box(Box(4,73,168,16),colors["PANEL"])
            text(8,77,"Supplies",colors["PANEL_TEXT"])
            text(69,77,"1/9",colors["PANEL_TEXT"])
        text(8,147,"Inventory",colors["INK"])
        for slot in groups[0]+groups[1]+groups[3]+([] if side else groups[2]):
            box(Box(slot.x-1,slot.y-1,18,18),"#614638")
            box(slot,"#af9c7e")
        labels={"pin":"Unpin","sort":"Sort","findButton":"Find","prev":"<","next":">","resetSides":"Reset","take":"Take"}
        if side:
            text(8,74,"Front: South",colors["INK"])
            labels.update({f"face{i}":v for i,v in enumerate(("Left E","Front S","Right W","Top U","Back N","Base D"))})
            labels.update({f"role{i}":v for i,v in enumerate(("Storage","Input","Output","Off"))})
            text(8,136,"Front: accepts supplies",colors["INK"])
        for name,b in visible_controls(all_controls,side=side,paged=True,buffer=True).items():
            box(b,"#304e4d",colors["EDGE"])
            label=labels.get(name,name)
            text(b.x+(b.w-len(label)*4.8)/2,b.y+(b.h-8)/2,label,colors["PANEL_TEXT"])
        svg.append('</g></g></g>')
    svg.append('<text x="32" y="884" class="note">Native item slots, page IDs and JEI transfer paths stay in place. Capabilities, live status, and inventory actions use distinct regions.</text></svg>')
    path=ROOT / "docs/audits/station-ui-layout.svg"
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text("\n".join(svg))
    print("Wrote",path.relative_to(ROOT))


if __name__ == "__main__":
    current_controls, current_slots = check()
    if "--render" in sys.argv:
        render(current_controls, current_slots)
