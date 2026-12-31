#!/usr/bin/env python3
"""Merge journal-inbox.md entries into "Agent Coding (journal).docx".

Run with the journal venv, isolated mode:
    ~/.venvs/journal/bin/python -I docs/touch/tools/journal_build.py <command> ...

Commands
    inspect DOCX                 outline of headings, boxes and section 9 notes (short)
    parse INBOX.md               inbox entries as JSON
    draft INBOX.md               a first plan.json (section left empty; fill it in)
    build DOCX PLAN OUT          apply the plan to DOCX and write OUT (DOCX is never modified)
    archive INBOX.md ARCHIVE.md [USAGE.csv]
                                 append the entries to the archive, reset the inbox;
                                 with USAGE.csv, first record each entry's Cost line there
    usage-add INBOX.md USAGE.csv record Cost lines as CSV rows (skips date+topic already there)
    usage-report USAGE.csv       cost per phase: sessions, total, mean, API time, lines
    usage-table DOCX USAGE.csv OUT
                                 write the usage-report table into the Heading 1 section whose
                                 title contains "Cost per phase" (replaces its table; DOCX unchanged)

The judgment work (which section an entry belongs to, tightening, cheat-sheet
wording) is done by the caller and written into the plan. This script only
does the mechanical, deterministic part. Needs lxml (in the journal venv).

Plan format (JSON):
{
  "status": "Phase 1 (codebase map)",            # optional; date is today
  "date": "2026-12-13",                          # optional, default today
  "insert_sections": [{"before": "7. Key prompt advice", "title": "7. Phase 2: design"}],
                                                 # optional new Heading 1s, applied first, "before" is
                                                 # a heading prefix as it is before any rename
  "rename": {"7. Key prompt advice": "8. ..."},  # optional exact heading renames
  "replace_text": [{"old": "section 7", "new": "section 8"}],  # optional; must match exactly one run
  "entries": [{
    "section": "6",               # number prefix of the Heading 1 to append to
    "heading": "6.3 Test baseline",   # optional Heading 2 to start the entry
    "prompt": ["verbatim line", "..."],
    "answer": ["paragraph", "..."],   # optional (CLAUDE'S ANSWER)
    "notes":  ["plain paragraph"],     # optional, e.g. cost line
    "boxes": [{"kind": "Lesson|Tip|Watch out", "text": "..."}],   # at most 3
    "footnote": "src1, src2"          # optional; attached to the last box or paragraph
  }],
  "cheatsheet": ["Bold lead. Rest of the line."],
  "open_questions": ["one line"],
  "drop_open_questions": ["prefix of an answered item"],
  "clear_inbox": true
}
"""
import copy
import datetime
import json
import re
import sys
import zipfile

from lxml import etree

W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
W14 = "http://schemas.microsoft.com/office/word/2010/wordml"
XML = "http://www.w3.org/XML/1998/namespace"
NS = {"w": W}


def q(tag):
    return "{%s}%s" % (W, tag)


def text_of(el):
    return "".join(t.text or "" for t in el.iter(q("t")))


# --------------------------------------------------------------------- inbox
FIELDS = ["Outcome", "Surprises", "Lesson", "Tip", "Watch out", "Cost",
          "Open questions / TODO", "Sources"]


def parse_inbox(path):
    entries, cur = [], None
    for raw in open(path, encoding="utf8").read().splitlines():
        if raw.startswith("## "):
            cur = {"title": raw[3:].strip(), "prompt": [], "fields": {}}
            entries.append(cur)
        elif cur is None:
            continue
        elif raw.startswith("> "):
            cur["prompt"].append(raw[2:].strip())
        else:
            m = re.match(r"\*\*([^*]+?):\*\*\s*(.*)", raw)
            if m and m.group(1) in FIELDS:
                cur["fields"][m.group(1)] = m.group(2).strip()
    return entries


