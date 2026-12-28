"""Check that false success paths in the recorded proof stay closed."""
import unittest
from verify import HERE, dataset, verify


class Receipts(unittest.TestCase):
    def setUp(self):
        self.saves,self.streams=dataset(HERE/"receipts/candidate")

    def reject(self):
        with self.assertRaises(ValueError):
            verify("candidate",self.saves,self.streams)

    def replace(self,phase,prefix,field,value):
        rows=self.streams[phase]
        n=next(i for i,line in enumerate(rows) if line.startswith(prefix+" "))
        fields=rows[n].split()
        self.assertNotEqual(fields[field],value)
        fields[field]=value
        rows[n]=" ".join(fields)
        self.reject()

    def test_valid(self):
        self.assertEqual(len(verify("candidate",self.saves,self.streams)),9)

    def test_duplicate(self):
        self.saves[3]["pieces"].append(self.saves[3]["pieces"][0])
        self.reject()

    def test_identity(self):
        self.saves[2]["pieces"][1]["components"]["minecraft:custom_data"]["CopperEquipment"]["Id"][-1]+=1
        self.reject()

    def test_credit_interval(self):
        self.saves[3]["pieces"][1]["components"]["minecraft:custom_data"]["CopperEquipment"]["ArmorCredits"]["minecraft:gold_ingot"]=[1,2]
        self.reject()

    def test_partial_repair(self):
        self.saves[2]["pieces"][0]["components"]["minecraft:damage"]+=1
        self.reject()

    def test_stale_attributes(self):
        self.replace(1,"settled 0",6,"7")

    def test_wrong_source(self):
        self.replace(2,"incoming",1,"fall")

    def test_worn_practice(self):
        self.replace(2,"settled 1",16,"2315")

    def test_free_repair(self):
        self.replace(2,"quote 1",4,"0")

    def test_fraction(self):
        self.replace(2,"fixed 0",13,"0")

    def test_recovery(self):
        self.replace(3,"seal",21,"1")

    def test_extra_hit(self):
        self.streams[2].append("incoming mob 3.0 3.0 false")
        self.reject()

    def test_payment(self):
        self.saves[1]["pieces"][0]["components"]["minecraft:custom_data"]["CopperEquipment"]["Investments"]["minecraft:iron_ingot"]-=1
        self.reject()

    def test_difficulty(self):
        self.replace(1,"trial",4,"EASY")

    def test_missed_tick(self):
        self.replace(1,"tick1 0",2,"999999")

    def test_immunity(self):
        self.replace(2,"before 2",4,"2")

    def test_training_carry(self):
        self.replace(3,"loaded 0",10,"0.0")

    def test_health(self):
        self.saves[3]["health"]+=1
        self.reject()
