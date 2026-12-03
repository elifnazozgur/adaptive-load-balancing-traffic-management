#!/usr/bin/env python3
"""Build PA3 SDD sections 14-17 (#137): a DOCX in the PA2 section 14-17 styles.

Requires Python 3 and python-docx 1.2.0. The Markdown file is the source; the DOCX is
regenerated from it. PA2 files are only read, never written.
"""
from pathlib import Path
import re

from docx import Document
from docx.shared import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
SECTION = ROOT / 'docs/assignment-3/sdd-sections'
NAME = 'SDD-14-17-Testability-Deployment-ChangeLog-FutureWork'
SOURCE = SECTION / (NAME + '.md')
TARGET = SECTION / (NAME + '.docx')
TEMPLATE = ROOT / 'docs/sdd-sections' / (NAME + '.docx')
TEXT_WIDTH = 6.3  # inches of text width in the PA2 template


def inline(paragraph, text):
    """Adds text with **bold** and `code` spans, like the PA2 sections."""
    for piece in re.split(r'(`[^`]+`|\*\*[^*]+\*\*)', text):
        if not piece:
            continue
        if piece.startswith('`'):
            run = paragraph.add_run(piece.strip('`'))
            run.font.name = 'Consolas'
            run.font.size = Pt(8.5)
        elif piece.startswith('**'):
            paragraph.add_run(piece.strip('*')).bold = True
        else:
            paragraph.add_run(piece)


def cells(line):
    return [c.strip() for c in line.strip().strip('|').split('|')]


def add_table(doc, rows, style):
    table = doc.add_table(rows=len(rows), cols=len(rows[0]))
    table.style = style
    table.autofit = False
    # Column widths grow with the text length, but never below the longest word.
    weights = []
    for c in range(len(rows[0])):
        texts = [row[c].replace('`', '').replace('*', '') for row in rows]
        longest_word = max(len(word) for text in texts for word in (text.split() or ['']))
        average = sum(len(text) for text in texts) / len(texts)
        weights.append(max(longest_word * 1.15, average ** 0.5 * 4))
    widths = [Inches(TEXT_WIDTH * w / sum(weights)) for w in weights]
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


def main():
    doc = Document(TEMPLATE)
    table_style = doc.tables[0].style
    for element in list(doc.element.body):
        if not element.tag.endswith('sectPr'):
            doc.element.body.remove(element)
    doc.core_properties.title = 'PA3 SDD v2.0 - Sections 14-17 Testability, Deployment, Change Log, Future Work'
    doc.core_properties.author = 'Alime Feyza Şahin (afeyza)'

    lines = SOURCE.read_text(encoding='utf-8').splitlines()
    first_after_heading = False
    in_code = False
    i = 0
    while i < len(lines):
        raw = lines[i]
        line = raw.strip()
        if line.startswith('```'):
            in_code = not in_code
        elif in_code:
            # PA2 prints commands one per line in the Compact style.
            run = doc.add_paragraph(style='Compact').add_run(raw)
            run.font.name = 'Consolas'
            run.font.size = Pt(8.5)
        elif not line:
            pass
        elif line.startswith('#'):
            level = len(line.split()[0])
            # PA2 sections 14-17: "14." is Heading 2 and "14.x" Heading 3.
            doc.add_heading(line[level:].strip().replace('`', ''), level=level + 1)
            first_after_heading = True
        elif line.startswith('|'):
            rows = []
            while i < len(lines) and lines[i].strip().startswith('|'):
                row = cells(lines[i])
                if not all(set(c) <= set('-: ') for c in row):
                    rows.append(row)
                i += 1
            add_table(doc, rows, table_style)
            continue
        elif line.startswith('- '):
            inline(doc.add_paragraph(style='Compact'), line[2:])
        elif re.match(r'^Table 1[4-7]\.\d+ ', line):
            inline(doc.add_paragraph(style='Body Text'), line)
        else:
            style = 'First Paragraph' if first_after_heading else 'Body Text'
            inline(doc.add_paragraph(style=style), line)
            first_after_heading = False
        i += 1
    doc.save(TARGET)


if __name__ == '__main__':
    main()
