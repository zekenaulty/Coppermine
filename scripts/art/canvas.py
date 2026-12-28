"""Copper & Canvas (#504): durable image jobs, a spend ledger and finishes for a private art library.

A job is one image request: a prompt, its parameters and zero or more labelled input images. Its folder is named by
the hash of all of that, so the same job is never paid for twice. A saved response is finished offline as often as
needed: a finish (quilting a seamless face, cutting a sheet) can change without a new request.

The library is private and lives outside Git:
    blobs/<sha256>.png          every input image, stored once
    jobs/<hash>/request.json    prompt, parameters and the labelled images
    jobs/<hash>/pending         held until the response and accounting are both complete
    jobs/<hash>/raw.png         the response
    jobs/<hash>/receipt.json    HTTP status, request ID, token usage and the response's SHA-256
    ledger.jsonl                paid requests with estimated costs, plus refusals marked separately
    masters/<ns>/<path>.png     the largest finished master of each texture, with a .json record

Costs are estimates from the token counts in each receipt and the published per-token rates below. Check the
provider's own usage page for the real figure. Keys are read from OPENAI_API_KEY only and never written anywhere.
"""
import base64
import hashlib
import io
import json
import os
import threading
import time
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np
from PIL import Image

from art import approved_items, tiling

# US dollars per token, from the provider's published image-model prices (December 2026).
RATES = {"image_input": 8e-6, "text_input": 5e-6, "output": 30e-6}
MODEL = "gpt-image-2.6-sunburst"
LIBRARY = Path(os.environ.get("COPPER_CANVAS", r"D:\Copperline Assets\Copper-and-Canvas"))


def digest(data):
    return hashlib.sha256(data).hexdigest()


def encode(value):
    return json.dumps(value, indent=2, sort_keys=True, ensure_ascii=False).encode("utf-8")


def png(image):
    out = io.BytesIO()
    image.save(out, "PNG", optimize=True)
    return out.getvalue()


def cost(usage):
    """Estimated US dollars for one response's usage block."""
    if not usage:
        return 0.0
    details = usage.get("input_tokens_details") or {}
    image_in = details.get("image_tokens", 0)
    text_in = details.get("text_tokens", usage.get("input_tokens", 0) - image_in)
    return image_in * RATES["image_input"] + text_in * RATES["text_input"] + usage.get("output_tokens", 0) * RATES["output"]


@dataclass
class Job:
    """One request. images: (label, png bytes) pairs, sent in order as Image 1, Image 2 and so on."""
    prompt: str
    quality: str = "high"
    size: str = "1024x1024"
    images: list = field(default_factory=list)
    model: str = MODEL
    tags: dict = field(default_factory=dict)
    background: str = ""  # "transparent" asks for a painting with its own alpha (cut-out sprites)

    def params(self):
        params = {"model": self.model, "prompt": self.prompt, "quality": self.quality, "size": self.size, "n": 1}
        if self.background:  # only when set, so every earlier job keeps its name
            params["background"] = self.background
        return params

    def record(self):
        return {"params": self.params(), "images": [{"label": label, "sha256": digest(data)}
                                                     for label, data in self.images], "tags": self.tags}

    def name(self):
        # Tags describe the job for people; they do not change what is asked for, so they are not hashed.
        record = self.record()
        record.pop("tags")
        return digest(encode(record))


def request(job, key, timeout=(120, 420)):  # a long connect/write limit: several uploads may share the line
    """One request with no retries, redirects or alternate hosts. Returns the PNG bytes and a receipt."""
    import requests

    headers = {"Authorization": "Bearer " + key}
    if job.images:
        files = [("image[]", (f"image-{index + 1}.png", data, "image/png"))
                 for index, (_, data) in enumerate(job.images)]
        call = dict(data=job.params(), files=files)
        endpoint = "edits"
    else:
        call = dict(json=job.params())
        endpoint = "generations"
    started = time.monotonic()
    try:
        response = requests.post("https://api.openai.com/v1/images/" + endpoint, headers=headers, timeout=timeout,
                                 allow_redirects=False, **call)
    except requests.RequestException as exc:
        # Network exceptions and error bodies may echo headers, submitted content or account details.
        raise RuntimeError(f"Image request interrupted ({type(exc).__name__} after "
                           f"{time.monotonic() - started:.0f}s), outcome unknown") from None
    receipt = {"http_status": response.status_code, "request_id": response.headers.get("x-request-id"),
               "seconds": round(time.monotonic() - started, 1), "endpoint": endpoint}
    if 400 <= response.status_code < 500:
        raise RefusedError(receipt)
    if response.status_code != 200:
        raise RuntimeError(f"Image API returned HTTP {response.status_code}, outcome unknown")
    body = response.json()
    receipt["usage"] = body.get("usage")
    return base64.b64decode(body["data"][0]["b64_json"], validate=True), receipt


