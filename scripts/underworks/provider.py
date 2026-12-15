"""Explicit, bounded Responses API lane. No SDK retries or automatic model escalation."""
import json
import os
import urllib.error
import urllib.request
from pathlib import Path

from .contract import SCHEMA, prompt

ENDPOINT = "https://api.openai.com/v1/responses"
MODELS = {"terra": "gpt-6.1-terra", "astra": "gpt-6.3-astra"}
TOKEN_LIMIT = 3200


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def write_json(path, value):
    path.write_text(json.dumps(value, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


def respond(model, message, *, schema=SCHEMA, name="underworks_candidate"):
    key = os.environ.get("OPENAI_API_KEY")
    if not key:
        raise ValueError("Set OPENAI_API_KEY for the API lane or use the offline prompt command.")
    body = {"model": MODELS[model], "input": message, "store": False,
            "reasoning": {"effort": "low"}, "max_output_tokens": TOKEN_LIMIT,
            "text": {"format": {"type": "json_schema", "name": name,
                                "strict": True, "schema": schema}}}
    request = urllib.request.Request(ENDPOINT, json.dumps(body).encode(),
                                     {"Content-Type": "application/json", "Authorization": "Bearer " + key})
    try:
        with urllib.request.build_opener(NoRedirect).open(request, timeout=150) as result:
            return json.load(result)
    except urllib.error.HTTPError as e:
        # Provider messages can echo credential fragments or user material.
        try:
            detail = json.loads(e.read()).get("error", {})
            code = str(detail.get("code") or detail.get("type"))
            code = code if code.replace("_", "").isalnum() and len(code) < 64 else "unknown"
        except (ValueError, AttributeError):
            code = "unknown"
        raise RuntimeError(f"API HTTP {e.code} ({code}). No retry.") from None
    except (OSError, ValueError) as e:
        raise RuntimeError(f"{type(e).__name__}: request outcome uncertain. No automatic retry.") from None


def generate(brief, model, repairs, folder: Path, check, call=respond, previous=None):
    """Store each response before validation. Never retry ambiguous network effects."""
    if repairs not in (0, 1):
        raise ValueError("At most one correction per authoring run")
    initial = message = prompt(brief, previous)
    folder.mkdir(parents=True, exist_ok=False)
    (folder / "brief.txt").write_text(brief, encoding="utf-8")
    if previous is not None:
        write_json(folder / "previous.json", previous)
    for attempt in range(1, repairs+2):
        receipt = folder / f"attempt-{attempt}.json"
        info = {"requested": MODELS[model], "status": "submitted", "max_output_tokens": TOKEN_LIMIT}
        write_json(receipt, info)
        result = call(model, message)
        info.update(model=result.get("model"), response_id=result.get("id"), usage=result.get("usage"),
                    status=result.get("status"))
        write_json(receipt, info)
        if result.get("status") != "completed":
            raise RuntimeError(f"Provider status {result.get('status')}. No retry.")
        texts = [part["text"] for item in result["output"] if item.get("type") == "message"
                 for part in item["content"] if part["type"] == "output_text"]
        if len(texts) != 1:
            raise RuntimeError("No single structured candidate. Check for a refusal.")
        raw = texts[0]
        (folder / f"proposal-{attempt}.json").write_text(raw, encoding="utf-8")
        try:
            design = json.loads(raw)
            compiled = check(design)
        except ValueError as error:
            info.update(validation="rejected", issues=str(error)[:1800])
            write_json(receipt, info)
            if attempt > repairs:
                raise
            message = (initial + "\nRepair your candidate. Return the complete JSON. Preserve all valid choices."
                       + "\nRejected candidate:\n" + raw + "\nHost checks:\n" + info["issues"])
        else:
            info["validation"] = "passed"
            write_json(receipt, info)
            return design, compiled
