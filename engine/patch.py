# Makes whatsmeow label the sound sticker message as media/sticker (run on the vendored copy).
import re

path = 'vendor/go.mau.fi/whatsmeow/send.go'
src = open(path).read()
for func, value in (('getTypeFromMessage', 'media'), ('getMediaTypeFromMessage', 'sticker')):
    pattern = r'func %s\((\w+) \*waE2E\.Message\) string \{\n' % func
    src, n = re.subn(pattern, lambda m: m.group(0) + '\tif isSoundSticker(%s) {\n\t\treturn "%s"\n\t}\n' % (m.group(1), value), src)
    if n != 1:
        raise SystemExit('patch failed for ' + func + '\n' + '\n'.join(l for l in src.splitlines() if l.startswith('func ')))
open(path, 'w').write(src)
open('vendor/go.mau.fi/whatsmeow/soundsticker.go', 'w').write('''package whatsmeow

import "go.mau.fi/whatsmeow/proto/waE2E"

func isSoundSticker(m *waE2E.Message) bool {
\tu := m.ProtoReflect().GetUnknown()
\treturn len(u) > 2 && u[0] == 0xb2 && u[1] == 0x08
}
''')
