"""Exercise station source drift without modifying production Java or the historical SVG."""
from contextlib import redirect_stdout
import io
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
from urllib.parse import unquote, urlsplit
from urllib.request import url2pathname

import station_layout as layout


class StationLayoutTests(unittest.TestCase):
    def changed(self, name, before, after, error):
        """Read all sources normally except for one mutation of the real file."""
        original = Path.read_text
        target = layout.JAVA / (name + ".java")
        self.assertEqual(original(target, encoding="utf-8").count(before), 1, before)

        def read(path, *args, **kwargs):
            text = original(path, *args, **kwargs)
            return text.replace(before, after) if path == target else text

        with patch.object(Path, "read_text", read), self.assertRaisesRegex(ValueError, error):
            layout.check()

    def test_current_views_and_preview(self):
        with TemporaryDirectory() as tmp, redirect_stdout(io.StringIO()):
            controls, groups = layout.check()
            self.assertEqual([len(group) for group in groups], [9, 1, 27, 36])
            visible = layout.visible_controls(controls, request=True, paged=True, find=True)
            self.assertTrue({"request", "prev", "next", "scrollbar", "findText", "filterButton"} <= visible.keys())
            self.assertFalse({"Supplies", "findButton", "take"} & visible.keys())
            self.assertEqual(set(layout.visible_controls(controls)), {"pin", "sort", "Supplies", "filterButton", "findButton"})
            self.assertEqual(set(layout.visible_controls(controls, overlay=layout.filters(), find=True, buffer=True)),
                             {"pin", "take", "filter panel", "findText", "Find count", "closeFind"})
            for products in (False, True):
                side = layout.visible_controls(controls, side=True, products=products)
                self.assertFalse({"pin", "request", "findText", "take", "scrollbar"} & side.keys())
                self.assertIn("role3", side)
                self.assertEqual("role4" in side, products)
            path = Path(tmp) / "test #1" / "test.svg"
            layout.render(controls, groups, path)
            root = ET.parse(path)
            labels = [node.text for node in root.iter("{http://www.w3.org/2000/svg}text")]
            self.assertEqual(labels.count("Request"), 1)
            self.assertIn("Products", labels)
            self.assertIn("1/3", labels)
            for image in root.iter("{http://www.w3.org/2000/svg}image"):
                uri = urlsplit(image.get("{http://www.w3.org/1999/xlink}href"))
                file = Path(url2pathname(uri.path)) if uri.scheme else path.parent / unquote(uri.path)
                self.assertTrue(file.is_file(), file)

    def test_scrollbar_cannot_be_painted_over_by_background(self):
        background = "super.renderBackground(graphics, mouseX, mouseY, partialTick);"
        bars = "for (var bar : scrollbars) bar.render(graphics, mouseX, mouseY);"
        self.changed("client/StationInventoryScreen", background + "\n        " + bars,
                     bars + "\n        " + background, "scrollbars after the complete background")

    def test_request_overlaps_arrow_only_when_paged(self):
        # Request is 44 wide from x 7 and the previous-page arrow starts at 52 (#636): 46 reaches it.
        self.changed(layout.SCREEN, "leftPos+7,topPos+74,44", "leftPos+7,topPos+74,46", "request overlaps prev")

    def test_bounds_and_active_cells(self):
        for before, after, message in (
            ("leftPos+164,topPos+2,13", "leftPos+170,topPos+2,13", "closeFind.*outside"),
            ("leftPos+171,topPos+89", "leftPos+167,topPos+89", "scrollbar overlaps slot"),
            ("leftPos+111,topPos+74", "leftPos+108,topPos+74", "filterButton overlaps next"),
            ("topPos+74,filters,b", "topPos+74,40,filters,b", "filterButton overlaps slot"),
            ("topPos+2,113,12", "topPos+2,122,12", "findText overlaps Find count"),
            ("topPos + 47, 52", "topPos + 47, 0", "pin.*outside"),
        ):
            with self.subTest(before=before):
                self.changed(layout.SCREEN, before, after, message)

    def test_visibility_and_page_selection(self):
        for before, after in (
            ("request.visible=!showingSides&&!covered&&menu.requestable();", "request.visible=menu.requestable();"),
            ("request.active=menu.getCarried().isEmpty();", "request.active=true;"),
            ("request!=null&&request.visible&&request.active", "request!=null"),
            ("else if(!filterPanel.open()){", "else {"),
            ("boolean covered=filterPanel.open();\n        sort.visible", "boolean covered=false;\n        sort.visible"),
            ("pin.visible=!side;", "pin.visible=true;"),
            ("menu.coverDrawer(true);", "menu.coverDrawer(false);"),
            ("prev.visible=next.visible=!showingSides&&!covered", "prev.visible=next.visible=!showingSides"),
            ("skip((long)filteredPage*PAGE)", "skip(filteredPage)"),
            ("targetPage()-1)));", "targetPage()+1)));"),
        ):
            with self.subTest(before=before):
                self.changed(layout.SCREEN, before, after + " // " + before + "\n", "review layout|direction")

    def test_overlay_and_sides(self):
        self.changed("client/FilterOverlay", "setVisible(true);", "setVisible(false);", "review layout")
        self.changed("client/FilterOverlay", "x + 136, y + 2", "x + 120, y + 2", "reset overlaps done")
        self.changed("client/FilterOverlay", "HEIGHT = 72", "HEIGHT = 73", "filter panel overlaps inventory header")
        self.changed("client/MachineItemSidePanel", "submit,options,available,true",
                     "submit,options,available,false", "review layout")
        self.changed("client/MachineItemSidePanel", "compact?32:45", "compact?29:45", "review layout")
        self.changed("client/StationNeighbourView", "x + 108, y + 41", "x + 100, y + 41", "fromBlock overlaps explore")

    def test_offhand_under_insert(self):
        self.changed("StationPlayerInventory", "inventory,40,layout.mainWidth()+10",
                     "inventory,40,layout.mainWidth()+29", "insert overlaps offhand")

    def test_drawer_addressing(self):
        for before, after in (
            ("i<27; i++) addSlot(StationPlayerInventory", "i<26; i++) addSlot(StationPlayerInventory"),
            ("i<9; i++) addSlot(new DisplaySlot(ghosts", "i<8; i++) addSlot(new DisplaySlot(ghosts"),
            ("for (int i=PAGE; i<MAX_DRAWER;", "addSlot(new DrawerSlot(0)); for (int i=PAGE; i<MAX_DRAWER;"),
            ("EXTRA_DRAWER = 82", "EXTRA_DRAWER = 81"),
            ("!drawerCovered && installed()", "installed()"),
            ("cells[ordinal]=cell;", "cells[ordinal]=ordinal;"),
            ("?ordinal%PAGE:cells[ordinal]", "?ordinal%PAGE:ordinal"),
            ("moved.index=id", "moved.index=cell"),
            ("8+18*(cell%9),90+18", "9+18*(cell%9),90+18"),
        ):
            with self.subTest(before=before):
                self.changed("ProjectTableMenu", before, after, "review layout|Native slot")


if __name__ == "__main__":
    unittest.main()