def draft_plan(path):
    plan = {"status": "", "entries": [], "cheatsheet": [], "open_questions": [],
            "clear_inbox": True}
    for e in parse_inbox(path):
        f = e["fields"]
        boxes = [{"kind": k, "text": f[k]} for k in ("Lesson", "Tip", "Watch out") if k in f]
        plan["entries"].append({
            "section": "", "heading": e["title"].split(" · ")[1] if " · " in e["title"] else e["title"],
            "prompt": e["prompt"],
            "answer": [f[k] for k in ("Outcome", "Surprises") if k in f],
            "notes": [],                       # cost lives in usage.csv, not in the docx
            "boxes": boxes[:3],
            "footnote": f.get("Sources", "").rstrip("."),
        })
        if "Open questions / TODO" in f:
            plan["open_questions"] += [s.strip() for s in
                                       re.split(r"(?<=\.)\s+", f["Open questions / TODO"]) if s.strip()]
    return plan


def archive(inbox, arch):
    body = open(inbox, encoding="utf8").read()
    entries = body.split("\n", 1)[1].strip() if "\n" in body else ""
    if not entries:
        print("inbox is empty; nothing archived")
        return
    try:
        old = open(arch, encoding="utf8").read()
    except FileNotFoundError:
        old = "# Journal archive\n"
    open(arch, "w", encoding="utf8").write(old.rstrip("\n") + "\n\n" + entries + "\n")
    open(inbox, "w", encoding="utf8").write("# Journal inbox\n")
    print("archived %d entries" % len(re.findall(r"^## ", entries, re.M)))


# ---------------------------------------------------------------------- usage
USAGE_COLS = ["date", "phase", "topic", "cost_usd", "api_s", "wall_s", "lines_added",
              "lines_removed", "model", "subagents", "raw"]
DUR = r"((?:\d+\s*[hms]\s*)+)"


def secs(txt):
    return sum(int(n) * {"h": 3600, "m": 60, "s": 1}[u] for n, u in re.findall(r"(\d+)\s*([hms])", txt or ""))


def parse_cost(entry):
    raw = entry["fields"].get("Cost", "")
    parts = [x.strip() for x in entry["title"].split(" · ")]
    date, topic = parts[0], (parts[1] if len(parts) > 1 else "")
    phase = re.sub(r"^Phase:?\s*", "Phase ", parts[-1]) if len(parts) > 2 else ""
    if "not verified" in phase:
        phase = ""
    m = re.search(r"\$([\d.]+)", raw)
    api = re.search(DUR + r"\s*API", raw) or re.search(r"API(?: time)?\s*" + DUR, raw)
    wall = re.search(DUR + r"\s*wall", raw) or re.search(r"wall\s*" + DUR, raw)
    added = re.search(r"(\d+) lines added(?:, (\d+) removed)?", raw)
    model = re.search(r"(sonnet|opus|fable|haiku)-\d+-\d+", raw)
    sub = re.search(r"subagents?:?\s*(yes|no)", raw, re.I)
    return {"date": date, "phase": phase, "topic": topic,
            "cost_usd": m.group(1) if m else "",
            "api_s": secs(api.group(1)) if api else "", "wall_s": secs(wall.group(1)) if wall else "",
            "lines_added": added.group(1) if added else "",
            "lines_removed": (added.group(2) or "0") if added else "",
            "model": model.group(0) if model else "", "subagents": sub.group(1).lower() if sub else "",
            "raw": raw}


def read_usage(path):
    import csv
    try:
        with open(path, encoding="utf8", newline="") as fh:
            return list(csv.DictReader(fh))
    except FileNotFoundError:
        return []


def usage_add(inbox, path):
    import csv
    rows = read_usage(path)
    seen = {(r["date"], r["topic"]) for r in rows}
    new = [r for r in map(parse_cost, parse_inbox(inbox)) if r["raw"] and (r["date"], r["topic"]) not in seen]
    for r in new:
        if not r["cost_usd"]:
            print("warning: no $ amount parsed for %r; raw text kept" % r["topic"])
    with open(path, "w", encoding="utf8", newline="") as fh:
        w = csv.DictWriter(fh, USAGE_COLS)
        w.writeheader()
        w.writerows(rows + new)
    print("usage: %d new rows (%d total) in %s" % (len(new), len(rows) + len(new), path))


USAGE_TABLE_HEAD = ["Phase", "Sessions", "Total $", "Mean $", "API min", "Lines added"]


