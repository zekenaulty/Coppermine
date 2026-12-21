"""QA channel, launch identity and Git hygiene tests. No installed game is used."""
from contextlib import redirect_stdout
import hashlib
import io
import json
from pathlib import Path
import shutil
import subprocess
import socket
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
        install.create_directories(self.root)
        self.source = self.root / 'source'
        self.source.mkdir()
        self.state = self.root / '.state'
        self.enterContext(patch.multiple(app, HOME=self.root, STATE=self.state, SOURCE=self.source))
        self.enterContext(redirect_stdout(io.StringIO()))
        with socket.socket() as probe:
            probe.bind(('127.0.0.1', 0))
            self.port = probe.getsockname()[1]
        app.write_json(self.state / 'qa.json', dict(home=str(self.root), branch=install.BRANCH, port=self.port))

    def test_empty_folder_allowed_but_hidden_files_preserved(self):
        target = self.root.parent / 'empty'
        target.mkdir()
        self.assertEqual(install.new_home(target), target)
        other = self.root.parent / 'occupied'
        other.mkdir()
        data = other / '.personal'
        data.write_text('keep')
        with self.assertRaises(FileExistsError):
            install.new_home(other)
        self.assertEqual('keep', data.read_text())

    def test_branch_file_validation(self):
        path = self.root / 'Branch.txt'
        for value in ('', 'main\nother', '-c', '../branch', 'refs/heads/main', 'name:dest', 'x & del'):
            path.write_text(value)
            with self.assertRaises((RuntimeError, subprocess.CalledProcessError)):
                app.selected_branch()
        path.write_text('codex/qa-test-build\n', encoding='utf-8-sig')
        self.assertEqual('codex/qa-test-build', app.selected_branch())

    def run_editor(self, name, reply, expected=0):
        # Run the shipped CMD and a new Python process from outside an install with spaces.
        wrapper = f'Edit {name}.cmd'
        shutil.copyfile(install.HERE / 'commands' / wrapper, self.root / wrapper)
        shutil.copyfile(install.HERE / 'coppermine.py', self.root / 'tools/coppermine.py')
        result = subprocess.run(['cmd.exe', '/d', '/c', 'call', self.root / wrapper],
                                cwd=self.root.parent, input=reply + '\n', text=True, timeout=15,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        self.assertEqual(result.returncode, expected, result.stdout)
        self.assertIn('Enter to cancel', result.stdout)
        return result.stdout

    def test_edit_branch_saves_game_selection_until_update(self):
        path = self.root / 'Branch.txt'
        path.write_text('main\n', encoding='utf-8-sig')
        output = self.run_editor('Branch', '  dev  ')
        self.assertIn('Current game source branch: main', output)
        self.assertIn('Saved dev to Branch.txt', output)
        self.assertIn('Update Coppermine.cmd', output)
        self.assertEqual('dev', app.selected_branch())
        self.assertEqual('main', app.active_branch())
        self.assertIn('Current game source branch: dev', self.run_editor('Branch', ''))
        self.assertEqual('dev', path.read_text().strip())

    def test_edit_port_saves_and_refreshes_stopped_address(self):
        path = self.root / 'Port.txt'
        path.write_text('25566\n')
        app.ensure_properties()
        props = self.root / 'server/server.properties'
        before = props.read_bytes()
        output = self.run_editor('Port', str(self.port))
        self.assertIn('Current server port: 25566', output)
        self.assertIn(f'Saved {self.port} to Port.txt', output)
        self.assertIn('next server start', output)
        self.assertEqual(self.port, app.configured_port())
        self.assertEqual(f'127.0.0.1:{self.port}', (self.root / 'Server Address.txt').read_text().strip())
        self.assertIn(f'Current server port: {self.port}', self.run_editor('Port', ''))
        self.assertEqual(before, props.read_bytes())

    def test_editors_cancel_or_reject_without_rewriting_files(self):
        for name, initial, invalid in [('Branch', 'main', ('-bad', 'dev..test', 'x & del')),
                                       ('Port', '25566', ('1023', '65536', '12xx'))]:
            path = self.root / f'{name}.txt'
            path.write_text(initial + '\n', encoding='utf-8-sig')
            before = path.read_bytes()
            for reply in ('', '   ', *invalid):
                with self.subTest(name=name, reply=reply):
                    output = self.run_editor(name, reply, expected=1 if reply.strip() else 0)
                    self.assertIn('unchanged', output)
                    self.assertEqual(before, path.read_bytes())
        self.assertFalse((self.root / 'Server Address.txt').exists())

    def test_port_prompt_rejects_a_busy_port(self):
        path = self.root / 'Port.txt'
        path.write_text('25566')
        with socket.socket() as other:
            other.bind(('127.0.0.1', 0))
            other.listen()
            output = self.run_editor('Port', str(other.getsockname()[1]), expected=1)
        self.assertIn('in use or unavailable', output)
        self.assertEqual('25566', path.read_text())

    def test_port_prompt_keeps_live_address_until_restart(self):
        path = self.root / 'Port.txt'
        path.write_text('25566')
        with patch.object(app, 'active_game_port', return_value=25566), \
                patch('builtins.input', return_value=str(self.port)):
            app.edit_setting('port')
        self.assertEqual(self.port, app.configured_port())
        self.assertEqual('127.0.0.1:25566', (self.root / 'Server Address.txt').read_text().strip())

    def test_manual_change_while_prompt_is_open_is_preserved(self):
        path = self.root / 'Branch.txt'
        path.write_text('main')
        def manual_edit(prompt):
            path.write_text('test/example')
            return 'dev'
        with patch('builtins.input', side_effect=manual_edit), self.assertRaisesRegex(RuntimeError, 'changed'):
            app.edit_setting('branch')
        self.assertEqual('test/example', app.selected_branch())

    def test_switch_branch_return_and_failed_build_rollback(self):
        # Exercise actual Git refs, including a tracking clone with only one initial branch.
        remote = self.root.parent / 'origin'
        subprocess.run(['git', 'init', '-q', '-b', install.BRANCH, remote], check=True)
        def upstream(*args):
            subprocess.run(['git', '-C', remote, '-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid',
                            *args], check=True, capture_output=True)
        (remote / 'fixture.txt').write_text('base')
        upstream('add', '.')
        upstream('commit', '-m', 'base')
        upstream('branch', 'dev')
        upstream('branch', 'old')
        subprocess.run(['git', 'clone', '-q', '--single-branch', remote, self.source], check=True)
        path = self.root / 'Branch.txt'
        path.write_text('dev')
        def publish(branch):
            self.assertEqual(app.check_source(branch), branch)
            app.write_json(self.state / 'installed.json', dict(home=str(self.root), branch=branch,
                           namespace=app.MOD, commit=app.git('rev-parse', 'HEAD', capture=True)))
        with patch.object(app, 'stop_server', return_value=False) as stop:
            with self.assertRaisesRegex(RuntimeError, '#382'):
                app.update()
            stop.assert_not_called()
            with patch.object(app, 'require_coppermine'), patch.object(app, 'stage', side_effect=publish):
                app.update()
                self.assertEqual('dev', app.check_source())
                path.write_text(install.BRANCH)
                app.update()
                self.assertEqual(install.BRANCH, app.check_source())
            path.write_text('dev')
            with patch.object(app, 'require_coppermine'), patch.object(app, 'stage', side_effect=RuntimeError('build')):
                with self.assertRaisesRegex(RuntimeError, 'build'):
                    app.update()
            self.assertEqual(install.BRANCH, app.check_source())
            self.assertEqual(install.BRANCH, app.installed()['branch'])

    def test_no_existing_or_nested_installation(self):
        with self.assertRaises(FileExistsError):
            install.new_home(self.root)
        with self.assertRaises(ValueError):
            install.new_home(self.root / 'server/another')
        self.assertFalse((self.root / 'server/another').exists())

    def test_bootstrap_only_allows_own_checkout_in_destination(self):
        target = self.root.parent / 'fresh'
        bootstrap = target / '.launcher'
        bootstrap.mkdir(parents=True)
        with self.assertRaises(FileExistsError):
            install.new_home(target)
        with patch.object(install, 'ROOT', bootstrap):
            self.assertEqual(target, install.new_home(target))
        self.assertEqual(install.BRANCH, 'main')

    def test_port_file_can_override_initial_value_preserving_other_settings(self):
        (self.root / 'server/eula.txt').write_text('eula=true\n')
        app.ensure_properties()
        props = self.root / 'server/server.properties'
        before = props.read_bytes() + b'# untouched\r\nmotd=keep this custom setting\r\n'
        props.write_bytes(before)
        with socket.socket() as probe:
            probe.bind(('127.0.0.1', 0))
            port = probe.getsockname()[1]
        (self.root / 'Port.txt').write_text(str(port), encoding='utf-8-sig')
        self.assertEqual(app.check_server(), port)
        self.assertEqual(before.replace(f'server-port={self.port}'.encode(), f'server-port={port}'.encode()),
                         props.read_bytes())
        self.assertEqual(app.connection_address(), f'127.0.0.1:{port}')
        self.assertEqual((self.root / 'Server Address.txt').read_text().strip(), app.connection_address())

    def test_port_change_does_not_redirect_a_running_game(self):
        (self.root / 'Port.txt').write_text('25568')
        with patch.object(app, 'control', return_value={'game_port': 25567}):
            self.assertEqual('127.0.0.1:25567', app.connection_address(join=True))
        self.assertEqual('127.0.0.1:25568', app.connection_address())
        with self.assertRaisesRegex(RuntimeError, 'Start Server.cmd'):
            app.connection_address(join=True)

    def test_bad_pending_port_does_not_interrupt_active_server(self):
        path = self.root / 'Port.txt'
        with socket.socket() as other, patch.object(app, 'stop_server') as stop, \
                patch.object(app, 'control', return_value={'game_port': self.port}):
            path.write_text('bad')
            with self.assertRaisesRegex(RuntimeError, 'Port.txt'):
                app.stop_for_restart()
            other.bind(('127.0.0.1', 0))
            other.listen()
            path.write_text(str(other.getsockname()[1]))
            with self.assertRaisesRegex(RuntimeError, 'in use or unavailable'):
                app.stop_for_restart()
            stop.assert_not_called()
            path.write_text(str(self.port))
            app.stop_for_restart()
            stop.assert_called_once()

    def test_previous_launcher_uses_actual_game_port_during_upgrade(self):
        app.ensure_properties()
        (self.root / 'Port.txt').write_text('25568')
        with patch.object(app, 'control', return_value={'java_pid': 123}):
            self.assertEqual(f'127.0.0.1:{self.port}', app.connection_address(join=True))

    def test_invalid_and_busy_ports_do_not_generate_world_or_fall_back(self):
        (self.root / 'server/eula.txt').write_text('eula=true\n')
        path = self.root / 'Port.txt'
        for bad in ('', '0', '80', '1023', '65536', '25567\n25568', 'port=25565'):
            path.write_text(bad)
            with self.assertRaisesRegex(RuntimeError, 'Port.txt'):
                app.check_server()
        with socket.socket() as other:
            other.bind(('127.0.0.1', 0))
            other.listen()
            path.write_text(str(other.getsockname()[1]))
            with self.assertRaisesRegex(RuntimeError, 'in use or unavailable'):
                app.check_server()
        self.assertFalse((self.root / 'server/world').exists())

    def test_loopback_and_fresh_world_only(self):
        with self.assertRaisesRegex(RuntimeError, 'eula'):
            app.check_server()
        (self.root / 'server/eula.txt').write_text('eula=true\n')
        app.check_server()
        props, text, values = app.server_properties()
        self.assertEqual('127.0.0.1', values['server-ip'])
        self.assertEqual(str(self.port), values['server-port'])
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
        with patch.object(app, 'control', return_value={'game_port': 25567}), \
                patch.object(app, 'installed', return_value=release), patch.object(app, 'verify_jar'), \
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
        paths = ['Port.txt', 'Branch.txt', 'Server Address.txt', '.launcher/Setup.cmd', 'server/Custom Save/data/file.dat', 'client/saves/Single Player/level.dat',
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