class RefusedError(RuntimeError):
    """A rejected request. Keep only receipt metadata and stop for review."""
    def __init__(self, receipt):
        super().__init__(f"Image API refused the request (HTTP {receipt['http_status']}). Review before continuing.")
        self.receipt = {k: receipt[k] for k in ("http_status", "request_id", "seconds", "endpoint") if k in receipt}


_LEDGER = threading.Lock()  # paint may run requests side by side; ledger lines are written one at a time


def require_editable(library, resource):
    """Ordinary painting jobs cannot rebuild an approved multi-edition item."""
    # A missing or restored legacy sidecar must never authorize a replacement purchase.
    # The entire first-party set changes together. Older, all-legacy libraries still work.
    keys = approved_items.RESOURCES if resource in approved_items.RESOURCES else (resource,)
    for key in keys:
        path = library.master_path(key).with_suffix(".json")
        if path.is_file() and approved_items.is_native(json.loads(path.read_text(encoding="utf-8"))):
            raise ValueError(f"{resource} is an approved item. Update its four cutouts in an artwork review.")


def reference_painting(library, resource):
    """Read one illustration for an anchor or earlier-art comparison, never a sheet of editions."""
    path = library.master_path(resource)
    sidecar = path.with_suffix(".json")
    if sidecar.is_file():
        record = json.loads(sidecar.read_text(encoding="utf-8"))
        if approved_items.is_native(record):
            data = approved_items.read(resource, path.read_bytes(), record, max(approved_items.SIZES))
            return Image.open(io.BytesIO(data))
    if resource in approved_items.RESOURCES:
        require_editable(library, resource)  # a missing or reverted marker in an otherwise native library
    return Image.open(path)


