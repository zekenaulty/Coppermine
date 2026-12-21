"""QA channel, launch identity and Git hygiene tests. No installed game is used."""
from contextlib import redirect_stdout
import hashlib
import io
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import coppermine as app
import install


class InstallationTests(unittest.TestCase):
    def setUp(self):
        base = Path(self.enterContext(tempfile.TemporaryDirectory(prefix='coppermine-qa-'))).resolve()
        self.root = install.new_home(base / 'QA instance')
        self.source = self.root / 'source'
        self.source.mkdir()
        self.state = self.root / '.state'
        self.enterContext(patch.multiple(app, HOME=self.root, STATE=self.state, SOURCE=self.source))
        self.enterContext(redirect_stdout(io.StringIO()))
        app.write_json(self.state / 'qa.json', dict(home=str(self.root), branch=install.BRANCH, port=25567))

    def test_no_existing_or_nested_installation(self):
        with self.assertRaises(FileExistsError):
            install.new_home(self.root)
        with self.assertRaises(ValueError):
            install.new_home(self.root / 'server/another')
        self.assertFalse((self.root / 'server/another').exists())

    def test_loopback_and_fresh_world_only(self):
        with self.assertRaisesRegex(RuntimeError, 'eula'):
            app.check_server()
        (self.root / 'server/eula.txt').write_text('eula=true\n')
        app.check_server()
        props, text, values = app.server_properties()
        self.assertEqual('127.0.0.1', values['server-ip'])
        self.assertEqual('25567', values['server-port'])
        self.assertEqual(r'coppermine\:hub', values['level-type'])
        app.check_server()
        props.write_text(text.replace('127.0.0.1', '0.0.0.0'))
        with self.assertRaisesRegex(RuntimeError, 'loopback'):
            app.check_server()
        props.write_text(text)
        (self.root / 'server/world/.coppermine-qa').unlink()
        data = self.root / 'server/world/level.dat'
        data.write_bytes(b'foreign save')
        with self.assertRaisesRegex(RuntimeError, 'unrecognized'):
            app.check_server()
        self.assertEqual(data.read_bytes(), b'foreign save')

    def test_legacy_namespace_blocked_even_with_marker(self):
        (self.root / 'server/eula.txt').write_text('eula=true\n')
        app.check_server()
        (self.root / 'server/world/dimensions/mycraft').mkdir(parents=True)
        (self.root / 'client/saves/example/dimensions/mycraft').mkdir(parents=True)
        for fn in (app.check_client, app.check_server):
            with self.assertRaisesRegex(RuntimeError, '(?i)legacy'):
                fn()

    def test_artifact_id_and_hash_are_mandatory(self):
        jar = self.source / 'coppermine-test.jar'
        for mod in ('mycraft', 'coppermine'):
            with zipfile.ZipFile(jar, 'w') as z:
                z.writestr('META-INF/neoforge.mods.toml', '[[mods]]\nmodId="' + mod + '"\n')
                z.writestr('data/coppermine/dimension/dungeon.json', '{}')
                z.writestr('data/coppermine/worldgen/world_preset/hub.json', '{}')
            digest = hashlib.sha256(jar.read_bytes()).hexdigest()
            if mod == 'mycraft':
                with self.assertRaisesRegex(RuntimeError, 'mod ID'):
                    app.verify_jar(jar, digest)
            else:
                app.verify_jar(jar, digest)
                with self.assertRaisesRegex(RuntimeError, 'digest'):
                    app.verify_jar(jar, '0' * 64)

    def test_wrong_branch_dirty_checkout_and_busy_client_stop_before_effects(self):
        app.git('init', '-q', '-b', 'unrelated')
        with patch.object(app, 'stop_server') as stop:
            with self.assertRaisesRegex(RuntimeError, 'must be on'):
                app.update()
            app.git('symbolic-ref', 'HEAD', 'refs/heads/' + install.BRANCH)
            (self.source / 'owner.txt').write_text('work in progress')
            with self.assertRaisesRegex(RuntimeError, 'local edits'):
                app.update()
            with app.lock('client'), self.assertRaisesRegex(RuntimeError, 'Close'):
                app.update()
            stop.assert_not_called()
        self.assertEqual('work in progress', (self.source / 'owner.txt').read_text())

    def test_control_file_from_another_install_cannot_stop_its_server(self):
        app.write_json(self.state / 'server.json', dict(home=str(self.source), port=12345, token='fixture'))
        with patch.object(app.socket, 'create_connection') as connect:
            self.assertIsNone(app.control('stop'))
            connect.assert_not_called()

    def test_join_is_scoped_to_qa_loopback_and_does_not_mutate_launch_commands(self):
        command = ['java', 'Client']
        release = dict(commit='test', version='0.41.0', branch=install.BRANCH, jar='test.jar',
                       digest='digest', launch={'client': dict(command=command, environment={})})
        with patch.object(app, 'installed', return_value=release), patch.object(app, 'verify_jar'), \
                patch.object(subprocess, 'call', return_value=0) as launch:
            app.run_game('client', use_installed=True, join=True)
            self.assertEqual(launch.call_args.args[0], ['java', 'Client', '--quickPlayMultiplayer',
                                                      '127.0.0.1:25567'])
            self.assertEqual(launch.call_args.kwargs['cwd'], self.root / 'client')
            self.assertEqual(command, ['java', 'Client'])

    def test_wrong_release_or_moved_directory_is_rejected(self):
        app.write_json(self.state / 'installed.json', dict(branch='main', namespace='coppermine'))
        with self.assertRaisesRegex(RuntimeError, 'does not belong'):
            app.installed()
        config = app.settings()
        config['home'] = str(self.source)
        app.write_json(self.state / 'qa.json', config)
        with self.assertRaisesRegex(RuntimeError, 'moved'):
            app.settings()

    def test_cache_is_allowlisted_and_hash_checked(self):
        folder = self.source / 'coppermine'
        folder.mkdir()
        cache = self.root / 'cache'
        cache.mkdir()
        for name in ('correct.jar', 'wrong.jar', 'extra.jar'):
            (cache / name).write_bytes(name.encode())
        rows = [dict(filename=name, sha256=hashlib.sha256(b'correct.jar').hexdigest())
                for name in ('correct.jar', 'wrong.jar')]
        (folder / 'mods.lock.json').write_text(json.dumps(dict(mods=rows)))
        install.seed_cache(self.source, cache)
        dest = self.source / '.local/mod-cache/coppermine'
        self.assertEqual(['correct.jar'], [p.name for p in dest.iterdir()])

    def test_repository_ignores_runtime_and_keeps_sources(self):
        paths = ['server/Custom Save/data/file.dat', 'client/saves/Single Player/level.dat',
                 'world/dimensions/coppermine/dungeon/data/foo.dat', 'saves/Some World/icon.png',
                 'backups/world-2026/world/level.dat', '.state/server.json', 'icons/client.ico',
                 'recent-player data/players.txt', 'tools/Coppermine Client.exe', 'server/eula.txt',
                 'launcher/windows/client/options.txt', 'launcher/windows/server/ops.json',
                 'client/screenshots/screenshot.png', 'source/.git/config', 'runs/a/level.dat',
                 'Coppermine Client.lnk', 'custom/region/r.0.0.mca', '.env', 'world-2026.zip']
        keep = ['launcher/windows/install.py', 'launcher/windows/commands/Start Server.cmd',
                'coppermine/src/main/resources/data/coppermine/worldgen/world_preset/hub.json']
        result = subprocess.run(['git', 'check-ignore', '--no-index', '--stdin'], cwd=install.ROOT,
                                input=('\n'.join(paths + keep) + '\n').encode(),
                                capture_output=True, check=True)
        self.assertEqual(paths, result.stdout.decode().splitlines())


if __name__ == '__main__':
    unittest.main()
