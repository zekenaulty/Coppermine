#!/usr/bin/env python3
"""Check station layout assumptions against Java and optionally draw a schematic.

Run from anywhere with Python 3.11+. This checks source contracts and geometry.
Use the separate bitmap label probe and a client for text and JEI behavior.
"""
import argparse
from dataclasses import dataclass
from itertools import combinations, product
import json
import os
from pathlib import Path
import re
from urllib.parse import quote
from xml.sax.saxutils import escape, quoteattr

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "coppermine/src/main/java/dev/zythis/coppermine"
ASSETS = ROOT / "coppermine/src/main/resources/assets/coppermine"
SCREEN = "client/ProjectTableScreen"


@dataclass(frozen=True)
class Box:
    x: int
    y: int
    w: int
    h: int

    def overlaps(self, other):
        return (self.x < other.x + other.w and other.x < self.x + self.w
                and self.y < other.y + other.h and other.y < self.y + self.h)

    def contains(self, other):
        return (self.x <= other.x and self.y <= other.y and other.w > 0 and other.h > 0
                and other.x + other.w <= self.x + self.w and other.y + other.h <= self.y + self.h)


def require(ok, message):
    if not ok:
        raise ValueError(message)


def source(name, *contracts):
    """Fail on drift in Java rules the model depends on, ignoring comments and whitespace."""
    java = (JAVA / (name + ".java")).read_text(encoding="utf-8")
    code = re.sub(r"/\*.*?\*/|//[^\n]*", "", java, flags=re.S)
    code = re.sub(r"\s+", "", code)
    for contract in contracts:
        require(contract in code, f"{name}: review layout assumption {contract}")
    return code


def numbers(code, pattern):
    matches = re.findall(pattern, code)
    require(len(matches) == 1, f"Expected one source match for {pattern}, got {len(matches)}")
    return (int(matches[0]),) if isinstance(matches[0], str) else tuple(map(int, matches[0]))


def controls():
    screen = source(SCREEN,
        "PAGE=ProjectTableEntity.PAGE;",
        "filterButton.active=menu.getCarried().isEmpty();", "findButton.active=menu.getCarried().isEmpty();",
        "request.visible=!showingSides&&!covered&&menu.requestable();",
        "request.active=menu.getCarried().isEmpty();",
        "request!=null&&request.visible&&request.active?new",
        "request.getX(),request.getY(),request.getWidth(),request.getHeight()",
        "elseif(!filterPanel.open()){if(!menu.requestable())g.drawString(font,StationUi.text(\"supplies\",\"Supplies\"),8,77,",
        "pin.visible=!side;", "take.visible=!side&&!stock.isEmpty();", "resetSides.visible=side;",
        "if(side&&finding)hideFind();", "if(side)filterPanel.close();",
        "booleancovered=filterPanel.open();findButton.visible=!finding&&!menu.showingSides()&&!covered;",
        "findText.visible=closeFind.visible=finding;",
        "filterButton.visible=!menu.showingSides()&&!covered;",
        "booleancovered=filterPanel.open();sort.visible=!showingSides&&!covered;",
        "menu.coverDrawer(true);filterPanel.show();", "menu.coverDrawer(false);updateMatches(true);",
        "prev.visible=next.visible=!showingSides&&!covered&&viewPages()>1;",
        "prev.active=sort.active&&targetPage()>0;", "next.active=sort.active&&targetPage()+1<viewPages();",
        "sort.active=menu.getCarried().isEmpty();",
        "this::viewPages,this::targetPage,this::requestPage,()->menu.getCarried().isEmpty(),"
        "()->!menu.showingSides()&&!filterPanel.open()",
        "returnsearching()||filters.active();",
        "filtering()?Math.max(1,Math.ceilDiv(shown.size(),PAGE)):menu.pages()",
        "skip((long)filteredPage*PAGE).limit(PAGE)", "if(filtering())returnfilteredPage;",
        "if(!menu.getCarried().isEmpty()||page<0||page>=viewPages()||page==targetPage())return;",
        "if(filtering()){filteredPage=page;applyView();return;}",
        "sendAction(ProjectTableMenu.SELECT_DRAWER_PAGE+page);",
        "if(viewPages()>1)StationUi.pageLabel(g,font,targetPage(),viewPages(),80,77,28,",
        "g.drawCenteredString(font,counter,142,4,")
    source("client/FilterOverlay", "this(x,y,14,view,press);", "super(x,y,12,height,")
    bar = source("client/PageScrollbar", "returnshown.getAsBoolean()&&pages.getAsInt()>1;")
    bar_width, = numbers(bar, r"intWIDTH=(\d+);")
    page_size = numbers(screen, r"super\(x,y,(\d+),(\d+),name,press,DEFAULT_NARRATION\)")
    result = {}
    for name, kind, x, y, args in re.findall(
            r"(\w+)=addRenderableWidget\(new([\w.]+)\((?:font,)?leftPos\+(\d+),topPos\+(\d+),([^;]+)", screen):
        if kind == "PageButton":
            size = page_size
            direction = {"prev": "-1", "next": "+1"}.get(name)
            require(f"requestPage(targetPage(){direction})" in args, f"{name}: wrong page direction")
        elif kind == "FilterOverlay.Toggle":
            toggle = re.fullmatch(r"(?:(\d+),)?filters,b->openFilters\(\)\)\)", args)
            require(toggle, "Review filter toggle arguments")
            size = (12, int(toggle[1] or 14))
        else:
            require(kind in ("TableButton", "EditBox"), f"Unknown widget {name}: {kind}")
            size = tuple(map(int, args.split(",")[:2]))
        if name == "request":
            require("sendAction(ProjectTableMenu.OPEN_REQUEST)" in args, "Request no longer opens the request screen")
        require(name not in result, f"Duplicate table control {name}")
        result[name] = Box(int(x), int(y), *size)
    expected = {"pin", "sort", "prev", "next", "resetSides", "take", "request",
                "findButton", "findText", "closeFind", "filterButton"}
    require(set(result) == expected and screen.count("addRenderableWidget(new") == len(expected),
            f"Review table controls: {sorted(set(result) ^ expected)}")
    x, y, height = numbers(screen, r"newPageScrollbar\(leftPos\+(\d+),topPos\+(\d+),(\d+),")
    result["scrollbar"] = Box(x, y, bar_width, height)
    return result


