"""Render the two presentation SVGs using only Python's standard library.

Run from any directory: python3 docs/diagrams/render_diagrams.py
Keep labels aligned with docs/architecture.md when behavior changes.
"""
from html import escape
from pathlib import Path
from math import atan2, cos, sin

OUT = Path(__file__).resolve().parent
BLUE = '#3164cd'
INK = '#1c2c46'
MUTED = '#6c7c94'


def begin(width, height, title):
    return [f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
            f'viewBox="0 0 {width} {height}" role="img" aria-label="{escape(title)}">',
            '<defs><marker id="arrow" markerWidth="10" markerHeight="10" refX="9" '
            'refY="3" orient="auto"><path d="M0,0 L0,6 L9,3 z" fill="#3164cd"/></marker></defs>',
            f'<rect width="{width}" height="{height}" fill="#f6f8fd"/>']


def text(parts, x, y, content, size=16, color=INK, weight='normal', anchor='middle'):
    parts.append(f'<text x="{x}" y="{y}" font-family="Arial, sans-serif" font-size="{size}" '
                 f'fill="{color}" font-weight="{weight}" text-anchor="{anchor}">{escape(content)}</text>')


def box(parts, x, y, width, height, title, lines, fill='#ffffff'):
    parts.append(f'<rect x="{x}" y="{y}" width="{width}" height="{height}" rx="16" '
                 f'fill="{fill}" stroke="#dae4f2" stroke-width="2"/>')
    text(parts, x + width / 2, y + 32, title, 20, BLUE, 'bold')
    for index, line in enumerate(lines):
        text(parts, x + width / 2, y + 59 + index * 23, line, 15)


def arrow(parts, x1, y1, x2, y2, label=None, lx=None, ly=None):
    parts.append(f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" '
                 'stroke="#3164cd" stroke-width="2"/>')
    angle = atan2(y2 - y1, x2 - x1)
    bx, by = x2 - 12 * cos(angle), y2 - 12 * sin(angle)
    points = [(x2, y2), (bx + 5 * sin(angle), by - 5 * cos(angle)),
              (bx - 5 * sin(angle), by + 5 * cos(angle))]
    coordinates = ' '.join(f'{x:.1f},{y:.1f}' for x, y in points)
    parts.append(f'<polygon points="{coordinates}" fill="#3164cd"/>')
    if label:
        text(parts, lx if lx is not None else (x1 + x2) / 2,
             ly if ly is not None else (y1 + y2) / 2 - 10, label, 14, BLUE)


def save(name, parts):
    (OUT / name).write_text('\n'.join(parts + ['</svg>']) + '\n', encoding='utf-8')


def dependencies():
    p = begin(1200, 760, 'Desktop Assistant production dependencies')
    text(p, 40, 42, 'Desktop Assistant | dependency direction', 27, weight='bold', anchor='start')
    text(p, 40, 72, 'Arrows point toward code that is depended on. They are not runtime call order.',
         16, MUTED, anchor='start')
    box(p, 40, 100, 1120, 83, 'AppBuilder: composition root',
        ['Constructs and injects views, controllers, presenters, use cases, API adapters and storage.'], '#e8f0ff')
    box(p, 40, 225, 320, 126, 'Swing views', ['MainFrame / NotesPanel / TodoPanel',
                                           'AgentDraftCard / SettingsDialog', 'Input, rendering and UI review'])
    box(p, 440, 225, 320, 126, 'Interface adapters', ['Controllers / presenters / view models',
                                                  'AgentToolDispatcher', 'Translate input and publish output'])
    box(p, 840, 225, 320, 126, 'External adapters', ['SQLite DAOs / OpenaiClient',
                                               'XweatherWeatherClient / AppSettings', 'Implement inward-facing ports'])
    arrow(p, 360, 280, 438, 280)
    box(p, 330, 435, 540, 126, 'Use cases + boundary interfaces',
        ['Validate and coordinate application operations',
         'AgentSettingsInteractor / AgentInteractor / feature interactors',
         'Data-access, model, input, output and review ports'], '#e8f0ff')
    arrow(p, 200, 351, 330, 470, 'Review boundary / DTOs', 170, 400)
    arrow(p, 600, 351, 600, 433, 'Use-case boundaries', 685, 401)
    arrow(p, 1000, 351, 870, 470, 'Implements ports', 1030, 400)
    box(p, 330, 635, 540, 80, 'Entities', ['Task / Note / Memory / WeatherReport / Event'])
    arrow(p, 600, 561, 600, 633, 'Domain state', 675, 607)
    text(p, 40, 743, 'Adapters also use entities. See architecture.md for exact rules and remaining UI prototype debt.',
         14, MUTED, anchor='start')
    save('dependencies.svg', p)


def creation():
    p = begin(1380, 880, 'Reviewed Agent creation sequence')
    text(p, 40, 42, 'Reviewed creation | confirm before saving', 27, weight='bold', anchor='start')
    xs = [100, 330, 560, 790, 1020, 1250]
    names = [('Student', ''), ('Chat UI', 'Swing event thread'), ('AgentInteractor', 'Background worker'),
             ('Model gateway', 'Remote response'), ('Tool dispatcher', 'Registered handler'),
             ('Feature use case', 'And durable storage')]
    for x, (name, subtitle) in zip(xs, names):
        p.append(f'<rect x="{x-95}" y="75" width="190" height="60" rx="12" fill="#e8f0ff"/>')
        text(p, x, 100, name, 17, BLUE, 'bold')
        text(p, x, 122, subtitle, 13, MUTED)
        p.append(f'<line x1="{x}" y1="137" x2="{x}" y2="800" stroke="#b8c9e5" stroke-dasharray="6 5"/>')
    flows = [(0, 1, 'Describe requested task or note'), (1, 2, 'Start request on worker'),
             (2, 3, 'Ask for answer / tool call'), (3, 2, 'Return creation draft'),
             (2, 1, 'Show editable review card'), (0, 1, 'Edit fields; confirm'),
             (1, 2, 'Return approved call'), (2, 4, 'Execute approved call'),
             (4, 5, 'Invoke feature-owned creation'), (5, 4, 'Return actual save outcome'),
             (4, 2, 'Return tool result'), (2, 1, 'Show success or failure')]
    for index, (start, end, label) in enumerate(flows):
        y = 185 + index * 54
        arrow(p, xs[start], y, xs[end], y, f'{index + 1}. {label}')
    text(p, 40, 825, 'Discard or hide an unconfirmed card: no creation tool runs and nothing is saved.',
         17, BLUE, 'bold', 'start')
    text(p, 40, 853, 'The UI remains responsive during review. Task deadline metadata is still session-only.',
         16, MUTED, anchor='start')
    save('agent-creation.svg', p)


if __name__ == '__main__':
    dependencies()
    creation()
