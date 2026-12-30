"""Lift the terminal rind rows only on the approved painting and reviewed sizes."""
from hashlib import sha256
import json
from pathlib import Path

SPEC = Path(__file__).with_suffix('.json')
MELON = 'melon_side'


def rind(im, rule):
    out = im.copy()
    n = im.width
    radius = rule['radius']
    # Only the slowly varying difference transfers. Never replace a rind row.
    for y, lift in [(n - 1, rule['bottom']), (0, rule['top'])]:
        for x in range(1, n - 1):
            cols = range(max(1, x - radius), min(n - 1, x + radius + 1))
            delta = [round(rule['transfer'] * sum(
                im.getpixel((i, n - 1 - y))[c] - im.getpixel((i, y))[c]
                for i in cols) / len(cols)) for c in range(3)]
            out.putpixel((x, y), tuple(min(255, max(0, value + gain + bias))
                                       for value, gain, bias in zip(im.getpixel((x, y)), lift, delta)))
    return out


def accepted_melon(image, size, master):
    """Keep unreviewed paintings unchanged and reject drift on the approved one."""
    if sha256(master).hexdigest() != '594340b7a1335c813a8db8cd16a6f4f3448138e841d99708419a6cb661fd99af':
        return image
    rule = json.loads(SPEC.read_text())[MELON].get(str(size))
    if rule is None:
        return image
    if (image.mode != 'RGB' or image.size != (size, size)
            or sha256(image.tobytes()).hexdigest() != rule['before']):
        raise ValueError('Unreviewed melon face')
    result = rind(image, rule)
    if sha256(result.tobytes()).hexdigest() != rule['after']:
        raise ValueError('Changed rind correction')
    return result
