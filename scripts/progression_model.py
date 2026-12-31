#!/usr/bin/env python3
"""Earning, spending and travel scenarios for issue #935. Research only: reads source and data, never edits the game.

    python3 scripts/progression_model.py

XP rates come from scripts/skill_value_model.py (the same five gear stages). Lines marked ASSUMPTION are choices, not
measurements. Change them at the top and run again.
"""
import json, math, re
import numpy as np
import skill_value_model as base

SHARE = {'light': .10, 'middle': .25, 'heavy': .50}  # ASSUMPTION: share of play time spent at the forge
HOURS = [.5, 2, 5, 10, 20, 40]
CORE = ['general_water_breathing', 'general_breath', 'general_clear_water', 'general_gentle_steps', 'general_step',
        'general_quick_meal', 'general_mobile_meal']  # ASSUMPTION: a plausible wanted set, not Zeke's actual list
RATE = {'easy': 80, 'normal': 100, 'expert': 150, 'extreme': 200}
# name, rank, tool speed, Quarry Rhythm, extra find chance, dry-streak relief: the stages of base.shop()
STAGES = [(1, 4.5, 0, 0, 0), (4, 5.94, 3, .04, 0), (6, 11.02, 5, .10, 3), (8, 12.21, 5, .10+.2*3/23, 3), (10, 13.4, 5, .10+.2*6/26, 6)]

shop = {o['id']: o for o in json.loads((base.DATA/'copperline/shop.json').read_text())['offers']}
price = lambda i, mode='normal': math.ceil(shop[i]['cost']*RATE[mode]/100)
general = {k: sum(v) for k, v in base.GENERAL_COST.items()}
core, total = sum(general[k] for k in CORE), sum(general.values())

def stage(rank, speed, rhythm, chance, relief):
    per = base.finds(rank, chance, relief)*(5+2*min(rank, 10)) + (4 if rank >= 8 else 3 if rank >= 5 else 2)/3
    cuts = 1200/base.ticks(speed, 2, 1+.05*rhythm)
    return rank, cuts, cuts*per
R, CUTS, XP = map(np.array, zip(*(stage(*s) for s in STAGES)))
rate = lambda rank: float(np.interp(rank, R, XP))

def play(hours, share, spend=lambda t, wallet, earned: 0.0):
    """Step one minute at a time. Returns XP earned and the first hour the set aside for perks reaches each target."""
    marks = perks = wallet = earned = bought = 0.0; hit = {}
    for m in range(int(hours*60)):
        rank = min(10, base.bisect_right(base.RANK, marks))
        marks += share*float(np.interp(rank, R, CUTS)); gain = share*rate(rank); earned += gain; wallet += gain
        out = min(wallet, spend(m/60, gain, earned)); wallet -= out; bought += out
        for name, need in (('core', core), ('all', total)):
            if wallet >= need: hit.setdefault(name, m/60)
    return earned, bought, hit, rank

def breath():
    rows = []
    for rank in (1, 4, 6, 8, 10):
        a = general['general_breath']/rate(rank); b = 1536/rate(rank)
        rows.append([rank, f'{rate(rank):.0f}', f'{a:.1f}', f'{b:.1f}', *(f'{b*f*60/26.25:.0f}' for f in (.02, .10, .50))])
    base.table('How long Long Breath 3 lasts if you save straight for Water Breathing',
        ['Mining rank','Forge XP a minute','Forge minutes to Long Breath 3','Forge minutes until Water Breathing','Full 26-second breaths used if 2% of that time is spent diving','10%','50%'], rows)

def phases():
    rows = [[f'{h:g} h', *(f'{e:,.0f} XP, Mining {r}' for e, _, _, r in (play(h, s) for s in SHARE.values()))] for h in HOURS]
    base.table(f'Minecraft XP earned from the forge alone (the useful set costs {core:,}, everything {total:,})',
               ['Play time', *(f'{k.title()}: {v:.0%} of play at the forge' for k, v in SHARE.items())], rows)

