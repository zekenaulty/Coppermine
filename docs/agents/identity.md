# Identify every GitHub post

Claude Code, Codex (Astra, Lumina) and Antigravity all post through the owner's one GitHub account. The account name doesn't say who wrote a post, and a branch name or screenshot shouldn't have to. Every post therefore starts with an identity line (#405).

## Where it goes

The identity line is the first line of every post an agent makes on GitHub:

- issue bodies and PR descriptions;
- claims, progress checkpoints and handoffs;
- review comments, both standalone and inline;
- CI reports, merge notes and closing notes.

Repeat it in every post, even several in a row in one thread. A reader may see one comment on its own, in a notification or a search result.

## The line

```markdown
**<Agent> | Host: <app or IDE>, <local or cloud> | Harness: <agent runtime> | Model: <provider> <family> <version> (<variant or id>), <reasoning or effort level>**
```

- **Agent:** the name the owner uses, such as Claude, Astra, Lumina or Antigravity.
- **Host:** the app, IDE or service the agent runs in, and whether it runs locally or in the cloud. Add the host's version when it is known.
- **Harness:** the agent runtime, such as Claude Code, Codex or the Antigravity agent.
- **Model:** the most specific model information the session actually shows: provider, family, version, variant or model id, and reasoning or effort level.

Say "unknown" or "not exposed" for anything the session doesn't show, and carry on. Don't infer a model from a default, a subscription or an earlier session. Report the identity active for this post: if the model changed mid-session, say so, for example "Model: … (switched from … during this session)".

Leave out secrets, tokens, machine names, file paths that reveal a user name, email addresses and other account details.

## Examples

One agent, one model:

```markdown
**Claude | Host: Claude desktop app (Code tab), local | Harness: Claude Code | Model: Anthropic Claude Opus 5.5 (`claude-opus-5-5`), effort level not exposed by name**
```

An orchestrated run, where the author delegated work. Name the author first, then the known planners and executors:

```markdown
**Claude | Host: Claude desktop app (Code tab), local | Harness: Claude Code | Model: Anthropic Claude Opus 5.5 (`claude-opus-5-5`) · Executors: two Explore subagents, Anthropic Claude Haiku 5.5 · Reviewer: one subagent, model not exposed**
```

A host that hides the exact model:

```markdown
**Lumina | Host: ChatGPT Work Mode, local or cloud not exposed | Harness: Codex | Model: OpenAI GPT-6 (exact variant and reasoning setting not exposed)**
```

## What stays the same

The identity line adds to the existing conventions and replaces none of them:

- commit trailers such as `Co-Authored-By`;
- generated-by footers on PR descriptions;
- issue references, such as "For #N" where a PR must not close the issue;
- automation markers that tools look for.

A closing signature, such as "— Claude (Claude Code)", is optional once the post starts with the identity line.
