"""Explicit, bounded Responses API lane. No SDK retries or automatic model escalation."""
import json
import os
import urllib.error
import urllib.request
from pathlib import Path

from authoring_io import parse
from .contract import SCHEMA, prompt

ENDPOINT = "https://api.openai.com/v1/responses"
MODELS = {"terra": "gpt-6.1-terra", "astra": "gpt-6.3-astra"}
TOKEN_LIMIT = 3200


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def write_json(path, value):
    path.write_text(json.dumps(value, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


def require_paid(allow_paid):
    if allow_paid is not True or os.environ.get("COPPERMINE_OFFLINE", "0") != "0":
        raise ValueError("Provider access disabled. Requires separate spending approval, --allow-paid and offline mode off.")

    if not os.environ.get("OPENAI_API_KEY", "").strip():
        raise ValueError("Missing provider credentials. No request made.")


def extract(reply, record):
    """Keep the transport outcome distinct from acceptance of the returned data."""
    if not isinstance(reply, dict):
        raise RuntimeError("Unexpected provider response. No retry.")
    record.update(model=reply.get("model"), response_id=reply.get("id"), usage=reply.get("usage"),
                  provider_status=reply.get("status"))
    if reply.get("status") != "completed" or reply.get("model") != record["requested"]:
        raise RuntimeError("Incomplete response or different provider model. No retry.")
    output = reply.get("output")
    if not isinstance(output, list) or any(not isinstance(item, dict) for item in output):
        raise RuntimeError("Malformed provider output. No retry.")
    messages = [item.get("content") for item in output if item.get("type") == "message"]
    if (len(messages) != 1 or not isinstance(messages[0], list) or len(messages[0]) != 1
            or not isinstance(messages[0][0], dict) or messages[0][0].get("type") != "output_text"
            or not isinstance(messages[0][0].get("text"), str)):
        raise RuntimeError("No single structured candidate. Check for a refusal. No retry.")
    return messages[0][0]["text"]


def respond(model, message, *, schema=SCHEMA, name="underworks_candidate", allow_paid=False,
            effort="low", limit=TOKEN_LIMIT):
    require_paid(allow_paid)
    key = os.environ["OPENAI_API_KEY"].strip()
    body = {"model": MODELS[model], "input": message, "store": False,
            "reasoning": {"effort": effort}, "max_output_tokens": limit,
            "text": {"format": {"type": "json_schema", "name": name,
                                "strict": True, "schema": schema}}}
    request = urllib.request.Request(ENDPOINT, json.dumps(body).encode(),
                                     {"Content-Type": "application/json", "Authorization": "Bearer " + key})
    try:
        with urllib.request.build_opener(NoRedirect).open(request, timeout=1300 if effort == "xhigh" else 150) as result:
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


def generate(brief, model, repairs, folder: Path, check, call=None, previous=None, *, allow_paid=False):
    """Store each response before validation. Never retry ambiguous network effects."""
    if repairs not in (0, 1):
        raise ValueError("At most one correction per authoring run")
    if call is None:
        require_paid(allow_paid)
        call = lambda model, message: respond(model, message, allow_paid=allow_paid)
    initial = message = prompt(brief, previous)
    folder.mkdir(parents=True, exist_ok=False)
    (folder / "brief.txt").write_text(brief, encoding="utf-8")
    if previous is not None:
        write_json(folder / "previous.json", previous)
    for attempt in range(1, repairs+2):
        receipt = folder / f"attempt-{attempt}.json"
        info = {"method": "provider", "requested": MODELS[model], "status": "submitted", "max_output_tokens": TOKEN_LIMIT}
        write_json(receipt, info)
        try:
            raw = extract(call(model, message), info)
        except RuntimeError:
            info["status"] = "unconfirmed"
            write_json(receipt, info)
            raise
        info["status"] = "completed"
        write_json(receipt, info)
        (folder / f"proposal-{attempt}.json").write_text(raw, encoding="utf-8")
        try:
            design = parse(raw, 32768)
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
