import unittest
from verify import dataset,verify,CHEST


class Settlement(unittest.TestCase):
    def setUp(self):
        self.rows,self.inputs,self.saved=dataset(1)

    def reject(self):
        with self.assertRaises(ValueError):
            verify(1,self.rows,self.inputs,self.saved)

    def mutate(self,phase,prefix,field,value):
        rows,clicks,saved=dataset(phase)
        n=next(n for n,s in enumerate(rows) if s.startswith(prefix+" "))
        row=rows[n].split()
        self.assertNotEqual(row[field],value)
        row[field]=value
        rows[n]=" ".join(row)
        with self.assertRaises(ValueError):
            verify(phase,rows,clicks,saved)

    def test_control(self):
        for phase in (0,1):
            verify(phase,*dataset(phase))

    def test_refusal_charged(self):
        self.mutate(0,"refused 2",5,"3")

    def test_shift_delivered_to_cursor(self):
        self.mutate(1,"paid 3",2,"cursor")

    def test_lost_compressed_remainder(self):
        self.mutate(1,"paid 5",3,"0")

    def test_change_preview(self):
        self.mutate(1,"quote 4",10,"0")

    def test_double_change(self):
        self.mutate(1,"closed 5",4,"19")

    def test_spent_replacement(self):
        self.mutate(1,"stale 1",7,"0")

    def test_old_revision_reused(self):
        self.mutate(1,"tokens 2",5,"1")

    def test_credited_twice(self):
        self.mutate(1,"seventh 0",10,"7")

    def test_shift_not_pressed(self):
        self.inputs[5]=self.inputs[5].replace("shift","normal")
        self.reject()

    def test_original_id_lost(self):
        item=next(x for x in self.saved["inventory"] if x["id"]==CHEST)
        item["components"]["minecraft:custom_data"]["CopperEquipment"]["Id"][-1]=42
        self.reject()

    def test_prior_payment_mutated(self):
        item=next(x for x in self.saved["inventory"] if x["id"]==CHEST)
        item["components"]["minecraft:custom_data"]["CopperEquipment"]["Investments"]["minecraft:iron_ingot"]+=1
        self.reject()

    def test_extra_result(self):
        self.saved["inventory"].append(next(x for x in self.saved["inventory"] if x["id"]==CHEST))
        self.reject()
