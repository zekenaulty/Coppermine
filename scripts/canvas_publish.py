"""Publish Copper & Canvas packs from a read-only build job to GitHub Releases (#668).

Only the trusted workflow checkout runs here. Read the isolated artifact directory as
data, never extract it or run its contents. Dry runs require no GitHub credentials.
"""
import argparse
import hashlib
import http.client
import json
import os
from pathlib import Path
import re
import stat
import tempfile
import zipfile

REPO = "zekenaulty/Coppermine"
MAX_ASSET = 2 ** 31
NOTICE_FILES = {"licenses/FONTS.md", "licenses/NotoSerif-LICENSE.txt", "licenses/ZillaSlab-OFL.txt"}


# Keep this in the trusted control checkout. The publisher runs with python -I,
# and a recipe is free to point at a pipeline older than these approvals.
APPROVAL_FILE = Path(__file__).with_name("canvas_approved.json")
APPROVAL_SHA256 = "97041d347d6ddad62e922cbc6eb722f636f770d9c3edc6732b6679ac75f26e30"


def approvals(spec):
    """Only existing historical test definitions predate the cumulative floor."""
    if spec["channel"] == "test" and spec["version"] in {
            "0028", "0029", "0030", "0031", "0032", "0033", "0034"}:
        return None
    raw = APPROVAL_FILE.read_bytes()
    if hashlib.sha256(raw).hexdigest() != APPROVAL_SHA256:
        raise ValueError("Changed Canvas inclusion ledger. Review supersessions and withdrawals before repinning.")
    ledger = json.loads(raw)
    if (spec["channel"], spec["version"]) != ("test", "0035"):
        ledger["members"].update(ledger["omni"])
    return ledger


def check_approved_members(spec, size, entries):
    ledger = approvals(spec)
    if ledger is None:
        return None
    included, inherited = [], []
    for name, tiers in ledger["members"].items():
        if str(size) not in tiers:
            raise ValueError(f"No approved inclusion policy for {name} at {size}x")
        expected = tiers[str(size)]
        if name + ".mcmeta" in entries and name + ".mcmeta" not in ledger["members"]:
            raise ValueError(f"Unexpected static metadata for {name} at {size}x")
        if expected is None:
            if name in entries:
                raise ValueError(f"Expected provider inheritance for {name} at {size}x")
            inherited.append(name)
        elif entries.get(name) != expected:
            raise ValueError(f"Missing or changed approved member {name} at {size}x")
        else:
            included.append(name)
    return dict(ledger=APPROVAL_SHA256, included=included, inherited=inherited)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def vanilla_font(entries, size):
    """The pinned 16x producer omits both derived sheets and the provider override."""
    return size == 16 and not any(
        name in NOTICE_FILES or (name.startswith("assets/") and "/font/" in name.lower())
        for name in entries
    )


def check_zip(path, hashes, *, size=None):
    """Match the published content to the build report without writing any member."""
    with zipfile.ZipFile(path) as archive:
        required = {"pack.mcmeta"}
        if not vanilla_font(hashes, size):
            required.update(NOTICE_FILES)
        if not required.issubset(hashes):
            raise ValueError("Missing pack metadata or font notices")
        if len(archive.infolist()) != len(hashes) or set(archive.namelist()) != set(hashes):
            raise ValueError("Duplicate or mismatched ZIP entries")
        if sum(entry.file_size for entry in archive.infolist()) > 8 * 1024**3:
            raise ValueError("Excessive uncompressed size")
        for name in required:
            if not 0 < archive.getinfo(name).file_size < 1_000_000 or not archive.read(name).strip():
                raise ValueError(f"Missing or oversized notice or metadata {name}")
        if json.loads(archive.read("pack.mcmeta"))["pack"]["pack_format"] != 34:
            raise ValueError("Unexpected pack format")
        for namespace in ("minecraft", "coppermine", "create"):
            if not any(n.startswith(f"assets/{namespace}/textures/") and n.endswith(".png") for n in hashes):
                raise ValueError(f"Missing {namespace} textures")
        for entry in archive.infolist():
            name = entry.filename
            if (not (name.startswith(("assets/", "licenses/")) or name in ("pack.mcmeta", "cutouts.json"))
                    or entry.orig_filename != name or "\\" in name or ":" in name
                    or any(part in ("", ".", "..") for part in name.split("/"))
                    or stat.S_ISLNK(entry.external_attr >> 16)
                    or not name.endswith((".mcmeta", ".json", ".png", ".md", ".txt", ".vsh", ".fsh"))):
                raise ValueError("Unexpected path in resource pack")
            with archive.open(entry) as stream:
                if hashlib.file_digest(stream, "sha256").hexdigest() != hashes[name]:
                    raise ValueError("Pack contents differ from build report")


