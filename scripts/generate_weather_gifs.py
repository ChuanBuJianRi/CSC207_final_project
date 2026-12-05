"""Regenerate the original sidebar weather artwork (development only: Pillow)."""
from math import sin, cos, pi
from pathlib import Path
from PIL import Image, ImageDraw

OUTPUT = Path(__file__).resolve().parents[1] / 'src/main/resources/view/weather'
SCALE = 3
SIZE = (160, 108)
BG = (237, 243, 253)


def frame(kind, index):
    image = Image.new('RGB', (SIZE[0] * SCALE, SIZE[1] * SCALE), BG)
    draw = ImageDraw.Draw(image)
    phase = index / 24

    def ellipse(box, fill):
        draw.ellipse(tuple(round(v * SCALE) for v in box), fill=fill)

    def line(points, fill, width=2):
        draw.line([(round(x * SCALE), round(y * SCALE)) for x, y in points], fill=fill,
                  width=round(width * SCALE))

    def cloud(x, y, color):
        ellipse((x + 8, y + 10, x + 49, y + 44), color)
        ellipse((x + 29, y, x + 72, y + 44), color)
        ellipse((x + 55, y + 15, x + 87, y + 44), color)
        draw.rounded_rectangle(tuple(round(v * SCALE) for v in (x + 15, y + 24, x + 82, y + 45)),
                               radius=10 * SCALE, fill=color)

    if kind == 'clear':
        cx, cy, radius = 80, 48, 20 + 1.3 * sin(2 * pi * phase)
        ellipse((cx - 32, cy - 32, cx + 32, cy + 32), '#FFF2CB')
        for ray in range(10):
            angle = ray * pi / 5 + phase * pi / 5
            line([(cx + 28 * cos(angle), cy + 28 * sin(angle)),
                  (cx + 35 * cos(angle), cy + 35 * sin(angle))], '#EAB04E', 3)
        ellipse((cx - radius, cy - radius, cx + radius, cy + radius), '#F7C65E')
        ellipse((cx - 12, cy - 13, cx - 5, cy - 6), '#FFDF94')
        ellipse((54, 95, 106, 99), '#DAE5F5')
    elif kind == 'unknown':
        for dot in range(12):
            angle = dot * pi / 6
            ellipse((78 + 22*cos(angle), 49 + 22*sin(angle),
                     82 + 22*cos(angle), 53 + 22*sin(angle)), '#A7B7CD')
        line([(80, 39), (80, 53)], '#7F94AF', 3)
        ellipse((78, 60, 82, 64), '#7F94AF')
    else:
        drift = 3 * sin(2 * pi * phase)
        if kind == 'cloudy':
            cloud(57 - drift, 19, '#C2D1E7')
            cloud(28 + drift, 36, '#F9FCFF')
        else:
            ellipse((42, 99, 119, 103), '#D8E5F6')
            if kind in ('rain', 'storm'):
                for drop in range(7):
                    x = 53 + drop * 9
                    y = 64 + ((phase * 30 + drop * 13) % 31)
                    line([(x, y), (x - 3, y + 7)], '#679DDE', 2)
            if kind == 'snow':
                for flake in range(6):
                    x = 48 + flake * 12 + 2 * sin(phase * 2*pi + flake)
                    y = 65 + ((phase * 29 + flake * 11) % 30)
                    line([(x - 3, y), (x + 3, y)], '#84ABDA', 1.2)
                    line([(x, y - 3), (x, y + 3)], '#84ABDA', 1.2)
            cloud(28 + drift, 21, '#A5B9D5' if kind == 'storm' else '#F9FCFF')
            if kind == 'storm':
                color = '#E8BC59' if index < 8 else '#F5D78B'
                draw.polygon([(x*SCALE,y*SCALE) for x,y in [(83,55),(72,76),(83,76),(76,94),(96,68),(85,68)]], fill=color)
    return image.resize(SIZE, Image.Resampling.LANCZOS)


if __name__ == '__main__':
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for condition in ['clear', 'cloudy', 'rain', 'snow', 'storm', 'unknown']:
        frames = [frame(condition, i) for i in range(24)]
        frames[0].save(OUTPUT / f'{condition}.gif', save_all=True, append_images=frames[1:],
                       duration=90, loop=0, disposal=2, optimize=False)
