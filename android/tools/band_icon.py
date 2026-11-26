#!/usr/bin/env python3
"""괴산점 가망고객 밴드 런처 아이콘 — 개통장부 아이콘(kt 마크 + 빨간 알약 「괴산점-」)의
아래 글자만 「가망고객밴드」로 다시 그린다.

  tools/icon-master-512.png       레거시 아이콘 (흰 바탕)
  tools/icon-foreground-512.png   adaptive 전경 (투명 바탕)

사용: python3 tools/band_icon.py
"""
from PIL import Image, ImageDraw, ImageFont

FONT = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.otf"
TEXT = "가망고객밴드"
S = 6

# 아래 글자 영역 — 개통장부 아이콘에서 잰 값 (여유 6px)
BOXES = {
    "tools/icon-master-512.png": (81, 372, 433, 477, (255, 255, 255, 255)),
    "tools/icon-foreground-512.png": (117, 349, 397, 430, (0, 0, 0, 0)),
}


def redraw(path):
    x0, y0, x1, y1, bg = BOXES[path]
    im = Image.open(path).convert("RGBA")
    ImageDraw.Draw(im).rectangle([x0, y0, x1, y1], fill=bg)   # 옛 글자 지우기

    w, h = x1 - x0 + 1, y1 - y0 + 1
    patch = Image.new("RGBA", (w * S, h * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(patch)
    size = h * S
    while size > 8:
        font = ImageFont.truetype(FONT, size)
        stroke = max(1, int(size * 0.012))
        bb = d.textbbox((0, 0), TEXT, font=font, stroke_width=stroke)
        tw, th = bb[2] - bb[0], bb[3] - bb[1]
        if tw <= w * S and th <= h * S:
            break
        size -= 1
    d.text(((w * S - tw) / 2 - bb[0], (h * S - th) / 2 - bb[1]), TEXT, font=font,
           fill=(17, 17, 17, 255), stroke_width=stroke, stroke_fill=(17, 17, 17, 255))
    im.alpha_composite(patch.resize((w, h), Image.LANCZOS), (x0, y0))
    im.save(path)
    print("%s -> %s (글자 %dpx)" % (path, TEXT, size))


if __name__ == "__main__":
    for p in BOXES:
        redraw(p)