def prepare(manifest, assets, tag, commit, staging):
    """Return the exact upload set. No artifact-supplied strings become upload paths."""
    manifest_bytes = manifest.read_bytes()
    spec = json.loads(manifest_bytes)
    channel, version, editions = spec["channel"], spec["version"], spec["editions"]
    if (spec["definition_commit"] != commit or channel not in ("test", "release") or not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9.-]{0,63}", version)
            or tag != f"copper-canvas/{channel}/{version}" or not re.fullmatch("[0-9a-f]{40}", commit)):
        raise ValueError("Invalid release identity")
    if not editions or any(type(n) is not int or n <= 0 for n in editions) or len(set(editions)) != len(editions):
        raise ValueError("Invalid release editions")

    names = {size: f"Copper-and-Canvas-{size}x-{version}.zip" for size in editions}
    paths = {p.name: p for p in assets.iterdir()}
    if (assets.is_symlink() or set(paths) != {"build-report.json", *names.values()}
            or any(p.is_symlink() or not p.is_file() or not 0 < p.stat().st_size < MAX_ASSET for p in paths.values())
            or paths["build-report.json"].stat().st_size > 64 * 1024**2):
        raise ValueError("Missing, unexpected or oversized build output")

    report = json.loads(paths["build-report.json"].read_bytes())
    fields = ("version", "channel", "pipeline", "artwork", "snapshot_id", "lock_sha256", "minecraft", "neoforge")
    if report["schema"] != 1 or any(report[key] != spec[key] for key in fields):
        raise ValueError("Build report does not match the release manifest")
    rows = report["editions"]
    if len(rows) != len(names) or {row["size"] for row in rows} != names.keys():
        raise ValueError("Incomplete or duplicate editions")
    hashes = {name: digest(path) for name, path in paths.items()}
    for row in rows:
        name = names[row["size"]]
        if row["filename"] != name or row["sha256"] != hashes[name] or row["bytes"] != paths[name].stat().st_size:
            raise ValueError("Edition identity, digest or size mismatch")
        check_zip(paths[name], row["entries"], size=row["size"])
        check_approved_members(spec, row["size"], row["entries"])

    paths["manifest.json"] = staging / "manifest.json"
    paths["manifest.json"].write_bytes(manifest_bytes)
    hashes["manifest.json"] = digest(paths["manifest.json"])
    sums = paths["SHA256SUMS"] = staging / "SHA256SUMS"
    sums.write_text("".join(f"{sha}  {name}\n" for name, sha in sorted(hashes.items())), encoding="ascii")
    hashes["SHA256SUMS"] = digest(sums)
    return paths, hashes


