// Generate original 16 x 96 pixel, seamless longitudinal profiles for the four corner facets.
// Run conduit_windows.py first. Use node scripts/art/conduit_rails.mjs --models-only
// to rebuild inventory models without replacing the hand-painted rails.
import {strict as assert} from 'node:assert';
import {execFileSync} from 'node:child_process';
import {readFileSync, writeFileSync} from 'node:fs';

const check = process.argv.includes('--check');
const root = 'demo/src/main/resources/assets/mycraft';
const profiles = {
    signal: '130e18 371724 6a111e a90e1e d61b27 ff4545 f12b34 e11723 d21221 c10d1c a70917 910719 730e1e 520f1d 301523 130e18',
    energy: '0c111b 455867 233140 091322 15aabe 63f9ff 116479 14232c 09151e 0a6474 36ebff 0b99b0 07111c 233443 32454c 0c111b',
    heat:   '14161e 57606a c4cfcc 767978 292535 8d3923 fa791d ffdb75 ffa331 e9571c 792d1c 27202c 8b827a 625d60 414049 13141e',
    fluid:  '0b1220 526879 c2e0df 36475e 10192b 174575 338aaa 77d4dd 36a5c3 197ca2 104f73 10192b 36475e 8caaaf 425664 0b1220'
};
const textures = {particle:'mycraft:block/conduit_forged', copper:'mycraft:block/conduit_shaft'};
for (const [name, profile] of Object.entries(profiles)) {
    const colors = profile.split(' ');
    const raster = Buffer.alloc(16*96*3);
    for (let y=0; y<96; y++) for (let x=0; x<16; x++) {
        // Small staggered highlights, never a transverse seam or connector.
        let scale = 1;
        if (name !== 'signal' && (x===2 || x===13) && (y+x*7)%24 < 6) scale = .58;
        if (name === 'energy' && (x===7 || x===8) && (y+3)%32 < 4) scale = 2.8;
        if (name === 'signal' && x===5 && y%48 > 34) scale = .90;
        for (let c=0; c<3; c++)
            raster[(y*16+x)*3+c] = Math.min(255,Math.round(parseInt(colors[x].slice(c*2,c*2+2),16)*scale));
    }
    textures[name] = 'mycraft:block/conduit_'+name;
    if (!check && !process.argv.includes('--models-only')) execFileSync('convert',['-size','16x96','-depth','8','rgb:-','-strip',
        'PNG32:'+root+'/textures/block/conduit_'+name+'.png'],{input:raster});
}

// Same octagonal section as ConduitRails. Four copper walls enclose a 4.8 px item bore.
// The four diagonal walls share their outside edges with the copper walls.
const radius = 3.68, shoulder = 2.04, bore = 2.4;
const rounded = value => +value.toFixed(5);
const axes = [['west','east'],['down','up'],['north','south']];
const elements = [];
function facet(axis, sign, name, outer, width, angle=0) {
    // Stagger overlapping end grains to keep the rim free of coplanar faces.
    const lip = angle ? .02 : 0;
    const from = [lip, 8-width, 8-width], to = [16-lip, 8+width, 8+width];
    from[axis] = sign ? 8+bore : 8-outer;
    to[axis] = sign ? 8+outer : 8-bore;
    const outside = axes[axis][sign], inside = axes[axis][1-sign];
    const faces = {
        [outside]: {texture:'#'+name, uv:[0,0,16,16], rotation:90},
        [inside]: {texture:'#edge', uv:[0,0,16,16], rotation:90},
    };
    for (const side of axes[0]) faces[side] = {texture:'#edge',uv:[0,0,16,5]};
    const part = {from:from.map(rounded),to:to.map(rounded),faces};
    if (angle) part.rotation = {origin:[8,8,8],axis:'x',angle};
    elements.push(part);
}
const diagonal = (radius+shoulder)/Math.SQRT2;
const halfWidth = (radius-shoulder)/Math.SQRT2;
for (const axis of [1,2]) for (const sign of [0,1]) {
    facet(axis, sign, 'copper', radius, shoulder);
    const channel = axis===1 ? (sign ? 'signal':'fluid') : (sign ? 'heat':'energy');
    facet(axis, sign, channel, diagonal, halfWidth, 45);
}
// Inventory icons carry the full maker's mark in place of the rotating gear pairs.
Object.assign(textures, {mark:'mycraft:block/conduit_hallmark',edge:'mycraft:block/conduit_forged'});
for (const axis of [1,2]) for (const sign of [0,1]) {
    const from = Array(3).fill(6.1), to = Array(3).fill(9.9);
    from[axis] = rounded(sign ? 8+radius : 8-radius-.28);
    to[axis] = rounded(sign ? 8+radius+.28 : 8-radius);
    const side = axes[axis][sign];
    const faces = {[side]:{texture:'#mark',uv:[0,0,16,16]}};
    for (const edge of axes.flat()) if (!axes[axis].includes(edge)) faces[edge]={texture:'#edge',uv:[0,0,16,2]};
    elements.push({from,to,faces});
}
// Validate the generated section independently of Minecraft. Each full-length edge must
// join exactly two outside faces. All corners stay inside the 4.25-pixel swept radius.
const corners = new Map();
for (const part of elements.slice(0,8)) {
    const angle = (part.rotation?.angle ?? 0) * Math.PI / 180;
    const side = Object.keys(part.faces)[0];
    const vertical = axes[1].includes(side);
    const plane = (['up','south'].includes(side) ? part.to : part.from)[vertical ? 1 : 2] - 8;
    for (const end of [part.from, part.to]) {
        const u = vertical ? plane : end[1]-8, v = vertical ? end[2]-8 : plane;
        assert(Math.hypot(u, v) <= 4.25 && Math.abs(plane) > bore);
        const corner = [u*Math.cos(angle)-v*Math.sin(angle),v*Math.cos(angle)+u*Math.sin(angle)]
            .map(n=>n.toFixed(3)).join(',');
        corners.set(corner, (corners.get(corner)??0)+1);
    }
}
assert.equal(corners.size,8);
for (const count of corners.values()) assert.equal(count,2);
function publish(file, body) {
    if (check) assert.equal(readFileSync(file,'utf8'), body, 'Stale conduit icon: '+file);
    else writeFileSync(file,body);
}
publish(root+'/models/block/copperline_conduit_inventory.json',
    JSON.stringify({parent:'minecraft:block/block',textures,elements},null,2)+'\n');

// The wireless item's existing crystal frame surrounds the same hollow sleeve.
const frame = JSON.parse(readFileSync(root+'/models/block/remote_conduit_frame.json','utf8'));
const parts = [...frame.elements, ...elements];
publish(root+'/models/block/remote_conduit.json',
    JSON.stringify({parent:frame.parent,textures:{...frame.textures,...textures}},null,2).slice(0,-2)
    + ',\n  "elements": [\n    '+parts.map(part => JSON.stringify(part)).join(',\n    ')+'\n  ]\n}\n');
