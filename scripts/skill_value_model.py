"""Skill value and metal economy model for issues #896 and #897. Research only: it reads source, it never edits the game.

    python3 scripts/skill_value_model.py                # every section, as Markdown
    python3 scripts/skill_value_model.py opening demand  # chosen sections
    python3 scripts/skill_value_model.py --json out.json

Python 3.11+ and NumPy >= 1.22. The node catalog and the material map are parsed from the checkout. Rank thresholds, pocket odds
and timing constants are copied from the classes named beside them, and `check()` fails if those lines have moved.
"""
import argparse, json, math, re, sys
from bisect import bisect_right
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'coppermine/src/main/java/dev/zythis/coppermine'
DATA = ROOT / 'coppermine/src/main/resources/data/coppermine'
# TradeRanks.START, OmniTool.LEVELS / GolemSkills.THRESHOLDS, MiningSkill.ODDS
RANK = [0,32,128,384,1024,2304,4608,8192,14336,24576,30000,36500,44000,52500,62000]
LEVEL = [0,30,90,220,480,960,1800,3200,5400,8800,14000,18000,23000,29000,36000,44000,53000,63000,74000,86000,99000]
ODDS = [16,14,13,11,10,9,8,7,6,5]
GRADES = [0,5,12,22,35]
RAW_RANK = {'easy': 3, 'normal': 4, 'expert': 5, 'extreme': 0}   # ProgressionConfig.defaults
MINERAL_RANK = {'easy': 6, 'normal': 6, 'expert': 7, 'extreme': 0}
SHOP = {'easy': (5, 7), 'normal': (6, 8), 'expert': (9, 12), 'extreme': None}  # copper, iron ingot price; shop.json, MiningShop.terms
NEVER = 10**9
out = {}

def text(name): return (JAVA / f'{name}.java').read_text()
def check():
    want = {'MiningSkill': ['ODDS={16,14,13,11,10,9,8,7,6,5}', 'Math.max(12,22-r)'],
            'TradeRanks': ['1024', '24576', '30000', '36500'], 'OmniTool': ['SPEED_PER_LEVEL=.08f', 'GOLEM_PER_LEVEL=.05f'],
            'CompanionWork': ['PACE = .5f', 'job.recovery = 5;'], 'PistolProgression': ['MAX_INVESTMENTS=16']}
    for name, needles in want.items():
        flat = re.sub(r'[\s_]', '', text(name))
        for n in needles:
            assert re.sub(r'[\s_]', '', n) in flat, f'{name}: {n} moved, recheck the model'

def table(title, head, rows):
    print(f'\n### {title}\n\n| ' + ' | '.join(head) + ' |\n|' + '---|' * len(head))
    for r in rows: print('| ' + ' | '.join(str(x) for x in r) + ' |')
    out[title] = {'head': head, 'rows': rows}

def level(x): return bisect_right(LEVEL, x) - 1
def scaled(l): return min(l, 10) + max(0, l - 10) / 4
def grade(l): return bisect_right(GRADES, min(l, 10)) - 1        # mining alone
def falloff(n): return (1 - .8**n) / .2
def cost(paid): return math.ceil(1 + .5 * paid - 1e-9)           # Metalwork.cost
def freq(p, d): return p / (1 - (1 - p)**d) if p < 1 else 1.0    # long-run finds per stroke with a guarantee at stroke d
def ticks(speed, hardness=2.0, factor=1.0):
    """Vanilla client breaking: whole ticks, then a 5-tick delay. At one whole block a tick there is no delay."""
    rate = np.float32(speed * factor / hardness / 30)
    if rate >= 1: return 1
    total, n = np.float32(0), 0
    while total < 1: total += rate; n += 1
    return n + 5

# ---------------------------------------------------------------- catalog
def catalog():
    src = re.sub(r'\s+', ' ', text('SkillTrees')).replace('HeartProgress.STRENGTH', '"combat_heart_strength"') \
        .replace('HeartProgress.COUNT', '"combat_extra_hearts"')
    nodes = []
    entry = r'"([a-z_]+)", "([^"]+)", "((?:[^"\\]|\\.)*)", ([\d.]+), Unit\.(\w+)'
    for m in re.finditer(r'branch\(nodes, Skill\.(\w+), (.*?)\);', src):
        for i, e in enumerate(re.findall(entry, m[2])):
            nodes.append(dict(tree=m[1], id=e[0], name=e[1], amount=float(e[3]), unit=e[4],
                              tier=0 if i < 2 else 1 if i < 4 else 2, ranks=5 if i < 2 else 3 if i < 4 else 0))
    for m in re.finditer(r'mastery\(nodes, Skill\.(\w+), "([a-z_]+)", "([^"]+)", "[^"]*", "[a-z_]+", ([\d.]+), Unit\.(\w+)\)', src):
        nodes.append(dict(tree=m[1], id=m[2], name=m[3], amount=float(m[4]), unit=m[5], tier=2, ranks=0))
    for m in re.finditer(r'side\(nodes, Skill\.(\w+), "([a-z_]+)", "([^"]+)", "[^"]*", "[a-z_]+", "[a-z_]+", (\d), ([\d.]+), Unit\.(\w+)\)', src):
        nodes.append(dict(tree=m[1], id=m[2], name=m[3], amount=float(m[5]), unit=m[6], tier=2, ranks=int(m[4])))
    for m in re.finditer(r'general\(nodes, "([a-z_]+)", "([^"]+)", "[^"]*", \d, \d, (\d),', src):
        nodes.append(dict(tree='GENERAL', id=m[1], name=m[2], amount=0, unit='', tier=0, ranks=int(m[3])))
    for m in re.finditer(r'technique\(nodes, Skill\.(\w+), "([a-z_]+)", "([^"]+)"', src):
        nodes.append(dict(tree=m[1], id=m[2], name=m[3], amount=1, unit='TOGGLE', tier=1, ranks=1))
    nodes.append(dict(tree='COMBAT', id='combat_extra_hearts', name='Extra Hearts', amount=2, unit='HEALTH', tier=1, ranks=20))
    nodes.append(dict(tree='MARKSMANSHIP', id='marksmanship_conservation', name='Cartridge Care', amount=.05, unit='PERCENT', tier=1, ranks=5))
    assert len({n['id'] for n in nodes}) == len(nodes) == 75, len(nodes)
    return nodes
