"""Private #838 item-only proof. Verify the provider before previewing a job or finishing a local file."""
import argparse
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile

import canvas_item_sheet as sheets
from PIL import Image

from art.canvas import Job

PLAN = Path(__file__).resolve().parents[1] / "art-and-assets/copper-canvas/plans/connector-study.json"
ITEM = "assets/create/textures/item/belt_connector.png"
MODEL = "assets/create/models/item/belt_connector.json"
SIZES = (16, 32, 64)


def checked(raw, pin):
    if sha256(raw).hexdigest() != pin:
        raise ValueError("unreviewed input")
    return raw


def provider(jar, spec):
    with ZipFile(BytesIO(checked(jar.read_bytes(), spec['jar']))) as source:
        policy = sheets.verified_policy(
            "create:item/belt_connector", checked(source.read(MODEL), spec["model"]),
            checked(source.read(ITEM), spec["sprite"]), metadata=ITEM + ".mcmeta" in source.namelist())
        sheets.check_references(source.read, source.namelist(), [policy["layer0"]])
        return policy


def finish(cell, size, policy):
    if size not in SIZES:
        raise ValueError("unsupported size")
    content, stats = sheets.render(cell, size, policy["layer0"], alpha_policy=policy["alpha_policy"])
    with Image.open(BytesIO(content)) as im:
        return content, sha256(im.tobytes()).hexdigest()


def contract(jar, plan):
    if plan['resource'] != 'create:item/belt_connector' or plan['status'] != 'review only':
        raise ValueError('wrong scope')
    policy = provider(jar, plan["provider"])
    if policy != plan.get("policy"):
        raise ValueError("wrong model, layer or alpha policy")
    if plan.get("background", "transparent") != "transparent" or plan.get("sprite", True) is not True:
        raise ValueError("Expected transparent item")
    return policy


def job(jar, plan):
    contract(jar, plan)
    return Job(plan["prompt"], background="transparent", tags={"resource": plan["resource"]})


def render(jar, source, output, plan):
    policy = contract(jar, plan)
    spec = plan["material"]
    _, _, editions = sheets.painted_cell(checked(source.read_bytes(), spec["sha256"]), policy, spec["padding"])
    # Only the reviewed study sizes have independent pixel pins.
    tiles = {n: editions[n] for n in SIZES}
    for n, content in tiles.items():
        with Image.open(BytesIO(content)) as im:
            checked(im.tobytes(), plan["rgba"][str(n)])
    output.mkdir(mode=0o700)
    receipt = {}
    for n, im in tiles.items():
        target = output / str(n) / ITEM
        target.parent.mkdir(parents=True)
        target.write_bytes(im)
        receipt[n] = sha256(target.read_bytes()).hexdigest()
    return receipt


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('jar', 'source', 'output'):
        parser.add_argument('--' + name, type=Path)
    args = parser.parse_args()
    plan = json.loads(PLAN.read_text(encoding='utf-8'))
    if all(vars(args).values()):
        data = render(args.jar, args.source, args.output, plan)
    elif args.jar and not (args.source or args.output):
        proposal = job(args.jar, plan)
        data = dict(proposal.record(), job=proposal.name())
    else:
        parser.error('provide --jar and optionally both --source and --output')
    print(json.dumps(data, indent=2))
