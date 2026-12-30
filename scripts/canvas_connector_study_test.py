"""No art, source checkout or network needed."""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image

import connector_study as study
import copper_canvas as producer


def pin(raw):
    return sha256(raw).hexdigest()


class ConnectorStudyTest(unittest.TestCase):
    def setUp(self):
        self.plan = json.loads(study.PLAN.read_text())
        self.policy = self.plan["policy"]
        self.paint = Image.new("RGBA", (128, 128))
        self.paint.paste("brown", (16, 24, 112, 104))
        self.paint.paste((0, 0, 0, 0), (44, 24, 84, 78))
        self.plan["material"]["padding"] = 0
        self.mask = Image.new("L", (16, 16))
        self.mask.paste(255, (2, 3, 14, 13))
        self.mask.paste(0, (5, 3, 11, 8))
        self.model = json.dumps(dict(parent=self.policy["parent"],
                                     textures=dict(layer0=self.policy["layer0"]))).encode()

        self.sprite = Image.new("RGBA", self.mask.size, "pink")
        self.sprite.putalpha(self.mask)
        self.entry = dict(target=self.policy["layer0"], kind="silhouette", sprite=True,
                          item_policy=self.policy, reference=False, brief="open belt")
        pins = pin(self.model), pin(study.sheets.png(self.sprite)), "legacy", "legacy-json"
        self.enterContext(patch.dict(study.sheets.REVIEWED, {self.entry["target"]: pins}))

    def test_clear_passage_and_strap(self):
        for n in study.SIZES:
            data, _ = study.finish(self.paint, n, self.policy)
            im = Image.open(BytesIO(data))
            self.assertEqual(im.getpixel((n//2, n//2)), (0, 0, 0, 0))
            self.assertEqual(im.getpixel((n//2, 11*n//16))[3], 255)
            for color in ("white", "black"):
                ground = Image.new("RGBA", im.size, color)
                result = Image.alpha_composite(ground, im)
                self.assertEqual(result.getpixel((n//2, n//2)), ground.getpixel((0, 0)))

    def test_wrong_mask_or_local_fill_even_with_matching_bounds_and_zero_holes(self):
        for n in study.SIZES:
            good = study.sheets.sprite_edition(self.paint, n)
            legacy = good.copy()
            legacy.putalpha(self.mask.resize(good.size, Image.Resampling.NEAREST))
            for wrong in (legacy, good.copy()):
                if wrong is not legacy:
                    x = n//2
                    y = next(y for y in range(n) if good.getpixel((x, y))[3])
                    wrong.putpixel((x, y-1), (12, 10, 4, 255))
                with patch.object(study.sheets, "sprite_edition", return_value=wrong):
                    with self.assertRaisesRegex(ValueError, "contour mismatch"):
                        study.finish(self.paint, n, self.policy)

    def test_passage_blocked_even_in_source(self):
        self.paint.paste("brown", (40, 44, 88, 54))
        with self.assertRaisesRegex(ValueError, "clear passage"):
            study.finish(self.paint, 32, self.policy)

    def test_policy_and_geometry(self):
        with self.assertRaises(ValueError):
            study.finish(self.paint, 48, self.policy)
        with self.assertRaises(ValueError):
            study.finish(self.paint, 32, dict(self.policy, alpha_policy="provider"))
        with self.assertRaises(ValueError):
            study.finish(self.paint.convert("RGB"), 32, self.policy)

    def test_ordinary_producer_blocks_silent_rgb_fallback(self):
        entry = dict(target=self.policy["layer0"], kind="silhouette")
        raw = study.sheets.png(self.paint)
        with self.assertRaisesRegex(ValueError, "Ambiguous item alpha"):
            producer.decode_painting(raw, [entry])
        entry["sprite"] = True
        self.assertEqual(producer.decode_painting(raw, [entry]).tobytes(), self.paint.tobytes())
        rgb = self.paint.convert("RGB")
        with self.assertRaisesRegex(ValueError, "Ambiguous item alpha"):
            producer.decode_painting(study.sheets.png(rgb), [entry])
        with self.assertRaisesRegex(ValueError, "Missing painted item alpha"):
            producer.edition(rgb, entry, 32, None, entry["target"])

    def test_final_file_guard_rejects_one_removed_pixel(self):
        result = study.sheets.sprite_edition(self.paint, 32)
        result.putpixel((16, 22), (0, 0, 0, 0))
        with self.assertRaisesRegex(ValueError, "1 solid pixels lost"):
            study.sheets.check_painted_alpha(self.paint, result, 32, self.policy["layer0"])

    def fixture(self):
        root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        jar = root / "game.jar"
        with ZipFile(jar, "x") as game:
            game.writestr(study.ITEM, study.sheets.png(self.sprite))
            game.writestr(study.MODEL, self.model)
        sources = producer.Sources(jar, root, root)
        library = producer.canvas.Library(root)
        self.enterContext(patch.object(producer, "MOD_CACHE", root))
        self.enterContext(patch.object(producer.canvas, "Library", return_value=library))
        self.enterContext(patch.object(producer, "Sources", wraps=producer.Sources, return_value=sources))
        return root, sources, library

    def test_plan_fails_before_job_creation_or_payment(self):
        root, sources, _ = self.fixture()
        args = SimpleNamespace(plan=root / "plan.json", only=None, out=None, max_requests=1)
        with patch.object(producer.canvas, "Job", side_effect=AssertionError) as job, \
                patch.object(producer.canvas, "request", side_effect=AssertionError) as paid:
            for change in (dict(sprite=False), dict(sprite=None), dict(background="opaque"),
                           dict(item_policy=None), dict(item_policy=dict(self.policy, layer0="stale")),
                           dict(kind="guided"), dict(sheet="mixed"), dict(tint=True),
                           dict(target="custom:item/gizmo")):
                args.plan.write_text(json.dumps({"jobs": [dict(self.entry, **change)]}))
                for args.dry_run in (True, False):
                    with self.subTest(change=change, dry=args.dry_run), self.assertRaises(ValueError):
                        producer.paint(args)
            with patch.dict(study.sheets.REVIEWED, {}, clear=True):
                with self.assertRaisesRegex(ValueError, "Unresolved item renderer"):
                    producer.item_contract(self.entry, sources)
            job.assert_not_called()
            paid.assert_not_called()
        self.assertFalse((root / "jobs").exists())

    def test_offline_finish_and_refinish_preserve_original(self):
        root, sources, library = self.fixture()
        args = SimpleNamespace(plan=root / "plan.json", only=None)
        args.plan.write_text(json.dumps({"jobs": [self.entry]}))
        with patch.object(producer.canvas, "request", side_effect=AssertionError):
            job, finish = producer.prepare(None, [self.entry], library, sources, producer.style(), None)
            self.assertEqual(job.background, "transparent")
            self.assertFalse(job.images)
            self.assertNotIn("magenta", job.prompt.lower())
            for bad in (self.paint.convert("RGB"), Image.new("RGBA", self.paint.size, "red")):
                with self.assertRaises(ValueError):
                    finish(study.sheets.png(bad))
            folder = library.folder(job)
            folder.mkdir(parents=True)
            raw = study.sheets.png(self.paint)
            (folder / "raw.png").write_bytes(raw)
            self.assertEqual(producer.refinish(args), 0)
            path = library.master_path(self.entry["target"])
            self.assertEqual(library.raw(job), raw)
            saved = path.read_bytes()
            with Image.open(path) as master:
                self.assertEqual(master.tobytes(), self.paint.tobytes())
            row = json.loads(path.with_suffix(".json").read_bytes())
            self.assertEqual(row["painted_item"]["original"], pin(raw))
            (folder / "raw.png").write_bytes(raw + b"changed")
            with self.assertRaisesRegex(ValueError, "Saved original differs"):
                producer.checked_item_master(row["resource"], path, row, sources, 32, library)
            (folder / "raw.png").write_bytes(raw)
            args.plan.write_text(json.dumps({"jobs": [dict(self.entry, sprite=False)]}))
            with self.assertRaises(ValueError):
                producer.refinish(args)
            self.assertEqual(path.read_bytes(), saved)

    def test_packed_provider_replay_and_stale_master_never_get_a_zip(self):
        root, sources, library = self.fixture()
        item = self.entry["target"]
        master, record, _ = producer.finish(self.entry, study.sheets.png(self.paint),
                                            self.sprite, False, library, sources)[0]
        path = library.save_master(item, master, record)
        args = SimpleNamespace(only=[item], no_font=True, no_variants=True, name="study", zip=root/"bad.zip")
        for n in study.sheets.SIZES:
            args.out, args.size = root/str(n), n
            old = self.sprite.resize((n, n), Image.Resampling.NEAREST)
            with patch.object(producer, "still_edition", return_value=old):
                with self.assertRaisesRegex(ValueError, "contour mismatch"):
                    producer.pack(args)
            self.assertFalse(args.zip.exists())
        args.only = None  # Full pack must also reject a missing policy before any output.
        args.out = root / "full"
        for key in ("sprite", "painted_item"):
            row = dict(record, resource=item)
            del row[key]
            path.with_suffix(".json").write_text(json.dumps(row))
            with self.assertRaisesRegex(ValueError, "Missing or stale"):
                producer.pack(args)
        master.putpixel((64, 64), (28, 14, 7, 255))
        library.save_master(item, master, record)
        with self.assertRaisesRegex(ValueError, "Changed painted item"):
            producer.pack(args)
        self.assertFalse(args.zip.exists())

    def test_release_receipts_admit_128_and_reject_stale_or_tampered_hashes(self):
        root, sources, library = self.fixture()
        item = self.entry["target"]
        master, record, _ = producer.finish(self.entry, study.sheets.png(self.paint),
                                            self.sprite, False, library, sources)[0]
        editions = record["painted_item"]["editions"]
        self.assertEqual(set(editions), {str(n) for n in study.sheets.SIZES})
        expected, _ = study.sheets.render(self.paint, 128, item, alpha_policy=self.policy["alpha_policy"])
        with Image.open(BytesIO(expected)) as image:
            self.assertEqual(image.size, (128, 128))
            self.assertEqual(image.getpixel((64, 64)), (0, 0, 0, 0))
            self.assertEqual(image.getpixel((64, 88))[3], 255)
        self.assertEqual(editions["128"], pin(expected))
        for mode, only in (("full", None), ("selective", [item])):
            for case, replacement in (("valid", editions), ("stale", {"128": editions["64"]}),
                                      ("missing", {}), ("tampered", {"128": "0" * 64})):
                with self.subTest(mode=mode, case=case):
                    name = f"{mode}-{case}"
                    args = SimpleNamespace(only=only, out=root / name, no_font=True,
                                           no_variants=True, name=name, size=128,
                                           zip=root / f"{name}.zip")
                    hashes = {k: v for k, v in editions.items() if k != "128"}
                    receipt = dict(record["painted_item"], editions=hashes | replacement)
                    library.save_master(item, master, dict(record, painted_item=receipt))
                    if case == "valid":
                        producer.pack(args)
                        with ZipFile(args.zip) as packed:
                            self.assertEqual(packed.read(study.ITEM), expected)
                    else:
                        with self.assertRaisesRegex(ValueError, "Wrong painted edition .*128px"):
                            producer.pack(args)
                        self.assertFalse(args.zip.exists())

    def test_pack_checks_after_cleanup_before_zip(self):
        root, sources, library = self.fixture()
        item = self.policy["layer0"]
        master, record, _ = producer.finish(self.entry, study.sheets.png(self.paint),
                                            self.sprite, False, library, sources)[0]
        library.save_master(item, master, record)
        args = SimpleNamespace(only=[item], out=root / "good", no_font=True, no_variants=True,
                               name="fixture", size=32, zip=root / "good.zip")
        producer.pack(args)
        with ZipFile(args.zip) as packed:
            self.assertEqual(packed.read(study.ITEM), study.finish(self.paint, 32, self.policy)[0])

        def fill_gap(folder):
            target = folder / study.ITEM
            with Image.open(target) as drawing:
                drawing.putpixel((16, 16), (16, 8, 4, 255))
                drawing.save(target)
            return 1

        args.out, args.zip = root / "bad", root / "bad.zip"
        with patch.object(producer, "blacken_clear", side_effect=fill_gap):
            with self.assertRaisesRegex(ValueError, "contour mismatch"):
                producer.pack(args)
        self.assertFalse(args.zip.exists())

    def test_item_only_and_drift(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            jar, art, output = root/'sample.jar', root/'mat.png', root/'result'
            self.paint.save(art)
            self.plan['material']['sha256'] = pin(art.read_bytes())
            buf = BytesIO()
            sprite = Image.new('RGBA', (16, 16), 'pink')
            sprite.putalpha(self.mask)
            sprite.save(buf, format='PNG')
            with ZipFile(jar, 'x') as z:
                z.writestr(study.ITEM, buf.getvalue())
                z.writestr(study.MODEL, self.model)
            spec = self.plan['provider']
            spec.update(jar=pin(jar.read_bytes()), sprite=pin(buf.getvalue()), model=pin(self.model))
            with self.assertRaises(ValueError):
                study.render(jar, art, output, self.plan)
            self.assertFalse(output.exists())
            self.plan['rgba'] = {str(n): study.finish(self.paint, n, self.policy)[1] for n in study.SIZES}
            study.render(jar, art, output, self.plan)
            self.assertEqual({p.relative_to(output).as_posix() for p in output.rglob('*') if p.is_file()},
                             {f'{n}/{study.ITEM}' for n in study.SIZES})
            with self.assertRaises(FileExistsError):
                study.render(jar, art, output, self.plan)
            for key in spec:
                with patch.dict(spec, {key: 'changed'}), self.assertRaises(ValueError):
                    study.provider(jar, spec)
            with ZipFile(jar, 'a') as z:
                z.writestr(study.ITEM + '.mcmeta', b'{}')
            spec['jar'] = pin(jar.read_bytes())
            with self.assertRaisesRegex(ValueError, 'metadata'):
                study.provider(jar, spec)

    def test_dry_description_and_scope(self):
        with patch('art.canvas.request', side_effect=AssertionError):
            with patch.object(study, "provider", return_value=self.policy):
                job = study.job(None, self.plan)
                self.assertEqual(job.name(), study.job(None, self.plan).name())
            self.assertEqual(job.images, [])
            self.assertEqual(job.background, 'transparent')

        self.plan['resource'] = 'create:block/belt_scroll'
        with self.assertRaisesRegex(ValueError, 'scope'):
            study.render(None, None, None, self.plan)
