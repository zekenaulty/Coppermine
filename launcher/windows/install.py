"""Create a new Windows QA installation from a committed Coppermine branch."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BRANCH = 'codex/qa-test-build'
REPOSITORY = 'https://github.com/zekenaulty/Coppermine.git'


def new_home(target):
    home = target.resolve()
    if target.is_symlink() or target.is_junction():
        raise ValueError('Refusing a linked installation folder.')
    for parent in home.parents:
        if ((parent / '.git').exists() or (parent / '.state').is_dir()
                or (parent / 'level.dat').is_file()):
            raise ValueError('Choose a new directory outside any checkout, installation or world.')
    home.mkdir(parents=True, exist_ok=True)
    if any(home.iterdir()):
        raise FileExistsError('Choose a new or empty installation folder. Existing files were left untouched.')
    for name in ('tools', 'icons', 'server', 'client', '.state'):
        (home / name).mkdir()
    return home


def build_launchers(home):
    tools = home / 'tools'
    for name in ('coppermine.py', 'installation.gradle'):
        shutil.copyfile(HERE / name, tools / name)
    for wrapper in (HERE / 'commands').glob('*.cmd'):
        shutil.copyfile(wrapper, home / wrapper.name)
    shutil.copyfile(HERE / 'README.md', home / 'README.md')
    subprocess.run([sys.executable, HERE / 'make_icons.py', home], check=True)
    compiler = Path(os.environ['WINDIR']) / 'Microsoft.NET/Framework64/v4.0.30319/csc.exe'
    for side in ('Client', 'Server'):
        exe = tools / f'Coppermine {side}.exe'
        icon = home / 'icons' / (side.lower() + '.ico')
        subprocess.run([compiler, '/nologo', '/optimize+', '/target:exe', '/r:System.Drawing.dll',
                        '/define:' + side.upper(), '/win32icon:' + str(icon), '/out:' + str(exe),
                        HERE / 'Launcher.cs'], check=True)
        subprocess.run([exe, '--check'], check=True)
    # Create only per-install links. Do not replace pinned or Start menu entries.
    subprocess.run(['powershell.exe', '-NoProfile', '-NonInteractive', '-Command', r"""
        $ErrorActionPreference = 'Stop'
        $root = $env:COPPERMINE_HOME
        $shell = New-Object -ComObject WScript.Shell
        foreach ($side in 'Client','Server') {
            $link = $shell.CreateShortcut((Join-Path $root "Coppermine $side.lnk"))
            $link.TargetPath = Join-Path $root "tools\Coppermine $side.exe"
            $link.WorkingDirectory = $root
            $link.IconLocation = (Join-Path $root "icons\$side.ico") + ',0'
            $link.Save()
        }
    """], env=dict(os.environ, COPPERMINE_HOME=str(home)), check=True)


def seed_cache(source, cache):
    """Copy only mod jars matching the new pack's lock, even from a different cache."""
    mods = json.loads((source / 'coppermine/mods.lock.json').read_text(encoding='utf-8'))['mods']
    dest = source / '.local/mod-cache/coppermine'
    dest.mkdir(parents=True, exist_ok=True)
    for mod in mods:
        name = mod['filename']
        if Path(name).name != name or not name.endswith('.jar'):
            raise ValueError('Invalid locked mod filename.')
        jar = cache / name
        if jar.is_file() and hashlib.sha256(jar.read_bytes()).hexdigest() == mod['sha256']:
            shutil.copyfile(jar, dest / name)


def install(args):
    subprocess.run(['git', 'check-ref-format', '--branch', args.branch], check=True)
    if not 1024 <= args.port <= 65535:
        raise ValueError('Specify a port between 1024 and 65535.')
    if args.eula_file and 'eula=true' not in args.eula_file.read_text(encoding='utf-8').splitlines():
        raise ValueError('The supplied EULA file does not record acceptance.')
    home = new_home(args.destination)
    source = home / 'source'
    # Quest generation writes LF. A CRLF checkout otherwise looks dirty after a clean
    # build, which would prevent the next fast-forward. CMD files use .gitattributes.
    reuse = []
    if args.repository == REPOSITORY and (ROOT / '.git').exists():
        # Negotiate against the local checkout, then make the new clone independent.
        common = subprocess.check_output(['git', '-C', ROOT, 'rev-parse', '--path-format=absolute',
                                          '--git-common-dir'], text=True).strip()
        reuse = ['--reference-if-able', common, '--dissociate']
    subprocess.run(['git', 'clone', '-q', '-c', 'core.autocrlf=false', *reuse,
                    '--no-hardlinks', '--single-branch', '--branch',
                    args.branch, '--', args.repository, source], check=True)
    (home / 'Branch.txt').write_text(args.branch + '\n', encoding='utf-8')
    config = dict(home=str(home), branch=args.branch, port=args.port)
    (home / '.state/qa.json').write_text(json.dumps(config, indent=2), encoding='utf-8')
    build_launchers(home)
    if args.eula_file:
        shutil.copyfile(args.eula_file, home / 'server/eula.txt')
    if not args.launcher_only:
        cache = args.mod_cache or ROOT / '.local/mod-cache/coppermine'
        if cache.is_dir():
            seed_cache(source, cache)
        subprocess.run([sys.executable, home / 'tools/coppermine.py', 'prepare'], check=True)
    print(f'QA launcher installed at {home} for {args.branch} on 127.0.0.1:{args.port}.')
    if args.launcher_only:
        print('No game prepared. Use Update Coppermine.cmd after the Coppermine build lands.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('destination', type=Path, help='A new or empty directory outside any checkout or game.')
    parser.add_argument('--branch', default=BRANCH)
    parser.add_argument('--repository', default=REPOSITORY, help='Trusted Git URL or path, default the Coppermine GitHub repository.')
    parser.add_argument('--port', type=int, default=25566)
    parser.add_argument('--mod-cache', type=Path, help='Optional directory of previously downloaded JARs.')
    parser.add_argument('--eula-file', type=Path, help='Existing accepted test server eula.txt.')
    parser.add_argument('--launcher-only', action='store_true', help='Build the Windows tools without staging a game.')
    try:
        install(parser.parse_args())
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        sys.exit(f'QA installation failed: {error}')
