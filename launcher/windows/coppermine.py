"""Local Coppermine installation, independent of the development checkout.

Gradle prepares each release and exits before Minecraft starts. This permits a
client and dedicated server to run together without retaining Gradle's locks.
"""
from contextlib import contextmanager, ExitStack
from datetime import datetime
import hashlib
import json
import msvcrt
import os
from pathlib import Path
import re
import secrets
import shutil
import socket
import subprocess
import sys
import threading
import time
import tomllib
import zipfile

HOME = Path(__file__).resolve().parents[1]
SOURCE = HOME / 'source'
STATE = HOME / '.state'
MOD = 'coppermine'


def settings():
    config = read_json(STATE / 'qa.json')
    if Path(config['home']) != HOME:
        raise RuntimeError('This installation was moved. Build a new QA installation at its destination.')
    return config


def checked_directory(path):
    if path.is_symlink() or path.is_junction() or path.resolve() != path:
        raise RuntimeError(f'Refusing a linked or external directory: {path}')
    if path.exists() and not path.is_dir():
        raise RuntimeError(f'Expected a directory: {path}')
    return path


def configure():
    if not (STATE / 'qa.json').is_file():
        raise RuntimeError('Run install.py first. Use the commands in the new QA installation.')
    for folder in (STATE, SOURCE, HOME / 'server', HOME / 'client', HOME / 'backups', HOME / 'tools'):
        checked_directory(folder)
    settings()
    os.environ['COPPERMINE_HOME'] = str(HOME)
    os.environ['JAVA_HOME'] = os.environ.get('COPPERMINE_JAVA_HOME', r'C:\Program Files\Java\jdk-21')
    os.environ['PYTHONUNBUFFERED'] = '1'


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix('.pending')
    temp.write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')
    temp.replace(path)


@contextmanager
def lock(name, timeout=0):
    path = STATE / (name + '.lock')
    with path.open('a+b') as handle:
        handle.seek(0, 2)
        if handle.tell() == 0:
            handle.write(b'0')
            handle.flush()
        handle.seek(0)
        deadline = time.monotonic() + timeout
        while True:
            try:
                msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
                break
            except OSError:
                if time.monotonic() >= deadline:
                    raise RuntimeError(f'Coppermine {name} is already running or being prepared.') from None
                time.sleep(0.1)
        try:
            yield
        finally:
            handle.seek(0)
            msvcrt.locking(handle.fileno(), msvcrt.LK_UNLCK, 1)


def git(*args, capture=False):
    result = subprocess.run(['git', '-C', str(SOURCE), *args], check=True,
                            text=True, encoding='utf-8', stdout=subprocess.PIPE if capture else None)
    return result.stdout.strip() if capture else None


def validate_branch(name):
    if not re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_./-]*', name) or name.startswith('refs/'):
        raise RuntimeError('Branch.txt must contain one short Git branch name, such as main or dev.')
    try:
        git('check-ref-format', 'refs/heads/' + name)
    except subprocess.CalledProcessError:
        raise RuntimeError('Invalid Git branch name. Use a short branch name such as main or dev.') from None
    return name


def selected_branch():
    return validate_branch((HOME / 'Branch.txt').read_text(encoding='utf-8-sig').strip())


def active_branch():
    if (STATE / 'installed.json').exists():
        return installed()['branch']
    return settings()['branch']


def check_source(branch=None):
    branch = branch or active_branch()
    if git('branch', '--show-current', capture=True) != branch:
        raise RuntimeError(f'The source checkout must be on {branch}. No branch was changed.')
    if git('status', '--porcelain', '--untracked-files=all', capture=True):
        raise RuntimeError('The source checkout has local edits. Commit or move those edits before updating.')
    return branch


def validate_metadata(metadata):
    if [mod['modId'] for mod in tomllib.loads(metadata)['mods']] != [MOD]:
        raise RuntimeError('Only the Coppermine mod ID is supported. No save migration is performed.')


