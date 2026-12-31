#!/usr/bin/env python3
"""How much the quest book and Project Table plans constrain a player. Research for issue #935; reads files only.

    python3 scripts/progression_freedom.py > docs/evidence/progression-935/freedom.json
"""
import collections, functools, glob, json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
quests = {}
for f in sorted((ROOT/'coppermine/content/chapters').glob('*.json')):
    chapter = json.loads(f.read_text())
    for q in chapter['quests']: quests[f"{chapter['id']}.{q['id']}"] = (chapter['id'], q)
parents = {k: [p if '.' in p else f'{c}.{p}' for p in q.get('requires', [])] for k, (c, q) in quests.items()}
depth = functools.lru_cache(None)(lambda k: 1+max(map(depth, parents[k]), default=0))
above = functools.lru_cache(None)(lambda k: frozenset(parents[k]).union(*map(above, parents[k])))
roots = [k for k in quests if not parents[k]]
plans = collections.defaultdict(list)
for f in sorted((ROOT/'coppermine/src/main/resources/data/coppermine/recipe').rglob('*.json')):
    d = json.loads(f.read_text())
    if d.get('type') == 'coppermine:integration': plans['+'.join(d['requires']) or 'none'].append(f.stem)
uses = collections.Counter(r for k, v in plans.items() for r in k.split('+') for _ in v)
print(json.dumps({
    'quests': len(quests), 'chapters': len({c for c, _ in quests.values()}), 'open_from_the_start': len(roots),
    'chapters_without_an_open_quest': sorted({c for c, _ in quests.values()}-{quests[k][0] for k in roots}),
    'steps_deep': dict(sorted(collections.Counter(map(depth, quests)).items())),
    'most_depended_on': collections.Counter(a for k in quests for a in above(k)).most_common(6),
    'project_table_plans': sum(map(len, plans.values())), 'plans_by_demonstration': dict(uses.most_common()), 'plans': plans}, indent=1))