def usage_rows(path):
    """Cost per phase as rows of strings: one per phase (sorted), then ALL. Columns as USAGE_TABLE_HEAD."""
    rows = read_usage(path)
    groups = {}
    for r in rows:
        groups.setdefault(r["phase"] or "(no phase)", []).append(r)

    def num(r, k):
        try:
            return float(r[k])
        except (ValueError, KeyError):
            return 0.0
    out, tot, api, lines = [], 0.0, 0.0, 0.0
    for ph, rs in sorted(groups.items()):
        c = sum(num(r, "cost_usd") for r in rs)
        a = sum(num(r, "api_s") for r in rs) / 60
        n = sum(num(r, "lines_added") for r in rs)
        tot, api, lines = tot + c, api + a, lines + n
        out.append([ph, str(len(rs)), "%.2f" % c, "%.2f" % (c / len(rs)), "%.1f" % a, "%d" % n])
    out.append(["ALL", str(len(rows)), "%.2f" % tot, "%.2f" % (tot / len(rows) if rows else 0),
                "%.1f" % api, "%d" % lines])
    return out


def usage_report(path):
    rows = read_usage(path)
    groups = {}
    for r in rows:
        groups.setdefault(r["phase"] or "(no phase)", []).append(r)

    def num(r, k):
        try:
            return float(r[k])
        except (ValueError, KeyError):
            return 0.0
    print("%-22s %4s %8s %8s %9s %7s" % ("phase", "n", "total$", "mean$", "api_min", "lines+"))
    tot = 0.0
    for ph, rs in sorted(groups.items()):
        c = sum(num(r, "cost_usd") for r in rs)
        tot += c
        print("%-22s %4d %8.2f %8.2f %9.1f %7d" % (ph[:22], len(rs), c, c / len(rs),
              sum(num(r, "api_s") for r in rs) / 60, sum(num(r, "lines_added") for r in rs)))
    print("%-22s %4d %8.2f %8.2f" % ("ALL", len(rows), tot, tot / len(rows) if rows else 0))


