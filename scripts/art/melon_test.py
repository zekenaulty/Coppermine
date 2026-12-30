import json
from unittest import TestCase
from unittest.mock import patch

from PIL import Image
from art import melon


class MelonTest(TestCase):
    def test_only_two_rows_without_corners(self):
        for size, rule in json.loads(melon.SPEC.read_text())['melon_side'].items():
            if not size.isdigit():
                continue
            n = int(size)
            image = Image.new('RGB', (n, n), (80, 85, 20))
            out = melon.rind(image, rule)
            self.assertEqual({(x, y) for x in range(n) for y in range(n)
                              if out.getpixel((x, y)) != image.getpixel((x, y))},
                             {(x, y) for x in range(1, n - 1) for y in (0, n - 1)})

    def test_unreviewed_size_is_inherited(self):
        image = Image.new('RGB', (128, 128))
        with patch.object(melon, 'sha256') as sha:
            sha.return_value.hexdigest.return_value = '594340b7a1335c813a8db8cd16a6f4f3448138e841d99708419a6cb661fd99af'
            self.assertIs(melon.accepted_melon(image, 128, b'known'), image)

    def test_unreviewed_painting_is_untouched(self):
        image = Image.new('RGB', (16, 16))
        self.assertIs(melon.accepted_melon(image, 16, b'other'), image)
        rule = json.loads(melon.SPEC.read_text())['melon_side']['16']
        with patch.object(melon, 'sha256') as sha:
            sha.return_value.hexdigest.side_effect = [
                '594340b7a1335c813a8db8cd16a6f4f3448138e841d99708419a6cb661fd99af',
                rule['before'], 'wrong output']
            with self.assertRaisesRegex(ValueError, 'correction'):
                melon.accepted_melon(image, 16, b'known')