def require_coppermine(ref):
    root = 'coppermine/src/main/resources/'
    paths = git('ls-tree', '-r', '--name-only', ref, '--', 'coppermine', capture=True).splitlines()
    descriptor = root + 'META-INF/neoforge.mods.toml'
    required = ('coppermine/pack.json', descriptor, root + 'data/coppermine/worldgen/world_preset/hub.json',
                root + 'data/coppermine/dimension/dungeon.json')
    if not all(path in paths for path in required):
        raise RuntimeError('This branch does not contain the Coppermine build from #382. '
                           'Update the QA branch first. No legacy build will be launched.')
    validate_metadata(git('show', ref + ':' + descriptor, capture=True))


def gradle(*args):
    offline = ['--offline'] if os.environ.get('COPPERMINE_OFFLINE') == '1' else []
    subprocess.run([str(SOURCE / 'gradlew.bat'), *offline, '--console=plain',
                    '--project-cache-dir', '.gradle/coppermine-install', *args],
                   cwd=SOURCE, check=True)


def verify_jar(jar, digest):
    if hashlib.sha256(jar.read_bytes()).hexdigest() != digest:
        raise RuntimeError('Staged Coppermine JAR digest mismatch.')
    with zipfile.ZipFile(jar) as archive:
        validate_metadata(archive.read('META-INF/neoforge.mods.toml').decode('utf-8'))
        for name in ('worldgen/world_preset/hub.json', 'dimension/dungeon.json'):
            archive.getinfo('data/coppermine/' + name)


def stage(branch=None):
    branch = check_source(branch)
    commit = git('rev-parse', 'HEAD', capture=True)
    require_coppermine(commit)
    version = read_json(SOURCE / 'coppermine/pack.json')['version']
    # play_client imports its sibling guidance module. Use the checkout's verified
    # stage routine, including its mixed-namespace and runtime packaging checks.
    sys.path.insert(0, str(SOURCE / 'scripts'))
    try:
        from play_client import stage as stage_jar
        digest = stage_jar()
    finally:
        sys.path.pop(0)
    jar = SOURCE / '.local/play-runtime' / digest / f'coppermine-{version}.jar'
    verify_jar(jar, digest)
    prepared_file = STATE / 'prepared.json'
    prepared_file.unlink(missing_ok=True)
    gradle('-I', str(HOME / 'tools/installation.gradle'), '-Pcoppermine', '-PkeepQuestEdits',
           '-PcopperPlay=' + digest, 'prepareCoppermineInstallation')
    prepared = read_json(prepared_file)
    original = Path(prepared.pop('moddev'))
    for side in ('client', 'server'):
        command = prepared[side]['command']
        classpath = command[command.index('-cp') + 1].split(os.pathsep)
        if jar not in map(Path, classpath):
            raise RuntimeError(f'The {side} classpath lacks the verified Coppermine JAR.')
    check_source(branch)
    if git('rev-parse', 'HEAD', capture=True) != commit:
        raise RuntimeError('The source changed during preparation.')
    # Never overwrite a previously working snapshot, including same-commit repairs.
    release = STATE / 'releases' / commit / secrets.token_hex(6)
    frozen = release / 'moddev'
    shutil.copytree(original, frozen)

    def rewrite(text):
        for old, new in ((str(original), str(frozen)),
                         (str(original).replace('\\', '\\\\'), str(frozen).replace('\\', '\\\\')),
                         (original.as_posix(), frozen.as_posix())):
            text = text.replace(old, new)
        return text

    for path in frozen.rglob('*'):
        if path.is_file() and path.suffix in ('.txt', '.xml', '.properties'):
            path.write_text(rewrite(path.read_text(encoding='utf-8')), encoding='utf-8')
    for side in ('client', 'server'):
        prepared[side]['command'] = [rewrite(arg) for arg in prepared[side]['command']]
    manifest = dict(commit=commit, digest=digest, version=version, branch=branch,
                    namespace=MOD, home=str(HOME), jar=str(jar), launch=prepared)
    ensure_properties()
    publish_address(configured_port())
    write_json(release / 'release.json', manifest)
    write_json(STATE / 'installed.json', manifest)
    print(f'Coppermine {version} ready: {branch} {commit[:12]}, build {digest[:12]}', flush=True)
    return manifest