GENERAL_COST = dict(general_breath=[64,128,192], general_water_breathing=[1536], general_clear_water=[128,256],
    general_conditioning=[96,192,288], general_quick_meal=[96,192,288], general_gentle_steps=[128], general_step=[1024],
    general_ladder=[512], general_mobile_meal=[1024], general_gather=[192,384,576], general_familiar=[384],
    general_trail=[512], general_wayback=[1024])
def prices(n, upto):
    if n['tree'] == 'GENERAL': return GENERAL_COST[n['id']][:upto]
    if n['id'].endswith('_discoveries'): return [256 * k * k for k in range(1, upto + 1)]
    if n['ranks'] == 0: return [128 * k * k for k in range(1, upto + 1)]
    return [(24 if n['tier'] == 0 else 64) * k for k in range(1, upto + 1)]
def value(n, r): return min(r, 32) if n['id'] == 'combat_heart_strength' else n['amount'] * (r / (r + 20) if n['ranks'] == 0 else r)
def fmt(n, v):
    return f'{100*v:.3g}%' if n['unit'] == 'PERCENT' else f'{v:.3g}'

def inventory():
    rows, total = [], 0
    for n in catalog():
        top = n['ranks'] or (32 if n['id'] == 'combat_heart_strength' else 20)
        p = prices(n, top)
        if n['ranks']: total += sum(p)
        rows.append([n['tree'].title(), n['name'], n['ranks'] or ('32' if top == 32 else 'open'), p[0], f'{sum(p):,}',
                     *(('', '') if n['tree'] == 'GENERAL' else (fmt(n, value(n, 1)), fmt(n, value(n, top)))), '' if n['ranks'] or top == 32 else fmt(n, n['amount'])])
    table('Catalog', ['Tree','Purchase','Ranks','First cost','Cost to last rank, or rank 20','Rank 1','Last rank or rank 20','Never exceeds'], rows)
    m = {'ranks': 0}
    table('Open mastery curve', ['Rank','This rank costs','Paid so far','Share of the maximum','Share this rank adds','Cost per 1% of maximum'],
          [[r, f'{128*r*r:,}', f'{sum(prices(dict(m, tree="", id=""), r)):,}', f'{100*r/(r+20):.1f}%',
            f'{100*(r/(r+20)-(r-1)/(r+19)):.2f}%', f'{128*r*r/(100*(r/(r+20)-(r-1)/(r+19))):,.0f}'] for r in (1,2,3,5,8,10,15,20,30,40)])

