r"""Dungeon-reset checks on disposable saves; never control the installed server.

Run: py -3 -m unittest discover -s launcher/windows -p test_coppermine.py -v
"""
from contextlib import redirect_stdout
import io
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

import coppermine


class DungeonResetTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='coppermine-dungeon-test-')
        self.home = Path(self.temp.name).resolve()
        self.world = self.home / 'server/world'
        self.state = self.home / '.state'
        self.state.mkdir()
        self.dungeon = self.world / 'dimensions/coppermine/dungeon'
        self.put('.coppermine-qa', b'')
        self.put('region/hub.mca', b'hub')
        self.put('level.dat', b'world seed and settings')
        self.put('session.lock', b'\xe2\x98\x83')
        self.put('playerdata/player.dat', b'inventory and personal notes')
        self.put('ftbquests/quests.snbt', b'quest progress')
        self.put('ftbteams/team.snbt', b'team data')
        self.put('ftbchunks/team.snbt', b'claims including coppermine:dungeon')
        self.put('data/coppermine_homes.dat', b'other homesteads')
        for relative in ('DIM-1', 'DIM1', 'dimensions/coppermine/home_sky',
                         'dimensions/coppermine/home_stone', 'dimensions/coppermine/home_ocean',
                         'dimensions/coppermine/wilds', 'dimensions/coppermine/monster_arena',
                         'dimensions/coppermine/proving_ground'):
            self.put(relative + '/region/terrain.mca', relative.encode())
        if 'missing' not in self._testMethodName:
            self.put('dimensions/coppermine/dungeon/region/terrain.mca', b'dungeon terrain')
            self.put('dimensions/coppermine/dungeon/entities/entities.mca', b'dungeon entities')
            self.put('dimensions/coppermine/dungeon/data/coppermine_dungeon_homes.dat', b'holds')
            self.put('dimensions/coppermine/dungeon/data/coppermine_survey_vaults.dat', b'vaults')
            self.put('dimensions/coppermine/dungeon/data/coppermine_underworks_courts_v2.dat', b'courts')
        self.properties = self.home / 'server/server.properties'
        self.properties.write_text('level-name=world\nlevel-type=coppermine\\:hub\n', encoding='utf-8')
        self.original = self.snapshot(self.world)
        self.original_properties = self.properties.read_bytes()
        self.addCleanup(self.clean_temp)
        self.enterContext(patch.object(coppermine, 'HOME', self.home))
        self.enterContext(patch.object(coppermine, 'STATE', self.state))
        self.stop = self.enterContext(patch.object(coppermine, 'stop_server', return_value=False))
        self.start = self.enterContext(patch.object(coppermine, 'start_server_window'))
        self.enterContext(patch.object(coppermine, 'installed', return_value={'commit': 'test-build'}))
        self.output = io.StringIO()
        self.enterContext(redirect_stdout(self.output))

    def clean_temp(self):
        # Check the exact recursive-cleanup target before TemporaryDirectory removes it.
        target = Path(self.temp.name).resolve()
        assert target == self.home
        assert target.parent == Path(tempfile.gettempdir()).resolve()
        assert target.name.startswith('coppermine-dungeon-test-')
        self.temp.cleanup()

    def put(self, relative, content):
        path = self.world / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)

    @staticmethod
    def snapshot(folder):
        return {p.relative_to(folder).as_posix(): p.read_bytes()
                for p in folder.rglob('*') if p.is_file()}

    def assert_unchanged(self):
        self.assertEqual(self.original, self.snapshot(self.world))
        self.assertEqual(self.original_properties, self.properties.read_bytes())

    def test_preview_does_not_stop_or_change_any_save_files(self):
        coppermine.reset_dungeon(confirmed=True, preview=True)
        self.assert_unchanged()
        self.stop.assert_not_called()
        self.start.assert_not_called()
        self.assertFalse((self.home / 'backups').exists())
        self.assertFalse(list(self.state.iterdir()))

    def test_cancel_does_not_stop_or_change_any_save_files(self):
        with patch('builtins.input', return_value=''):
            coppermine.reset_dungeon()
        self.assert_unchanged()
        self.stop.assert_not_called()
        self.start.assert_not_called()

    def test_archives_exact_dungeon_and_preserves_every_other_world_and_player_file(self):
        coppermine.reset_dungeon(confirmed=True)
        self.assertFalse(self.dungeon.exists())
        prefix = 'dimensions/coppermine/dungeon/'
        preserved = {k: v for k, v in self.original.items() if not k.startswith(prefix)}
        archived = {k.removeprefix(prefix): v for k, v in self.original.items() if k.startswith(prefix)}
        self.assertEqual(preserved, self.snapshot(self.world))
        backups = list((self.home / 'backups').glob('dungeon-*'))
        self.assertEqual(1, len(backups))
        self.assertEqual(archived, self.snapshot(backups[0] / 'dungeon'))
        self.assertEqual(self.original_properties, self.properties.read_bytes())
        record = json.loads((self.state / 'last-dungeon-reset.json').read_text())
        self.assertEqual('coppermine:dungeon', record['dimension'])
        self.stop.assert_called_once()
        self.start.assert_not_called()

    def test_running_server_stops_before_move_and_restarts_after_locks_release(self):
        def stop():
            self.assertTrue(self.dungeon.is_dir())
            return True

        def start():
            self.assertFalse(self.dungeon.exists())
            with coppermine.lock('server'), coppermine.lock('update'):
                pass

        self.stop.side_effect = stop
        self.start.side_effect = start
        coppermine.reset_dungeon(confirmed=True)
        self.start.assert_called_once()

    def test_missing_dungeon_does_not_stop_server(self):
        coppermine.reset_dungeon(confirmed=True)
        self.assert_unchanged()
        self.stop.assert_not_called()
        self.start.assert_not_called()

    def test_shutdown_failure_does_not_move_files_or_start_another_server(self):
        self.stop.side_effect = RuntimeError('shutdown was not acknowledged')
        with self.assertRaisesRegex(RuntimeError, 'shutdown was not acknowledged'):
            coppermine.reset_dungeon(confirmed=True)
        self.assert_unchanged()
        self.start.assert_not_called()

    def test_record_failure_restores_original_dungeon_before_restarting(self):
        original_write = coppermine.write_json

        def write(path, value):
            if path == self.state / 'last-dungeon-reset.json':
                raise OSError('simulated state write failure')
            original_write(path, value)

        self.stop.return_value = True
        self.start.side_effect = self.assert_unchanged
        with patch.object(coppermine, 'write_json', side_effect=write):
            with self.assertRaisesRegex(OSError, 'simulated state write failure'):
                coppermine.reset_dungeon(confirmed=True)
        self.assert_unchanged()
        self.start.assert_called_once()

    def test_busy_minecraft_session_lock_prevents_move(self):
        code = ('import msvcrt,sys; f=open(sys.argv[1],"r+b"); '
                'msvcrt.locking(f.fileno(),msvcrt.LK_NBLCK,1); '
                'print("LOCKED",flush=True); sys.stdin.readline()')
        child = subprocess.Popen([sys.executable, '-c', code, str(self.world / 'session.lock')],
                                 stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
        try:
            self.assertEqual('LOCKED', child.stdout.readline().strip())
            with self.assertRaisesRegex(RuntimeError, 'save is still locked'):
                coppermine.reset_dungeon(confirmed=True)
            with self.assertRaisesRegex(RuntimeError, 'save is still locked'):
                coppermine.reset_world(confirmed=True)
        finally:
            child.communicate('\n', timeout=10)
        self.assert_unchanged()
        self.start.assert_not_called()

    def test_failed_rollback_keeps_archive_and_leaves_server_stopped(self):
        original_write = coppermine.write_json
        original_rename = Path.rename

        def write(path, value):
            if path == self.state / 'last-dungeon-reset.json':
                raise OSError('simulated state write failure')
            original_write(path, value)

        def rename(path, target):
            if path.name == 'dungeon' and path.parent.name.startswith('dungeon-'):
                raise OSError('simulated rollback failure')
            return original_rename(path, target)

        self.stop.return_value = True
        with patch.object(coppermine, 'write_json', side_effect=write), patch.object(Path, 'rename', new=rename):
            with self.assertRaisesRegex(OSError, 'simulated rollback failure'):
                coppermine.reset_dungeon(confirmed=True)
        self.start.assert_not_called()
        self.assertFalse(self.dungeon.exists())
        backups = list((self.home / 'backups').glob('dungeon-*/dungeon'))
        self.assertEqual(1, len(backups))
        self.assertEqual(b'dungeon terrain', (backups[0] / 'region/terrain.mca').read_bytes())
        self.assertIn('Server stays stopped', self.output.getvalue())

    def test_external_world_name_is_refused_before_stop(self):
        self.properties.write_text('level-name=../outside\n', encoding='utf-8')
        with self.assertRaises(RuntimeError):
            coppermine.reset_dungeon(confirmed=True)
        self.assertEqual(self.original, self.snapshot(self.world))
        self.stop.assert_not_called()

    def test_linked_dimension_parent_is_refused_before_stop(self):
        target = self.home / 'external'
        target.mkdir()
        # Archive the fixture subtree before putting a directory junction in its place.
        namespace = self.world / 'dimensions/coppermine'
        namespace.rename(target / 'coppermine')
        result = subprocess.run(['cmd', '/c', 'mklink', '/J', str(namespace), str(target / 'coppermine')],
                                capture_output=True, text=True)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        with self.assertRaisesRegex(RuntimeError, 'linked or external dimension'):
            coppermine.reset_dungeon(confirmed=True)
        self.assertTrue((target / 'coppermine/dungeon/region/terrain.mca').is_file())
        self.stop.assert_not_called()

    def test_world_folder_list_covers_all_ten_installed_dimensions(self):
        coppermine.list_worlds()
        self.assertEqual(10, len(coppermine.WORLD_FOLDERS))
        for _, dimension, relative, _ in coppermine.WORLD_FOLDERS:
            self.assertIn(dimension, self.output.getvalue())
            self.assertIn(str(self.world / relative), self.output.getvalue())
        self.assert_unchanged()
        self.stop.assert_not_called()


    def test_whole_world_preview_cancel_and_backup(self):
        coppermine.reset_world(preview=True)
        with patch('builtins.input', return_value='NO'):
            coppermine.reset_world()
        self.assert_unchanged()
        self.stop.assert_not_called()
        coppermine.reset_world(confirmed=True)
        self.assertFalse(self.world.exists())
        archive, = (self.home / 'backups').glob('world-*')
        self.assertEqual(self.original, self.snapshot(archive / 'world'))
        self.assertEqual(self.original_properties, (archive / 'server.properties.before-reset').read_bytes())
        self.assertIn('level-type=coppermine\\:hub', self.properties.read_text())
        self.start.assert_not_called()

    def test_world_record_failure_restores_original_and_properties(self):
        original_write = coppermine.write_json

        def write(path, value):
            if path == self.state / 'last-world-reset.json':
                raise OSError('record failed')
            original_write(path, value)

        with patch.object(coppermine, 'write_json', side_effect=write):
            with self.assertRaisesRegex(OSError, 'record failed'):
                coppermine.reset_world(confirmed=True)
        self.assert_unchanged()

    def test_world_changed_during_confirmation_does_not_move_new_target(self):
        other = self.home / 'server/other'
        other.mkdir()
        (other / '.coppermine-qa').touch()
        self.stop.side_effect = lambda: self.properties.write_text('level-name=other\n')
        with self.assertRaisesRegex(RuntimeError, 'changed after preview'):
            coppermine.reset_world(confirmed=True)
        self.assertTrue(other.is_dir())
        self.assertEqual(self.original, self.snapshot(self.world))

    def test_foreign_world_is_never_archived(self):
        (self.world / '.coppermine-qa').unlink()
        with self.assertRaisesRegex(RuntimeError, 'not created'):
            coppermine.reset_world(confirmed=True)
        with self.assertRaisesRegex(RuntimeError, 'unrecognized'):
            coppermine.reset_dungeon(confirmed=True)
        self.assertTrue(self.dungeon.exists())


if __name__ == '__main__':
    unittest.main()
