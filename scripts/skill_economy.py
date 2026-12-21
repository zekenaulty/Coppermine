"""#376 analytical model and paired Monte Carlo percentiles.
Run with Python 3 and NumPy >=1.22 (reference 2.3.5). Inputs reflect stock server settings.
Only the windows in this script are modeled. Truncated rank tables suffice through rank 15.
"""
from bisect import bisect_right
import numpy as np

N, SEED = 8192, 376
RANK = [0,32,128,384,1024,2304,4608,8192,14336,24576,30000,36500,44000,52500,62000]
LEVEL = [0,30,90,220,480,960,1800,3200,5400,8800,14000,18000,23000,29000,36000,44000,53000,63000,74000,86000,99000]
MINE, FARM = [16,14,13,11,10,9,8,7,6,5], [14,13,12,10,9,8,7,6,5,4]
def level(x): return bisect_right(LEVEL,x)-1
def scaled(x): return min(x,10)+max(0,x-10)/4
def pays(x,unlock,start,end):
    return level(x)>=unlock and x%(start-(start-end)*(level(x)-unlock)//(20-unlock))==0
def quant(a): return tuple(np.quantile(a,[.5,.9],method='inverted_cdf').tolist())
def schedule():
    # CompanionWork, OmniTool, CobbleforgeEntity, GolemSkills and GolemTalentPolicy.
    # Half pace on hardness 2. One successful cut pays one worker and tool mark, plus honing.
    t = xp = paid = 0
    ranks = [0]*4
    for k in range(32000):
        rhythm,prospector,rich,mastery = ranks
        u = scaled(level(xp))
        speed = 4.5*(1+.05*sum(level(xp)>=i for i in (5,12,22,35)))*(1+.08*u)
        bonus = 1+.05*u+.04*scaled(level(k))+.05*rhythm
        rate,progress = np.float32(speed/120*bonus),np.float32(0)
        while progress<1:
            progress += rate
            t += 1
        rank = bisect_right(RANK,k)
        yield (t,rank,.02*prospector+.2*mastery/(20+mastery),.1*rich,6 if u>=10 else 3 if u>=5 else 0)
        t += 5
        xp += 1+pays(k+1,1,16,5)
        for j,limit in enumerate([5,5,3,100]):
            cost = (24 if j<2 else 64 if j==2 else 128)*(ranks[j]+1)**(2 if j==3 else 1)
            if (ranks[j]>=limit or paid+cost>k+1 or j==2 and (k+1<128 or prospector<2)
                    or j==3 and (k+1<1024 or rich<3)): continue
            ranks[j]+=1
            paid+=cost
            break

class Ledger:
    # Propagate exact probability mass by current dry streak, plus paired random paths for percentiles.
    def __init__(self):
        self.mass=np.zeros(22)
        self.fresh=1.
        self.steps=0
        self.dry=np.zeros(N,dtype=np.int8)
        self.first=np.ones(N,dtype=bool)
    def stroke(self,p,d,first,draw):
        self.steps+=1
        no=(1-p)*(self.mass[:d-1].sum()+(self.fresh if self.steps<first else 0))
        fresh_dry=self.fresh*(1-p) if self.steps<first else 0
        self.mass[1:]=self.mass[:-1]*(1-p)
        self.mass[d:]=0
        self.mass[0]=1-no
        self.fresh=fresh_dry
        self.dry+=1
        hit=(draw<p)|(self.dry>=np.where(self.first,first,d))
        self.first[hit]=False
        self.dry[hit]=0
        return 1-no,hit

def helpers():
    schedule_rows=list(schedule())
    print('bare cargo upper bound (9x64), minutes to stroke 576',schedule_rows[575][0]/1200)
    for r in (3,4,6,7,9,11):
        i=next(i for i,row in enumerate(schedule_rows) if row[1]==r)
        print('eligibility',r,i+1,round(schedule_rows[i][0]/1200,3),schedule_rows[i][2:])
    for mode,cap in [('legacy',40),('zero practice',1),('trained + proof',11)]:
        rng=np.random.default_rng(SEED)
        loot=np.random.default_rng(SEED+1)
        ledger=Ledger()
        paths=np.zeros((3,N),dtype=np.int32)
        expected=np.zeros(3)
        first=np.zeros((2,N))
        n=0
        for minute in [30,60,180]:
            # Fresh workers cannot reach rank 11 in this window. No dust draw until then.
            while schedule_rows[n][0]<=minute*1200:
                t,r,bonus,rich,relief=schedule_rows[n]
                r=min(r,cap)
                h,hit=ledger.stroke(1/MINE[min(10,r)-1]+bonus,max(12,22-r)-relief,12-relief,rng.random(N))
                expected[0]+=h
                paths[0]+=hit
                if mode=='legacy' and r>=6:
                    pool=15 if r>=9 else 14
                    size=4+2*(r//3)
                    expected[1]+=h*size*(1+rich)/(2*pool)
                    expected[2]+=h*(1+rich)/pool if r>=9 else 0
                    roll=loot.integers(0,2*pool,N)
                    gold=hit & (roll==0)
                    paths[1,gold]+=int(size*(1+rich))+(loot.random(gold.sum())<size*rich%1).astype(int)
                    if r>=9:
                        diamond=hit & ((roll==1)|(roll==2))
                        paths[2,diamond]+=1+(loot.random(diamond.sum())<rich).astype(int)
                elif mode!='legacy' and r>=7:
                    expected[1]+=h/28
                    paths[1]+=hit & (loot.random(N)<1/28)
                if r>=(6 if mode=='legacy' else 7):
                    mask=(first==0)&(paths[1:]>0)
                    first[mask]=t/1200
                n+=1
            print(mode,minute,n,'per helper: exact mean, sampled p50 and p90 / 4 helpers')
            for name,row,e in zip(['pockets','gold','diamond'],paths,expected):
                print(name,round(e,3),quant(row),round(4*e,3),quant(row.reshape(-1,4).sum(1)))
        for label,row in zip(['first gold','first diamond'],first):
            if row.any():
                print(label,'elapsed minutes',np.round(quant(np.where(row>0,row,np.inf)),2))



def wallet(rank,mixed):
    # Separate credits per tick. Rinses share Mining's dry streak. Each harvest is one ripe crop or log.
    actions='ccchchccsh'*2 if mixed else 'c'*30
    ledgers=[Ledger(), Ledger()]
    marks=[RANK[rank-1]]*2
    cuts=0
    rng=np.random.default_rng(SEED)
    wallet=np.zeros(N,dtype=np.int32)
    targets=[64,384,1920,3584,9216]
    reach=np.zeros((len(targets),N))
    expected=0.
    steps=0
    mean_at={}
    print('mixed' if mixed else 'forge',rank)
    while np.any(wallet<targets[-1]) or steps < len(actions)*60:
        action=actions[steps%len(actions)]
        steps+=1
        minutes=steps/len(actions)
        farm=int(action=='h')
        marks[farm]+=1 if action=='c' else 2
        r=bisect_right(RANK,marks[farm])
        m=min(r,10)
        if action=='c': cuts+=1
        periodic=int(action=='c' and pays(cuts,3,32,12))
        p=1/(FARM if farm else MINE)[m-1]
        h,hit=ledgers[farm].stroke(p,max(12-farm,22-farm-r),12-2*farm,rng.random(N))
        value=5-farm+2*m
        stroke=2+(r>=5)+(r>=8)
        expected+=periodic+h*value+stroke/3
        wallet+=periodic+hit*value+(rng.random(N)<1/3)*stroke
        for j,price in enumerate(targets):
            if price not in mean_at and expected>=price: mean_at[price]=minutes
            hit_price=(wallet>=price)&(reach[j]==0)
            reach[j,hit_price]=minutes
        if minutes in [10,60]:
            print('XP at',minutes,round(expected,2),quant(wallet),'marks',marks)
    for j,price in enumerate(targets):
        print(price,'mean wallet crosses',round(mean_at[price],2),'time p50/p90',np.round(quant(reach[j]),2))


def rates():
    def freq(p,d): return p/(1-(1-p)**d)
    for title,pro,master,rich,quarry,relief in [('base',0,0,0,0,0),('trained',5,8,3,0,6),('rank 40',5,19,3,18,6)]:
        p=.2+.02*pro+.2*master/(20+master)
        picks=1800*freq(p,12-relief)
        y=1+.1*rich+.5*quarry/(20+quarry)
        print(title,'pockets/hr, legacy gold, legacy dia, new gold, N dia, E dia; new helper fines and dust / 100 cuts')
        print(np.round([picks,picks*10*y/30,picks*y/15,picks/28,picks/128,picks/256,picks/18/28,picks/18/15],3))
    print('30 hand sifts/min, base Mining 10+, legacy gold and new gold',1800*freq(.2,12)*10/8,1800*freq(.2,12)/28)
    print('30 table actions/min',[(4/3+freq(.5,10)*x)*30 for x in [36,18]])
    for price in [64,384,1920,3584,9216]:
        print(price,[price//v for v in (20,24,36,48)])

if __name__=='__main__':
    helpers()
    wallet(1,False)
    for r in [1,6,10]:
        wallet(r,True)
    rates()