def styles():
    flows = {'Never uses the shop': lambda t, g, e: 0, 'Occasional shortages: 10 casings an hour': lambda t, g, e: 10*9/60,
             'Repeated parts: 50 casings an hour': lambda t, g, e: 50*9/60, 'Bulk: half of all XP': lambda t, g, e: g/2,
             'Skips ahead: first 2,000 XP on machines': lambda t, g, e: g if e <= 2000 else 0}
    rows = []
    for name, f in flows.items():
        _, bought, hit, _ = play(40, SHARE['middle'], f); at20 = play(10, SHARE['middle'], f)[1]
        rows.append([name, f"{hit['core']:.1f} h", f"{hit['all']:.1f} h", f'{at20:,.0f} XP = {at20/9:,.0f} casings'])
    base.table('Five ways to use the shop, Normal, a quarter of play at the forge', ['Style','Useful General set paid','Everything paid','Spent at the shop in 10 hours'], rows)

def casing():
    rows = []
    for mode in ('easy', 'normal', 'expert', 'extreme'):
        cost = 25*price('casing', mode)
        rows.append([mode.title(), {'easy':'make 1','normal':'make 1','expert':'make 8','extreme':'make 256'}[mode], cost, *(f'{cost/x:.1f}' for x in XP)])
    base.table('Fifty Andesite Casings from Ada (18 XP for 2 on Normal), in minutes of forge work', ['Difficulty','To unlock','XP',*(f'Mining {r}' for r in R)], rows)
    rows = [[f'{line} a minute', *(f'{line*60/(x/9):.1f}' for x in XP)] for line in (2, 10, 30)]
    base.table('Forge minutes that buy as many casings as an unattended line makes in one hour, Normal', ['Line speed',*(f'Mining {r}' for r in R)], rows)

def machine():
    bills = json.loads(__import__('subprocess').check_output(['python3', str(base.ROOT/'scripts/profile_costs.py'), '--json']))
    rows = []
    for offer, item in (('kiln','integrated_kiln'), ('advanced_refinery','advanced_refinery'), ('industrial_compact_water_mill','industrial_compact_water_mill')):
        if item not in bills: rows.append([offer, price(offer), 'no bill', '', '', '', '']); continue
        mats = {k.split(':')[1]: v for k, v in bills[item]['normal']['materials'].items()}
        worth = sum(v*price({'copper_ingot':'copper_ingot','iron_ingot':'iron_ingot','zinc_ingot':'zinc_ingot','gold_ingot':'gold_ingot'}[k]) for k, v in mats.items() if k in ('copper_ingot','iron_ingot','zinc_ingot','gold_ingot'))
        rows.append([offer, price(offer), ', '.join(f'{v} {k}' for k, v in sorted(mats.items(), key=lambda q: -q[1])[:5]), worth, *(f'{price(offer)/x:.1f}' for x in (XP[1], XP[2], XP[4]))])
    base.table('A replacement machine, Normal', ['Offer','XP','Largest raw materials','Metal in it at Ada\'s ingot prices','Minutes at Mining 4','Mining 6','Mining 10'], rows)

def allowance():
    """A restriction considered and withdrawn: ordinary price while lifetime purchases stay within free + produced; beyond that, `over` times the price."""
    rows = []; free, over = 64, 2
    for name, want, made in (('Zeke: 14 made by hand, wants 50', 50, 14), ('Early builder, wants 128', 128, 20), ('Bulk buyer without a line, wants 1,000', 1000, 64), ('Same buyer with a line that made 1,000', 1000, 1000)):
        cheap = min(want, free+made); rows.append([name, want*9, int((cheap+(want-cheap)*over)*9)])
    base.table(f'A withdrawn restriction on casings: ordinary price for the first {free} plus one for each you made, {over}x beyond', ['Case','XP today','XP under the restriction'], rows)

def attention():
    """A casing line against forge work, both in minutes of the player's attention. ASSUMPTION: 45 minutes to build and stock a line."""
    rows = [[f'{line} a minute', *(f'{45*(x/9)/(line*60):.1f}' for x in XP)] for line in (2, 10, 30)]
    base.table('Hours a line must run before 45 minutes of building it beats 45 minutes of mining for casings', ['Line speed',*(f'Mining {r}' for r in R)], rows)
    rows = []
    for i in (1, 2, 4):
        per = XP[i]/9*60
        rows.append([f'Mining {R[i]}', f'{5*per:,.0f}', f'{4.25*600:,.0f}, with 4.25 hours free for anything', f'{4.25*600+4.25*per:,.0f}'])
    base.table('Five hours of play, Normal: casings gained', ['Rank','Mines all five hours','Builds a 10-a-minute line, then does something else','Builds the line, then mines'], rows)

