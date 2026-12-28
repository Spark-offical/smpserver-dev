"""Check example additions and reject broken edits without touching the active roster."""
import json
from pathlib import Path
import tempfile
import unittest

from catalog import CONTENT, load, read


class CatalogTest(unittest.TestCase):
    def put(self, path, **fields):
        (self.root / path).write_text(json.dumps(fields), encoding='utf-8')

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        (self.root / 'weapons').mkdir()
        (self.root / 'attachments').mkdir()
        self.put('rarities.json', rare={'name': 'Rare', 'color': '#77c4ff'})
        self.gun = read(CONTENT / 'weapons/vx7.json.example')
        self.part = read(CONTENT / 'attachments/v2.json.example')
        self.put('weapons/vx7.json', **self.gun)
        self.put('weapons/akm.json', **dict(self.gun, order=1, name='AKM'))
        self.put('weapons/start.json', **dict(self.gun, order=2, name='HG', model='g17', starter=True, weight=0))
        self.put('attachments/v2.json', **self.part)

    def test_identity_and_compatibility(self):
        self.put('attachments/any.json', **dict(self.part, name='Any', weapons=['*']))
        self.put('weapons/other.json', **dict(self.gun, name='OTHER', order=3))
        data = load(self.root)
        self.assertEqual([w['id'] for w in data['weapons']], ['akm', 'start', 'other', 'vx7'])
        items = {a['id']: a for a in data['attachments']}
        self.assertEqual(set(items['any']['weapons']), {'akm', 'other', 'vx7'})
        self.assertEqual(set(items['v2']['weapons']), {'akm', 'vx7'})
        self.assertEqual(items['v2']['rarity']['color'], '#77c4ff')

    def test_invalid_edits(self):
        for path, base, edits in [
            ('weapons/vx7.json', self.gun, [dict(order=1), dict(delayTicks=0), dict(starter=True, weight=0),
                                           dict(capacity=True), dict(scope='false'), dict(model='missing'),
                                           dict(reloadTick=10), dict(weight=-1)]),
            ('attachments/v2.json', self.part, [dict(reduction=100), dict(weapons=['start']),
                                                dict(weapons=['typo']), dict(rarity='missing'),
                                                dict(mass=0), dict(mass=13), dict(mass=True), dict(mass=1.5)])
        ]:
            for edit in edits:
                with self.subTest(edit=edit):
                    self.put(path, **dict(base, **edit))
                    with self.assertRaises(ValueError):
                        load(self.root)
            self.put(path, **base)

    def test_storage_mass_is_independent_of_spawn_weight(self):
        legacy = dict(self.part, name='Legacy', weight=0)
        legacy.pop('mass', None)
        self.put('attachments/legacy.json', **legacy)
        self.put('attachments/heavy.json', **dict(self.part, name='Heavy', weight=1, mass=12))
        items = {a['id']: a for a in load(self.root)['attachments']}
        self.assertEqual(items['legacy']['mass'], 1)
        self.assertEqual(items['heavy']['mass'], 12)
        self.assertEqual(items['heavy']['weight'], 1)

    def test_reserved_backpack_assets(self):
        self.put('weapons/bag_board.json', **dict(self.gun, name='BOARD', order=3))
        with self.assertRaisesRegex(ValueError, 'non-reserved ID'):
            load(self.root)

    def test_hotbar_limit(self):
        for i in range(6):
            self.put(f'weapons/x{i}.json', **dict(self.gun, name=f'X{i}', order=10+i))
        self.assertEqual(len(load(self.root)['weapons']), 9)
        self.put('weapons/overflow.json', **dict(self.gun, name='OVER', order=20))
        with self.assertRaisesRegex(ValueError, '2..9'):
            load(self.root)

    def test_duplicate_key(self):
        (self.root / 'rarities.json').write_text('{"rare": {}, "rare": {}}', encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'duplicate key'):
            load(self.root)


if __name__ == '__main__':
    unittest.main()
