"""Static check of the offline page before it goes out.

The page is VBScript inside an HTA. Nothing here can run VBScript, so this reads the file the way
the engine would and reports what would blow up on Windows:

  1. every identifier the script calls that is neither defined in the file, a Dim'd variable nor a
     VBScript built-in
  2. any inline on...="..." handler (those are parsed as JScript and cannot see the VBScript)
  3. the JScript block must parse as JavaScript
  4. Sub/Function/If/For/Do blocks must balance
"""
import re
import subprocess
import sys
import tempfile

PATH = sys.argv[1] if len(sys.argv) > 1 else 'سجّل-بياناتك.hta'

BUILTINS = set('''
abs array asc ascw atn cbool cbyte ccur cdate cdbl chr chrb chrw cint clng cos createobject csng
cstr date dateadd datediff datepart dateserial datevalue day escape exp filter fix formatcurrency
formatdatetime formatnumber formatpercent getobject getref hex hour inputbox instr instrrev int
isarray isdate isempty isnull isnumeric isobject join lbound lcase left len loadpicture log ltrim
mid minute month monthname msgbox now oct randomize redim replace rgb right rnd round rtrim second
setlocale sgn sin space split sqr strcomp string strreverse tan time timer timeserial timevalue
trim ubound ucase unescape vartype weekday weekdayname year
'''.split())

KEYWORDS = set('''
and byref byval call case class const dim do each else elseif empty end eqv erase event exit false
for function get global gosub goto if imp in is let loop me mod new next not nothing null on option
or paramarray preserve private property public raiseevent redim rem resume select set step stop sub
then to true until wend while with xor err
'''.split())

src = open(PATH, encoding='utf-8-sig').read()
blocks = re.findall(r'<script[^>]*language="(\w+)"[^>]*>(.*?)</script>', src, re.S | re.I)
print('script blocks: %s' % [l.lower() for l, _ in blocks])

vb = '\n'.join(b for l, b in blocks if l.lower() == 'vbscript')
js = '\n'.join(b for l, b in blocks if l.lower() in ('jscript', 'javascript'))
html = re.sub(r'<script[^>]*>.*?</script>', '', src, flags=re.S | re.I)

problems = []

# ---- 1. identifiers
defined = set(m.lower() for m in re.findall(r'^\s*(?:Sub|Function)\s+([A-Za-z_]\w*)', vb, re.M | re.I))
dims = set()
for m in re.findall(r'^\s*Dim\s+([^\n]+)', vb, re.M | re.I):
    for name in m.split(','):
        name = name.strip().split('(')[0].strip()
        if re.match(r'^[A-Za-z_]\w*$', name):
            dims.add(name.lower())
print('defined subs/functions: %d, dim\'d names: %d' % (len(defined), len(dims)))

clean = []
for line in vb.split('\n'):
    line = re.sub(r"'(?![^\"]*\")[^\n]*$", '', line)
    line = re.sub(r'"(?:[^"]|"")*"', '""', line)
    clean.append(line)
code = '\n'.join(clean)

calls = set()
for m in re.finditer(r'(?<![\w.])([A-Za-z_]\w*)\s*\(', code):
    calls.add(m.group(1).lower())
for line in code.split('\n'):
    m = re.match(r'\s*([A-Za-z_]\w*)\s+[^=]', line)
    if m:
        calls.add(m.group(1).lower())

unknown = sorted(c for c in calls
                 if c not in defined and c not in BUILTINS and c not in KEYWORDS and c not in dims)
if unknown:
    problems.append('undefined identifiers in VBScript: %s' % ', '.join(unknown))
else:
    print('VBScript identifiers: all defined, dim\'d or built-in')

# ---- 2. inline handlers
inline = re.findall(r'\bon(load|click|change|submit|focus|blur|keyup|keydown|mouseover)\s*=\s*"([^"]*)"', html, re.I)
if inline:
    problems.append('inline handlers left (they run as JScript): %s' % inline)
else:
    print('inline handlers: none')

# ---- 3. the JScript block must parse
if js.strip():
    with tempfile.NamedTemporaryFile('w', suffix='.js', delete=False, encoding='utf-8') as f:
        f.write(js)
        tmp = f.name
    r = subprocess.run(['node', '--check', tmp], capture_output=True, text=True)
    if r.returncode != 0:
        problems.append('JScript does not parse: %s' % r.stderr.strip()[:400])
    else:
        print('JScript block: parses')

# ---- 4. block balance, counted at line starts only
pairs = [
    (r'^\s*Sub\s+\w+', r'^\s*End Sub'),
    (r'^\s*Function\s+\w+', r'^\s*End Function'),
    (r'^\s*For\b', r'^\s*Next\b'),
    (r'^\s*Do\b', r'^\s*Loop\b'),
    (r'^\s*With\b', r'^\s*End With'),
    (r'^\s*If\b.*\bThen\s*$', r'^\s*End If'),
    (r'^\s*While\b', r'^\s*Wend'),
]
for open_re, close_re in pairs:
    o = len(re.findall(open_re, code, re.M | re.I))
    c = len(re.findall(close_re, code, re.M | re.I))
    if o != c:
        problems.append('%s vs %s: %d vs %d' % (open_re, close_re, o, c))
print('block balance: %s' % ('checked' if not any(' vs ' in p for p in problems) else 'MISMATCH'))

if problems:
    print('\nPROBLEMS')
    for p in problems:
        print(' - ' + p)
    sys.exit(1)
print('\nOK: no undefined identifiers, no inline handlers, blocks balanced')