class Library:
    def __init__(self, root=LIBRARY):
        self.root = Path(root)

    def folder(self, job):
        return self.root / "jobs" / job.name()

    def raw(self, job):
        return self.raw_by_name(job.name())

    def raw_by_name(self, name):
        """Read a response by job digest, applying the same checks when replaying a recorded repair."""
        if len(name) != 64 or any(c not in "0123456789abcdef" for c in name):
            raise ValueError("Invalid saved job digest")
        folder = self.root / "jobs" / name
        # A writer could still be between raw.png and the receipt or ledger. Keep all of it for reconciliation.
        def check_pending():
            if (folder / "pending").exists() or (folder / "raw.png.partial").exists():
                raise RuntimeError(f"An earlier request for {folder.name[:12]} has an unknown outcome. Check usage "
                                   "first, then reconcile the pending marker.")
        check_pending()
        data = self._saved(folder)
        check_pending()
        return data

    @staticmethod
    def _saved(folder):
        path, receipt = folder / "raw.png", folder / "receipt.json"
        data = path.read_bytes() if path.is_file() else None
        if receipt.is_file():
            record = json.loads(receipt.read_text(encoding="utf-8"))
            if data is None or record.get("sha256") != digest(data):
                raise RuntimeError(f"Missing or mismatched image for receipt {folder.name[:12]}. Restore the saved job.")
        return data

    def _paid_rows(self):
        path = self.root / "ledger.jsonl"
        if not path.is_file():
            return []
        with _LEDGER:
            rows = [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]

        def refused(row):
            # Earlier libraries kept the refusal marker in tags only.
            old = str((row.get("tags") or {}).get("outcome", "")).startswith("refused (attempt ")
            return row["usd"] == 0 and (row.get("outcome") == "refused" or old)

        return [row for row in rows if not refused(row)]

    def spent(self):
        """Estimated dollars and the number of paid requests in this library's ledger."""
        rows = self._paid_rows()
        return sum(row["usd"] for row in rows), len(rows)

    def paint(self, job, key=None, *, allow=True):
        """The saved response, or one new paid request when allow is true. Returns (png bytes, paid)."""
        folder = self.folder(job)
        saved = self.raw(job)
        if saved is not None:
            return saved, False
        if not allow:
            raise RuntimeError(f"Not painted yet and no request allowed: {folder.name[:12]}")
        if any(row.get("job") == folder.name for row in self._paid_rows()):
            raise RuntimeError(f"Job {folder.name[:12]} was already paid for. Restore the saved response.")
        key = key or os.environ.get("OPENAI_API_KEY", "").strip()
        if not key:
            raise RuntimeError("Set OPENAI_API_KEY in the environment for a paid request.")
        folder.mkdir(parents=True, exist_ok=True)
        blobs = self.root / "blobs"
        blobs.mkdir(parents=True, exist_ok=True)
        for _, data in job.images:
            blob = blobs / f"{digest(data)}.png"
            if not blob.exists():
                blob.write_bytes(data)
        pending = folder / "pending"
        try:
            with pending.open("x", encoding="utf-8") as marker:
                marker.write(time.strftime("%Y-%m-%dT%H:%M:%S"))
        except FileExistsError:
            raise RuntimeError(f"An earlier request for {folder.name[:12]} has an unknown outcome. Check usage first, "
                               "then reconcile the pending marker.") from None
        # A concurrent worker may have finished after our first lookup.
        saved = self._saved(folder)
        if saved is not None:
            pending.unlink()
            return saved, False
        (folder / "request.json").write_bytes(encode(job.record()))
        try:
            data, receipt = request(job, key)
        except RefusedError as exc:
            number = 1
            while (folder / f"refused-{number}.json").exists():
                number += 1
            (folder / f"refused-{number}.json").write_bytes(encode(exc.receipt))
            (folder / "refused.json").write_bytes(encode(exc.receipt))
            row = {"time": time.strftime("%Y-%m-%dT%H:%M:%S"), "job": folder.name, "model": job.model,
                   "quality": job.quality, "size": job.size, "images": len(job.images), "usage": None, "usd": 0.0,
                   "outcome": "refused", "http_status": exc.receipt["http_status"], "tags": job.tags}
            with _LEDGER, (self.root / "ledger.jsonl").open("a", encoding="utf-8") as ledger:
                ledger.write(json.dumps(row, sort_keys=True) + "\n")
            pending.unlink()
            raise
        receipt["sha256"] = digest(data)
        receipt["attempts"] = 1
        # Never let a concurrent reader see a partial PNG.
        temporary = folder / "raw.png.partial"
        with temporary.open("xb") as output:
            output.write(data)
        temporary.replace(folder / "raw.png")
        (folder / "receipt.json").write_bytes(encode(receipt))
        row = {"time": time.strftime("%Y-%m-%dT%H:%M:%S"), "job": folder.name, "model": job.model,
               "quality": job.quality, "size": job.size, "images": len(job.images), "usage": receipt.get("usage"),
               "usd": round(cost(receipt.get("usage")), 5), "tags": job.tags}
        with _LEDGER, (self.root / "ledger.jsonl").open("a", encoding="utf-8") as ledger:
            ledger.write(json.dumps(row, sort_keys=True) + "\n")
        pending.unlink()
        return data, True

    def master_path(self, resource):
        namespace, path = resource.split(":", 1)
        return self.root / "masters" / namespace / f"{path}.png"

    @staticmethod
    def history_name(history, stem, suffix=""):
        """A history name no earlier entry has: saves within one second get -2, -3 and so on."""
        base = f"{stem}-{time.strftime('%Y%m%d-%H%M%S')}"
        name, n = base + suffix, 1
        while any((history / f"{name}{ext}").exists() for ext in (".png", ".json", ".txt")):
            n += 1
            name = f"{base}-{n}{suffix}"
        return name

    def reject(self, resource, reason):
        """Move a rejected master out of masters/ into history/ with a -rejected note, so no edition ships it.
        Returns whether there was a master to move."""
        require_editable(self, resource)
        target = self.master_path(resource)
        if not target.exists():
            return False
        history = self.root / "history" / target.relative_to(self.root / "masters").parent
        history.mkdir(parents=True, exist_ok=True)
        name = self.history_name(history, target.stem, "-rejected")
        target.replace(history / f"{name}.png")
        if target.with_suffix(".json").exists():
            target.with_suffix(".json").replace(history / f"{name}.json")
        (history / f"{name}.txt").write_text(f"Rejected: {reason}\n", encoding="utf-8")
        return True

    def save_master(self, resource, image, record):
        require_editable(self, resource)
        target = self.master_path(resource)
        target.parent.mkdir(parents=True, exist_ok=True)
        data = png(image)
        record = dict(record, resource=resource, size=list(image.size), sha256=digest(data),
                      saved=time.strftime("%Y-%m-%dT%H:%M:%S"))
        previous = target.with_suffix(".json")
        if target.exists() and target.read_bytes() == data:
            previous.write_bytes(encode(record))  # the same painting again: only its record changes, nothing to file
            return target
        if target.exists():
            # Keep every earlier master beside the new one; nothing approved is ever overwritten silently.
            history = self.root / "history" / target.relative_to(self.root / "masters").parent
            history.mkdir(parents=True, exist_ok=True)
            name = self.history_name(history, target.stem)
            target.replace(history / f"{name}.png")
            if previous.exists():
                previous.replace(history / f"{name}.json")
        target.write_bytes(data)
        previous.write_bytes(encode(record))
        return target