def slots():
    # Match the native slot layout in registration order. Menu indices survive paging and filtering.
    menu = source("ProjectTableMenu",
        "DRAWER=10,PLAYER=37,END_PLAYER=73;", "EXTRA_DRAWER=82,PAGE=ProjectTableEntity.PAGE;",
        "DrawerSlot(inti){this(i,i%PAGE);}",
        "ProjectTableEntity.GRID+i,8+18*(cell%9),90+18*(cell/9)",
        "returnordinal<PAGE?DRAWER+ordinal:EXTRA_DRAWER+ordinal-PAGE;",
        "return!showingSides()&&!drawerCovered&&installed()&&(filteredCells==null?ordinal/PAGE==page():filteredCells[ordinal]>=0);",
        "cells[ordinal]=cell;", "intcell=cells==null||cells[ordinal]<0?ordinal%PAGE:cells[ordinal];",
        "intid=drawerMenuSlot(ordinal);", "newDrawerSlot(ordinal,cell);moved.index=id;slots.set(id,moved);",
        "returntable!=null||!showingSides();", "returnlive()&&(table!=null||!showingSides());")
    source("ProjectTableEntity", "GRID=9,PAGE=27,")
    # These loops must be contiguous. Even an extra hidden slot shifts every later ID.
    result = "addSlot(newDisplaySlot(result,0,141,34,false)"
    before, found, rest = menu.partition(result)
    require(found and "addSlot(" not in before, "Native slot 0 must be the result")
    registrations = (
        "for(inti=0;i<9;i++)addPhysical(i,17+18*(i%3),16+18*(i/3));",
        "for(inti=0;i<PAGE;i++)addSlot(newDrawerSlot(i));",
        "for(inti=0;i<27;i++)addSlot(StationPlayerInventory.playerSlot(inv,9+i,8+18*(i%9),158+18*(i/9),()->playerInventory));",
        "for(inti=0;i<9;i++)addSlot(StationPlayerInventory.playerSlot(inv,i,8+18*i,216,()->playerInventory));",
        "for(inti=0;i<9;i++)addSlot(newDisplaySlot(ghosts,i,-10000,-10000,true));",
        "for(inti=PAGE;i<MAX_DRAWER;i++)addSlot(newDrawerSlot(i));",
    )
    _, found, rest = rest.partition("});")
    for registration in registrations:
        require(found and rest.startswith(registration), "Native slot order or geometry changed at " + registration)
        rest = rest[len(registration):]

    def grid(x, y, cols, rows):
        return [Box(x + 18*c, y + 18*r, 16, 16) for r in range(rows) for c in range(cols)]

    return grid(17, 16, 3, 3), [Box(141, 34, 16, 16)], grid(8, 90, 9, 3), grid(8, 158, 9, 3) + grid(8, 216, 9, 1)


