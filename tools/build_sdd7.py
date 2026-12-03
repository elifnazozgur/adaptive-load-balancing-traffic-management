#!/usr/bin/env python3
"""Build the figures and Word document for PA3 SDD Section 7.

Requires Python3, python-docx1.2.0 and Graphviz dot. Mermaid sources carry the same
model and flow. The build uses the DOT layouts for the previews.
"""
from pathlib import Path
import re
import struct
import subprocess
from docx import Document
from docx.enum.section import WD_SECTION_START, WD_ORIENT
from docx.opc.constants import RELATIONSHIP_TYPE as RT
from docx.shared import Inches, Pt
from docx.oxml import OxmlElement

ROOT = Path(__file__).resolve().parents[1]
SECTION = ROOT / 'docs/assignment-3/sdd-sections'


def inline(paragraph, text):
    for piece in re.split(r'(`[^`]+`)', text):
        run = paragraph.add_run(piece.strip('`'))
        if piece.startswith('`'):
            run.font.name = 'Consolas'
            run.font.size = Pt(8.5)


def main():
    for name in ('data-model-full-system', 'data-flow-full-system'):
        for fmt in ('png', 'svg'):
            subprocess.run(['dot', '-T' + fmt, '-Gdpi=180', str(SECTION / (name + '.dot')),
                            '-o', str(SECTION / (name + '.' + fmt))], check=True)
    doc = Document(ROOT / 'docs/sdd-sections/SDD-7-Data-Design.docx')
    table_style = doc.tables[0].style if doc.tables else doc.styles['Normal Table']
    for element in list(doc.element.body):
        if not element.tag.endswith('sectPr'):
            doc.element.body.remove(element)
    # The template's document properties describe the PA2 document.
    package = doc.part.package
    for rel_id, rel in list(package.rels.items()):
        if rel.reltype in (RT.CORE_PROPERTIES, RT.EXTENDED_PROPERTIES):
            del package.rels[rel_id]
    doc.core_properties.title = 'PA3 SDD v2.0 — Section 7 Data Design'
    doc.core_properties.author = 'Umut Başer'
    doc.core_properties.subject = 'Full-system data design'
    doc.add_paragraph('Software Design Document — PA3 section', style='Subtitle')
    portrait_size = (doc.sections[0].page_width, doc.sections[0].page_height)
    landscape_figure = False
    lines = (SECTION / 'SDD-7-Data-Design.md').read_text().splitlines()
    i = 0
    while i < len(lines):
        line = lines[i].strip()
        if not line:
            i += 1
            continue
        if line.startswith('#'):
            level = len(line.split()[0])
            doc.add_heading(line[level:].strip(), level=min(level, 3))
        elif line.startswith('!['):
            name = re.search(r'\]\(([^)]+)\)', line)[1]
            w, h = struct.unpack('>II', (SECTION / name).read_bytes()[16:24])
            if name == 'data-model-full-system.png':
                section = doc.add_section(WD_SECTION_START.NEW_PAGE)
                section.orientation = WD_ORIENT.LANDSCAPE
                section.page_width, section.page_height = portrait_size[1], portrait_size[0]
                width = 9.3
                landscape_figure = True
            else:
                width = min(6.1, 6.0 * w / h)
            doc.add_picture(str(SECTION / name), width=Inches(width))
            doc.paragraphs[-1].paragraph_format.keep_with_next = True
        elif line.startswith('|'):
            rows = []
            while i < len(lines) and lines[i].strip().startswith('|'):
                row = [x.strip() for x in lines[i].strip().strip('|').split('|')]
                if not all(re.fullmatch(r':?-+:?', cell) for cell in row):
                    rows.append(row)
                i += 1
            table = doc.add_table(rows=0, cols=len(rows[0]))
            table.style = table_style
            for n, row in enumerate(rows):
                cells = table.add_row().cells
                for cell, value in zip(cells, row):
                    inline(cell.paragraphs[0], value)
                    for run in cell.paragraphs[0].runs:
                        run.font.size = Pt(8.5)
                        run.bold = n == 0
                if n == 0:
                    repeat = OxmlElement('w:tblHeader')
                    table.rows[-1]._tr.get_or_add_trPr().append(repeat)
                no_split = OxmlElement('w:cantSplit')
                table.rows[-1]._tr.get_or_add_trPr().append(no_split)
            continue
        else:
            style = 'Caption' if line.startswith(('Figure 7.', 'Table 7.')) else None
            inline(doc.add_paragraph(style=style), line)
            if line.startswith('Figure 7.1') and landscape_figure:
                doc.paragraphs[-1].paragraph_format.keep_with_next = False
                section = doc.add_section(WD_SECTION_START.NEW_PAGE)
                section.orientation = WD_ORIENT.PORTRAIT
                section.page_width, section.page_height = portrait_size
                landscape_figure = False
        i += 1
    out = SECTION / 'SDD-7-Data-Design.docx'
    doc.save(out)
    print(out.relative_to(ROOT))


if __name__ == '__main__':
    main()