# ---------------------------------------------------------------- reach
EYE = 1.62
def reach():
    ranks = [('none', 0, 0)] + [(f'Scaffolder {r}', .2*r, 64*r*(r+1)//2) for r in (1,2,3)]
    ranks += [(f'Scaffolder 3 + Scaffold Mastery {n}', .6 + n/(n+20), 384 + 128*n*(n+1)*(2*n+1)//6) for n in (1,2,3,5,8,10,20,40)]
    def floor(x): return math.sqrt(x*x - EYE*EYE)
    # A cell counts when its top face, or the face you would build against, is inside the ray from the eye.
    base = 4.5
    rows = []
    for name, extra, paid in ranks:
        r = base + extra
        far = floor(r)
        centre = math.floor(far + .5) if (far + .5) % 1 else int(far - .5)
        gain = far - floor(base)
        ceiling = math.floor(EYE + r)                         # whole block overhead whose underside is in range
        # Cells of a flat floor you can click, standing at a block centre, and averaged over where you stand.
        def cells(dx, dz):
            n = 0
            for x in range(-8, 9):
                for z in range(-8, 9):
                    ax = max(x - dx, 0, dx - (x + 1)); az = max(z - dz, 0, dz - (z + 1))
                    n += ax*ax + az*az + EYE*EYE < r*r
            return n
        mean = np.mean([cells((i+.5)/16, (j+.5)/16) for i in range(16) for j in range(16)])
        rows.append([name, f'{paid:,}', f'{r:.3f}', f'{far:.3f}', centre, f'{100*min(1, gain):.0f}%' if gain < 1 else f'{gain:.2f} blocks',
                     ceiling, cells(.5,.5), f'{mean:.1f}'])
    table('Placement reach', ['Purchase','Building XP','Range','Farthest floor point','Block at the limit, counted from yours, standing centred',
          'Standing spots that gain a block in a straight line','Highest ceiling block above the floor','Floor cells in range, centred','Mean over standing spots'], rows)
    need = []
    for label, dist in [('one more floor block, standing centred', 4.5), ('two more floor blocks, centred', 5.5),
                        ('one more ceiling block', None)]:
        r = math.hypot(dist, EYE) if dist else 7 - EYE
        extra = r - base
        if extra <= .6 + 1e-9: rank = math.ceil(extra/.2 - 1e-9); paid = 64*rank*(rank+1)//2; what = f'Scaffolder {rank}'
        else:
            m = extra - .6; n = math.ceil(20*m/(1-m)); paid = 384 + 128*n*(n+1)*(2*n+1)//6; what = f'Scaffolder 3 + mastery {n}'
        need.append([label, f'{extra:.3f}', what, f'{paid:,}', f'{paid+72:,}'])
    table('Reach thresholds', ['Result','Extra range needed','First purchase that does it','Building XP','With the required Builder\'s Eye 2'], need)

# ---------------------------------------------------------------- whole-tick and whole-point effects
def strokes():
    tools = [('Copper Omni-Tool, Mining 0', 4.5), ('Iron pickaxe', 6), ('Iron-core Omni-Tool, Mining 5', 7.1*1.05*1.4),
             ('Diamond pickaxe', 8), ('Diamond pickaxe, Efficiency V', 34), ('Copper Omni-Tool, Mining 10', 4.5*1.05*1.8)]
    rows = []
    for block, hard in [('Cobbleforge or cobblestone', 2.0), ('Stone', 1.5), ('Deepslate', 3.0)]:
        for name, speed in tools:
            t = [ticks(speed, hard, 1 + .05*r) for r in range(6)]
            idle = [r for r in range(1, 6) if t[r] == t[r-1]]
            rows.append([block, name, *t, ', '.join(map(str, idle)) or 'none', f'{100*(t[0]/t[5]-1):.0f}%'])
    table('Quarry Rhythm in whole ticks', ['Block','Tool','No rank','1','2','3','4','5','Ranks with no change','Extra blocks at rank 5'], rows)
    rows = []
    for name, speed in [('Iron axe on a log', 6), ('Copper Omni-Tool on a log', 4.5), ('Diamond axe on a log', 8)]:
        t = [ticks(speed, 2.0, 1 + .05*r) for r in range(6)]
        rows.append([name, *t, ', '.join(str(r) for r in range(1,6) if t[r]==t[r-1]) or 'none', f'{100*(t[0]/t[5]-1):.0f}%'])
    table('Woodland Rhythm in whole ticks', ['Case','No rank','1','2','3','4','5','Ranks with no change','Extra blocks at rank 5'], rows)
    table('Sure Footing', ['Rank','XP so far','Safe fall','Damage from a 4, 5, 6 and 7 block drop'],
          [[r, 12*r*(r+1), f'{3+.4*r:.1f}', ', '.join(str(max(0, math.ceil(d - 3 - .4*r - 1e-6))) for d in (4,5,6,7))] for r in range(6)])
    rows = []
    for name, base in [('Vanilla sword, 1.6', 1.6), ('Bladed Omni-Tool, 1.2', 1.2)]:
        for share in (1.0, .9):
            t = [math.ceil(share * 20/(base*(1+.04*r)) - .5 - 1e-6) for r in range(4)]
            rows.append([name, f'{share:.0%} charge', *t, ', '.join(str(r) for r in (1,2,3) if t[r]==t[r-1]) or 'none'])
    table('Sword Tempo in whole ticks', ['Weapon','Hit at','No rank','1','2','3','Ranks with no change'], rows)
    table('Plated Poise', ['Rank','XP so far','Added','Whole armor points gained on a plain Clockwork suit (12 armor)'],
          [[r, 32*r*(r+1), f'{.5*r:g}', math.floor(12+.5*r)-12] for r in range(4)])
    rows = []
    for hp, mob in [(20, 'Zombie or skeleton, 20 HP'), (24, 'Drowned or witch class, 24-26 HP'), (40, 'Enderman class, 40 HP')]:
        for w, d in [('Iron sword, 6', 6), ('Diamond sword, 7', 7), ('Flintlock, 12', 12)]:
            h = [math.ceil(hp/(d*(1+.03*r)) - 1e-6) for r in range(6)]
            rows.append([mob, w, *h, next((r for r in range(1,6) if h[r] < h[0]), 'never')])
    table('Monster Slayer in whole hits, before armor', ['Target','Weapon','No rank','1','2','3','4','5','First rank that saves a hit'], rows)

# ---------------------------------------------------------------- pockets
def pocket(rank, profile, rich=0.0, raw_rank=None, growth=1.0):
    """Expected metal per pocket, in ingots or raw units. Rank is the effective rank. Nuggets count one ninth."""
    m = min(rank, 10); b = m // 3
    rr = RAW_RANK[profile] if raw_rank is None else raw_rank
    raw = rr > 0 and rank >= rr
    mr = MINERAL_RANK[profile]; minerals = mr > 0 and rank >= mr
    if profile == 'easy': pool = 15 if m >= 9 else 14 if m >= 6 else 11 if m >= 3 else 8
    else: pool = 8 + (3 if raw else 0) + (3 if minerals else 0)
    y = 1 + min(1, rich*growth); size = 4 + 2*b*growth
    return dict(copper=y*(2*size/9 + (2+b*growth if raw else 0))/pool, iron=y*(size/9 + (1+(b+1)//2*growth if raw else 0))/pool,
                zinc=y*(size/9 + (1+(b+1)//2*growth if raw else 0))/pool)
def dry(rank, relief=0): return max(4, max(12, 22 - rank) - relief)
def relief(l): return 6 if l >= 10 else 3 if l >= 5 else 0

class Worker:
    """One companion at one forge. CompanionWork.COBBLEFORGE, OmniTool, GolemSkills and GolemTalentPolicy, cut by cut."""
    # core: speed, golem bonus from traits and drives, durability before grade
    TOOLS = {'copper': (4.5, 0, 180), 'iron': (6.5 + .2*falloff(4), .25, 320 + 15*falloff(4)),
             'diamond': (8 + .2*falloff(12) + .2*falloff(12), .25 + .2, 1100 + 15*falloff(12) + 40*falloff(12))}
    def __init__(self, tool='copper', xp=0, practice=0):
        self.base, self.trait, self.dur = self.TOOLS[tool]
        self.xp, self.k, self.t, self.paid, self.ranks = xp, 0, 0, 0, [0]*4
        for _ in range(practice): self.earn()
        if practice: self.k = practice
    def earn(self):
        self.k += 1
        while True:
            bought = False
            for j, cap in enumerate([5, 5, 3, NEVER]):
                r = self.ranks[j]
                c = (24 if j < 2 else 64 if j == 2 else 128) * (r+1)**(2 if j == 3 else 1)
                if r >= cap or self.paid + c > self.k or j == 2 and (self.k < 128 or self.ranks[1] < 2) \
                        or j == 3 and (self.k < 1024 or self.ranks[2] < 3): continue
                self.ranks[j] += 1; self.paid += c; bought = True; break
            if not bought: return
    def state(self):
        l = level(self.xp); u = scaled(l); rh, pr, ri, ma = self.ranks
        speed = self.base * (1 + .05*grade(l)) * (1 + .08*u)
        bonus = 1 + .05*u + self.trait + min(.5, .04*scaled(level(self.k))) + .05*rh
        rate = np.float32(speed/120*bonus)
        n, p = 0, np.float32(0)
        while p < 1: p += rate; n += 1
        skip = min(.8, .04*u); dur = self.dur * (1 + .1*grade(l))
        return dict(ticks=n+5, chance=.02*pr + .2*ma/(20+ma), rich=.1*ri, relief=relief(l), wear=(1-skip)/math.ceil(dur*.25),
                    rank=bisect_right(RANK, self.k), tool=l)
    def cut(self):
        s = self.state(); self.t += s['ticks']
        l = level(self.xp); period = 16 - 11*(l-1)//19 if l else NEVER
        self.xp += 1 + (l >= 1 and (self.k+1) % period == 0)
        self.earn(); return s

def finds(rank, chance, rel, growth=1.0):
    """Growth 1 is the game. Growth 0 is a rank 1 worker with no talents or tool relief; the rank 1 case never changes."""
    p = 1/16 + growth*(1/ODDS[min(10, rank)-1] - 1/16 + chance); d = 21 - growth*(21 - dry(rank, rel))
    return freq(p, d)
def yield_per_cut(s, operator, profile, raw_rank=None, ceiling=40, growth=1.0):
    rank = min(s['rank'], ceiling) if profile == 'easy' else min(s['rank'], operator, ceiling)
    f = finds(rank, s['chance'], s['relief'], growth); e = pocket(rank, profile, s['rich'], raw_rank, growth)
    return {m: f*e[m] for m in e}

SCHEDULES = {}
def schedule(tool, hours=100):
    """Time of every cut, and which distinct worker state it was made in."""
    if tool not in SCHEDULES:
        w = Worker(tool); states, index, ids, when = [], {}, [], []
        while w.t < hours*72000:
            key = (level(w.xp), level(w.k), bisect_right(RANK, w.k), *w.ranks)
            if key not in index: index[key] = len(states); states.append(w.state())
            i = index[key]; s = states[i]; w.t += s['ticks']; l = key[0]
            w.xp += 1 + (l >= 1 and (w.k+1) % (16 - 11*(l-1)//19) == 0); w.earn()
            ids.append(i); when.append(w.t)
        SCHEDULES[tool] = states, np.array(ids), np.array(when)
    return SCHEDULES[tool]

def timeline(tool, minutes, operator, profile, **kw):
    """operator: rank, or a function of elapsed minutes. Returns cumulative gross metal and wear at each mark."""
    states, ids, when = schedule(tool)
    ranks = np.array([operator(m) for m in range(int(when[-1]//1200)+2)] if callable(operator) else [operator]*(int(when[-1]//1200)+2))
    op = ranks[when//1200]; key = ids*64 + op; uniq, inv = np.unique(key, return_inverse=True)
    y = [yield_per_cut(states[k//64], int(k % 64), profile, **kw) for k in uniq]
    total = {m: np.cumsum(np.array([v[m] for v in y])[inv]) for m in ('copper','iron','zinc')}
    wear = np.cumsum(np.array([s['wear'] for s in states])[ids]); rows = []
    for stop in minutes:
        n = int(np.searchsorted(when, stop*1200, 'right')); j = max(0, n-1)
        rows.append(dict(minutes=stop, cuts=n, wear=wear[j], state=states[ids[j]], **{m: total[m][j] for m in total}))
    return rows

def operator_curve(minute):
    """Player rank while the helper works: about 600 Mining marks an hour from ordinary play (10 active forge minutes)."""
    return bisect_right(RANK, 600*minute/60)

def production():
    # One hour at a fixed stage, so equal time and equal actions can be read side by side.
    stages = [('Opening', 1, 'Copper Omni-Tool, Mining 0', 4.5, 0, (0,0,0,0,0), 0, 'copper', 0),
              ('Early workshop', 4, 'Copper Omni-Tool, Mining 4', 4.5*1.32, 480, (3,2,0,0,0), 0, 'copper', 480),
              ('Powered workshop', 6, 'Iron-core Omni-Tool, Mining 6', 7.09*1.05*1.48, 2400, (5,5,3,0,0), 3, 'iron', 2400),
              ('Established', 8, 'Iron-core Omni-Tool, Mining 8', 7.09*1.05*1.64, 8200, (5,5,3,3,1), 3, 'iron', 8200),
              ('Advanced', 10, 'Iron-core Omni-Tool, Mining 10', 7.09*1.05*1.8, 25000, (5,5,3,6,4), 6, 'iron', 25000),
              ('Mature', 12, 'Diamond-core Omni-Tool, Mining 12', 9.86*1.05*1.84, 60000, (5,5,3,9,6), 6, 'diamond', 60000)]
    rows, acts = [], []
    for profile in ('easy','normal','expert','extreme'):
        for name, rank, tool, speed, marks, (rh,pr,ri,ma,qu), rel, gtool, practice in stages:
            t = ticks(speed, 2, 1+.05*rh); cuts = 72000/t
            f = freq(1/ODDS[min(10,rank)-1] + .02*pr + .2*ma/(20+ma), dry(rank, rel))
            e = pocket(rank, profile, .1*ri + .5*qu/(20+qu))
            f0 = freq(1/16, 21); e0 = pocket(1, profile)
            w = Worker(gtool, xp=practice, practice=practice); s = w.state(); gcuts = 72000/s['ticks']
            y = yield_per_cut(s, rank, profile)
            core = 'copper' if gtool == 'copper' else 'iron' if gtool == 'iron' else 'diamond'
            net = {m: gcuts*(y[m] - (s['wear'] if core == m else 0)) for m in ('copper','iron')}
            rows.append([profile.title(), name, rank, round(cuts), f'{cuts*f*e["copper"]:.0f} / {cuts*f*e["iron"]:.0f}',
                         round(gcuts), f'{gcuts*y["copper"]:.0f} / {gcuts*y["iron"]:.0f}', f'{net["copper"]:.0f} / {net["iron"]:.0f}'])
            if profile in ('normal','extreme'):
                acts.append([profile.title(), name, f'{100*f*e["copper"]:.1f} / {100*f*e["iron"]:.1f}',
                             f'{100*y["copper"]:.1f} / {100*y["iron"]:.1f}', f'{f*e["copper"]/(f0*e0["copper"]):.1f}x',
                             f'{y["copper"]/(f0*e0["copper"]):.1f}x', f'{gcuts*y["copper"]/((72000/33)*f0*e0["copper"]):.1f}x'])
    table('One hour at the forge', ['Difficulty','Stage','Player Mining rank','Player cuts','Player copper / iron','Companion cuts',
          'Companion copper / iron','Companion after repairing its own tool'], rows)
    table('Equal actions: metal per 100 cuts', ['Difficulty','Stage','Player copper / iron','Companion copper / iron',
          'Player copper against an unskilled cut','Companion copper against an unskilled cut','Companion copper an hour against a fresh one'], acts)

def split():
    """What makes the difference between a fresh and an advanced companion on Normal, one change at a time."""
    w = Worker('iron', xp=25000, practice=25000); s = w.state()
    fresh = Worker().state()
    steps = [('Fresh companion, player Mining 1', dict(fresh), 1)]
    a = dict(fresh, ticks=s['ticks']); steps.append(('+ faster cuts (tool, practice, Quarry Rhythm)', a, 1))
    a = dict(a, relief=s['relief']); steps.append(('+ mastered tool, finds due sooner', a, 1))
    a = dict(a, chance=s['chance']); steps.append(('+ Prospector and Prospecting Mastery', a, 1))
    a = dict(a, rich=s['rich']); steps.append(('+ Rich Seams', a, 1))
    a = dict(a, rank=10); steps.append(('+ Mining rank 3 for both', a, 3)); steps.append(('+ Mining rank 4, raw metals open', a, 4))
    steps.append(('+ Mining rank 10 for both', a, 10))
    rows, last = [], None
    for name, st, op in steps:
        st = dict(st, rank=max(st['rank'], op)); y = yield_per_cut(st, op, 'normal'); v = 72000/st['ticks']*y['copper']; i = 72000/st['ticks']*y['iron']
        rows.append([name, f'{v:.0f}', f'{i:.0f}', '' if last is None else f'x{v/last:.2f}']); last = v
    table('Where the growth comes from (Normal, per hour)', ['Step','Copper','Iron','Copper multiplier'], rows)

def instant():
    """At one whole block a tick vanilla skips the 5-tick delay, and the Cobbleforge never leaves its place."""
    rows = []
    for name, base, eff in [('Iron pickaxe', 6, 0), ('Diamond pickaxe, Efficiency V', 8, 26), ('Netherite pickaxe, Efficiency V', 9, 26),
                            ('Diamond-core Omni-Tool, Mining 12', TOP, 0), ('Diamond-core Omni-Tool, Mining 12, Efficiency V', TOP, 26)]:
        for haste in (0, 2):
            t = [1200//ticks((base+eff)*(1+.2*haste), 2, 1+.05*r) for r in (0,3,4,5)]
            rows.append([name, f'Haste {haste}' if haste else 'none', *t, f'{(base+eff)*(1+.2*haste):.1f}'])
    table('Cuts a minute at the Cobbleforge', ['Tool','Beacon','No Rhythm','Rhythm 3','Rhythm 4','Rhythm 5','Speed before Rhythm (60 is instant)'], rows)
TOP = (8 + .4*falloff(12))*1.05*1.84

def sustained():
    marks = [30, 60, 180, 600, 1800, 6000]
    rows = []
    for profile in ('easy','normal','expert','extreme'):
        for label, op in [('player keeps mining a little', operator_curve), ('player stays at Mining 3', 3)]:
            for r in timeline('copper', marks, op, profile):
                rows.append([profile.title(), label, f"{r['minutes']/60:g}", f"{r['cuts']:,}", f"{r['copper']:,.0f}", f"{r['iron']:,.0f}",
                             f"{r['copper']-r['wear']:,.0f}", f"{r['copper']/81:.1f} / {r['iron']/81:.1f}"])
    table('One companion left at the forge', ['Difficulty','Player','Hours','Cuts','Copper found','Iron found','Copper after tool repairs',
          'Raw found as 9x9 compressed blocks, copper / iron'], rows)

def upkeep():
    """When a starter companion stops costing copper. Its own finds against repairs to its copper Omni-Tool."""
    states, ids, when = schedule('copper'); rows = []
    for profile, label, op, kw in [(p, str(r), r, {}) for p in ('easy','normal','extreme') for r in (1, 3, 4, 8)] + \
            [('normal', f'3, companion growth {g:.0%}', 3, dict(growth=g)) for g in (.75, .5, .25, 0)]:
        if ids.size:
            memo = [yield_per_cut(s, op, profile, **kw)['copper'] - s['wear'] for s in states]
            net = np.cumsum(np.array(memo)[ids]); low = int(net[:60000].argmin()); back = np.nonzero(net[low:] >= 0)[0]
            rows.append([profile.title(), label, f'{-net[low]:.1f}', f'{when[low]/1200:.0f} min', f'{when[low+back[0]]/1200:.0f} min' if len(back) else 'never in 100 h'])
    table('A starter companion pays for its own tool', ['Difficulty','Player Mining rank','Deepest copper debt','Debt stops growing','Debt repaid'], rows)

def shop():
    """Minecraft XP from active forge work, priced at Ada's copper and iron rows. MiningSkill.pocketXp and strokeXp."""
    rows = []
    for name, rank, speed, rh, chance, rel in [('Opening', 1, 4.5, 0, 0, 0), ('Early workshop', 4, 5.94, 3, .04, 0), ('Powered workshop', 6, 11.02, 5, .10, 3),
                                               ('Established', 8, 12.21, 5, .10+.2*3/23, 3), ('Advanced', 10, 13.4, 5, .10+.2*6/26, 6)]:
        m = min(rank, 10); per = finds(rank, chance, rel)*(5+2*m) + (4 if rank >= 8 else 3 if rank >= 5 else 2)/3
        a = 1200/ticks(speed, 2, 1+.05*rh)*per; f = finds(rank, chance, rel)*1200/ticks(speed, 2, 1+.05*rh)
        rows.append([name, rank, f'{a:.0f}'] + [f'{a/k[0]:.0f} / {a/k[1]:.0f}' if k else 'not sold' for k in SHOP.values()] + [f"{f*pocket(rank,'normal')['copper']:.1f}", f'{9216/a:.0f} min'])
    table('Active forge XP against the shop', ['Stage','Mining rank','XP a minute','Easy: copper / iron ingots a minute','Normal','Expert','Extreme',
          'Normal pocket copper a minute, before yield talents','Time to earn every General perk (9,216 XP)'], rows)

# ---------------------------------------------------------------- opening
def opening(n=20000, seed=896):
    """Copper to mend the first Omni-Tool. Work with it until it wears out, then with a stone pickaxe, as in the playtest."""
    rng = np.random.default_rng(seed); rows = []
    for profile in ('easy','normal','expert','extreme'):
        copper = np.zeros(n); xp = np.zeros(n); d = np.zeros(n, int); first = np.ones(n, bool)
        minute = {2: np.full(n, np.inf), 4: np.full(n, np.inf)}; shop = np.full(n, np.inf); t = 0; tool_xp = 0; at_break = None
        shop_cost = SHOP[profile][0] if SHOP[profile] else NEVER
        for k in range(1, 3000):
            if k <= 179: t += ticks(4.5*(1+.08*level(tool_xp))); tool_xp += 1
            else: t += ticks(4.0)
            rank = bisect_right(RANK, k); m = min(rank, 10); b = m//3
            d += 1
            hit = (rng.random(n) < 1/ODDS[m-1]) | (d >= np.where(first, 12, dry(rank)))
            first[hit] = False; d[hit] = 0
            raw = RAW_RANK[profile] and rank >= RAW_RANK[profile]
            slot = rng.integers(0, 11 if raw else 8, n)
            copper += hit*(((slot == 5) | (slot == 6))*(4+2*b)/9 + (slot == 9)*(2+b))
            xp += hit*(5+2*m) + (rng.random(n) < 1/3)*(3 if rank >= 5 else 2)
            if k == 179: at_break = (t/1200, copper.copy(), xp.copy())
            for need in minute: minute[need][(copper >= need) & np.isinf(minute[need])] = t/1200
            # One smelted or packed ingot opens the shop row; the other comes from Minecraft XP.
            shop[(copper >= 1) & (xp >= shop_cost) & np.isinf(shop)] = t/1200
            if k >= 179 and np.isfinite(minute[4]).all(): break
        q = lambda a: ' / '.join(f'{x:.1f}' for x in np.quantile(a, [.1,.5,.9]))
        rows.append([profile.title(), f'{at_break[0]:.1f}', q(at_break[1]), f'{100*np.mean(at_break[1] >= 2):.0f}%', q(minute[2]), q(minute[4]),
                     q(shop) if SHOP[profile] else 'not sold', f'{np.mean(at_break[2]):.0f} XP, ' + (f'{shop_cost} each' if SHOP[profile] else 'not sold')])
    table('First repair, forge only (10th / 50th / 90th percentile)', ['Difficulty','Minutes until the tool wears out','Copper by then',
          'Runs with 2 copper by then','Minutes to 2 copper, a full Project Table repair','Minutes to 4, a full crafting-grid repair',
          'Minutes if one copper ingot is bought from Ada','XP earned by wear-out, shop price'], rows)

# ---------------------------------------------------------------- demand
def materials(): return {v['material']: v for v in json.loads((DATA/'data_maps/item/omni_material.json').read_text())['values'].values()}
def steps_until_refused(m, kind):
    """Whole useful payments, each checked the way Metalwork.improved does: any stat above its previous rounded value."""
    f = {k: m.get(k, 0) for k in ('durability','speed','enchantability','damage','armor','toughness')}
    grade_d, n = 1.0, 0
    def stats(n):
        w = falloff(n)
        if kind == 'omni': return (round(180 + f['durability']*w), round(f['enchantability']*w), float(np.float32(4.5) + np.float32(f['speed']*w)))
        if kind == 'gun': return (round(2*f['durability']*w), round(f['enchantability']*w), float(np.float32(12) + np.float32(f['damage']*w)))
        return (round(2*f['durability']*w), round(f['enchantability']*w), f['armor']*w, f['toughness']*w)
    while n < 400 and any(a > b for a, b in zip(stats(n+1), stats(n))): n += 1
    return n
def bill(n): return sum(cost(k) for k in range(n))
def share(x): return math.ceil(math.log(1-x)/math.log(.8) - 1e-9)

def demand():
    mats = materials()
    table('Cost of repeat payments in one material', ['Payments','Items paid','Share of the possible gain'],
          [[n, bill(n), f'{100*(1-.8**n):.1f}%'] for n in (1,4,8,11,16,21,31,40,50)])
    rows = []
    for name in ('copper','iron','bronze','steel','tin','zinc','brass','andesite','gold','rose_gold','quartz','amethyst','diamond','netherite'):
        m = mats[name]; r = [name]
        for kind in ('armor','omni','gun'):
            n = steps_until_refused(m, kind); r += [n, f'{bill(n):,}']
        rows.append(r)
    table('When the bench finally refuses a material', ['Material','Armor piece, payments','Items','Omni-Tool, payments','Items',
          'Firearm with #899, payments','Items'], rows)
    # What a sensible owner buys. "Working" stops at 90% of each metal's possible gain, "finished" at 99%.
    craft = {'Helmet': (5,0), 'Chestplate': (8,0), 'Leggings': (7,0), 'Boots': (4,0), 'Omni-Tool': (2,0), 'Flintlock Pistol': (1,2), 'Clockwork Shotgun': (1,3)}
    w, z = bill(share(.9)), bill(share(.99))
    def gun_now(): # 16 bonus payments shared by every metal. Best damage: iron, then copper, on equal marginal gain.
        paid = {'iron': 0, 'copper': 0}; spent = {'iron': 0, 'copper': 0}; dmg = {'iron': .25, 'copper': .1}
        for _ in range(16):
            m = max(paid, key=lambda x: dmg[x]*.8**paid[x]); spent[m] += cost(paid[m]); paid[m] += 1
        return spent
    now = gun_now(); rows = []; totals = {}
    for item, (c, i) in craft.items():
        gun = item in ('Flintlock Pistol', 'Clockwork Shotgun')
        plans = {'iron core': (c, i + bill(4)), 'working': (c + w, i + w), 'finished': (c + z, i + z)}
        if gun: plans['working, 16 shared payments'] = (c + now['copper'], i + now['iron'])
        cell = lambda k: f'{plans[k][0]} / {plans[k][1]}'
        rows.append([item, f'{c} / {i}', cell('iron core'), cell('working, 16 shared payments') if gun else cell('working'), cell('working'),
                     cell('working, 16 shared payments') if gun else cell('finished'), cell('finished')])
        for k, (a, b) in dict(craft=(c, i), core=plans['iron core'], work_now=plans['working, 16 shared payments'] if gun else plans['working'],
                              work_899=plans['working'], done_now=plans['working, 16 shared payments'] if gun else plans['finished'],
                              done_899=plans['finished']).items():
            t = totals.setdefault(k, [0, 0]); t[0] += a; t[1] += b
    rows.append(['**All seven**'] + [f'**{totals[k][0]} / {totals[k][1]}**' for k in ('craft','core','work_now','work_899','done_now','done_899')])
    table('Seven destinations: copper / iron ingots', ['Item','Craft','Craft + iron core','90% of the gain, today','90%, with #899','99% of the gain, today','99%, with #899'], rows)
    out['totals'] = totals
    return totals

def recurring():
    rows = []
    for name, tool, xp in [('Copper core, Mining 0', 'copper', 0), ('Copper core, Mining 5', 'copper', 960), ('Copper core, Mining 10', 'copper', 14000),
                           ('Iron core, Mining 5', 'iron', 960), ('Iron core, Mining 10', 'iron', 14000), ('Diamond core, Mining 12', 'diamond', 23000)]:
        w = Worker(tool, xp=xp); s = w.state(); per = 1/s['wear']
        rows.append([name, f'{per:.0f}', f'{100/per:.2f}'])
    table('Repair bill by tool', ['Tool','Cuts per core item in the field','Core items per 100 cuts'], rows)

def coverage():
    if 'totals' not in out: demand()
    totals = out['totals']
    # Workshop bills from scripts/profile_costs.py --json: copper / iron per order.
    import profile_costs as pc
    orders = pc.audit(ROOT)
    def metal(name, prof):
        o = orders[name][prof]; mat = o['materials'] if isinstance(o, dict) else o.materials
        return mat.get('minecraft:copper_ingot', 0), mat.get('minecraft:iron_ingot', 0)
    projects = [('Integrated Kiln','integrated_kiln',1), ('21 Mechanical Crafters','create:mechanical_crafter',1), ('Compact Water Mill','compact_water_mill',1),
                ('Industrial Compact Water Mill','industrial_compact_water_mill',1), ('Quarry Refinery','quarry_refinery',1),
                ('Advanced Refinery','advanced_refinery',1), ('64 Conduits','copperline_conduit',8), ('Master Solar Panel','master_solar_panel',1),
                ('Master Solar Hearth','master_solar_hearth',1)]
    stage = {'Early workshop': ('copper', 480, 4), 'Powered workshop': ('iron', 2400, 6), 'Advanced': ('iron', 25000, 10)}
    rate = {}
    for profile in ('easy','normal','expert','extreme'):
        for st, (tool, k, rank) in stage.items():
            w = Worker(tool, xp=k, practice=k); s = w.state(); y = yield_per_cut(s, rank, profile); g = 72000/s['ticks']
            rate[profile, st] = tuple(g*(y[m] - (s['wear'] if m == tool else 0)) for m in ('copper','iron'))
    def hours(need, r): return max((n/x if x > 0 else math.inf) for n, x in zip(need, r) if n) if any(need) else 0
    f = lambda h: 'never' if math.isinf(h) else f'{h*60:.0f} min' if h < 1.5 else f'{h:.1f} h'
    rows = []
    for profile in ('normal','expert','extreme'):
        for label, key in [('Workshop: kiln, crafters, both water mills, Quarry Refinery, Advanced Refinery, 64 conduits', 'shop'),
                           ('Seven items: iron cores', 'core'), ('Seven items at 90%, today', 'work_now'), ('Seven items at 90%, with #899', 'work_899'),
                           ('Seven items at 99%, today', 'done_now'), ('Seven items at 99%, with #899', 'done_899'), ('Master Solar Panel + Hearth', 'solar')]:
            if key == 'shop': need = [sum(q*metal(n, profile)[j] for _, n, q in projects[:7]) for j in (0,1)]
            elif key == 'solar': need = [sum(metal(n, profile)[j] for _, n, q in projects[7:]) for j in (0,1)]
            else: need = totals[key]
            rows.append([profile.title(), label, f'{need[0]:,} / {need[1]:,}'] + [f(hours(need, rate[profile, st])) for st in stage])
    table('Hours for one companion to pay each bill', ['Difficulty','Bill','Copper / iron', *[f'{s} companion' for s in stage]], rows)

# ---------------------------------------------------------------- candidate settings
def curves():
    marks = [30, 60, 180, 600, 1800, 6000]
    cases = [('Leave alone', {}), ('Companion growth 75%', dict(growth=.75)), ('Companion growth 50%', dict(growth=.5)),
             ('Companion growth 25%', dict(growth=.25)), ('Companion growth 0%', dict(growth=0)), ('Companion rank ceiling 6', dict(ceiling=6)),
             ('Companion rank ceiling 3', dict(ceiling=3)), ('rawMetalRank 7 (existing key, also moves the player)', dict(raw_rank=7)),
             ('rawMetalRank 0 (existing key, also moves the player)', dict(raw_rank=0))]
    for profile in ('normal','extreme'):
        rows = []
        for metal in ('copper','iron'):
            for name, kw in cases:
                if profile == 'extreme' and 'raw_rank' in kw: continue
                t = timeline('copper', marks, operator_curve, profile, **kw)
                rows.append([metal, name] + [f"{r[metal]:,.0f}" for r in t] + [f"{t[1][metal]/base[1][metal]:.0%} / {t[-1][metal]/base[-1][metal]:.0%}"
                             if (base := timeline('copper', marks, operator_curve, profile)) else ''])
        table(f'Candidate settings, one {profile.title()} companion, cumulative metal found',
              ['Metal','Setting','30 min','1 h','3 h','10 h','30 h','100 h','Share of today at 1 h / 100 h'], rows)

SECTIONS = dict(inventory=inventory, reach=reach, strokes=strokes, production=production, split=split, instant=instant, sustained=sustained, upkeep=upkeep, shop=shop, opening=opening,
                demand=demand, recurring=recurring, coverage=coverage, curves=curves)
if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    cli.add_argument('sections', nargs='*', help=', '.join(SECTIONS)); cli.add_argument('--json', type=Path)
    args = cli.parse_args(); check()
    for s in args.sections or SECTIONS: SECTIONS[s]()
    if args.json: args.json.write_text(json.dumps(out, indent=1, default=str) + '\n')