def installed():
    path = STATE / 'installed.json'
    if not path.is_file():
        raise RuntimeError('Run Update Coppermine.cmd to prepare the installation.')
    release = read_json(path)
    if release.get('namespace') != MOD or release.get('home') != str(HOME) or not release.get('branch'):
        raise RuntimeError('The prepared build does not belong to this Coppermine installation.')
    return release


def validate_port(raw):
    if not re.fullmatch(r'[0-9]{4,5}', raw) or not 1024 <= int(raw) <= 65535:
        raise RuntimeError('Port.txt must contain one port number between 1024 and 65535.')
    return int(raw)


def configured_port():
    path = HOME / 'Port.txt'
    # Installations predating Port.txt retain their original port.
    return validate_port(path.read_text(encoding='utf-8-sig').strip() if path.exists()
                         else str(settings().get('port', '')))


def check_port_available(port):
    with socket.socket() as probe:
        probe.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        try:
            probe.bind(('127.0.0.1', port))
        except OSError as exc:
            raise RuntimeError(f'127.0.0.1:{port} is in use or unavailable. '
                               'Choose another port with Edit Port.cmd, then start the server.') from exc


def publish_address(port):
    address = f'127.0.0.1:{port}'
    path = HOME / 'Server Address.txt'
    if not path.exists() or path.read_bytes().strip() != address.encode('ascii'):
        if path.is_symlink():
            raise RuntimeError('Refusing to overwrite a linked address file.')
        path.write_text(address + '\n', encoding='ascii')
    return address


def active_game_port():
    running = control('status')
    if not running:
        return None
    # Older launchers only reported the Java PID. The control port in
    # .state/server.json is unrelated to the Minecraft listener.
    if 'game_port' in running:
        return running['game_port']
    return int(server_properties()[2]['server-port'])


def connection_address(join=False):
    active = active_game_port()
    address = publish_address(active or configured_port())
    if join and active is None:
        raise RuntimeError(f'Start Server.cmd in {HOME} first, then join {address}.')
    return address


def show_address():
    active = active_game_port()
    desired = configured_port()
    print(f'Direct Connection: {publish_address(active or desired)}')
    if active is None:
        print('Server stopped. Use Start Server.cmd in this folder.')
    elif active != desired:
        print(f'Port {desired} will take effect on the next server start.')
    print('After startup, use Join Server.cmd to connect automatically. Ignore the LAN discovery address.')


def edit_setting(kind):
    branch = kind == 'branch'
    path = HOME / ('Branch.txt' if branch else 'Port.txt')
    label = 'game source branch' if branch else 'server port'
    before = path.read_bytes() if path.exists() else None
    current = (before.decode('utf-8-sig').strip() if before is not None
               else str(settings().get(kind, '')))
    print(f'Current {label}: {current or "(unset)"}')
    if branch:
        print('Use a short name such as main or dev. Update Coppermine.cmd checks GitHub and applies the change.')
        print('The installed launcher stays on its current version.')
    else:
        print('Choose a port from 1024 to 65535. It takes effect on the next server start or restart.')
    try:
        raw = input(f'New {label} (Enter to cancel): ').strip()
    except (EOFError, KeyboardInterrupt):
        raw = ''
    if not raw:
        print(f'Cancelled. {path.name} is unchanged.')
        return

    # Allow a manual edit while the prompt is open, but never overwrite it.
    with lock('update'):
        try:
            value = validate_branch(raw) if branch else validate_port(raw)
            if not branch and value != active_game_port():
                check_port_available(value)
        except RuntimeError as error:
            raise RuntimeError(f'{error} {path.name} is unchanged.') from None
        if path.is_symlink() or (path.read_bytes() if path.exists() else None) != before:
            raise RuntimeError(f'{path.name} was changed or linked. Reopen the prompt and try again.')
        pending = path.with_suffix(f'.{secrets.token_hex(6)}.pending')
        try:
            pending.write_text(f'{value}\n', encoding='utf-8')
            pending.replace(path)
        finally:
            pending.unlink(missing_ok=True)
        print(f'Saved {value} to {path.name}.')
        if branch:
            print('Close the client and run Update Coppermine.cmd to build that game branch.')
        else:
            show_address()


def stop_for_restart():
    active = active_game_port()
    if active is not None:
        desired = configured_port()
        if desired != active:
            check_port_available(desired)
    return stop_server()


