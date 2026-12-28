"""Validate the editable files and resolve one catalog for Paper and the pack."""
import argparse
import json
import re
from pathlib import Path

from reticle import HIP
from shapes import MODELS

ROOT = Path(__file__).resolve().parents[1]
CONTENT = ROOT / 'content'
ID = re.compile(r'[a-z][a-z0-9_-]{0,31}')
SLOTS = ('grip', 'laser', 'mag')


def unique(pairs):
    result = {}
    for k, v in pairs:
        if k in result:
            raise ValueError(f'duplicate key {k}')
        result[k] = v
    return result


def read(path):
    try:
        data = json.loads(path.read_text(encoding='utf-8-sig'), object_pairs_hook=unique)
    except (OSError, ValueError) as e:
        raise ValueError(f'{path}: {e}') from e
    if not isinstance(data, dict):
        raise ValueError(f'{path}: expected a JSON object')
    return data


def fields(path, obj, keys):
    if not isinstance(obj, dict):
        raise ValueError(f'{path}: expected a JSON object')
    wrong = obj.keys() ^ set(keys.split())
    if wrong:
        raise ValueError(f'{path}: missing or unknown fields: {sorted(wrong)}')


def check(path, key, valid, expected):
    if not valid:
        raise ValueError(f'{path}: {key} must be {expected}')


def number(path, data, key, lo, hi, integer=True):
    n = data[key]
    check(path, key, (type(n) is int or (not integer and type(n) is float)) and lo <= n <= hi,
          ('an integer ' if integer else '') + f'in {lo}..{hi}')


def label(path, obj, limit):
    s = obj['name']
    check(path, 'name', isinstance(s, str) and s.isprintable() and s.strip() == s and 1 <= len(s) <= limit,
          f'1..{limit} printable characters')


def definitions(root, folder):
    for file in sorted((root / folder).glob('*.json')):
        check(file, 'filename', ID.fullmatch(file.stem), 'a lowercase ID')
        yield file, read(file)


def load(root=CONTENT):
    path = root / 'rarities.json'
    rarities = read(path)
    for key, r in rarities.items():
        check(path, key, ID.fullmatch(key), 'a lowercase ID')
        fields(path, r, 'name color')
        label(path, r, 6)
        check(path, key + '.color', isinstance(r['color'], str) and re.fullmatch('#[a-fA-F0-9]{6}', r['color']), '#RRGGBB')

    weapons = {}
    for file, w in definitions(root, 'weapons'):
        fields(file, w, 'order name category model mode capacity delayTicks reloadTicks damage pellets '
                        'recoil hipSpread aimSpread zoom scope tone starter weight')
        key = file.stem
        check(file, 'filename', key not in ('ads', 'scope', 'case', 'brass', 'k9') and
              not key.startswith(('bag_', 'bench_', 'workbench')) and not key.endswith('_held'), 'a non-reserved ID')
        label(file, w, 10)
        check(file, 'name', re.fullmatch('[A-Z0-9-]+', w['name']), 'uppercase A-Z, digits or -')
        for attr, choices in [('category', HIP), ('model', MODELS), ('mode', ('SEMI', 'AUTO', 'PUMP', 'BOLT'))]:
            check(file, attr, isinstance(w[attr], str) and w[attr] in choices, ', '.join(choices))
        for attr in ('starter', 'scope'):
            check(file, attr, type(w[attr]) is bool, 'true or false')
        for attr, maximum in [('order', 9999), ('capacity', 99), ('delayTicks', 200),
                              ('reloadTicks', 1200), ('damage', 1000), ('pellets', 32)]:
            number(file, w, attr, 1, maximum)
        for attr, lo, hi in [('recoil', 0, 10), ('hipSpread', 0, 1), ('aimSpread', 0, 1),
                             ('zoom', 0, .99), ('tone', .5, 2)]:
            number(file, w, attr, lo, hi, False)
        number(file, w, 'weight', 0, 100)
        check(file, 'starter weight', not w['starter'] or w['weight'] == 0, '0')
        for attr in ('order', 'name'):
            check(file, attr, all(other[attr] != w[attr] for other in weapons.values()), 'unique')
        weapons[key] = dict(w, id=key, slots=list(MODELS[w['model']].slots))

    check(root, 'weapons', 2 <= len(weapons) <= 9, '2..9 files')
    check(root, 'starter', sum(w['starter'] for w in weapons.values()) == 1, 'true for exactly one weapon')
    check(root, 'weapon weight', any(w['weight'] for w in weapons.values()), 'positive for at least one weapon')
    items = []
    for file, a in definitions(root, 'attachments'):
        a.setdefault('mass', 1)
        fields(file, a, 'name slot rarity reduction weapons weight mass')
        label(file, a, 10)
        check(file, 'name', all(other['name'] != a['name'] for other in items), 'unique')
        check(file, 'slot', a['slot'] in SLOTS, ', '.join(SLOTS))
        check(file, 'rarity', isinstance(a['rarity'], str) and a['rarity'] in rarities, 'defined in rarities.json')
        number(file, a, 'reduction', 0, 99)
        number(file, a, 'weight', 0, 100)
        number(file, a, 'mass', 1, 12)
        allowed = [k for k, w in weapons.items() if a['slot'] in w['slots']]
        refs = a['weapons']
        if refs == ['*']:
            refs = allowed
        check(file, 'weapons', isinstance(refs, list) and refs and all(k in allowed for k in refs)
              and len(set(refs)) == len(refs), f'a non-empty list of compatible IDs from {allowed}')
        items.append(dict(a, id=file.stem, weapons=refs, rarity=rarities[a['rarity']]))
    return dict(weapons=sorted(weapons.values(), key=lambda w: w['order']), attachments=items)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    try:
        data = load()
    except ValueError as error:
        parser.error(str(error))
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(data, ensure_ascii=False), encoding='utf-8')
    print('Catalog OK:', ', '.join(w['id'] for w in data['weapons']), '/', len(data['attachments']), 'attachments')
