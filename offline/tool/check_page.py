"""Static check of the offline page before it goes out.

The page runs inside mshta, which cannot be started here, so this reads it the way the engine would
and reports what would break on Windows:

  1. no VBScript left anywhere (the page is JScript only, so an inline handler and the code it
     calls are the same language)
  2. every script block parses as JavaScript (node --check)
  3. every function called in the page is either defined in the page or a browser built-in
  4. every inline on...="..." handler names a function the page defines
"""
import re
import subprocess
import sys
import tempfile

PATH = sys.argv[1] if len(sys.argv) > 1 else 'سجّل-بياناتك.hta'

BUILTINS = set('''
Array Boolean Date Error JSON Math Number Object RegExp String
ActiveXObject GetObject Enumerator VBArray
alert confirm decodeURI decodeURIComponent encodeURI encodeURIComponent escape unescape eval
isFinite isNaN parseFloat parseInt
document window navigator location
setTimeout clearTimeout setInterval clearInterval
'''.split())

src = open(PATH, encoding='utf-8-sig').read()
problems = []

# ---- 1. no VBScript
if re.search(r'language\s*=\s*"VBScript"', src, re.I):
    problems.append('VBScript block still in the page')
else:
    print('VBScript: none')

blocks = re.findall(r'<script[^>]*>(.*?)</script>', src, re.S | re.I)
print('script blocks: %d' % len(blocks))

# ---- 2. each block parses
for i, body in enumerate(blocks):
    with tempfile.NamedTemporaryFile('w', suffix='.js', delete=False, encoding='utf-8') as f:
        f.write(body)
        tmp = f.name
    r = subprocess.run(['node', '--check', tmp], capture_output=True, text=True)
    if r.returncode != 0:
        problems.append('block %d does not parse: %s' % (i, r.stderr.strip().splitlines()[-1][:200]))
if not any('does not parse' in p for p in problems):
    print('all blocks parse')

code = '\n'.join(blocks)

# ---- 3. called names
defined = set(re.findall(r'function\s+([A-Za-z_$][\w$]*)\s*\(', code))
defined |= set(re.findall(r'var\s+([A-Za-z_$][\w$]*)\s*=\s*function', code))
defined |= set(re.findall(r'([A-Za-z_$][\w$]*)\s*:\s*function', code))
declared = set(re.findall(r'\bvar\s+([A-Za-z_$][\w$]*)', code))

clean = []
for line in code.split('\n'):
    line = re.sub(r'//[^\n]*$', '', line)
    line = re.sub(r'"(?:[^"\\]|\\.)*"', '""', line)
    line = re.sub(r"'(?:[^'\\]|\\.)*'", "''", line)
    clean.append(line)
code_clean = '\n'.join(clean)

called = set()
for m in re.finditer(r'(?<![\w.$])([A-Za-z_$][\w$]*)\s*\(', code_clean):
    called.add(m.group(1))

unknown = sorted(c for c in called
                 if c not in defined and c not in BUILTINS and c not in declared
                 and c not in ('if', 'for', 'while', 'switch', 'catch', 'function', 'return', 'typeof', 'new'))
if unknown:
    problems.append('called but never defined: %s' % ', '.join(unknown))
else:
    print('called names: all defined or built-in (%d functions defined)' % len(defined))

# ---- 4. inline handlers
html = re.sub(r'<script[^>]*>.*?</script>', '', src, flags=re.S | re.I)
bad = []
for m in re.finditer(r'\bon(load|click|change|submit|focus|blur|keyup|keydown)\s*=\s*"([^"]*)"', html, re.I):
    body = m.group(2).strip()
    fn = re.match(r'([A-Za-z_$][\w$]*)\s*\(', body)
    if not fn or fn.group(1) not in defined:
        bad.append(body)
if bad:
    problems.append('inline handlers calling something undefined: %s' % bad)
else:
    print('inline handlers: every one calls a defined function')

if problems:
    print('\nPROBLEMS')
    for p in problems:
        print(' - ' + p)
    sys.exit(1)
print('\nOK')