def ensure_properties():
    folder = HOME / 'server'
    folder.mkdir(exist_ok=True)
    props = folder / 'server.properties'
    port = configured_port()
    if not props.exists():
        props.write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\n"
                         'motd=Coppermine - local server\nview-distance=8\nsimulation-distance=6\n'
                         'level-name=world\nlevel-type=coppermine\\:hub\ngenerator-settings={}\n'
                         'spawn-protection=0\n', encoding='utf-8')


def check_server():
    folder = HOME / 'server'
    eula = folder / 'eula.txt'
    if not eula.exists() or 'eula=true' not in eula.read_text(encoding='utf-8').splitlines():
        raise RuntimeError('Read https://www.minecraft.net/eula and set eula=true in server/eula.txt before starting.')
    ensure_properties()
    props, _, values = server_properties()
    if values.get('server-ip') != '127.0.0.1':
        raise RuntimeError('The QA server must use its configured loopback address.')
    port = configured_port()
    check_port_available(port)
    if values.get('level-type', '').replace(r'\:', ':') != 'coppermine:hub':
        raise RuntimeError('Expected a fresh Coppermine Hub preset. Existing settings were left intact.')
    world, _ = world_reset_paths(values)
    checked_directory(world / 'dimensions')
    if world_is_foreign(world) and any(world.iterdir()):
        raise RuntimeError('Refusing an unrecognized or legacy save. Use a new QA directory.')
    if values.get('server-port') != str(port):
        # Only change the managed port, preserving comments, settings and line endings.
        updated, count = re.subn(rb'(?m)^server-port=[^\r\n]*', f'server-port={port}'.encode(),
                                 props.read_bytes())
        if count != 1 or props.is_symlink():
            raise RuntimeError('Expected one server-port entry in a local server.properties.')
        pending = props.with_suffix('.port-pending')
        pending.write_bytes(updated)
        pending.replace(props)
    world.mkdir(exist_ok=True)
    (world / '.coppermine-qa').touch(exist_ok=True)
    return port


def check_client():
    saves = checked_directory(HOME / 'client/saves')
    if saves.exists():
        for save in saves.iterdir():
            if save.is_dir():
                checked_directory(save)
                if (save / 'dimensions/mycraft').exists():
                    raise RuntimeError('Legacy save found. Use a new, isolated Coppermine client.')


def control(action):
    try:
        record = read_json(STATE / 'server.json')
        if record.get('home') != str(HOME):
            return None
        with socket.create_connection(('127.0.0.1', record['port']), timeout=3) as connection:
            connection.sendall((json.dumps(dict(token=record['token'], action=action)) + '\n').encode())
            result = json.loads(connection.makefile('rb').readline(4096))
            return result if result.get('ok') else None
    except (OSError, ValueError, KeyError):
        return None


def stop_server():
    status = control('status')
    if status:
        print('Saving the world and stopping the Coppermine server...', flush=True)
        if not control('stop'):
            raise RuntimeError('The server did not acknowledge stop. It was not killed.')
        deadline = time.monotonic() + 120
        while time.monotonic() < deadline:
            try:
                with lock('server'):
                    return True
            except RuntimeError:
                time.sleep(0.5)
        raise RuntimeError('Server shutdown is taking over two minutes; inspect its console before retrying.')
    with lock('server'):
        return False


def start_server_window():
    subprocess.Popen([str(HOME / 'tools/Coppermine Server.exe'), '--installed'],
                     cwd=HOME, creationflags=subprocess.CREATE_NEW_CONSOLE)
    print('Opened the Coppermine server console.', flush=True)


def server_properties():
    path = HOME / 'server/server.properties'
    text = path.read_text(encoding='utf-8')
    values = {}
    for line in text.splitlines():
        if '=' in line and not line.lstrip().startswith('#'):
            key, value = line.split('=', 1)
            values[key.strip()] = value.strip()
    return path, text, values


