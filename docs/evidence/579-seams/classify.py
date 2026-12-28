"""Test 28 hypotheses for #579. Local numeric inputs only. Python 3.10+."""
import argparse
import csv
import hashlib
import io
from collections import Counter, defaultdict
from pathlib import Path
import re

PINS = {
    'inventory': '1efe91347dd54fcd64444a85351879d2edaefcfb1ff093f153404231cb38e69f',
    'axes': '856569964551e04bac1e6227638dc77f66fa3dfa9aee44cbe47388a161b005c5',
    'state_refs': '6fd5431fd9fdcecfeff26d8a72e0173dd58f2a32bc1bbd5c2955837b84983384',
}
C, J, D, M, U = 'continuous', 'joint', 'directed', 'model', 'unresolved'

# Expectations never use measured flags or edge values. X is texture left/right.
# Y is texture top/bottom. Evidence codes in README.md. First matching rule wins.
MC = [
    ('grass_block_(side|snow)|mycelium_side|podzol_side|(crimson|warped)_nylium_side', C,D,'layers','turf over substrate'),
    ('.*_glazed_terracotta', J,J,'note','rotated ornament'),
    ('(.*_)?(concrete(_powder)?|terracotta|wool)', C,C,'use','continuous color field'),
    ('.*(_log|_stem)_top|.*bamboo_block_top', J,J,'note','end grain'),
    ('.*(_log|_stem)|.*bamboo_block', D,C,'use','grain along trunk'),
    ('.*_planks', C,D,'use','board courses'),
    ('bamboo_mosaic', U,U,'use','mosaic pattern'),
    ('muddy_mangrove_roots_(side|top)|melon_top', C,C,'note','natural repeat'),
    ('melon_side', C,C,'note','known band on rind'),
    ('pumpkin_(side|top)', U,U,'use','single fruit outline shared with carved faces'),
    ('carved_pumpkin|jack_o_lantern', J,J,'note','carved face'),
    ('(.*_)?froglight_(top|side)', J,J,'note','light rim'),
    ('(.*_)?chiseled_.*|bookshelf|structure_block_.*|jigsaw_.*', J,J,'note','framed composition'),
    ('(diamond|gold|iron|lapis|netherite|copper)_block|(weathered|oxidized|exposed)_copper', J,J,'note','framed ingot or gem'),
    ('(.*_)?cut_copper|cut_(red_)?sandstone|purpur_block', J,J,'use','cut panels'),
    ('(.*_)?(bricks|tiles)', C,D,'use','masonry courses'),
    ('polished_.*|smooth_stone(_slab_side)?', J,J,'note','finished stone'),
    ('(quartz|purpur)_pillar', D,C,'use','shaft fluting'),
    ('(quartz|purpur)_pillar_top', J,J,'use','shaft cap'),
    ('quartz_block_bottom', C,C,'use','smooth quartz field'),
    ('quartz_block_(side|top)|emerald_block', U,U,'use','possible bevel'),
    ('(red_)?sandstone(_top|_bottom)?|.*_coral_block|.*_ore|.*sponge|ancient_debris_.*|'
     'glowstone|shroomlight|redstone_block|nether_wart_block|budding_amethyst', C,C,'family','natural or quilted repeat'),
    ('andesite|amethyst_block|basalt_(top|side)|bedrock|blackstone(_top)?|blue_ice|calcite|clay|coal_block|'
     'coarse_dirt|cobbled_deepslate|cobblestone|crimson_nylium|crying_obsidian|dark_prismarine|deepslate(_top)?|diorite|'
     'dirt|dripstone_block|end_stone|gilded_blackstone|granite|grass_block_top|gravel|honeycomb_block|moss_block|'
     'mossy_cobblestone|mud|mycelium_top|netherrack|obsidian|packed_ice|packed_mud|podzol_top|raw_.*_block|red_sand|'
     'rooted_dirt|sand|smooth_basalt|snow|soul_sand|soul_soil|stone|tuff|warped_nylium|warped_wart_block', C,C,'use','bulk material'),
    ('hay_block_.*|bone_block_.*', C,C,'use','fiber or bone'),
    ('(barrel|bee_nest|beehive|blast_furnace|cartography_table|crafter|crafting_table|dispenser|dropper|'
     'fletching_table|furnace|jukebox|loom|observer|piston|smithing_table|smoker|target|tnt|trial_spawner|vault)_.*|'
     'note_block|(.*_)?copper_bulb.*|redstone_lamp.*|lodestone_.*|respawn_anchor_.*', J,J,'use','framed object or working face'),
    ('suspicious_.*|sculk_catalyst_.*', M,M,'use','state or substrate transition'),
]
CREATE = [
    ('palettes/stone_types/(natural/.*|limestone|scorchia|scoria)|.*zinc_ore|raw_zinc_block', C,C,'use','raw stone or ore'),
    ('palettes/stone_types/cut/.*', C,C,'use','plain cut family like quilted andesite'),
    ('palettes/stone_types/(brick|small_brick)/.*', C,D,'use','masonry courses'),
    ('palettes/stone_types/(polished|slab|cap)/.*', J,J,'use','polished stone or shaft cap'),
    ('palettes/stone_types/(layered|pillar)/.*', M,M,'use','connected texture can replace face'),
    ('palettes/rose_quartz_side|cardboard_block_front', C,C,'quilt','quilted repeat'),
    ('palettes/rose_quartz_top', U,U,'use','possible end grain'),
    ('(bound_)?cardboard_block_.*', U,U,'use','possible flap or binding'),
    ('copper/.*shingles', C,D,'use','shingle courses'),
    ('copper/.*|palettes/.*tiles', J,J,'use','panel or tile work'),
    ('andesite_block|brass_block|zinc_block|(industrial|weathered)_iron_block(_top)?', J,J,'use','framed alloy or ingot'),
]


