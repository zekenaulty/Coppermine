"""Export a brief or compile one candidate. Never admit, publish, retry or change methods."""
import argparse
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from authoring_io import ROOT, MAX_DESIGN, fingerprint, load, parse
from authoring_tasks import TASKS, task_for, validate_design
from dungeon_studio import read
from underworks import provider
from underworks.provider import write_json


def packet(args, task):
    data = dict(version=1, task=args.task, batch=args.batch, instructions=task.prompt,
                constraints="Return just the complete design object. No wrapper, credentials, commands or extra keys.",
                schema=task.schema, example=task.example, example_source=task.source,
                validation=task.checks, admission="Review candidate only. Verify independently before admission.")
    if args.blind:
        # The exercise gets the task and full schema but no prior solution.
        data["example_sha256"] = fingerprint(data.pop("example"))
        if args.task == "astra":
            prompt, context = data["instructions"].split('\n{"batch":', 1)
            batch, _, extra = context.partition("\n")
            parsed = json.loads('{"batch":' + batch)
            parsed.pop("prior")
            parsed.pop("notes")
            data["instructions"] = prompt + "\n" + json.dumps(parsed) + "\n" + extra
    if args.method == "replay" and args.saved:
        saved = load(args.saved / "brief.json", 262144)
        if any(saved.get(key) != value for key, value in data.items()):
            raise ValueError("Saved brief has different context. Review a new candidate against current inputs.")
        return saved
    if args.instructions:
        text = read(args.instructions, 6000).strip()
        if not text:
            raise ValueError("Empty author instructions")
        data["request"] = text
    if args.revise:
        prior = load(args.revise / "provenance.json")
        if (prior["task"], prior["batch"], prior["source"]) != (args.task, args.batch, task.source):
            raise ValueError("Revision belongs to a different task, batch or example")
        original = load(args.revise / "brief.json", 262144)
        if fingerprint(original) != prior["brief_sha256"]:
            raise ValueError("Changed revision brief")
        if "request" in original:
            data.setdefault("request", original["request"])
        previous = read(args.revise / "proposal.json", MAX_DESIGN)
        if text_digest(previous) != prior["proposal_sha256"]:
            raise ValueError("Previous proposal changed. Keep the original and submit edits as a new design.")
        data["revision"] = dict(previous=previous, feedback=prior.get("issues", "See new instructions"),
                                previous_provenance=fingerprint(prior))
    return data


def text_digest(text):
    return hashlib.sha256(text.encode()).hexdigest()


def proposal(args, brief, record):
    if args.method == "replay":
        if args.saved:
            previous = load(args.saved / "provenance.json")
            text = read(args.saved / "proposal.json", MAX_DESIGN)
            if (previous["status"] != "candidate" or fingerprint(previous) != args.receipt_sha256 or
                    previous["brief_sha256"] != fingerprint(brief) or
                    previous["proposal_sha256"] != text_digest(text) or
                    (previous["task"], previous["batch"], previous["source"]) !=
                    (args.task, args.batch, brief["example_source"])):
                raise ValueError("Saved candidate, task or independently reviewed receipt does not match")
            record["replay_of"] = args.receipt_sha256
            record["original_method"] = previous.get("original_method", previous["method"])
            return text
        return json.dumps(brief["example"], ensure_ascii=False)
    if args.method == "agent":
        if not args.author.strip():
            raise ValueError("Supply the actual operating agent identity or mark unknown fields explicitly")
        record["author"] = args.author.strip()
        return read(args.design, MAX_DESIGN)

    # Write intent before crossing the transport boundary. Never resume a submitted request.
    provider.require_paid(args.allow_paid)
    high = args.task in ("astra", "revision", "islands")
    limit = 9000 if args.task == "islands" else 12000 if high else provider.TOKEN_LIMIT
    message = json.dumps({k: v for k, v in brief.items() if k != "schema"}, ensure_ascii=False)
    record.update(status="submitted", requested=provider.MODELS[args.model],
                  effort="xhigh" if high else "low", max_output_tokens=limit)
    write_json(args.out / "provenance.json", record)
    reply = provider.respond(args.model, message, schema=brief["schema"], name=args.task,
                             effort=record["effort"], limit=limit, allow_paid=args.allow_paid)
    return provider.extract(reply, record)