def child_buttons(code, x, y):
    """Buttons positioned relative to a shared panel's origin."""
    return {name: Box(x + int(dx or 0), y + int(dy), int(w), int(h))
            for name, dx, dy, w, h in re.findall(
                r"(\w+)=StationUi\.button\(.*?\.bounds\(x(?:\+(\d+))?,y\+(\d+),(\d+),(\d+)\)", code)}


def filters():
    x, y = numbers(source(SCREEN), r"newFilterOverlay\(leftPos\+(\d+),topPos\+(\d+),")
    overlay = source("client/FilterOverlay",
        "newCategoryButton(x+4+(i%3)*58,y+16+(i/3)*14,category)",
        "super(x,y,56,13,category.label()", "widget.visible=shown;",
        "voidshow(){open=true;refreshMods();sync();setVisible(true);}",
        "open=false;setVisible(false);closed.run();", "StationUi.line(g,font,title,x+4,y+4,90,")
    panel = Box(x, y, *numbers(overlay, r"intWIDTH=(\d+),HEIGHT=(\d+);"))
    buttons = child_buttons(overlay, x, y)
    require(set(buttons) == {"reset", "done", "previousMod", "nextMod", "mod"}, "Review filter controls")
    source("ItemFilters", "BUILDING,ORES_METALS,MACHINERY,COMPONENTS,SEEDS_CROPS,FOOD,TOOLS,EQUIPMENT,MISC;")
    buttons.update({f"category{i}": Box(x+4+i%3*58, y+16+i//3*14, 56, 13) for i in range(9)})
    buttons["title"] = Box(x+4, y+4, 90, 9)
    check_boxes("filter panel", panel, buttons)
    return panel


def sides(products):
    screen = source(SCREEN, "r->r!=PortMode.PRODUCTS||menu.supportsProducts()")
    x, y = numbers(screen, r"newStationNeighbourView\(leftPos\+(\d+),topPos\+(\d+),")
    view = source("client/StationNeighbourView", "returnx+i%3*54;", "returny+i/3*20;")
    size = numbers(view, r"intW=(\d+),H=(\d+),")
    buttons = child_buttons(view, x, y)
    require(set(buttons) == {"toBlock", "fromBlock", "explore"}, "Review neighbour controls")
    buttons.update({f"tile{i}": Box(x+i%3*54, y+i//3*20, *size) for i in range(6)})
    # sync() moves and resizes buttons after construction when the fifth role is available.
    x, y = numbers(screen, r"newMachineItemSidePanel<>\(leftPos\+(\d+),topPos\+(\d+),")
    source("client/MachineItemSidePanel",
        "this(x,y,add,front,read,submit,options,available,true);", "this.compactChoices=compactChoices;",
        "compact=compactChoices&&displayed.size()==5;", ".bounds(x+(i%3)*54,y+11+(i/3)*17,52,15)",
        "b.setY(y+(compact?2:11)+(i/3)*(compact?15:17));b.setHeight(compact?13:15);",
        "columns=compact?3:4,row=index/columns,col=index%columns,n=Math.min(columns,displayed.size()-row*columns),cell=164/n;",
        "b.setPosition(x+col*cell,y+(compact?32:45)+row*(compact?15:17));b.setWidth(cell-1);b.setHeight(compact?14:16);")
    for i in range(6):
        top = y + (2 if products else 11) + i//3 * (15 if products else 17)
        buttons[f"face{i}"] = Box(x + i%3*54, top, 52, 13 if products else 15)
    for row, count in enumerate((3, 2) if products else (4,)):
        cell = 164 // count
        for i in range(count):
            buttons[f"role{row*3+i}"] = Box(x+i*cell, y+(32+row*15 if products else 45), cell-1, 14 if products else 16)
    return buttons


def visible_controls(all_controls, *, side=False, products=False, find=False, paged=False,
                     buffer=False, request=False, overlay=None):
    if side:
        return {"resetSides": all_controls["resetSides"], **sides(products)}
    names = ["pin"]
    if buffer:
        names.append("take")
    extra = {}
    if find:
        names.extend(("findText", "closeFind"))
        extra["Find count"] = Box(120, 4, 44, 9)
    if overlay:
        extra["filter panel"] = overlay
    else:
        names.extend(("filterButton", "sort"))
        if not find:
            names.append("findButton")
        if request:
            names.append("request")
        else:
            extra["Supplies"] = Box(8, 77, 43, 9)
        if paged:
            names.extend(("prev", "next", "scrollbar"))
            extra["page counter"] = Box(66, 77, 28, 9)
    return {**{name: all_controls[name] for name in names}, **extra}


def check_boxes(state, bounds, boxes):
    for name, box in boxes.items():
        require(bounds.contains(box), f"{state}: {name} {box} outside {bounds}")
    for (a, first), (b, second) in combinations(boxes.items(), 2):
        if first.overlaps(second):
            raise ValueError(f"{state}: {a} overlaps {b}")


def check():
    buttons = controls()
    craft, output, drawer, player = groups = slots()
    menu = source("ProjectTableMenu")
    width, = numbers(menu, r"LAYOUT=newStationPlayerInventory.Layout\((\d+),8,158,216,92\);")
    height, = numbers(source(SCREEN, "imageWidth=ProjectTableMenu.LAYOUT.mainWidth();"), r"imageHeight=(\d+);")
    bounds = Box(2, 2, width - 4, height - 4)
    source("client/StationPlayerInventoryUi", "headerX=left+layout.playerX()-1;",
           "headerY=top+layout.inventoryY()-13;", ".bounds(headerX+134,headerY,28,12)")
    panel = filters()
    states = 0

    def verify(active, **state):
        nonlocal states
        visible = visible_controls(buttons, **state)
        visible["inventory header"] = Box(7, 145, 162, 12)
        visible.update({f"slot {i}": slot for i, slot in enumerate(active)})
        check_boxes(state, bounds, visible)
        states += 1

    # A filter panel covers all drawer slots and toolbar actions, even during Find.
    # Item sides replaces BOTH crafting and drawer slots. The player inventory stays.
    for find, buffer in product((False, True), repeat=2):
        verify(craft + output + player, find=find, buffer=buffer, overlay=panel)
        for paged, request in product((False, True), repeat=2):
            verify(craft + output + drawer + player, find=find, buffer=buffer, paged=paged, request=request)
    for products in (False, True):
        verify(player, side=True, products=products)
    check_navigation(width, height)
    print(f"PASS: {states} table states, native slots, tabs, insert and portrait at {len(VIEWPORTS)} viewport sizes.")
    return buttons, groups


VIEWPORTS = ((320, 240), (320, 270), (427, 240), (427, 267), (640, 360), (854, 480))


def check_navigation(table_width, table_height):
    nav = source("client/StationNavigation", "List.of(RESERVES,FLUIDS,ENGINES,PRODUCTION)",
                 "List.of(WORKBENCH,SUPPLIES,BELT_SETTINGS,REFINE,SMELT,GRID,GOLEMS)",
                 "List.of(EQUIPMENT,COMPONENTS,ROUTING,CHANNELS,COMPANION)",
                 "compact=top<18||screen!=null&&screen.width<346&&top<69;",
                 "portraitBottom=preferredY+222;", "pitch=Math.clamp((available-WIDTH)/7,13,ROW);",
                 "portraitSize=Math.min(WIDTH,available-7*pitch);",
                 "b.setWidth(13);b.setHeight(15);b.setX(x+i*13);")
    width, gap, row = numbers(nav, r"WIDTH=(\d+),GAP=(\d+),ROW=(\d+)")
    tabs = numbers(nav, r"int\[\]widths=\{(\d+),(\d+),(\d+),(\d+),(\d+)\}")
    require(sum(tabs)+4 == 274, "Review header width and JEI exclusion area")
    inventory = source("client/StationPlayerInventoryUi", "cardX=left+layout.mainWidth()+4;",
                       "cardY=top+layout.equipmentY();", ".bounds(cardX+25,cardY+100,cardWidth-27,17)")
    equipment = source("StationPlayerInventory",
                       "ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};",
                       'CURIO_KEYS={"back","belt","feet","charm"};')
    armor = numbers(equipment, r"newSlot\(inventory,39-i,layout.mainWidth\(\)\+(\d+),layout.equipmentY\(\)\+(\d+)\+i\*18\)")
    curio = numbers(equipment, r"intx=layout.mainWidth\(\)\+(\d+),y=layout.equipmentY\(\)\+(\d+)\+i\*18;")
    hand = numbers(equipment, r"newSlot\(inventory,40,layout.mainWidth\(\)\+(\d+),layout.equipmentY\(\)\+(\d+)\)")
    source("AdvancedRefineryMenu", "newStationPlayerInventory.Layout(186,12,142,200,92)")
    max_card, min_card = numbers(inventory, r"intWIDTH=(\d+),MIN_WIDTH=(\d+),")
    station = source("client/StationInventoryScreen", "width-212-4-StationPlayerInventoryUi.WIDTH+rail",
                     "Math.max(rail,Math.min(anchor,width-imageWidth-right))")
    # A correct hit box can still disappear under the drawer wash or Belt paper (#867).
    require("super.renderBackground(graphics,mouseX,mouseY,partialTick);"
            "for(varbar:scrollbars)bar.render(graphics,mouseX,mouseY);" in station,
            "Draw station scrollbars after the complete background")
    require(table_height == 240, "Review station footprint")
    for viewport, height in VIEWPORTS:
        anchor = (viewport - 212 - 4 - max_card + width + gap)//2
        space = height - table_height
        top = max(18, space//2) if space >= 18 else space//2
        for main_width in (table_width, 186):
            left = max(width+gap, min(anchor, viewport-main_width-4-min_card))
            x = left-width-gap
            # Bundled FTB toolbar occupies the upper left. JEI pins its buttons at the bottom.
            sidebar = Box(0, 0, 68, 51)
            footer = Box(0, height-30, 50, 30)
            y = max(top, 51+gap) if x < 68 else top
            bottom = min(top+222, height-(30 if x < 50 else 2))
            pitch = max(13, min(row, (bottom-y-18-gap-width)//7))
            size = min(width, bottom-y-18-gap-7*pitch)
            require(size >= 40, "Station portrait too small")
            art = Box(x+(width-size)//2, bottom-size, size, size)
            compact = top < 18 or (viewport < 346 and top < 69)
            header = Box(x, y, 65, 15) if compact else Box(max(68+gap, x) if top-18 < 51 else x, top-18, 274, 16)
            card = left+main_width+4
            card_width = min(max_card, viewport-card)
            require(card_width >= min_card, f"Equipment card clipped at {viewport}")
            boxes = dict(rail=Box(x, y+16, width, 7*pitch), art=art, header=header,
                         sidebar=sidebar, footer=footer, station=Box(left, top, main_width, table_height),
                         insert=Box(card+25, top+192, card_width-27, 17))
            for group, (dx, dy), rows in (("armor", armor, 4), ("curio", curio, 4), ("offhand", hand, 1)):
                for i in range(rows):
                    boxes[f"{group} {i}"] = Box(left+main_width+dx, top+92+dy+18*i, 16, 16)
            check_boxes((viewport, height), Box(0, 0, viewport, height), boxes)


def render(all_controls, groups, path):
    """Draw the checked coordinates without overwriting the dated audit by default."""
    path = path.resolve()
    palette = (JAVA / "client/StationUi.java").read_text(encoding="utf-8")
    colors = {name: "#"+value for name, value in re.findall(r"public static final int (\w+)\s*=\s*0xff([0-9a-f]{6})", palette)}
    theme = json.loads((ASSETS / "station_theme.json").read_text(encoding="utf-8"))
    colors.update({name.upper(): value for name, value in theme["text"].items()})
    require(all(re.fullmatch("#[0-9a-fA-F]{6}", value) for value in colors.values()), "Invalid station theme")
    width, = numbers(source("ProjectTableMenu"), r"LAYOUT=newStationPlayerInventory.Layout\((\d+),")
    svg = ['<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="1600" height="900" viewBox="0 0 1600 900">',
           '<rect width="1600" height="900" fill="#1f2c29"/>',
           '<style>text{font-family:monospace;font-size:8px} .heading{font-family:sans-serif;font-size:24px;fill:#fff0d3} .note{font-family:sans-serif;font-size:14px;fill:#c4d1bf}</style>',
           '<text x="32" y="36" class="heading">Coppermine station interface</text>',
           '<text x="32" y="62" class="note">Source layout schematic · Minecraft font, item icons, tooltips and JEI require separate checks</text>']

    def box(b, color, stroke=None):
        svg.append(f'<rect x="{b.x}" y="{b.y}" width="{b.w}" height="{b.h}" fill="{color}"'+(f' stroke="{stroke}" stroke-width="1"' if stroke else '')+'/>')

    def text(x,y,label,color):
        svg.append(f'<text x="{x}" y="{y+7}" fill="{color}">{escape(label)}</text>')

    def plate(w, h, art, portrait=False):
        box(Box(0,0,w,h),colors["EDGE"])
        box(Box(1,1,w-2,h-2),colors["COPPER"])
        box(Box(2,2,w-4,h-4),"#49382c")
        for name, opacity in [(art,1)] + ([] if portrait else [("parchment",.51)]):
            texture = ASSETS / "textures/gui/station" / f"{name}.png"
            require(texture.is_file(), f"Missing station art: {texture}")
            try:
                href = quote(Path(os.path.relpath(texture, path.parent)).as_posix())
            except ValueError:  # Separate Windows drives have no relative path.
                href = texture.as_uri()
            svg.append(f'<image x="3" y="3" width="{w-6}" height="{h-6}" preserveAspectRatio="xMidYMid slice" opacity="{opacity}" xlink:href={quoteattr(href)}/>')
        if not portrait:
            svg.append(f'<rect x="3" y="3" width="{w-6}" height="{h-6}" fill="#fff0cd" opacity=".63"/>')

    for panel, side in enumerate((False,True)):
        svg.append(f'<g transform="translate({36+panel*790},104)">')
        svg.append(f'<text class="note" x="0" y="0">{"Advanced Refinery with crew and drawer pages" if not side else "Item sides with Products and a connected conduit"}</text>')
        svg.append('<g transform="translate(0,62) scale(2.65)">')
        art = "ports" if side else "table"
        x = 0
        for label,w in zip(("Station","Reserves","Fluids","Engines","Production"),(51,55,44,51,69)):
            box(Box(x,-18,w,16),"#166357" if not x else "#304e4d",colors["EDGE"])
            text(x+5,-14,label,colors["PANEL_TEXT"])
            x += w+1
        actions = ("Equipment","Components","Item sides","Channels","< Tasks") if side else ("Workbench","Refine","Smelt","More...")
        plate(66,18+18*len(actions),"navigation")
        svg.append('<g transform="translate(0,156)">')
        plate(66,66,art,portrait=True)
        svg.append('</g>')
        text(6,5,"More" if side else "Station",colors["INK"])
        for i,label in enumerate(actions):
            selected = i==(2 if side else 0)
            box(Box(2,16+18*i,62,16),"#166357" if selected else "#304e4d",colors["EDGE"])
            if selected:
                box(Box(3,18+18*i,2,12),colors["WARNING"])
            text(7,20+18*i,label,colors["PANEL_TEXT"])
        svg.append('<g transform="translate(70,0)">')
        plate(width,240,art)
        text(8,5,"Item sides" if side else "Advanced Refinery",colors["INK"])
        box(Box(7,14,170,57),colors["PANEL"])
        if not side:
            box(Box(75,14,56,57),colors["PAPER"])
            text(83,18,"Pinned",colors["INK"])
            text(134,19,"Result",colors["PANEL_TEXT"])
            box(Box(80,35,39,3),"#9a9b85")
            box(Box(119,33,3,7),"#9a9b85")
            box(Box(4,73,176,16),colors["PANEL"])
        text(8,147,"Inventory",colors["INK"])
        for slot in groups[3] + ([] if side else groups[0]+groups[1]+groups[2]):
            box(Box(slot.x-1,slot.y-1,18,18),"#614638")
            box(slot,"#af9c7e")
        labels = {"pin":"Unpin", "sort":"Sort", "findButton":"Find", "prev":"<", "next":">",
                  "resetSides":"Reset", "take":"Take", "request":"Request", "page counter":"1/3",
                  "filterButton":"▽", "scrollbar":"", "toBlock":"To block", "fromBlock":"From block", "explore":"Explore"}
        if side:
            for i, label in enumerate(("Left E","Front N","Right W","Top U","Back S","Bottom D")):
                labels[f"face{i}"] = labels[f"tile{i}"] = label
            labels.update({f"role{i}": v for i, v in enumerate(("Store","Input","Output","Off","Products"))})
        for name,b in visible_controls(all_controls, side=side, products=True, paged=True, buffer=True, request=True).items():
            box(b,"#304e4d",colors["EDGE"])
            label=labels[name]
            text(b.x+(b.w-len(label)*4.8)/2,b.y+(b.h-8)/2,label,colors["PANEL_TEXT"])
        svg.append('</g></g></g>')
    svg.append('</svg>')
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text("\n".join(svg)+"\n", encoding="utf-8")
    print("Wrote", path)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--render", type=Path, nargs="?", const=ROOT / ".local/station-ui-layout.svg")
    args = parser.parse_args()
    current_controls, current_slots = check()
    if args.render:
        render(current_controls, current_slots, args.render)
