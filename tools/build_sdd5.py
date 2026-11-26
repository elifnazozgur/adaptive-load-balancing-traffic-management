#!/usr/bin/env python3
"""Build PA3 SDD section 5 (#131): DOT previews and a DOCX in the PA2 section 5 styles.

Requires Python 3, python-docx 1.2.0 and Graphviz dot. The Markdown file is the source;
the DOCX is regenerated from it. The Mermaid files carry the same diagrams for the
full-document assembly (#138). PA2 files are only read, never written.
"""
from pathlib import Path
import re
import struct
import subprocess

from docx import Document
from docx.enum.section import WD_ORIENT, WD_SECTION_START
from docx.shared import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
SECTION = ROOT / 'docs/assignment-3/sdd-sections'
SOURCE = SECTION / 'SDD-5-Architectural-Design.md'
TARGET = SECTION / 'SDD-5-Architectural-Design.docx'
TEMPLATE = ROOT / 'docs/sdd-sections/SDD-5-Architectural-Design.docx'
FIGURES = ('arch-full-system', 'flow-uc01', 'flow-uc03', 'flow-uc04')
# Wide figures get a landscape page of their own so that their labels stay readable.
LANDSCAPE = {'arch-full-system.png', 'flow-uc03.png'}
PORTRAIT_WIDTH, LANDSCAPE_WIDTH = 6.3, 9.3  # inches of text width in the PA2 template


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
    table.autofit = False
    # Column widths grow with the text length, but never below the longest word.
    weights = []
    for c in range(len(rows[0])):
        texts = [row[c].replace('`', '') for row in rows]
        longest_word = max(len(word) for text in texts for word in (text.split() or ['']))
        average = sum(len(text) for text in texts) / len(texts)
        weights.append(max(longest_word * 1.15, average ** 0.5 * 4))
    widths = [Inches(PORTRAIT_WIDTH * w / sum(weights)) for w in weights]
    for c, width in enumerate(widths):
        table.columns[c].width = width
    for r, row in enumerate(rows):
        for c, text in enumerate(row):
            cell = table.cell(r, c)
            cell.width = widths[c]
            cell.text = ''
            inline(cell.paragraphs[0], text)
            if r == 0:
                for run in cell.paragraphs[0].runs:
                    run.bold = True


def new_section(doc, landscape, portrait_size):
    section = doc.add_section(WD_SECTION_START.NEW_PAGE)
    section.orientation = WD_ORIENT.LANDSCAPE if landscape else WD_ORIENT.PORTRAIT
    width, height = portrait_size
    section.page_width, section.page_height = (height, width) if landscape else (width, height)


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
    doc.core_properties.title = 'PA3 SDD v2.0 - Section 5 Architectural Design'
    doc.core_properties.author = 'Alime Feyza Şahin (afeyza)'
    portrait_size = (doc.sections[0].page_width, doc.sections[0].page_height)

    lines = SOURCE.read_text(encoding='utf-8').splitlines()
    first_after_heading = False
    in_landscape = False
    i = 0
    while i < len(lines):
        line = lines[i].strip()
        if not line:
            i += 1
            continue
        if line.startswith('#'):
            level = len(line.split()[0])
            # PA2 section 5: "5." is Heading 2 and "5.x" Heading 3.
            doc.add_heading(line[level:].strip().replace('`', ''), level=level + 1)
            first_after_heading = True
        elif line.startswith('!['):
            name = re.search(r'\]\(([^)]+)\)', line)[1]
            w, _ = struct.unpack('>II', (SECTION / name).read_bytes()[16:24])
            if name in LANDSCAPE:
                new_section(doc, True, portrait_size)
                in_landscape = True
            limit = LANDSCAPE_WIDTH if in_landscape else PORTRAIT_WIDTH
            doc.add_picture(str(SECTION / name), width=Inches(min(limit, w / 180)))
        elif line.startswith('|'):
            rows = []
            while i < len(lines) and lines[i].strip().startswith('|'):
                row = cells(lines[i])
                if not all(set(c) <= set('-: ') for c in row):
                    rows.append(row)
                i += 1
            add_table(doc, rows, table_style)
            continue
        elif re.match(r'^(Table|Figure) 5\.\d+ ', line):
            inline(doc.add_paragraph(style='Body Text'), line)
            if in_landscape and line.startswith('Figure'):
                new_section(doc, False, portrait_size)
                in_landscape = False
        else:
            style = 'First Paragraph' if first_after_heading else 'Body Text'
            inline(doc.add_paragraph(style=style), line)
            first_after_heading = False
        i += 1
    doc.save(TARGET)


if __name__ == '__main__':
    main()
