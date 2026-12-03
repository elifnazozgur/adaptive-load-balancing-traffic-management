#!/usr/bin/env python3
"""Build a PA3 SDD section DOCX from its Markdown source in the PA2 section styles.

Used for §6.1–6.4 (#133), §8 (#135) and §9–13 (#136):

    python3 tools/build_sdd_section.py SDD-6-1-4-Component-Design
    python3 tools/build_sdd_section.py SDD-8-Design-Patterns
    python3 tools/build_sdd_section.py SDD-9-13-Implementation-UI-Interfaces-Performance-Errors

The Markdown file in docs/assignment-3/sdd-sections/ is the source; the DOCX next to it
is regenerated. Figures are Mermaid files (.mmd) rendered to PNG beforehand with the
Mermaid CLI (`mmdc -i x.mmd -o x.png -s 2 -b white`); this script only places the PNGs.
The PA2 template in docs/sdd-sections/ is only read. Heading levels follow PA2: "6." is
Heading 2, "6.1" Heading 3, "6.1.1" Heading 4. Requires python-docx 1.2.0.
"""
from pathlib import Path
import re
import struct
import sys

from docx import Document
from docx.shared import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
SECTION = ROOT / 'docs/assignment-3/sdd-sections'
TEMPLATES = {'6': 'SDD-6-Component-Design.docx', '8': 'SDD-8-Design-Patterns.docx',
             '9': 'SDD-9-13-Implementation-UI-Interfaces-Performance-Errors.docx'}
MAX_WIDTH = 6.3  # inches, the text width of the PA2 template
DPI = 200        # PNGs are rendered at scale 2 (about 200 dpi on the page)


def inline(paragraph, text):
    """Adds text with **bold** and `code` spans; code in Consolas as in the PA2 sections."""
    for piece in re.split(r'(`[^`]+`|\*\*[^*]+\*\*)', text):
        if not piece:
            continue
        if piece.startswith('`'):
            run = paragraph.add_run(piece[1:-1])
            run.font.name = 'Consolas'
            run.font.size = Pt(8.5)
        elif piece.startswith('**'):
            paragraph.add_run(piece[2:-2]).bold = True
        else:
            paragraph.add_run(piece)


def cells(line):
    return [c.strip() for c in line.strip().strip('|').split('|')]


def add_table(doc, rows, style):
    table = doc.add_table(rows=len(rows), cols=len(rows[0]))
    table.style = style
    for r, row in enumerate(rows):
        for c, text in enumerate(row):
            cell = table.cell(r, c)
            cell.text = ''
            inline(cell.paragraphs[0], text)
            if r == 0:
                for run in cell.paragraphs[0].runs:
                    run.bold = True


def build(name):
    source = SECTION / (name + '.md')
    lines = source.read_text(encoding='utf-8').splitlines()
    first = re.match(r'#+\s+(\d+)', lines[0])[1]
    doc = Document(ROOT / 'docs/sdd-sections' / TEMPLATES[first])
    table_style = doc.tables[0].style
    for element in list(doc.element.body):
        if not element.tag.endswith('sectPr'):
            doc.element.body.remove(element)
    doc.core_properties.title = 'PA3 SDD v2.0 - ' + re.sub(r'^#+\s+', '', lines[0])
    doc.core_properties.author = 'Elif Naz Özgür (elifnazozgur)'

    first_after_heading = False
    in_code = False
    i = 0
    while i < len(lines):
        raw = lines[i]
        line = raw.strip()
        if line.startswith('```'):
            in_code = not in_code
            i += 1
            continue
        if in_code:
            p = doc.add_paragraph(style='Body Text')
            run = p.add_run(raw)
            run.font.name = 'Consolas'
            run.font.size = Pt(8)
            p.paragraph_format.space_after = Pt(0)
            i += 1
            continue
        if not line:
            i += 1
            continue
        if line.startswith('#'):
            title = re.sub(r'^#+\s+', '', line).replace('`', '')
            number = re.match(r'(\d+(?:\.\d+)*)', title)[1]
            level = 2 if title.startswith(number + '.') and '.' not in number else number.count('.') + 2
            doc.add_heading(title, level=level)
            first_after_heading = True
        elif line.startswith('!['):
            image = SECTION / re.search(r'\]\(([^)]+)\)', line)[1]
            w, _ = struct.unpack('>II', image.read_bytes()[16:24])
            doc.add_picture(str(image), width=Inches(min(MAX_WIDTH, w / DPI)))
        elif line.startswith('|'):
            rows = []
            while i < len(lines) and lines[i].strip().startswith('|'):
                row = cells(lines[i])
                if not all(set(c) <= set('-: ') for c in row):
                    rows.append(row)
                i += 1
            add_table(doc, rows, table_style)
            continue
        elif re.match(r'^[-*] ', line) or re.match(r'^\d+\. ', line):
            # The PA2 templates have no list styles: bullets and numbers are written as text.
            p = doc.add_paragraph(style='Body Text')
            p.paragraph_format.left_indent = Inches(0.25)
            inline(p, re.sub(r'^[-*]\s+', '• ', line))
        else:
            style = 'First Paragraph' if first_after_heading else 'Body Text'
            inline(doc.add_paragraph(style=style), line)
            first_after_heading = False
        i += 1
    doc.save(SECTION / (name + '.docx'))


if __name__ == '__main__':
    for arg in sys.argv[1:]:
        build(arg)
