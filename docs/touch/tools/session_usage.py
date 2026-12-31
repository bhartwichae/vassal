#!/usr/bin/env python3
"""Print the usage of the current Claude Code session as one line, for the /journal command.

Sources:
- the status-line snapshot ~/.claude/usage-snapshots/<session_id>.json, written by ~/.claude/statusline.py after each
  response: cost (Claude Code's own estimate), API and wall time, lines added and removed, plan limits
  (rate_limits.five_hour and seven_day used_percentage; that these are the /usage "session" and "weekly" bars is inferred);
- the session transcript and its subagents/ folder: tokens and computed cost per model, cache share (parsed with
  usage_sessions.scan; the transcript format is internal to Claude Code and may change).

The session is the one named by the argument (a session id), else the one with the newest snapshot. A fallback is
printed as a WARNING and recorded in the marker ("source", "arg"), because other sessions write snapshots too.
Each run writes a marker ~/.claude/usage-snapshots/<session_id>.journaled.json. The next run in the same session reports
only the usage since that marker, so a second /journal does not count the first part twice. --no-mark skips the marker.

Usage: python3 -I docs/touch/tools/session_usage.py [SESSION_ID] [--no-mark]
"""
import datetime as dt
import glob
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import usage_sessions as us  # noqa: E402  (same folder; -I leaves the script folder off sys.path)

SNAP_DIR = os.path.expanduser("~/.claude/usage-snapshots")
UUID = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")


def human_tokens(n):
	if n >= 1e6:
		return f"{n / 1e6:.1f}m"
	if n >= 1e3:
		return f"{n / 1e3:.1f}k"
	return str(n)


def human_time(ms):
	s = int(round(ms / 1000))
	h, rest = divmod(s, 3600)
	m, s = divmod(rest, 60)
	return f"{h}h {m}m" if h else f"{m}m {s}s"


def load(path):
	try:
		with open(path, encoding="utf-8") as f:
			return json.load(f)
	except (OSError, ValueError):
		return None


def pick_session(arg):
	"""Return (session id, snapshot, source); source is "argument" or "fallback" (the newest snapshot)."""
	if arg and UUID.match(arg):
		return arg, load(os.path.join(SNAP_DIR, arg + ".json")), "argument"
	snaps = [p for p in glob.glob(os.path.join(SNAP_DIR, "*.json")) if not p.endswith(".journaled.json")]
	if not snaps:
		return None, None, "fallback"
	newest = max(snaps, key=os.path.getmtime)
	return os.path.basename(newest)[:-len(".json")], load(newest), "fallback"


def find_transcript(sid, snap):
	path = (snap or {}).get("transcript_path")
	if path and os.path.exists(path):
		return path
	hits = glob.glob(os.path.join(us.ROOT, "*", sid + ".jsonl"))
	return hits[0] if hits else None


def model_part(model, tok, cost):
	_, cw5, cw1, cr, out = tok
	price = f"${cost:.2f}" if model in us.PRICES else "price unknown"
	return (f"{model} {price} ({human_tokens(cr)} cache read, {human_tokens(cw5 + cw1)} cache write, "
		f"{human_tokens(out)} output)")


def main(argv):
	mark = "--no-mark" not in argv
	args = [a for a in argv[1:] if a != "--no-mark"]
	arg = args[0] if args else None
	sid, snap, source = pick_session(arg)
	if not sid:
		print("usage: no status-line snapshot found (is ~/.claude/statusline.py set as the status line?)")
		return 0
	marker_path = os.path.join(SNAP_DIR, sid + ".journaled.json")
	marker = load(marker_path)
	since = dt.datetime.fromisoformat(marker["time"]) if marker else None
	parts = []

	cost = (snap or {}).get("cost") or {}
	base = (marker or {}).get("cost") or {}

	def delta(key):
		v = cost.get(key)
		return None if v is None else v - (base.get(key) or 0)

	if cost:
		c, api, wall = delta("total_cost_usd"), delta("total_api_duration_ms"), delta("total_duration_ms")
		add, rem = delta("total_lines_added"), delta("total_lines_removed")
		if c is not None:
			parts.append(f"Estimated ${c:.2f}")
		if api is not None and wall is not None:
			parts.append(f"API {human_time(api)}, wall {human_time(wall)}")
		if add is not None and rem is not None:
			parts.append(f"{add} lines added, {rem} removed")

	transcript = find_transcript(sid, snap)
	if transcript:
		main_msgs = us.scan(transcript)["msgs"]
		sub_msgs = []
		for sf in glob.glob(transcript[:-len(".jsonl")] + "/subagents/*.jsonl"):
			sub_msgs += us.scan(sf)["msgs"]
		if since:
			main_msgs = [m for m in main_msgs if m[0] > since]
			sub_msgs = [m for m in sub_msgs if m[0] > since]
		allm = main_msgs + sub_msgs
		costs = {}
		for _, model, _, c in allm:
			costs[model] = costs.get(model, 0) + c
		tokens = us.tokens_by_model(allm)
		if tokens:
			parts.append(", ".join(model_part(m, tokens[m], costs[m]) for m in sorted(tokens, key=lambda m: -costs[m]))
				+ " (computed from the transcript)")
			tin = sum(t[0] + t[1] + t[2] + t[3] for t in tokens.values())
			tcr = sum(t[3] for t in tokens.values())
			if tin:
				parts.append(f"prompt cache {100 * tcr / tin:.0f}% of input from cache")
		if sub_msgs:
			sub_cost = sum(m[3] for m in sub_msgs)
			models = sorted({m[1] for m in sub_msgs})
			unknown = us.unpriced(sub_msgs)
			price = f"price unknown for {', '.join(unknown)}" if unknown else f"${sub_cost:.2f}"
			parts.append(f"subagents: yes, {price} on {', '.join(models)}")
		else:
			parts.append("subagents: none")
	else:
		parts.append("transcript not found")

	rl = (snap or {}).get("rate_limits") or {}
	lim = []
	for key, label in (("five_hour", "5h"), ("seven_day", "7d")):
		v = (rl.get(key) or {}).get("used_percentage")
		if isinstance(v, (int, float)):
			lim.append(f"{label} {v:.0f}%")
	if lim:
		parts.append("plan limits " + ", ".join(lim) + " (status line)")
	if since:
		parts.append(f"since the last /journal at {since:%H:%M}")
	snap_time = dt.datetime.fromtimestamp(os.path.getmtime(os.path.join(SNAP_DIR, sid + ".json"))).astimezone() \
		if snap else None
	if snap_time:
		parts.append(f"as of {snap_time:%H:%M}")
	if source == "fallback":
		parts.append(f"WARNING: session id not passed (argument {arg!r}), used the newest snapshot {sid[:8]}; "
			"check that it is this session")
	print("; ".join(parts))

	if mark and snap:
		with open(marker_path, "w", encoding="utf-8") as f:
			json.dump({"time": dt.datetime.now().astimezone().isoformat(), "cost": cost, "source": source, "arg": arg}, f)
	return 0


if __name__ == "__main__":
	sys.exit(main(sys.argv))
