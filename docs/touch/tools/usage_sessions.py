#!/usr/bin/env python3
"""Reconcile Claude Code session logs with docs/touch/usage.csv.

Reads the session logs (~/.claude/projects/<project>/*.jsonl, plus <session>/subagents/*.jsonl),
counts each assistant message once (by request id) and prices its token usage at API rates.
Read-only: it never changes the logs or the CSV. See docs/touch/USAGE_RECONCILIATION.md.

Run with the journal venv, isolated mode:
    ~/.venvs/journal/bin/python -I docs/touch/tools/usage_sessions.py <command> [PROJECT_GLOB ...]

Commands
    sessions   one block per session: times, title, slash commands, first prompts, tokens per model
    costs      per session: total cost (main thread and subagents); for each /journal call, the pasted
               /cost figure next to the cost computed up to that moment; and the cost after the last /journal

PROJECT_GLOB matches folder names under ~/.claude/projects (default: *vassal* *touch-spike*).

Prices (USD per million tokens, from the claude-api reference, cached 2026-12-10): input, output, cache read.
A model that is not in PRICES counts as $0 in the totals; unpriced() names such models, so the output can say so.
Cache writes are priced at 1.25x input (5 min) and 2x input (1 h): standard multipliers, not verified.
Computed costs run about 5% below the /cost figures Claude Code shows (some background calls are not logged).
"""
import collections
import datetime as dt
import glob
import json
import os
import re
import sys

ROOT = os.path.expanduser("~/.claude/projects")
PRICES = {
	"claude-opus-5-6": (4.00, 20.00, 0.20),
	"claude-sonnet-5-6": (2.00, 10.00, 0.10),
	"claude-opus-5-5": (4.00, 20.00, 0.20),
	"claude-sonnet-5-5": (2.00, 10.00, 0.10),
	"claude-haiku-5-5": (0.10, 0.50, 0.01),
}
DEFAULT_GLOBS = ["*vassal*", "*touch-spike*"]


def ts(s):
	return dt.datetime.fromisoformat(s.replace("Z", "+00:00")).astimezone()


def text_of(content):
	if isinstance(content, list):
		return " ".join(b.get("text", "") for b in content if isinstance(b, dict) and b.get("type") == "text")
	return content if isinstance(content, str) else ""


def scan(path):
	"""Return messages [(time, model, tokens[in, cw5m, cw1h, cr, out], cost)], /journal calls, prompts, commands, title."""
	seen, msgs, journals, prompts, cmds, title = set(), [], [], [], [], None
	for line in open(path, encoding="utf-8"):
		try:
			o = json.loads(line)
		except ValueError:
			continue
		ty = o.get("type")
		if ty == "ai-title":
			title = o.get("aiTitle")
		elif ty == "assistant" and o.get("timestamp"):
			m = o["message"]
			key = o.get("requestId") or m.get("id")
			if key in seen:
				continue
			seen.add(key)
			u = m.get("usage") or {}
			cc = u.get("cache_creation") or {}
			cw5 = cc.get("ephemeral_5m_input_tokens", 0)
			cw1 = cc.get("ephemeral_1h_input_tokens", 0) if cc else u.get("cache_creation_input_tokens", 0)
			tok = [u.get("input_tokens", 0), cw5, cw1, u.get("cache_read_input_tokens", 0), u.get("output_tokens", 0)]
			model = m.get("model", "?")
			pin, pout, pcr = PRICES.get(model, (0, 0, 0))
			cost = (tok[0] * pin + tok[1] * pin * 1.25 + tok[2] * pin * 2 + tok[3] * pcr + tok[4] * pout) / 1e6
			msgs.append((ts(o["timestamp"]), model, tok, cost))
		elif ty == "user" and not o.get("toolUseResult") and not o.get("isSidechain"):
			c = text_of(o["message"].get("content"))
			if not c or c.startswith("<system-reminder") or c.startswith("<local-command"):
				continue
			if "<command-name>" in c:
				name = c.split("<command-name>")[1].split("<")[0]
				args = c.split("<command-args>")[1].split("<")[0] if "<command-args>" in c else ""
				cmds.append((name + " " + " ".join(args.split())).strip()[:60])
				if name == "/journal" and o.get("timestamp"):
					mm = re.search(r"\$\s?([0-9]+\.[0-9]+)", args)
					journals.append((ts(o["timestamp"]), float(mm.group(1)) if mm else None))
				continue
			prompts.append(" ".join(c.split())[:110])
	return dict(msgs=msgs, journals=journals, prompts=prompts, cmds=cmds, title=title)