def trim_gutter(image, limit=0.6, black=0.35, flat=0.15, deepest=12 / 640):
    """IMAGE without the sliver of a sheet's dark gutter its crop caught at any edge (#504: glowstone's 4-7 px of 640
    drew a dark grid over every wall). An edge run counts when its lines are dark (mean under LIMIT of the median
    luminance) and flat (spread under FLAT of it), its darkest line near-black (under BLACK of it) and it lies within
    DEEPEST of the size: a designed border is a texel or more wide, or textured, and is kept. The crop is resized back to the image's size. Returns (image, cut)."""
    a = np.asarray(image.convert("RGB"), dtype=np.float64) @ np.array([0.299, 0.587, 0.114])
    med = float(np.median(a))
    reach = max(1, int(round(deepest * image.width)))

    def depth(lines):
        means, spread = lines[:2 * reach].mean(axis=1), lines[:2 * reach].std(axis=1)
        gutterish = (means < limit * med) & (spread < flat * med)  # the gutter is flat; bark or a bevel is not
        dark = np.nonzero(gutterish[:reach])[0]
        if not len(dark) or means[:dark[-1] + 1].min() >= black * med:
            return 0
        if gutterish[dark[-1] + 1:2 * reach].mean() > 0.5:
            return 0  # the flat dark run goes on past the sliver: a designed border, kept
        return int(dark[-1]) + 1
    cut = (depth(a.T), depth(a), depth(a.T[::-1]), depth(a[::-1]))
    if not any(cut):
        return image, cut
    left, top, right, bottom = cut
    cropped = image.crop((left, top, image.width - right, image.height - bottom))
    return cropped.resize(image.size, Image.LANCZOS), cut


QUILT_LEAST = 9  # the narrowest band tiling._cyclic_cut can cut (its feather's margin each side); a tile under
# twice this (a 16x edition's walnut) is too small to quilt and is used as it is


def seamless(image, band=0.125):
    """Make one non-repeating painting tile in both directions by quilting it against itself.

    The right band is laid over the left and the two are joined along the cyclic path where they agree best, then
    the same down the image. The result is smaller by one band on each axis and wraps exactly; a broad periodic
    smoothing removes any remaining difference in tone across the wrap.
    """
    rgb = np.asarray(image.convert("RGB"), dtype=np.float64)
    size = rgb.shape[0]
    width = min(max(16, int(round(size * band))), min(rgb.shape[:2]) // 2)  # a tile under 32 (a small edition's)
    if width < QUILT_LEAST:
        return image.convert("RGB")
    x, _ = tiling._quilt_axis(rgb, rgb.shape[1] - width, 0, width)
    y, _ = tiling._quilt_axis(np.transpose(x, (1, 0, 2)), x.shape[0] - width, 0, width)
    result = Image.fromarray(np.clip(np.transpose(y, (1, 0, 2)) + .5, 0, 255).astype(np.uint8))
    return tiling.make_periodic(result)


def seamless_x(image, band=0.125):
    """Make a painting repeat left to right only, for a side face whose top and bottom differ (grass over dirt):
    quilted against itself across its vertical edges like seamless(), then stretched back to its own width."""
    rgb = np.asarray(image.convert("RGB"), dtype=np.float64)
    width = min(max(16, int(round(rgb.shape[1] * band))), rgb.shape[1] // 2)  # a tile under 32 wide quilts in half
    if width < QUILT_LEAST:
        return image.convert("RGB")
    joined, _ = tiling._quilt_axis(rgb, rgb.shape[1] - width, 0, width)
    return resize_wrap_x(Image.fromarray(np.clip(joined + .5, 0, 255).astype(np.uint8)), image.width, image.height)


def resize_wrap_x(image, width, height):
    """Resample an image that repeats left to right with its own neighbours on both sides; top and bottom clamp."""
    rgb = np.asarray(image.convert("RGB"))
    wide = Image.fromarray(np.concatenate([rgb, rgb, rgb], axis=1))
    return wide.resize((width * 3, height), Image.LANCZOS).crop((width, 0, width * 2, height))


def shrink(image, size, *, wrap):
    """Resize a master to an edition. Repeating faces resample across their wrap; others clamp at the edge. wrap "x"
    repeats left to right only."""
    if image.size == (size, size):
        return image.copy()
    if wrap == "x":
        return resize_wrap_x(image, size, size)
    if wrap:
        return tiling.wrap_resize(image.convert("RGB"), size)
    return image.resize((size, size), Image.LANCZOS, reducing_gap=3.0)