class GitHub:
    """Send credentials only to fixed GitHub hosts. Never follow upload redirects."""
    def __init__(self):
        if os.environ["GITHUB_REPOSITORY"].lower() != REPO.lower():
            raise ValueError("Publication is restricted to the upstream repository")
        self.token = os.environ["GH_TOKEN"]

    def request(self, method, endpoint, payload=None, file=None):
        host = "uploads.github.com" if file else "api.github.com"
        headers = {"Authorization": f"Bearer {self.token}", "User-Agent": "Coppermine-canvas",
                   "Accept": "application/vnd.github+json"}
        conn = http.client.HTTPSConnection(host, timeout=600)
        url = f"/repos/{REPO}/{endpoint}"
        try:
            if file:
                headers["Content-Type"] = "application/zip" if file.suffix == ".zip" else "application/octet-stream"
                headers["Content-Length"] = str(file.stat().st_size)
                with file.open("rb") as data:
                    conn.request(method, url, data, headers)
            else:
                headers["Content-Type"] = "application/json"
                conn.request(method, url, json.dumps(payload).encode() if payload else None, headers)
            response = conn.getresponse()
            if response.status not in (200, 201):
                raise RuntimeError(f"GitHub {method} {endpoint} failed (HTTP {response.status})")
            return json.load(response)
        finally:
            conn.close()

    def check_tag(self, tag, commit):
        obj = self.request("GET", f"git/ref/tags/{tag}")["object"]
        if obj["type"] == "tag":
            obj = self.request("GET", f"git/tags/{obj['sha']}")["object"]
        if obj["type"] != "commit" or obj["sha"] != commit:
            raise ValueError("Tag no longer identifies the reviewed commit")

    def lookup(self, tag):
        # The by-tag endpoint only returns published releases. Include our unfinished drafts.
        matches, page = [], 1
        while True:
            releases = self.request("GET", f"releases?per_page=100&page={page}")
            matches.extend(r for r in releases if r["tag_name"] == tag)
            if len(releases) < 100:
                break
            page += 1
        if len(matches) > 1:
            raise ValueError("Multiple releases use this tag")
        return matches[0] if matches else None


def missing_assets(release, fields, hashes):
    if any(release[key] != fields[key] for key in ("tag_name", "name", "body", "prerelease")):
        raise ValueError("Conflicting release metadata. Preserve existing release.")
    missing = set(hashes)
    for asset in release["assets"]:
        name = asset["name"]
        if (name not in missing or asset["state"] != "uploaded"
                or asset.get("digest") != f"sha256:{hashes[name]}"):
            raise ValueError("Conflicting or unverified asset. Preserve existing downloads.")
        missing.remove(name)
    if missing and not release["draft"]:
        raise ValueError("Published release incomplete. Refusing to change it.")
    return missing


def publish(api, tag, commit, paths, hashes):
    api.check_tag(tag, commit)
    _, channel, version = tag.split("/")
    fields = {
        "tag_name": tag, "name": f"Copper & Canvas {channel} {version}",
        "target_commitish": commit, "prerelease": channel == "test", "make_latest": "false",
        "body": ("Download the Copper-and-Canvas ZIP for your preferred resolution. "
                 "GitHub’s generated source archives are not playable packs. "
                 f"Verify downloads against SHA256SUMS.\n\nBuild definition `{commit}`"
                 f"\n\nSHA256SUMS digest `{hashes['SHA256SUMS']}`"),
    }
    release = api.lookup(tag)
    if release is None:
        release = api.request("POST", "releases", {**fields, "draft": True})
    endpoint = f"releases/{release['id']}"
    missing = missing_assets(release, fields, hashes)
    if release["draft"]:
        for name in sorted(missing):
            api.request("POST", f"{endpoint}/assets?name={name}", file=paths[name])
        refreshed = api.request("GET", endpoint)
        if missing_assets(refreshed, fields, hashes) or not refreshed["draft"]:
            raise ValueError("Draft changed during staging")
        api.check_tag(tag, commit)
        release = api.request("PATCH", endpoint, {"draft": False, "make_latest": "false"})
        missing_assets(release, fields, hashes)
        if release["draft"]:
            raise ValueError("Release remained a draft")
    print(f"Verified https://github.com/{REPO}/releases/tag/{tag}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--assets", type=Path, required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as temp:
        paths, hashes = prepare(args.manifest, args.assets, args.tag, args.commit, Path(temp))
        print(paths["SHA256SUMS"].read_text(), end="")
        if not args.dry_run:
            publish(GitHub(), args.tag, args.commit, paths, hashes)


if __name__ == "__main__":
    main()