# ----------------------------------------------------------------- docx model
class Doc:
    def __init__(self, src):
        self.zin = zipfile.ZipFile(src)
        self.parts = {n: self.zin.read(n) for n in self.zin.namelist()}
        self.order = self.zin.namelist()
        self.doc = etree.fromstring(self.parts["word/document.xml"])
        self.body = self.doc.find("w:body", NS)

    # -- paragraph classification (the file has direct formatting, no pStyle) --
    @staticmethod
    def sig(p):
        pPr = p.find("w:pPr", NS)
        if pPr is None:
            return {}
        shd = pPr.find("w:shd", NS)
        left = pPr.find("w:pBdr/w:left", NS)
        r = p.find(".//w:r/w:rPr", NS)
        font = r.find("w:rFonts", NS).get(q("ascii")) if r is not None and r.find("w:rFonts", NS) is not None else ""
        sz = r.find("w:sz", NS).get(q("val")) if r is not None and r.find("w:sz", NS) is not None else ""
        st = pPr.find("w:pStyle", NS)
        num = pPr.find("w:numPr/w:numId", NS)
        return {"style": st.get(q("val")) if st is not None else "",
                "fill": shd.get(q("fill")) if shd is not None else "",
                "left": left.get(q("color")) if left is not None and left.get(q("color")) else "",
                "font": font, "sz": sz,
                "num": num.get(q("val")) if num is not None else ""}

    def kind(self, p):
        s = self.sig(p)
        if s.get("style") in ("Heading1", "Heading2", "Heading3", "Title", "Subtitle"):
            return s["style"]
        if s.get("fill") == "ffedd5":
            return "PromptLabel" if s["sz"] == "17" else "Prompt"
        if s.get("left") == "a8a29e":
            return "AnswerLabel" if s["sz"] == "17" else "Answer"
        for fill, k in (("fffbeb", "Lesson"), ("ecfdf5", "Tip"), ("fef2f2", "Watch out"),
                        ("f5f5f4", "CodeBlock")):
            if s.get("fill") == fill:
                return k
        if s.get("num"):
            return "Bullet"
        return "Normal"

    def paras(self):
        return [c for c in self.body if c.tag == q("p")]

    def find_heading(self, level, prefix):
        for c in self.body:
            if c.tag == q("p") and self.kind(c) == "Heading%d" % level and text_of(c).startswith(prefix):
                return c
        raise SystemExit("heading not found: %r" % prefix)

    def section_end(self, h1):
        """Element before which new content for section h1 goes (next Heading 1)."""
        el = h1.getnext()
        while el is not None and not (el.tag == q("p") and self.kind(el) == "Heading1"):
            el = el.getnext()
        return el

    # -- exemplars --
    def exemplar(self, kind, last=False):
        found = [p for p in self.paras() if self.kind(p) == kind]
        if kind == "Bullet":
            found = [p for p in found if self.sig(p)["sz"] == "22" and self.sig(p)["num"] == "1"]
        if kind == "Normal":
            found = [p for p in found if self.sig(p)["sz"] == "22" and text_of(p).strip()
                     and self.sig(p)["font"] == "Calibri"]
        if not found:
            raise SystemExit("no exemplar paragraph of kind %s" % kind)
        return found[-1 if last else 0]

    @staticmethod
    def strip_ids(el):
        for e in el.iter():
            for a in list(e.attrib):
                if a.startswith("{%s}" % W14) or a in (q("rsidR"), q("rsidRPr"), q("rsidP"),
                                                       q("rsidRDefault"), q("rsidDel")):
                    del e.attrib[a]
        return el

    def make(self, kind, text, label=None):
        """Clone an exemplar and replace its text; label is the bold lead run."""
        ex = self.strip_ids(copy.deepcopy(self.exemplar(kind)))
        runs = ex.findall("w:r", NS)
        for r in runs[1:]:
            ex.remove(r)
        first = runs[0]
        if kind in ("Lesson", "Tip", "Watch out"):          # bold label run + body run
            body_rpr = copy.deepcopy(first.find("w:rPr", NS))
            b = body_rpr.find("w:b", NS)
            b.set(q("val"), "0")
            body_rpr.find("w:bCs", NS).set(q("val"), "0")
            self.set_text(first, "%s · " % kind)
            r2 = etree.SubElement(ex, q("r"))
            r2.append(body_rpr)
            t = etree.SubElement(r2, q("t"))
            t.text = text
            t.set("{%s}space" % XML, "preserve")
        elif kind == "Bullet" and label:
            self.set_text(first, label)                    # bold lead
            r2 = copy.deepcopy(self.exemplar("Bullet", last=True).findall("w:r", NS)[-1])
            self.set_text(r2, " " + text)
            ex.append(r2)
        else:
            self.set_text(first, text)
            if kind == "Normal":                           # exemplar starts with a bold lead
                for tag in ("b", "bCs"):
                    el = first.find("w:rPr/w:%s" % tag, NS)
                    if el is not None:
                        el.set(q("val"), "0")
        return ex

    @staticmethod
    def set_text(run, text):
        for t in run.findall("w:t", NS):
            run.remove(t)
        t = etree.SubElement(run, q("t"))
        t.text = text
        t.set("{%s}space" % XML, "preserve")

    def make_heading1(self, text):
        return self.make_heading2(text, kind="Heading1")

    def make_heading2(self, text, kind="Heading2"):
        h = self.strip_ids(copy.deepcopy(self.exemplar(kind)))
        for e in list(h):
            if e.tag != q("pPr"):
                h.remove(e)
        r = etree.SubElement(h, q("r"))
        etree.SubElement(etree.SubElement(r, q("rPr")), q("rtl")).set(q("val"), "0")
        t = etree.SubElement(r, q("t"))
        t.text = text
        return h

    # -- tables --
    def make_table(self, head, rows, first_col_w=2638):
        """Clone the journal's first table (header shading, borders, fonts) with len(head) columns.
        Columns after the first are right-aligned and share the remaining width."""
        tpl = self.body.find("w:tbl", NS)
        if tpl is None:
            raise SystemExit("no table in the journal to copy the style from")
        tbl = self.strip_ids(copy.deepcopy(tpl))
        trs = tbl.findall("w:tr", NS)
        head_tr, body_tr = trs[0], trs[1] if len(trs) > 1 else trs[0]
        for tr in trs:
            tbl.remove(tr)
        grid = tbl.find("w:tblGrid", NS)
        for g in list(grid):
            grid.remove(g)
        total = int(float(tbl.find("w:tblPr/w:tblW", NS).get(q("w"))))
        rest = (total - first_col_w) // (len(head) - 1)
        widths = [total - rest * (len(head) - 1)] + [rest] * (len(head) - 1)
        for w in widths:
            etree.SubElement(grid, q("gridCol")).set(q("w"), str(w))

        def row(tpl_tr, cells):
            tr = copy.deepcopy(tpl_tr)
            tcs = tr.findall("w:tc", NS)
            cell_tpl = tcs[0]
            for tc in tcs:
                tr.remove(tc)
            for i, text in enumerate(cells):
                tc = copy.deepcopy(cell_tpl)
                tcpr = tc.find("w:tcPr", NS)
                if tcpr is None:
                    tcpr = etree.Element(q("tcPr"))
                    tc.insert(0, tcpr)
                for old in tcpr.findall("w:tcW", NS):
                    tcpr.remove(old)
                tcw = etree.Element(q("tcW"))
                tcw.set(q("w"), str(widths[i]))
                tcw.set(q("type"), "dxa")
                tcpr.insert(0, tcw)
                ps = tc.findall("w:p", NS)
                for extra in ps[1:]:
                    tc.remove(extra)
                para = ps[0]
                runs = para.findall("w:r", NS)
                for r in runs[1:]:
                    para.remove(r)
                self.set_text(runs[0], text)
                if i > 0:
                    ppr = para.find("w:pPr", NS)
                    jc = etree.Element(q("jc"))
                    jc.set(q("val"), "right")
                    rpr = ppr.find("w:rPr", NS)
                    if rpr is not None:
                        rpr.addprevious(jc)
                    else:
                        ppr.append(jc)
                tr.append(tc)
            return tr
        tbl.append(row(head_tr, head))
        for i, cells in enumerate(rows):
            tr = row(body_tr, cells)
            if i == len(rows) - 1:                       # bold total row
                for rpr in tr.iter(q("rPr")):
                    for tag in ("b", "bCs"):
                        el = rpr.find("w:%s" % tag, NS)
                        if el is None:
                            el = etree.SubElement(rpr, q(tag))
                        el.set(q("val"), "1")
            tbl.append(tr)
        return tbl

    def set_section_table(self, name, head, rows):
        """Replace the tables in the Heading 1 section whose title contains name with one new table."""
        h1 = next((p for p in self.paras() if self.kind(p) == "Heading1" and name in text_of(p)), None)
        if h1 is None:
            raise SystemExit("no Heading 1 containing %r" % name)
        end = self.section_end(h1)
        el = h1.getnext()
        while el is not None and el is not end:
            nxt = el.getnext()
            if el.tag == q("tbl"):
                el.getparent().remove(el)
            el = nxt
        tbl = self.make_table(head, rows)
        if end is not None:
            end.addprevious(tbl)
        else:
            self.body.find("w:sectPr", NS).addprevious(tbl)

    # -- footnotes --
    def footnote_ref(self, p, text):
        name = "word/footnotes.xml"
        if name not in self.parts:
            self.parts[name] = (
                '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                '<w:footnotes xmlns:w="%s">'
                '<w:footnote w:type="separator" w:id="0"><w:p><w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr><w:r><w:separator/></w:r></w:p></w:footnote>'
                '<w:footnote w:type="continuationSeparator" w:id="1"><w:p><w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>'
                '</w:footnotes>' % W).encode()
            self.order.append(name)
            rels = self.parts["word/_rels/document.xml.rels"].decode()
            rels = rels.replace("</Relationships>",
                                '<Relationship Id="rIdFn1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footnotes" Target="footnotes.xml"/></Relationships>')
            self.parts["word/_rels/document.xml.rels"] = rels.encode()
            ct = self.parts["[Content_Types].xml"].decode()
            ct = ct.replace("</Types>",
                            '<Override PartName="/word/footnotes.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml"/></Types>')
            self.parts["[Content_Types].xml"] = ct.encode()
            self.ensure_footnote_styles()
        fx = etree.fromstring(self.parts[name])
        ids = [int(f.get(q("id"))) for f in fx.findall("w:footnote", NS)]
        n = max(ids + [1]) + 1
        fn = etree.SubElement(fx, q("footnote"))
        fn.set(q("id"), str(n))
        fp = etree.SubElement(fn, q("p"))
        etree.SubElement(etree.SubElement(fp, q("pPr")), q("pStyle")).set(q("val"), "FootnoteText")
        r = etree.SubElement(fp, q("r"))
        etree.SubElement(etree.SubElement(r, q("rPr")), q("rStyle")).set(q("val"), "FootnoteReference")
        etree.SubElement(r, q("footnoteRef"))
        r = etree.SubElement(fp, q("r"))
        t = etree.SubElement(r, q("t"))
        t.text = " " + text
        t.set("{%s}space" % XML, "preserve")
        self.parts[name] = etree.tostring(fx, xml_declaration=True, encoding="UTF-8", standalone=True)
        ref = etree.SubElement(p, q("r"))
        etree.SubElement(etree.SubElement(ref, q("rPr")), q("rStyle")).set(q("val"), "FootnoteReference")
        etree.SubElement(ref, q("footnoteReference")).set(q("id"), str(n))

    def ensure_footnote_styles(self):
        s = self.parts["word/styles.xml"].decode()
        add = ""
        if 'w:styleId="FootnoteText"' not in s:
            add += ('<w:style w:type="paragraph" w:styleId="FootnoteText"><w:name w:val="footnote text"/>'
                    '<w:basedOn w:val="Normal"/><w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>'
                    '<w:rPr><w:sz w:val="18"/><w:szCs w:val="18"/></w:rPr></w:style>')
        if 'w:styleId="FootnoteReference"' not in s:
            add += ('<w:style w:type="character" w:styleId="FootnoteReference"><w:name w:val="footnote reference"/>'
                    '<w:rPr><w:vertAlign w:val="superscript"/></w:rPr></w:style>')
        self.parts["word/styles.xml"] = s.replace("</w:styles>", add + "</w:styles>").encode()
        st = self.parts["word/settings.xml"].decode()
        if "<w:footnotePr>" not in st:
            fp = '<w:footnotePr><w:footnote w:id="0"/><w:footnote w:id="1"/></w:footnotePr>'
            if "<w:endnotePr>" in st:
                st = st.replace("<w:endnotePr>", fp + "<w:endnotePr>", 1)
            elif "<w:compat" in st:
                st = st.replace("<w:compat", fp + "<w:compat", 1)
            else:
                st = st.replace("</w:settings>", fp + "</w:settings>")
            self.parts["word/settings.xml"] = st.encode()

    def renumber_footnotes(self):
        """Store the footnotes in the order their references appear, with ids counting up.

        footnote_ref gives each new footnote the next free id and appends it to footnotes.xml,
        so an entry placed in an earlier section gets a higher id than the footnotes after it.
        Word matches footnotes by id, but LibreOffice pairs the n-th reference with the n-th
        footnote in footnotes.xml and then shows another entry's sources. Separator footnotes
        (those with a w:type) keep their ids and their place; footnotes that nothing references
        are kept after the referenced ones."""
        name = "word/footnotes.xml"
        refs = self.doc.findall(".//w:footnoteReference", NS)
        if name not in self.parts or not refs:
            return
        fx = etree.fromstring(self.parts[name])
        notes = {f.get(q("id")): f for f in fx.findall("w:footnote", NS) if f.get(q("type")) is None}
        ref_ids = [r.get(q("id")) for r in refs]
        if len(set(ref_ids)) != len(ref_ids):
            raise SystemExit("a footnote is referenced twice: %r" % sorted(i for i in ref_ids if ref_ids.count(i) > 1))
        missing = [i for i in ref_ids if i not in notes]
        if missing:
            raise SystemExit("dangling footnote reference(s): %r" % missing)
        typed = [int(f.get(q("id"))) for f in fx.findall("w:footnote", NS) if f.get(q("type")) is not None]
        start = max(typed + [0]) + 1
        for f in notes.values():
            fx.remove(f)
        unreferenced = [i for i in notes if i not in ref_ids]  # kept, after the referenced ones
        for k, old in enumerate(ref_ids + unreferenced):
            notes[old].set(q("id"), str(start + k))
            fx.append(notes[old])
        for k, r in enumerate(refs):
            r.set(q("id"), str(start + k))
        self.parts[name] = etree.tostring(fx, xml_declaration=True, encoding="UTF-8", standalone=True)

    # -- writing --
    def save(self, out):
        self.renumber_footnotes()
        self.parts["word/document.xml"] = etree.tostring(
            self.doc, xml_declaration=True, encoding="UTF-8", standalone=True)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for n in self.order:                               # same member order, new parts last
                z.writestr(n, self.parts[n])


