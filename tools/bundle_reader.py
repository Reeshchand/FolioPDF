"""Refresh reader sources and script integrity hashes in the portable app."""
import base64
import hashlib
import re
from pathlib import Path

root = Path(__file__).resolve().parents[1]
target = root / 'FolioPDF.html'
html = target.read_text(encoding='utf-8')
for ext, marker in [('js', '// FOLIO_READER'), ('css', '/* FOLIO_READER */')]:
    code = (root / 'web' / ('reader.' + ext)).read_text(encoding='utf-8')
    start, end = marker + ' START\n', marker + ' END'
    if ext == 'css': start, end = '/* FOLIO_READER START */\n', '/* FOLIO_READER END */'
    if html.count(start) != 1 or html.count(end) != 1:
        raise ValueError('Expected a single reader section')
    html = html.split(start)[0] + start + code + end + html.split(end)[1]

scripts = re.findall('<script>(.*?)</script>', html, re.S)
digests = ["'sha256-" + base64.b64encode(hashlib.sha256(s.encode()).digest()).decode() + "'" for s in scripts]
assert len(digests) == 9
html = re.sub(r"script-src 'wasm-unsafe-eval' blob: [^;]+;", "script-src 'wasm-unsafe-eval' blob: " + ' '.join(digests) + ';',html,count=1)
target.write_bytes(html.encode('utf-8'))
