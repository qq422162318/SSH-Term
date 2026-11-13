import re

src = open('conduit-ssh/lib/core/theme/app_palette.dart').read()

pat = re.compile(r'AppPalette\.(\w+)\s*=>\s*const PaletteSpec\(')
palettes = []
for m in pat.finditer(src):
    name = m.group(1)
    i = m.end()
    depth = 1
    j = i
    while j < len(src) and depth > 0:
        c = src[j]
        if c == '(': depth += 1
        elif c == ')': depth -= 1
        j += 1
    body = src[i:j-1]
    palettes.append((name, body))

def split_top_level(s):
    out = []; depth = 0; cur = []
    quote = None
    i = 0
    while i < len(s):
        c = s[i]
        if quote:
            cur.append(c)
            if c == quote:
                # handle escaped char
                quote = None
            i += 1
            continue
        if c in "'\"":
            quote = c; cur.append(c)
        elif c in '([':
            depth += 1; cur.append(c)
        elif c in ')]':
            depth -= 1; cur.append(c)
        elif c == ',' and depth == 0:
            out.append(''.join(cur)); cur = []
        else:
            cur.append(c)
        i += 1
    if cur: out.append(''.join(cur))
    return [x.strip() for x in out if x.strip()]

def parse_named(s):
    depth = 0
    for idx, c in enumerate(s):
        if c in '([': depth += 1
        elif c in ')]': depth -= 1
        elif c == ':' and depth == 0:
            return s[:idx].strip(), s[idx+1:].strip()
    return None, None

def color_kt(v):
    m = re.fullmatch(r'Color\((0x[0-9A-Fa-f]{8})\)', v.strip())
    return f'Color({m.group(1)})' if m else None

def term_kt(body, indent):
    args = {}
    for part in split_top_level(body):
        k, v = parse_named(part)
        if k is not None: args[k] = v
    keys = ['cursor','selection','foreground','background','black','red','green','yellow','blue',
            'magenta','cyan','white','brightBlack','brightRed','brightGreen','brightYellow',
            'brightBlue','brightMagenta','brightCyan','brightWhite']
    lines = [indent + 'TerminalTheme(']
    for k in keys:
        c = color_kt(args[k]); assert c, f"bad color {k}={args[k]}"
        lines.append(indent + f'    {k} = {c},')
    lines.append(indent + '),')
    return '\n'.join(lines)

def term_body(v):
    return v[v.index('(')+1 : v.rindex(')')]

out = []
out.append('package com.sshterm.ui.theme')
out.append('')
out.append('import androidx.compose.ui.graphics.Color')
out.append('')
out.append('data class TerminalTheme(')
for k in ['cursor','selection','foreground','background','black','red','green','yellow','blue',
          'magenta','cyan','white','brightBlack','brightRed','brightGreen','brightYellow',
          'brightBlue','brightMagenta','brightCyan','brightWhite']:
    out.append(f'    val {k}: Color,')
out.append(')')
out.append('')
out.append('data class PaletteSpec(')
for k in ['label','caption','accent','accentSecondary','canvas','panel','panelElevated','hairline',
          'border','foreground','mutedForeground','subtleForeground','success','warning','danger',
          'canvasLight','foregroundLight','terminalDark','terminalLight']:
    typ = 'String' if k in ('label','caption') else ('TerminalTheme' if k in ('terminalDark','terminalLight') else 'Color')
    out.append(f'    val {k}: {typ},')
out.append(')')
out.append('')

fb_match = re.search(r'const TerminalTheme _lightFallbackTerminal = TerminalTheme\((.*?)\);', src, re.S)
fb_term = term_kt(fb_match.group(1), '').rstrip(',')
out.append('val lightFallbackTerminal = ' + fb_term.strip())
out.append('')

out.append('enum class AppPalette(val spec: PaletteSpec) {')
for name, body in palettes:
    args = {}
    for part in split_top_level(body):
        k, v = parse_named(part)
        if k is not None: args[k] = v
    lines = [f'    {name}(PaletteSpec(']
    for k in ['label','caption','accent','accentSecondary','canvas','panel','panelElevated','hairline',
              'border','foreground','mutedForeground','subtleForeground','success','warning','danger',
              'canvasLight','foregroundLight']:
        if k in ('label','caption'):
            v = args[k].strip().strip('"').strip("'")
            lines.append(f'        {k} = "{v}",')
        else:
            lines.append(f'        {k} = {color_kt(args[k])},')
    lines.append('        terminalDark = ' + term_kt(term_body(args['terminalDark']), '            '))
    tl = args['terminalLight']
    if tl.strip() == '_lightFallbackTerminal':
        lines.append('        terminalLight = lightFallbackTerminal,')
    else:
        lines.append('        terminalLight = ' + term_kt(term_body(tl), '            '))
    lines.append('    ),')
    lines.append('    ),')
    out.append('\n'.join(lines))
out.append('}')
out.append('')

open('sshterm/app/src/main/java/com/sshterm/ui/theme/AppPalette.kt','w').write('\n'.join(out) + '\n')
print("palettes:", len(palettes), [p[0] for p in palettes])