# ---------------------------------------------------------------------- build
def apply_plan(d, plan):
    today = plan.get("date") or datetime.date.today().isoformat()
    # New Heading 1 sections go in first, located by the headings as they are before any rename.
    for ins in plan.get("insert_sections", []):
        d.find_heading(1, ins["before"]).addprevious(d.make_heading1(ins["title"]))
    for old, new in plan.get("rename", {}).items():
        h = d.find_heading(1, old)
        runs = h.findall(".//w:t", NS)
        runs[0].text = new
        for t in runs[1:]:
            t.text = ""

    # Exact text replacements inside one run each, for example a "section 7" reference after a renumber.
    for rep in plan.get("replace_text", []):
        hits = [t for t in d.body.iter(q("t")) if t.text and rep["old"] in t.text]
        if len(hits) != 1:
            raise SystemExit("replace_text %r: found in %d runs, need exactly 1" % (rep["old"], len(hits)))
        hits[0].text = hits[0].text.replace(rep["old"], rep["new"])

    for e in plan.get("entries", []):
        if not e.get("section"):
            raise SystemExit("entry %r has no section" % e.get("heading"))
        h1 = d.find_heading(1, e["section"] + ".")
        end = d.section_end(h1)
        new = []
        if e.get("heading"):
            new.append(d.make_heading2(e["heading"]))
        if e.get("prompt"):
            new.append(d.make("PromptLabel", "YOUR PROMPT"))
            new += [d.make("Prompt", t) for t in e["prompt"]]
        if e.get("answer"):
            new.append(d.make("AnswerLabel", "CLAUDE'S ANSWER"))
            new += [d.make("Answer", t) for t in e["answer"]]
        new += [d.make("Normal", t) for t in e.get("notes", [])]
        boxes = e.get("boxes", [])
        if len(boxes) > 3:
            raise SystemExit("at most 3 boxes per entry (%r)" % e.get("heading"))
        new += [d.make(b["kind"], b["text"]) for b in boxes]
        if not new:
            continue
        if e.get("footnote"):
            d.footnote_ref(new[-1], e["footnote"])
        for el in new:
            if end is not None:
                end.addprevious(el)
            else:
                d.body.find("w:sectPr", NS).addprevious(el)

    def list_section(prefix, items, drop=()):
        h1 = d.find_heading(1, prefix)
        end = d.section_end(h1)
        el = h1.getnext()
        last = h1
        existing = []
        while el is not None and el is not end:
            if el.tag == q("p") and d.kind(el) == "Bullet":
                existing.append(el)
                last = el
            el = el.getnext()
        for b in list(existing):
            if any(text_of(b).startswith(x) for x in drop):
                if b is last:
                    last = b.getprevious() if b.getprevious() is not None else h1
                b.getparent().remove(b)
                existing.remove(b)
        have = [text_of(b) for b in existing]
        for it in items:
            if any(it[:40] == x[:40] for x in have):
                continue                                       # no duplicates
            m = re.match(r"^(.{3,80}?[.:])\s+(.*)$", it)
            p = d.make("Bullet", m.group(2) if m else "", label=m.group(1) if m else None) if m else \
                d.make("Bullet", "", label=it)
            last.addnext(p)
            last = p

    if plan.get("cheatsheet"):
        list_section(
            next(text_of(h)[:2] for h in d.paras() if d.kind(h) == "Heading1" and "cheat sheet" in text_of(h)),
            plan["cheatsheet"])
    if plan.get("open_questions") or plan.get("drop_open_questions"):
        list_section(next(text_of(h)[:2] for h in d.paras()
                          if d.kind(h) == "Heading1" and "Open questions" in text_of(h)),
                     plan.get("open_questions", []), plan.get("drop_open_questions", []))

    if plan.get("clear_inbox"):
        h9 = d.find_heading(1, next(text_of(h)[:2] for h in d.paras()
                                    if d.kind(h) == "Heading1" and "Inbox" in text_of(h)))
        intro = h9.getnext()                                   # keep heading + one-line intro
        el = intro.getnext()
        while el is not None and not (el.tag == q("p") and d.kind(el) == "Heading1"):
            nxt = el.getnext()
            if el.tag != q("sectPr"):
                el.getparent().remove(el)
            el = nxt

    lu = next((p for p in d.paras() if text_of(p).startswith("Last updated:")), None)
    if lu is not None and (plan.get("status") or plan.get("date")):
        m = re.match(r"Last updated:\s*\S+\s*·\s*Status:\s*(.*)", text_of(lu))
        status = plan.get("status") or (m.group(1) if m else "")
        ts = lu.findall(".//w:t", NS)
        ts[0].text = "Last updated: %s  ·  Status: %s" % (today, status)
        for t in ts[1:]:
            t.text = ""