def world_reset_paths(values):
    name = values.get('level-name', 'world')
    if (not name or name.endswith(('.', ' ')) or name.lower() in ('mods', 'config', 'logs', 'defaultconfigs')
            or any(c in name for c in '/\\:') or os.path.isreserved(name)):
        raise RuntimeError('Reset supports a world folder directly inside the QA server directory.')
    server = checked_directory(HOME / 'server')
    world = server / name
    if world.is_symlink() or world.is_junction() or world.resolve().parent != server:
        raise RuntimeError('World reset refused a linked or external world folder.')
    if world.exists() and not world.is_dir():
        raise RuntimeError('World reset expected a directory, not a file.')
    backups = HOME / 'backups'
    if backups.resolve().parent != HOME.resolve() or backups.is_symlink() or backups.is_junction():
        raise RuntimeError('World reset refused a linked or external backup folder.')
    stamp = datetime.now().astimezone().strftime('%Y-%m-%d_%H-%M-%S_%f')
    return world, backups / ('world-' + stamp)


def world_is_foreign(world):
    return world.exists() and (not (world / '.coppermine-qa').is_file()
                               or (world / 'dimensions/mycraft').exists())


def reset_world(confirmed=False, preview=False):
    _, _, values = server_properties()
    requested, backup = world_reset_paths(values)
    print(f'Fresh world preset: coppermine:hub\nWorld folder: {requested}\nBackup folder: {backup}', flush=True)
    if preview:
        print('Preview only: no server or world was changed.')
        return
    if world_is_foreign(requested):
        raise RuntimeError('Refusing to reset a world not created by this QA installation.')
    if not confirmed:
        print('This resets terrain, player inventories, quests, team homes and ALL dimensions.\n'
              'The complete previous world is kept in the backup folder.\n'
              'A running server will save, stop and restart; players will disconnect.', flush=True)
        if input('Type RESET to continue, or press Enter to cancel: ').strip() != 'RESET':
            print('Reset cancelled. Nothing changed.')
            return
    with lock('update'):
        # Re-read after confirmation; the running server also writes its properties.
        restart = stop_for_restart()
        with lock('server'):
            properties, old_text, values = server_properties()
            world, _ = world_reset_paths(values)
            if world != requested:
                raise RuntimeError('World changed after preview. Server remains stopped.')
            # A Windows handle inside a directory prevents its rename. Probe the lock,
            # then close our handle before the move under the launcher server lock.
            with unlocked_world(world):
                if world_is_foreign(world):
                    raise RuntimeError('Refusing to reset a world not created by this QA installation.')
            backup.mkdir(parents=True, exist_ok=False)
            saved_properties = backup / 'server.properties.before-reset'
            shutil.copyfile(properties, saved_properties)
            write_json(backup / 'reset.json', dict(world=str(world), preset='coppermine:hub',
                       previous_level_type=values.get('level-type'), server_was_running=restart,
                       installed_commit=installed()['commit']))
            existed = world.exists()
            if existed:
                # Same-volume rename preserves the whole save without deleting anything.
                world.rename(backup / world.name)
            try:
                replacements = {'level-type': 'coppermine\\:hub', 'generator-settings': '{}'}
                seen = set()
                lines = old_text.splitlines()
                for index, line in enumerate(lines):
                    key = line.split('=', 1)[0].strip() if '=' in line else ''
                    if key in replacements and not line.lstrip().startswith('#'):
                        lines[index] = key + '=' + replacements[key]
                        seen.add(key)
                lines.extend(key + '=' + value for key, value in replacements.items() if key not in seen)
                temp = properties.with_suffix('.reset-pending')
                temp.write_text('\n'.join(lines) + '\n', encoding='utf-8')
                temp.replace(properties)
                write_json(STATE / 'last-world-reset.json', dict(backup=str(backup), world=str(world),
                           preset='coppermine:hub', previous_world_preserved=existed))
            except Exception:
                if existed and not world.exists():
                    (backup / world.name).rename(world)
                shutil.copyfile(saved_properties, properties)
                raise
            print(f'Previous world preserved at: {backup}\nNext world will generate as Coppermine Hub.', flush=True)
    if restart:
        start_server_window()
    else:
        print('Run Start Server.cmd to generate the fresh Hub world.')


