#!/usr/bin/env python3
"""Convert Phase 1 `xinput test-xi2 --root` captures into gesture replay fixtures.

Usage: python3 -I xi2_to_replay.py <touch-spike logs dir> <output dir>

Reads the XI2 captures of the four XToolkit configurations (wayland100, wayland150,
xorg-100, xorg150; the -wl runs saw no XI2 touches) and keeps only the XI2.2 touch events
(TouchBegin, TouchUpdate, TouchEnd) of the touch device. Each output line is

    time_ms,type,id,x,y,emulating

time_ms is the X server time of the event, type is DOWN, MOVE or UP, id is the XI2 touch id
(detail), x and y are root coordinates (AWT logical pixels at scale 1.0, Phase 1 finding 3),
and emulating is 1 when XI2 flagged the touch as the one driving core-pointer emulation.
Where a step was captured twice, the later capture with touch events in it is used.
"""
import pathlib
import re
import sys

CONFIGS = ["wayland100", "wayland150", "xorg-100", "xorg150"]
STEPS = {
    1: "single-finger tap on each crosshair",
    2: "single-finger double-tap on the centre crosshair",
    3: "single-finger press and hold, about 1 second",
    4: "single-finger drag from the left to the right crosshair",
    5: "two-finger pan, left to right",
    6: "two-finger pinch in, then out",
    7: "three-finger tap",
}
TYPES = {"TouchBegin": "DOWN", "TouchUpdate": "MOVE", "TouchEnd": "UP"}
EVENT = re.compile(r"EVENT type \d+ \((\w+)\)")


def parse(path):
    rows, cur = [], None
    for raw in path.read_text(errors="replace").splitlines():
        line = raw.split(" ", 1)[1] if " " in raw else ""
        m = EVENT.search(line)
        if m:
            cur = {"type": TYPES.get(m.group(1))} if m.group(1) in TYPES else None
            continue
        if cur is None:
            continue
        key, _, val = line.strip().partition(":")
        val = val.strip()
        if key == "device":
            cur["device"] = val.split()[0]
        elif key == "time":
            cur["time"] = int(val)
        elif key == "detail":
            cur["id"] = int(val)
        elif key == "flags":
            cur["emulating"] = 1 if "emulating" in val.split() else 0
        elif key == "root":
            x, y = val.split("/")
            cur["x"], cur["y"] = x, y
        elif key == "windows":
            rows.append(cur)
            cur = None
    return rows


def main(src, dst):
    src, dst = pathlib.Path(src), pathlib.Path(dst)
    dst.mkdir(parents=True, exist_ok=True)
    for cfg in CONFIGS:
        for step, what in STEPS.items():
            caps = sorted(src.glob(f"xinput-{cfg}-g{step}-*.txt"))
            if not caps:
                print(f"missing: {cfg} g{step}", file=sys.stderr)
                continue
            cap, rows = next(((c, r) for c in reversed(caps) if (r := parse(c))), (caps[-1], []))
            devices = {r["device"] for r in rows}
            if len(devices) > 1:
                sys.exit(f"{cap.name}: more than one touch device {devices}")
            out = dst / f"{cfg}-g{step}.csv"
            with out.open("w", newline="\n") as f:
                f.write(f"# Phase 1 XI2 capture {cap.name} (touch-spike), config {cfg}, step {step}: {what}\n")
                f.write("# Made by docs/touch/tools/xi2_to_replay.py. Columns: time_ms,type,id,x,y,emulating\n")
                for r in rows:
                    f.write(f"{r['time']},{r['type']},{r['id']},{r['x']},{r['y']},{r['emulating']}\n")
            print(f"{out.name}: {len(rows)} events, {sum(r['type'] == 'DOWN' for r in rows)} touches")


if __name__ == "__main__":
    main(*sys.argv[1:3])
