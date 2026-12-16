// Generate original 16 x 96 pixel, seamless longitudinal profiles for the four corner pipes.
// Run conduit_windows.py first. Use node scripts/art/conduit_rails.mjs --models-only
// to share its plate with inventory models without replacing the hand-painted rails.
import {execFileSync} from 'node:child_process';
import {readFileSync, writeFileSync} from 'node:fs';

const root = 'demo/src/main/resources/assets/mycraft';
const profiles = {
    signal: '130e18 371724 6a111e a90e1e d61b27 ff4545 f12b34 e11723 d21221 c10d1c a70917 910719 730e1e 520f1d 301523 130e18',
    energy: '0c111b 455867 233140 091322 15aabe 63f9ff 116479 14232c 09151e 0a6474 36ebff 0b99b0 07111c 233443 32454c 0c111b',
    heat:   '14161e 57606a c4cfcc 767978 292535 8d3923 fa791d ffdb75 ffa331 e9571c 792d1c 27202c 8b827a 625d60 414049 13141e',
    fluid:  '0b1220 526879 c2e0df 36475e 10192b 174575 338aaa 77d4dd 36a5c3 197ca2 104f73 10192b 36475e 8caaaf 425664 0b1220'
};
const textures = {particle:'mycraft:block/conduit_forged', copper:'mycraft:block/conduit_copper_span'};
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
    if (!process.argv.includes('--models-only')) execFileSync('convert',['-size','16x96','-depth','8','rgb:-','-strip',
        'PNG32:'+root+'/textures/block/conduit_'+name+'.png'],{input:raster});
}

function span(name, y, z, width) {
    const faces = {};
    for (const face of ['north','south','up','down'])
        faces[face] = {texture:'#'+name, uv:[0,0,16,16], rotation:90};
    for (const face of ['east','west']) faces[face] = {texture:'#'+name,uv:[0,0,16,3]};
    return {from:[0,y,z],to:[16,+(y+width).toFixed(2),+(z+width).toFixed(2)],faces};
}
const elements = [span('copper',5.6,5.6,4.8),span('energy',10,3.75,2.25),
    span('signal',10,10,2.25),span('fluid',3.75,3.75,2.25),span('heat',3.75,10,2.25)];
// Use the same embossed plate on every exposed side of the inventory bundle.
const core = JSON.parse(readFileSync(root+'/models/block/copperline_conduit_core.json','utf8'));
const plate = core.elements.find(e => e.faces.north?.texture === '#mark');
Object.assign(textures, {mark:core.textures.mark,edge:core.textures.edge});
const axes = [['west','east'],['down','up'],['north','south']];
for (const [axis, directions] of axes.entries()) for (const [sign, side] of directions.entries()) {
    const from = Array(3).fill(plate.from[0]), to = Array(3).fill(plate.to[0]);
    from[axis] = sign ? 16-plate.to[2] : plate.from[2];
    to[axis] = sign ? 16-plate.from[2] : plate.to[2];
    const faces = {[side]:{...plate.faces.north,uv:[0,0,16,16]}};
    for (const edge of axes.flat()) if (!directions.includes(edge)) faces[edge]=plate.faces.east;
    elements.push({from,to,faces});
}
writeFileSync(root+'/models/block/copperline_conduit_inventory.json',
    JSON.stringify({parent:'minecraft:block/block',textures,elements},null,2)+'\n');

// The wireless item's existing crystal frame surrounds the same center and pipes.
const frame = JSON.parse(readFileSync(root+'/models/block/remote_conduit_frame.json','utf8'));
const parts = [...frame.elements, ...elements];
writeFileSync(root+'/models/block/remote_conduit.json',
    JSON.stringify({parent:frame.parent,textures:{...frame.textures,...textures}},null,2).slice(0,-2)
    + ',\n  "elements": [\n    '+parts.map(part => JSON.stringify(part)).join(',\n    ')+'\n  ]\n}\n');