def role(row):
    ns, name = row['texture'].split(':block/')
    if not int(row['cube_choice_faces']):
        if ns == 'minecraft' and name in ('farmland', 'farmland_moist', 'dirt_path_top', 'powder_snow',
                                          'azalea_top', 'flowering_azalea_top', 'brown_mushroom_block',
                                          'red_mushroom_block', 'mushroom_stem', 'mushroom_block_inside'):
            return C,C,'face','full UV on smaller or multipart model'
        if name.endswith('_connected'):
            return M,M,'model','connected atlas'
        if int(row['choice_faces']):
            return M,M,'model','partial or custom geometry'
        if int(row['static_faces']):
            return M,M,'model','no direct blockstate use found'
        if name.endswith('_particle'):
            return M,M,'model','particle slot'
        return U,U,'model','no static faces found'
    if ns == 'coppermine':
        if name in ('tin_block', 'steel_block', 'bronze_block', 'rose_gold_block'):
            return J,J,'use','framed ingot candidate'
        return M,M,'model','machine or lamp'
    for pattern, x, y, basis, family in MC if ns == 'minecraft' else CREATE:
        if re.fullmatch(pattern, name):
            return x,y,basis,family
    if ns == 'create':
        return M,M,'model','equipment or casing'
    return U,U,'use','design pending'


def rows(src, key):
    raw = (src / f'{key}.csv').read_bytes()
    if hashlib.sha256(raw).hexdigest() != PINS[key]:
        raise ValueError(f'Unexpected {key} input. Review the Test 28 rule scope.')
    return csv.DictReader(io.StringIO(raw.decode('utf8')))


def write(out, key, data):
    with (out / f'{key}.csv').open('x', encoding='utf8', newline='') as f:
        writer = csv.DictWriter(f, fieldnames=list(data[0]), lineterminator='\n')
        writer.writeheader()
        writer.writerows(data)