WORLD_FOLDERS = (
    ('Hub / Overworld', 'minecraft:overworld', '', '0'),
    ('Nether', 'minecraft:the_nether', 'DIM-1', '-1'),
    ('The End', 'minecraft:the_end', 'DIM1', '1'),
    ('Sky Islands', 'coppermine:home_sky', 'dimensions/coppermine/home_sky', '-'),
    ('Stone Block', 'coppermine:home_stone', 'dimensions/coppermine/home_stone', '-'),
    ('Ocean World', 'coppermine:home_ocean', 'dimensions/coppermine/home_ocean', '-'),
    ('Wilds', 'coppermine:wilds', 'dimensions/coppermine/wilds', '-'),
    ('Underworks / Dungeon', 'coppermine:dungeon', 'dimensions/coppermine/dungeon', '-'),
    ('Monster Arena', 'coppermine:monster_arena', 'dimensions/coppermine/monster_arena', '-'),
    ('Proving Ground', 'coppermine:proving_ground', 'dimensions/coppermine/proving_ground', '-'),
)


def list_worlds():
    _, _, values = server_properties()
    world, _ = world_reset_paths(values)
    print(f'Coppermine world save: {world}\n'
          'Use the namespaced ID in game commands. Numbers below are legacy IDs only.\n')
    for name, dimension, relative, legacy in WORLD_FOLDERS:
        folder = world / relative
        print(f'{name} | {dimension} | legacy: {legacy}\n'
              f'  {folder} [{"present" if folder.is_dir() else "not generated"}]')
    print('\nThe Hub shares the save root with player/team data and other dimensions.\n'
          'Reset Dungeon World.cmd archives ONLY dimensions/coppermine/dungeon.\n'
          'Reset Server World.cmd resets the ENTIRE save, including every dimension.')


def dungeon_reset_paths(values):
    world, backup = world_reset_paths(values)
    server = HOME / 'server'
    if server.is_symlink() or server.is_junction() or server.resolve().parent != HOME.resolve():
        raise RuntimeError('Dungeon reset refused a linked or external server folder.')
    dungeon = world
    for part in ('dimensions', 'coppermine', 'dungeon'):
        dungeon = dungeon / part
        if dungeon.is_symlink() or dungeon.is_junction() or dungeon.resolve() != dungeon:
            raise RuntimeError('Dungeon reset refused a linked or external dimension folder.')
        if dungeon.exists() and not dungeon.is_dir():
            raise RuntimeError('Dungeon reset expected directories along the dimension path.')
    if world_is_foreign(world):
        raise RuntimeError('Refusing a dungeon in an unrecognized save.')
    return world, dungeon, backup.with_name(backup.name.replace('world-', 'dungeon-', 1))


@contextmanager
def unlocked_world(world):
    # Catch a server opened outside our launcher as well as the managed server.
    session = world / 'session.lock'
    if not session.exists():
        yield
        return
    try:
        handle = session.open('r+b')
        try:
            msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
        except OSError:
            handle.close()
            raise
    except OSError:
        raise RuntimeError('The Minecraft save is still locked. Stop its server before resetting.') from None
    try:
        yield
    finally:
        handle.seek(0)
        msvcrt.locking(handle.fileno(), msvcrt.LK_UNLCK, 1)
        handle.close()