def sessions(globs):
	out = []
	for g in globs:
		for d in sorted(glob.glob(os.path.join(ROOT, g))):
			for f in glob.glob(os.path.join(d, "*.jsonl")):
				s = scan(f)
				s["sub"] = []
				for sf in glob.glob(f[:-len(".jsonl")] + "/subagents/*.jsonl"):
					s["sub"] += scan(sf)["msgs"]
				if not s["msgs"] and not s["sub"]:
					continue
				s["sid"] = os.path.basename(f)[:8]
				s["project"] = os.path.basename(d)
				out.append(s)
	out.sort(key=lambda s: min(m[0] for m in s["msgs"] + s["sub"]))
	return out


def tokens_by_model(msgs):
	t = collections.defaultdict(lambda: [0] * 5)
	for _, model, tok, _ in msgs:
		t[model] = [a + b for a, b in zip(t[model], tok)]
	return t


def unpriced(msgs):
	"""Return the models that used tokens but have no entry in PRICES, sorted."""
	return sorted(m for m, t in tokens_by_model(msgs).items() if m not in PRICES and any(t))


def cmd_sessions(all_s):
	for s in all_s:
		allm = sorted(s["msgs"] + s["sub"])
		print(f'## {s["sid"]} [{s["project"]}] {allm[0][0]:%Y-%m-%d %H:%M} -> {allm[-1][0]:%m-%d %H:%M}  title={s["title"]!r}')
		if s["cmds"]:
			print("   commands:", "; ".join(s["cmds"])[:300])
		for p in s["prompts"][:4]:
			print("   >", p)
		if len(s["prompts"]) > 4:
			print(f'   (+{len(s["prompts"]) - 4} more prompts)')
		for label, msgs in (("main", s["msgs"]), ("sub", s["sub"])):
			for model, r in tokens_by_model(msgs).items():
				print(f"   {label} {model}: in={r[0]} cw5m={r[1]} cw1h={r[2]} cr={r[3]} out={r[4]}")


def cmd_costs(all_s):
	grand = 0.0
	for s in all_s:
		allm = sorted(s["msgs"] + s["sub"], key=lambda m: m[0])
		total = sum(m[3] for m in allm)
		sub = sum(m[3] for m in s["sub"])
		grand += total
		print(f'{s["sid"]} [{s["project"]}] {allm[0][0]:%Y-%m-%d %H:%M} -> {allm[-1][0]:%m-%d %H:%M}'
			f'  total ${total:.2f} (subagents ${sub:.2f})  {s["title"] or ""}')
		for t, pasted in s["journals"]:
			upto = sum(m[3] for m in allm if m[0] <= t)
			print(f'   /journal {t:%m-%d %H:%M}: pasted {"$%.2f" % pasted if pasted is not None else "-"}, computed ${upto:.2f}')
		if s["journals"]:
			last = max(t for t, _ in s["journals"])
			tail = sum(m[3] for m in allm if m[0] > last)
			print(f"   after the last /journal: ${tail:.2f}")
		else:
			print("   no /journal in this session")
	print(f"ALL ${grand:.2f}")
	unknown = unpriced([m for s in all_s for m in s["msgs"] + s["sub"]])
	if unknown:
		print(f"WARNING: price unknown, counted as $0: {', '.join(unknown)} (add to PRICES)")


def main(argv):
	if len(argv) < 2 or argv[1] not in ("sessions", "costs"):
		print(__doc__)
		return 2
	all_s = sessions(argv[2:] or DEFAULT_GLOBS)
	(cmd_sessions if argv[1] == "sessions" else cmd_costs)(all_s)
	return 0


if __name__ == "__main__":
	sys.exit(main(sys.argv))