def process(src, out):
    inv = {r['texture']:r for r in rows(src,'inventory') if r['packed'] == r['source'] == 'opaque'}
    pairs = {(r['texture'],r['axis']):r for r in rows(src,'axes') if r['texture'] in inv}
    refs = defaultdict(list)
    for r in rows(src, 'state_refs'):
        if int(r['cube_faces']):
            refs[r['texture']].append(r)
    assert len(inv) == 1138 and len(pairs) == 2276
    by_id, flags, edges = [], [], []
    for t,r in inv.items():
        assert sum(int(z['cube_faces']) for z in refs[t]) == int(r['cube_choice_faces'])
        x,y,basis,family = role(r)
        base = r['layer_base'] or r['variant_base'] or r['via']
        row = dict(texture=t, x=x, y=y, basis=basis, family=family, route=r['route'], base=base,
                   quilt_history=r['quilt_history'], cube_choice_faces=r['cube_choice_faces'],
                   cube_blocks=' '.join(sorted({z['block'] for z in refs[t]})))
        for axis,status in [('x',x),('y',y)]:
            a = pairs[t,axis]
            row[f'flag_{axis}'] = a['priorities']
            row[f'score_{axis}'] = a['score']
            if a['priorities']:
                flags.append(dict(texture=t, axis=axis, expected=status, family=family, basis=basis,
                                  **{k:a[k] for k in ['priorities','score','join','drift','source_join','source_drift',
                                                     'edge_first','edge_last','route','quilt_history','earlier_repair']}, base=base))
            elif status == C:
                def common(prefix):
                    f,l = (float(a[prefix + k]) for k in ('edge_first','edge_last'))
                    return min(abs(f),abs(l)) if f*l > 0 else 0.0
                edges.append(dict(texture=t, axis=axis, extra=round(common('')-common('source_'),3),
                                  **{k:a[k] for k in ['edge_first','edge_last','source_edge_first',
                                                      'source_edge_last','score','route','cube_choice_faces']}))
        by_id.append(row)
    assert len(flags)==748 and len({v['texture'] for v in flags})==596
    flags.sort(key=lambda v: (v['expected'], -float(v['score']), v['texture'], v['axis']))
    edges.sort(key=lambda v: (-v['extra'], v['texture'], v['axis']))
    assert len(edges)==479 and len({v['texture'] for v in flags if v['expected']==C})==40
    write(out,'expectations',by_id)
    write(out,'flagged',flags)
    write(out,'edges',edges)
    return by_id, flags


def wall_pass(records, flags):
    """Rank each ID by strongest eligible axis. Two samples per recolor base."""
    ids = {r['texture']: r for r in records}
    prior = {'minecraft:block/'+name for name in ('sandstone_bottom', 'melon_side', 'muddy_mangrove_roots_side')}
    assert prior.issubset({v['texture'] for v in flags if v['expected']==C})
    first, colors, shortlist = set(), Counter(), []

    def placement(texture):
        blocks = ids[texture]['cube_blocks'].split()
        block = texture.replace(':block/', ':')
        if texture.endswith('_shingles'):
            block = 'create:waxed_' + texture.split('/')[-1]
        if block not in blocks:
            block, = [b for b in blocks if not b.endswith('_slab')]
        return block + ('[axis=y]' if block.endswith('_log') else '')

    for v in flags:
        t, base = v['texture'], v['base']
        if v['expected'] != C or t in prior or t in first:
            continue
        first.add(t)
        if v['route'] == 'recolored':
            colors[base] += 1
            if colors[base] > 2:
                continue
        if base:
            companion = base
        elif '/cut/' in t:
            companion = 'create:block/palettes/stone_types/cut/andesite_cut'
        elif '/brick/' in t:
            companion = 'create:block/palettes/stone_types/brick/andesite_cut_brick'
        elif t == 'minecraft:block/sand':
            companion = 'minecraft:block/red_sand'
        else:
            assert t in ('minecraft:block/quartz_bricks', 'minecraft:block/stone_bricks')
            companion = 'minecraft:block/nether_bricks'
        focus = 'course' if v['family'].endswith('courses') else 'field'
        axes = ' '.join(a for a in 'xy' if ids[t][a] == C and ids[t][f'flag_{a}'])
        shortlist.append(dict(rank=len(shortlist)+1, focus=focus, block=placement(t), texture=t,
                              check=axes, strongest=v['axis'], metric=v['priorities'], score=v['score'],
                              route=v['route'], comparison=placement(companion), comparison_texture=companion,
                              comparison_flag_same_axis=ids[companion]['flag_' + v['axis']]))
    assert len(first)==37 and len(shortlist)==20
    return shortlist


def report(ids, flags, wall):
    print('Namespace, axes, flags, IDs, flagged IDs, continuous, joint, directed, model, unresolved')
    for ns in ('minecraft', 'create', 'coppermine', ''):
        group = [r for r in ids if r['texture'].startswith(ns)]
        subset = [r for r in flags if r['texture'].startswith(ns)]
        expected = Counter(r[k] for r in group for k in 'xy')
        flagged = Counter(v['expected'] for v in subset)
        print(ns or 'all', 2*len(group), len(subset), len(group), len({v['texture'] for v in subset}),
              *(f'{flagged[s]}/{expected[s]}' for s in (C,J,D,M,U)))
    print('shortlist', Counter(r['focus'] for r in wall))


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--src', type=Path, required=True)
    cli.add_argument('--out', type=Path, required=True)
    args = cli.parse_args()
    args.out.mkdir(parents=True, exist_ok=False)
    records, flags = process(args.src, args.out)
    wall = wall_pass(records, flags)
    write(args.out,'wall-pass',wall)
    report(records,flags,wall)