def reset_dungeon(confirmed=False, preview=False):
    _, _, values = server_properties()
    _, dungeon, backup = dungeon_reset_paths(values)
    requested = dungeon
    print(f'Dimension: coppermine:dungeon (The Underworks)\n'
          f'Dungeon folder: {dungeon}\nBackup folder: {backup}', flush=True)
    print('This archives dungeon terrain, builds, entities, Hold assignments and encounter data.\n'
          'Other worlds, inventories, quests, personal field notes and FTB claims are preserved.\n'
          'Unclaim unwanted dungeon chunks in FTB Chunks first. Move all players out of the dungeon.\n'
          'A running server will save, stop and restart; players will disconnect.', flush=True)
    if preview:
        print('Preview only: no server or world was changed.')
        return
    if not dungeon.is_dir():
        print('No dungeon folder exists. Nothing changed.')
        return
    if not confirmed and input('Type DUNGEON to continue, or press Enter to cancel: ').strip() != 'DUNGEON':
        print('Dungeon reset cancelled. Nothing changed.')
        return
    restart = False
    try:
        with lock('update'):
            restart = stop_for_restart()
            with lock('server'):
                _, _, values = server_properties()
                world, dungeon, _ = dungeon_reset_paths(values)
                if dungeon != requested:
                    raise RuntimeError('Dungeon changed after preview. Nothing was archived.')
                with unlocked_world(world):
                    if not dungeon.is_dir():
                        print('No dungeon folder exists. Nothing changed.')
                        return
                    backup.mkdir(parents=True, exist_ok=False)
                    record = dict(dimension='coppermine:dungeon', dungeon=str(dungeon), backup=str(backup),
                                  server_was_running=restart, installed_commit=installed()['commit'],
                                  ftb_claims_preserved=True, player_data_preserved=True)
                    write_json(backup / 'reset.json', record)
                    # A same-volume rename preserves all dimension-local files without deletion.
                    dungeon.rename(backup / 'dungeon')
                    try:
                        write_json(STATE / 'last-dungeon-reset.json', record)
                    except Exception:
                        try:
                            (backup / 'dungeon').rename(dungeon)
                        except Exception:
                            restart = False
                            print(f'Could not restore the dungeon. Server stays stopped. Recover from {backup}.', flush=True)
                            raise
                        raise
                    print(f'Dungeon archived at: {backup / "dungeon"}\n'
                          'Only coppermine:dungeon will regenerate, using the existing world seed.\n'
                          'Use a Dungeon Gate to establish a new Hold.', flush=True)
    finally:
        if restart:
            start_server_window()
    if not restart:
        print('Run Start Server.cmd to regenerate the dungeon.')


def run_game(side, use_installed=False, join=False):
    with lock(side):
        with lock('update', timeout=30):
            release = installed()
            if not use_installed and (release['commit'] != git('rev-parse', 'HEAD', capture=True)
                                      or release['branch'] != git('branch', '--show-current', capture=True)):
                raise RuntimeError('Source changed. Run Update Coppermine.cmd to rebuild both sides.')
            verify_jar(Path(release['jar']), release['digest'])
            if side == 'server':
                port = check_server()
                address = publish_address(port)
            else:
                check_client()
                address = connection_address(join)
            launch = release['launch'][side]
        print(f'Coppermine {side}: {release["version"]}, {release["branch"]} {release["commit"][:12]}', flush=True)
        print(f'Server address: {address} (see Server Address.txt)', flush=True)
        if side == 'server':
            print('Type stop to save and shut down. Restart Server.cmd also saves before restarting.', flush=True)
        environment = dict(os.environ, **launch['environment'])
        if side == 'client':
            command = list(launch['command'])
            if join:
                command.extend(['--quickPlayMultiplayer', address])
            return subprocess.call(command, cwd=HOME / side, env=environment)
        with socket.socket() as listener:
            listener.bind(('127.0.0.1', 0))
            listener.listen(4)
            listener.settimeout(1)
            token = secrets.token_hex(24)
            child = subprocess.Popen(launch['command'], cwd=HOME / side, env=environment,
                                     stdin=subprocess.PIPE, text=True, bufsize=1)
            write_json(STATE / 'server.json', dict(home=str(HOME), port=listener.getsockname()[1], token=token,
                                                 pid=os.getpid(), java_pid=child.pid))
            input_lock = threading.Lock()

            def send(text):
                with input_lock:
                    if child.poll() is None:
                        child.stdin.write(text)
                        child.stdin.flush()

            def console_input():
                try:
                    for line in sys.stdin:
                        send(line)
                except (OSError, ValueError):
                    pass

            def requests():
                while child.poll() is None:
                    try:
                        connection, _ = listener.accept()
                    except socket.timeout:
                        continue
                    except OSError:
                        return
                    with connection:
                        connection.settimeout(3)
                        try:
                            request = json.loads(connection.makefile('rb').readline(4096))
                            if request.get('token') != token:
                                continue
                            action = request.get('action')
                            if action == 'stop':
                                send('save-all flush\nstop\n')
                            connection.sendall((json.dumps(dict(ok=action in ('status', 'stop'),
                                                               game_port=port, java_pid=child.pid)) + '\n').encode())
                        except (OSError, ValueError):
                            pass

            threading.Thread(target=console_input, daemon=True).start()
            threading.Thread(target=requests, daemon=True).start()
            try:
                return child.wait()
            finally:
                record = STATE / 'server.json'
                if record.exists() and read_json(record).get('token') == token:
                    record.unlink()


