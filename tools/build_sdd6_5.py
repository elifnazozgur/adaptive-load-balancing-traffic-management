#!/usr/bin/env python3
"""Build PA3 SDD section 6.5 (#132): DOT previews and a DOCX in the PA2 section 6 styles.

Requires Python 3, python-docx 1.2.0 and Graphviz dot. The Markdown file is the source;
the DOCX is regenerated from it. The Mermaid files carry the same class diagrams for the
full-document assembly (#138). PA2 files are only read, never written.
"""
from pathlib import Path
import re
import struct
import subprocess

from docx import Document
from docx.shared import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
SECTION = ROOT / 'docs/assignment-3/sdd-sections'
SOURCE = SECTION / 'SDD-6-5-Fault-Tolerance-Components.md'
TARGET = SECTION / 'SDD-6-5-Fault-Tolerance-Components.docx'
TEMPLATE = ROOT / 'docs/sdd-sections/SDD-6-Component-Design.docx'
FIGURES = ('class-server-state', 'class-resilience', 'class-health')
MAX_WIDTH = 6.3  # inches, the text width of the PA2 template


def inline(paragraph, text):
    """Adds text with `code` spans in Consolas, like the PA2 sections."""
    for piece in re.split(r'(`[^`]+`)', text):
        if not piece:
            continue
        run = paragraph.add_run(piece.strip('`'))
        if piece.startswith('`'):
            run.font.name = 'Consolas'
            run.font.size = Pt(8.5)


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


def main():
    for name in FIGURES:
        for fmt in ('png', 'svg'):
            subprocess.run(['dot', '-T' + fmt, '-Gdpi=180', str(SECTION / (name + '.dot')),
                            '-o', str(SECTION / (name + '.' + fmt))], check=True)

    doc = Document(TEMPLATE)
    table_style = doc.tables[0].style
    for element in list(doc.element.body):
        if not element.tag.endswith('sectPr'):
            doc.element.body.remove(element)
    doc.core_properties.title = 'PA3 SDD v2.0 - Section 6.5 Fault Tolerance and Health Components'
    doc.core_properties.author = 'Alime Feyza Şahin (afeyza)'

    lines = SOURCE.read_text(encoding='utf-8').splitlines()
    first_after_heading = False
    i = 0
    while i < len(lines):
        line = lines[i].strip()
        if not line:
            i += 1
            continue
        if line.startswith('#'):
            level = len(line.split()[0])
            # PA2 section 6: "6." is Heading 2 and "6.x" Heading 3, so "6.5" is 3 and "6.5.x" 4.
            doc.add_heading(line[level:].strip().replace('`', ''), level=level + 2)
            first_after_heading = True
        elif line.startswith('!['):
            name = re.search(r'\]\(([^)]+)\)', line)[1]
            w, h = struct.unpack('>II', (SECTION / name).read_bytes()[16:24])
            width = min(MAX_WIDTH, w / 180)
            doc.add_picture(str(SECTION / name), width=Inches(width))
        elif line.startswith('|'):
            rows = []
            while i < len(lines) and lines[i].strip().startswith('|'):
                row = cells(lines[i])
                if not all(set(c) <= set('-: ') for c in row):
                    rows.append(row)
                i += 1
            add_table(doc, rows, table_style)
            continue
        elif re.match(r'^(Table|Figure) 6\.5\.\d+ ', line):
            inline(doc.add_paragraph(style='Body Text'), line)
        else:
            style = 'First Paragraph' if first_after_heading else 'Body Text'
            inline(doc.add_paragraph(style=style), line)
            first_after_heading = False
        i += 1
    doc.save(TARGET)


if __name__ == '__main__':
    main()
