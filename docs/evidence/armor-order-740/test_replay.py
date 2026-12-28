"""Mutate copies of the fixture receipts to test the offline rejection paths."""
from pathlib import Path
import json
import tempfile
import unittest

from replay import HERE, reports


class Ledger(unittest.TestCase):
    def setUp(self):
        tmp=tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder=Path(tmp.name)
        for f in (HERE/"receipts").iterdir():
            (self.folder/f.name).write_bytes(f.read_bytes())

    def reject(self):
        with self.assertRaises(ValueError):
            list(reports(self.folder))

    def turn(self,prefix,column,new):
        f=self.folder/"turns.rows"
        lines=f.read_text().splitlines()
        index=next(n for n,v in enumerate(lines) if v.startswith(prefix+" "))
        row=lines[index].split()
        self.assertNotEqual(row[column],str(new))
        row[column]=str(new)
        lines[index]=" ".join(row)
        f.write_text("\n".join(lines)+"\n")
        self.reject()

    def history(self,key,inner,value):
        f=self.folder/"states.tsv"
        lines=f.read_text().splitlines()
        n=next(i for i,v in enumerate(lines) if v.startswith("prepaid-single\tend\t"))
        route,label,payload=lines[n].split("\t")
        s=json.loads(payload)
        gear=s["components"]["minecraft:custom_data"]["CopperEquipment"]
        self.assertNotEqual(gear[key][inner],value)
        gear[key][inner]=value
        lines[n]="\t".join((route,label,json.dumps(s)))
        f.write_text("\n".join(lines)+"\n")
        self.reject()

    def test_original(self):
        for name,text in reports(self.folder):
            self.assertEqual(text,(HERE/name).read_text())

    def test_extra_charge(self):
        self.turn("reverse-single 6 13",6,4)

    def test_lost_revival(self):
        self.turn("reverse-single 7 13",6,0)

    def test_wrong_batch_value(self):
        self.turn("forward-single 0 11",5,64)

    def test_free_step(self):
        self.turn("forward-shift 1 0",6,0)

    def test_armor_exceeds_cap(self):
        self.turn("forward-single 1 0",12,2.001)

    def test_missing_terminal_probe(self):
        self.turn("forward-single -2 0",1,24)

    def test_new_credit_at_core_only_position(self):
        self.history("ArmorCredits","minecraft:diamond",[0,22])

    def test_double_charge(self):
        self.history("Investments","minecraft:diamond",24)

    def test_lost_identity(self):
        self.history("Id",0,1)