def update():
    restart = False
    with ExitStack() as stack:
        stack.enter_context(lock('update'))
        # A running client can be singleplayer: never discard its unsaved world.
        try:
            stack.enter_context(lock('client'))
        except RuntimeError:
            raise RuntimeError('Close the Coppermine client, then run Update Coppermine.cmd again.') from None
        current = check_source()
        configured_port()  # Reject invalid settings before touching the checkout.
        branch = selected_branch()
        print(f'Current branch: {current}. Checking origin/{branch}...', flush=True)
        remote_ref = 'refs/remotes/origin/' + branch
        git('fetch', '--no-tags', 'origin', 'refs/heads/' + branch + ':' + remote_ref)
        candidate = git('rev-parse', remote_ref, capture=True)
        local_ref = 'refs/heads/' + branch
        exists = local_ref in git('for-each-ref', '--format=%(refname)', local_ref, capture=True).splitlines()
        if exists:
            git('merge-base', '--is-ancestor', local_ref, candidate)
        require_coppermine(candidate)
        check_source(current)
        restart = stop_for_restart()
        try:
            with lock('server'):
                if branch != current:
                    if exists:
                        git('switch', '--no-overwrite-ignore', '--no-guess', branch)
                    else:
                        git('switch', '--no-overwrite-ignore', '--no-track', '-c', branch, candidate)
                git('merge', '--ff-only', '--no-overwrite-ignore', candidate)
                stage(branch)
        except Exception:
            if branch != current and git('branch', '--show-current', capture=True) == branch:
                # Leave unexpected edits for inspection, never reset or discard them.
                try:
                    check_source(branch)
                    git('switch', '--no-overwrite-ignore', '--no-guess', current)
                except (RuntimeError, subprocess.CalledProcessError):
                    print(f'Source kept on {branch}. Preserve any edits before returning to {current}.')
            if restart and (STATE / 'installed.json').exists():
                print('Update failed; reopening the previous prepared build.', flush=True)
                # Release the update lock before the server opens.
                stack.close()
                start_server_window()
            raise
    if restart:
        start_server_window()
    print('Update complete. Start Client.cmd opens the matching client.', flush=True)


def main():
    configure()
    action = sys.argv[1] if len(sys.argv) > 1 else ''
    if action in ('client', 'server'):
        return run_game(action, '--installed' in sys.argv, '--join' in sys.argv)
    if action == 'update':
        update()
    elif action == 'prepare':
        with lock('update'), lock('client'), lock('server'):
            stage()
    elif action == 'restart':
        with lock('update'):
            stop_for_restart()
        start_server_window()
    elif action == 'stop':
        if not stop_server():
            print('The Coppermine server is already stopped.')
    elif action == 'reset':
        reset_world(confirmed='--yes' in sys.argv, preview='--preview' in sys.argv)
    elif action == 'reset-dungeon':
        reset_dungeon(confirmed='--yes' in sys.argv, preview='--preview' in sys.argv)
    elif action == 'worlds':
        list_worlds()
    elif action == 'address':
        show_address()
    elif action in ('edit-branch', 'edit-port'):
        edit_setting(action.removeprefix('edit-'))
    elif action == 'status':
        print(json.dumps(dict(server=control('status'), address=connection_address(),
                              configured_port=configured_port(), active=active_branch(),
                              selected=selected_branch(), installed=installed()['commit']), indent=2))
    else:
        raise RuntimeError('Expected client, server, update, restart, stop, reset, reset-dungeon, worlds, '
                           'address, edit-branch, edit-port, status or prepare.')
    return 0


if __name__ == '__main__':
    try:
        raise SystemExit(main())
    except (RuntimeError, subprocess.CalledProcessError, OSError, ValueError, KeyError, zipfile.BadZipFile) as exc:
        print(f'\nCoppermine: {exc}', file=sys.stderr, flush=True)
        raise SystemExit(1)
