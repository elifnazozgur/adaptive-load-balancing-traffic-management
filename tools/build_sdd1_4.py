#!/usr/bin/env python3
"""Build PA3 SDD sections 1–4 from Markdown and the retained context DOT layout.

Requires Python 3, python-docx 1.2.0 and Graphviz neato. Mermaid carries the same
context relationships.
"""
from pathlib import Path
import re
import struct
import subprocess

from docx import Document
from docx.enum.section import WD_SECTION_START, WD_ORIENT
from docx.opc.constants import RELATIONSHIP_TYPE as RT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
SECTION = ROOT / "docs/assignment-3/sdd-sections"


def inline(paragraph, text):
    for piece in re.split(r"(`[^`]+`)", text):
        run = paragraph.add_run(piece.strip("`"))
        if piece.startswith("`"):
            run.font.name = "Consolas"
            run.font.size = Pt(8.5)


def main():
    for fmt in ("png", "svg"):
        subprocess.run(["neato", "-n2", "-T" + fmt, "-Gdpi=180", str(SECTION / "context-full-system.dot"),
                        "-o", str(SECTION / ("context-full-system." + fmt))], check=True)
    doc = Document(ROOT / "docs/sdd-sections/SDD-1-4-System-Overview.docx")
    for element in list(doc.element.body):
        if not element.tag.endswith("sectPr"):
            doc.element.body.remove(element)
    # The template's document properties describe the PA2 document.
    package = doc.part.package
    for rel_id, rel in list(package.rels.items()):
        if rel.reltype in (RT.CORE_PROPERTIES, RT.EXTENDED_PROPERTIES):
            del package.rels[rel_id]
    doc.core_properties.author = "Umut Başer"
    doc.core_properties.title = "PA3 SDD Sections 1–4: Full-System Overview and Context"
    doc.core_properties.subject = "Full-system overview and context"
    doc.add_heading("Software Design Document", 0)
    doc.add_paragraph("Adaptive Load Balancing and Fault-Tolerant Traffic Management System")
    portrait_size = (doc.sections[0].page_width, doc.sections[0].page_height)
    table_style = doc.styles["Normal Table"]
    lines = (SECTION / "SDD-1-4-System-Overview.md").read_text(encoding="utf-8").splitlines()
    landscape = False
    index = 0
    while index < len(lines):
        line = lines[index].strip()
        if not line:
            index += 1
            continue
        if line.startswith("# "):
            doc.add_heading(line[2:], 2)
        elif line.startswith("## "):
            doc.add_heading(line[3:], 3)
        elif line.startswith("!["):
            name = re.search(r"\]\(([^)]+)\)", line)[1]
            section = doc.add_section(WD_SECTION_START.NEW_PAGE)
            section.orientation = WD_ORIENT.LANDSCAPE
            section.page_width, section.page_height = portrait_size[1], portrait_size[0]
            width, height = struct.unpack(">II", (SECTION / name).read_bytes()[16:24])
            doc.add_picture(str(SECTION / name), width=Inches(min(9.3, 5.3 * width / height)))
            doc.paragraphs[-1].paragraph_format.keep_with_next = True
            landscape = True
        elif line.startswith("|"):
            rows = []
            while index < len(lines) and lines[index].strip().startswith("|"):
                row = [cell.strip() for cell in lines[index].strip().strip("|").split("|")]
                if not all(re.fullmatch(r":?-+:?", cell) for cell in row):
                    rows.append(row)
                index += 1
            table = doc.add_table(rows=0, cols=len(rows[0]))
            table.style = table_style
            borders = OxmlElement("w:tblBorders")
            for side in ("top", "left", "bottom", "right", "insideH", "insideV"):
                border = OxmlElement("w:" + side)
                for name, value in (("val", "single"), ("sz", "4"), ("color", "CCD6E0")):
                    border.set(qn("w:" + name), value)
                borders.append(border)
            table._tbl.tblPr.append(borders)
            for number, row in enumerate(rows):
                entry = table.add_row()
                for cell, text in zip(entry.cells, row):
                    inline(cell.paragraphs[0], text)
                    for run in cell.paragraphs[0].runs:
                        run.font.size = Pt(8.5)
                        run.bold = number == 0
                if number == 0:
                    entry._tr.get_or_add_trPr().append(OxmlElement("w:tblHeader"))
                entry._tr.get_or_add_trPr().append(OxmlElement("w:cantSplit"))
            continue
        else:
            caption = line.startswith(("Figure 2.", "Table 2.", "Table 4."))
            paragraph = doc.add_paragraph(style="Caption" if caption else None)
            inline(paragraph, line)
            if line.startswith("Figure 2.1") and landscape:
                paragraph.paragraph_format.keep_with_next = False
                section = doc.add_section(WD_SECTION_START.NEW_PAGE)
                section.orientation = WD_ORIENT.PORTRAIT
                section.page_width, section.page_height = portrait_size
                landscape = False
        index += 1
    out = SECTION / "SDD-1-4-System-Overview.docx"
    doc.save(out)
    print(out.relative_to(ROOT))


if __name__ == "__main__":
    main()
