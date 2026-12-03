"""Regenerate the UT rows and Summary sheet of TestReport.xlsx from a final mvn verify.
Usage: python3 tools/regen_test_report_ut.py <xlsx> <surefire-dir> <jacoco.xml> <commit> <ci-run-url> <date>
Usage: python3 regen_ut.py <xlsx> <surefire-dir> <jacoco.xml> <commit> <ci-run-url> <date>
Rerun notes recorded by team members are kept; only the CI result fields are replaced.
"""
import sys, glob, re, xml.etree.ElementTree as ET, openpyxl
xlsx, sure, jac, commit, ci, date = sys.argv[1:7]
P = 'com.bil482.loadbalancer.'
res = {}
for f in glob.glob(sure + '/TEST-*.xml'):
    r = ET.parse(f).getroot()
    res[r.get('name')] = [int(r.get(k)) for k in ('tests', 'failures', 'errors', 'skipped')]
root = ET.parse(jac).getroot()
def pct(el, t):
    c = next((c for c in el.findall('counter') if c.get('type') == t), None)
    return 100.0 * int(c.get('covered')) / (int(c.get('covered')) + int(c.get('missed')))
pkg = {p.get('name').replace('/', '.'): (pct(p, 'LINE'), pct(p, 'BRANCH')) for p in root.findall('package')}
ENV = f'GitHub Actions CI, 4 builds: ubuntu-latest and windows-latest × JDK 17 and 21; Maven 3.9; commit {commit}'
wb = openpyxl.load_workbook(xlsx); ws = wb['Test Report']
ut_cls = ut_cases = 0
for row in ws.iter_rows(min_row=2):
    v = row[0].value
    if isinstance(v, str) and v.startswith('B. Unit tests'):
        row[0].value = re.sub(r'commit \w+', f'commit {commit}', v)
    if not (isinstance(v, str) and v.startswith('UT-')):
        continue
    full = P + row[1].value
    t, fl, er, sk = res[full]
    assert fl == er == 0, full
    ut_cls += 1; ut_cases += t
    p = full.rsplit('.', 1)[0]; ln, br = pkg[p.replace('.', '/') if False else p]
    row[4].value = f'All {t} test cases pass'
    row[5].value = f'{t - sk}/{t} passed, {fl} failures, {er} errors, {sk} skipped'
    row[7].value = date; row[8].value = ENV
    logs = (row[9].value or '').split('\n')
    logs[0] = ci
    row[9].value = '\n'.join(logs)
    notes = (row[11].value or '').split('\n')
    label = 'Package ' + (p[len(P):] if p != P[:-1] else '(root)')
    notes[0] = f'{label}: {ln:.1f} % line, {br:.1f} % branch coverage'
    row[11].value = '\n'.join(notes)
    row[10].value = 'Pass'
tot = [sum(x[i] for x in res.values()) for i in range(4)]
s = wb['Summary']
line, branch = pct(root, 'LINE'), pct(root, 'BRANCH')
vals = {'Commit': commit, 'Run date': date, 'CI run': ci, 'Environment': ENV,
        'Test classes (all)': len(res), 'Test cases (all)': tot[0],
        'Unit-test classes / cases': f'{ut_cls} / {ut_cases}',
        'Acceptance-test classes / cases': f'{len(res) - ut_cls} / {tot[0] - ut_cases}',
        'Failures / errors / skipped': f'{tot[1]} / {tot[2]} / {tot[3]}',
        'Line coverage (JaCoCo)': f'{line:.1f} %', 'Branch coverage (JaCoCo)': f'{branch:.1f} %'}
for r in s.iter_rows(min_row=2):
    k = r[0].value
    if k in vals: r[1].value = vals[k]
    elif k in pkg: r[1].value = f'{pkg[k][0]:.1f} / {pkg[k][1]:.1f}'
wb.save(xlsx)
print(f'{len(res)} classes, {tot[0]} tests, UT {ut_cls}/{ut_cases}, line {line:.1f} branch {branch:.1f}')