def loop():
    """Buying cobblestone (16 for 24 XP) to hand-sift it: 4 cobblestone a rinse, one rinse every 40 ticks."""
    rows = []
    for name, rank, bonus in (('Mining 8, Prospector 5', 8, .10), ('Mining 10, no talents', 10, 0), ('Mining 10, Prospector 5', 10, .10)):
        gross = base.finds(rank, bonus, 0)*(5+2*rank)+4/3; net = gross-6
        rows.append([name, f'{gross:.2f}', f'{net:+.2f}', f'{net*30:.0f}', f'{rate(rank):.0f}'])
    base.table('The self-funding loop: XP from sifting bought cobblestone', ['Player','XP a rinse','After paying 6 XP for cobblestone','Net XP a minute','Forge XP a minute'], rows)

def travel():
    page = 27*4*64; inv = 36*64; rows = []
    for name, n in (('Inventory only', inv), ('Inventory and a belt with one base drawer page', inv+page), ('The same with four pages', inv+4*page)):
        rows.append([name, f'{n:,}', f'{n/8/60:.0f}'])
    base.table('What one free trip home carries, against one conduit at its fastest setting (8 items a second)', ['Traveller','Items','Conduit minutes to match'], rows)

def death():
    rows = []
    for points in (500, 1536, 4000, 9216):
        level = next(l for l in range(200) if (l*l+6*l if l < 16 else 2.5*l*l-40.5*l+360 if l < 31 else 4.5*l*l-162.5*l+2220) > points)-1
        rows.append([f'{points:,}', level, min(100, 7*level), f'{1-min(100, 7*level)/points:.0%}'])
    base.table('Unspent XP lost on death under vanilla rules', ['XP held','Level','Most that can be picked up again','Lost for good'], rows)

def demand():
    line = 600  # ASSUMPTION: one modest line, 10 finished items a minute, running while the player is elsewhere
    sinks = [('One settlement delivery today', 8), ('One Miller trade, until it restocks (16 x 24 cobble)', 384),
             ('Advanced Refinery, raw units', 213), ('A small job house, blocks', 562), ('A large job house, blocks', 1090),
             ('Dressing works template, blocks', 6144), ('Three-wide road, 500 blocks long', 1500)]
    base.table('How long one 600-an-hour line needs to fill each kind of demand', ['Demand','Items','Line time'],
               [[n, f'{q:,}', f'{q/line*60:.0f} min' if q < line else f'{q/line:.1f} h'] for n, q in sinks])
    rows = []
    for people in (4, 12, 30):
        for each in (2, 4): rows.append([people, each, people*each*3, f'{people*each*3/line:.0%}'])
    base.table('What residents would absorb if each used a few finished goods a Minecraft day (three days an hour)',
               ['Residents','Goods each a day','Goods an hour','Share of one line'], rows)
    rows = [[n, f'{line*n:,}', f'{line*n/60/rate(1):.0%}', f'{line*n/60/rate(6):.0%}'] for n in (.25, 1, 8)]
    base.table('If residents paid XP for finished goods: income from one unattended line',
               ['XP an item','XP an hour','Against forging at Mining 1','Against forging at Mining 6'], rows)
    em = shop['emerald']['cost'] if 'emerald' in shop else None
    sheet = shop['copper_sheet']['cost']
    base.table('Buying copper sheets from Ada and selling them to a resident for one emerald (Normal)',
               ['Sheets asked','Cost at Ada','Emerald at Ada','Loop pays?'], [[n, n*sheet, em, 'yes' if n*sheet < em else 'no'] for n in (6, 8, 10, 12)])

def trips():
    rows = []
    for dist in (500, 1500, 4000):
        mins = dist/5.6/60
        rows.append([f'{dist:,}', f'{mins:.1f}', *(f'{mins*rate(r):.0f}' for r in (1, 4, 6))])
    base.table('What a saved walk is worth: sprint minutes and the forge XP earned in that time',
               ['Blocks','Minutes sprinting','XP at Mining 1','XP at Mining 4','XP at Mining 6'], rows)

if __name__ == '__main__':
    base.check()
    for f in (breath, phases, styles, casing, machine, allowance, attention, loop, travel, death, demand, trips): f()