def execute(args):
    if not __debug__:
        raise ValueError("Authoring requires Python assertions enabled")
    if any(args.out.resolve().is_relative_to(ROOT / root) for root in
           ("coppermine/src", "coppermine/content", "docs/village-studio", "docs/dungeon-studio")):
        raise ValueError("Keep authoring attempts outside shipped resources and reviewed source folders")
    if args.method == "replay" and args.blind and not args.saved:
        raise ValueError("Blind replay requires a reviewed saved attempt")
    if args.method == "replay" and bool(args.saved) != bool(args.receipt_sha256):
        raise ValueError("Saved replay needs both --saved and the reviewed --receipt-sha256")
    if args.method == "provider":
        provider.require_paid(args.allow_paid)
    task = task_for(args.task, args.batch, args.room)
    validate_design(args.task, task, task.example)
    brief = packet(args, task)
    if args.method == "brief":
        args.out.parent.mkdir(parents=True, exist_ok=True)
        with args.out.open("x", encoding="utf-8") as stream:
            json.dump(brief, stream, ensure_ascii=False, indent=2)
            stream.write("\n")
        return
    if args.from_brief and fingerprint(load(args.from_brief, 262144)) != fingerprint(brief):
        raise ValueError("Stale or changed brief. Regenerate it with the same task, instructions and revision.")
    args.out.mkdir(parents=True, exist_ok=False)
    write_json(args.out / "brief.json", brief)
    record = dict(version=1, method=args.method, task=args.task, batch=args.batch,
                  source=task.source, example_sha256=fingerprint(task.example),
                  brief_sha256=fingerprint(brief), status="pending")
    if args.revise:
        record["revises"] = brief["revision"]["previous_provenance"]
    try:
        raw = proposal(args, brief, record)
        record.update(status="validating", proposal_sha256=text_digest(raw))
        (args.out / "proposal.json").write_text(raw, encoding="utf-8", newline="")
        design = parse(raw, 32768 if args.task == "room" else MAX_DESIGN)
        validate_design(args.task, task, design)
        record["design_sha256"] = fingerprint(design)
        # Failed compilers can leave partial files. Never offer those for admission.
        with TemporaryDirectory(dir=args.out) as tmp:
            staging = Path(tmp)
            task.compile(design, staging)
            for path in staging.iterdir():
                path.rename(args.out / path.name)
        record.update(status="candidate", admission="pending")
    except (ValueError, RuntimeError, OSError, KeyError, IndexError, TypeError, AssertionError, RecursionError) as exc:
        uncertain = record["status"] == "submitted"
        record.update(status="unconfirmed" if uncertain else "rejected",
                      issues=str(exc)[:1800] or type(exc).__name__)
        raise ValueError(f"{record['status']}: {record['issues']} (see provenance.json)") from exc
    finally:
        write_json(args.out / "provenance.json", record)
    print(f"Receipt SHA-256 {fingerprint(record)}")
    print(f"Validated {args.method} candidate in {args.out}. Admission and publication pending.")


def main(argv=None):
    cli = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    methods = cli.add_subparsers(dest="method", required=True)
    for method in ("brief", "replay", "agent", "provider"):
        sub = methods.add_parser(method, allow_abbrev=False)
        sub.add_argument("task", choices=TASKS)
        sub.add_argument("--batch", type=int, choices=range(1, 9), help="Ordered Astra or revision batch")
        sub.add_argument("--room", help="Exact shipped Underworks name (default is the Bellworks draft)")
        sub.add_argument("--out", type=Path, required=True, help="New brief file or new candidate directory")
        sub.set_defaults(instructions=None, revise=None, from_brief=None, blind=False)
        if method != "provider":
            sub.add_argument("--blind", action="store_true", help="Withhold the worked example in offline exercises")
        if method == "replay":
            sub.add_argument("--saved", type=Path, help="Previously reviewed candidate directory")
            sub.add_argument("--receipt-sha256", help="Canonical provenance digest from independent review")
        else:
            sub.add_argument("--instructions", type=Path, help="Additional task or revision instructions")
            sub.add_argument("--revise", type=Path, help="Prior candidate directory with recorded proposal")
        if method in ("agent", "provider"):
            sub.add_argument("--from-brief", type=Path, help="Require an exact match with an exported brief")
        if method == "agent":
            sub.add_argument("--author", required=True, help="Operating agent, harness and known model details")
            sub.add_argument("--design", type=Path, required=True)
        if method == "provider":
            sub.add_argument("--model", choices=provider.MODELS, required=True)
            sub.add_argument("--allow-paid", action="store_true", required=True,
                             help="Confirm separate approval for one provider request")
    try:
        execute(cli.parse_args(argv))
    except (ValueError, RuntimeError, OSError, KeyError, TypeError, RecursionError) as exc:
        cli.exit(1, f"Authoring stopped: {exc}\n")


if __name__ == "__main__":
    main()