# --------------------------------------------------------------------- verify
def outline(d):
    out = []
    for p in d.paras():
        k = d.kind(p)
        if k.startswith("Heading") and text_of(p).strip():
            out.append("%s %s" % (k[-1], text_of(p)[:60]))
    return out


def summary(d):
    from collections import Counter
    c = Counter(d.kind(p) for p in d.paras())
    return dict(c)


def verify(path):
    z = zipfile.ZipFile(path)
    assert z.testzip() is None, "corrupt zip"
    for n in z.namelist():
        if n.endswith(".xml") or n.endswith(".rels"):
            etree.fromstring(z.read(n))
    ids = re.findall(r'footnoteReference w:id="(\d+)"', z.read("word/document.xml").decode())
    if ids:
        fx = etree.fromstring(z.read("word/footnotes.xml"))
        stored = [f.get(q("id")) for f in fx.findall("w:footnote", NS) if f.get(q("type")) is None]
        for i in ids:
            assert i in stored, "dangling footnote %s" % i
        # LibreOffice pairs references and footnotes by position, not by id (see renumber_footnotes).
        assert stored[:len(ids)] == ids, "footnotes.xml order differs from the reference order: %r vs %r" % (stored, ids)
    return len(ids)


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    cmd = argv[1]
    if cmd == "inspect":
        d = Doc(argv[2])
        print("\n".join(outline(d)))
        print(summary(d))
        notes = []
        h9 = next(p for p in d.paras() if d.kind(p) == "Heading1" and "Inbox" in text_of(p))
        el = h9.getnext()
        while el is not None and not (el.tag == q("p") and d.kind(el) == "Heading1"):
            notes.append(text_of(el)[:70])
            el = el.getnext()
        print("Inbox section children: %d (non-empty %d)" % (len(notes), sum(1 for n in notes if n.strip())))
    elif cmd == "parse":
        print(json.dumps(parse_inbox(argv[2]), indent=1, ensure_ascii=False))
    elif cmd == "draft":
        print(json.dumps(draft_plan(argv[2]), indent=1, ensure_ascii=False))
    elif cmd == "build":
        d = Doc(argv[2])
        before = outline(d), summary(d)
        apply_plan(d, json.load(open(argv[3], encoding="utf8")))
        d.save(argv[4])
        n = verify(argv[4])
        d2 = Doc(argv[4])
        after = outline(d2), summary(d2)
        print("headings before/after: %d/%d; footnotes: %d" % (len(before[0]), len(after[0]), n))
        print("kind counts before:", before[1])
        print("kind counts after: ", after[1])
        for l in after[0]:
            if l not in before[0]:
                print("new/changed heading:", l)
    elif cmd == "archive":
        if len(argv) > 4:
            usage_add(argv[2], argv[4])
        archive(argv[2], argv[3])
    elif cmd == "usage-add":
        usage_add(argv[2], argv[3])
    elif cmd == "usage-report":
        usage_report(argv[2])
    elif cmd == "usage-table":
        d = Doc(argv[2])
        d.set_section_table("Cost per phase", USAGE_TABLE_HEAD, usage_rows(argv[3]))
        d.save(argv[4])
        verify(argv[4])
        print("cost table: %d phase rows plus ALL, in %s" % (len(usage_rows(argv[3])) - 1, argv[4]))
    else:
        print(__doc__)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
