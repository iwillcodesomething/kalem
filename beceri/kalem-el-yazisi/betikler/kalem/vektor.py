"""V5: vuruşlardan vektör çizim (SVG, PDF) ve denetim için yeniden pikselleştirme (Kotlin: VektorCizim.kt, K-25)."""
from __future__ import annotations

import io
import math

import numpy as np

F32 = np.float32


def _kapsul(a, en, boy, p, q):
    r = max(p.kalinlik, q.kalinlik) / F32(2)
    px, py = p.x + F32(0.5), p.y + F32(0.5)
    qx, qy = q.x + F32(0.5), q.y + F32(0.5)
    x0 = max(0, int(math.floor(float(min(px, qx) - r - F32(1)))))
    x1 = min(en - 1, int(math.ceil(float(max(px, qx) + r + F32(1)))))
    y0 = max(0, int(math.floor(float(min(py, qy) - r - F32(1)))))
    y1 = min(boy - 1, int(math.ceil(float(max(py, qy) + r + F32(1)))))
    if x1 < x0 or y1 < y0:
        return
    vx, vy = qx - px, qy - py
    l2 = vx * vx + vy * vy
    cx = np.arange(x0, x1 + 1, dtype=F32)[None, :] + F32(0.5)
    cy = np.arange(y0, y1 + 1, dtype=F32)[:, None] + F32(0.5)
    if l2 <= F32(0):
        t = np.zeros((y1 - y0 + 1, x1 - x0 + 1), F32)
    else:
        t = np.clip(((cx - px) * vx + (cy - py) * vy) / l2, F32(0), F32(1))
    rr = (p.kalinlik + (q.kalinlik - p.kalinlik) * t) / F32(2)
    dx = cx - (px + t * vx)
    dy = cy - (py + t * vy)
    k = np.clip(rr + F32(0.5) - np.sqrt(dx * dx + dy * dy), F32(0), F32(1))
    bolge = a[y0: y1 + 1, x0: x1 + 1]
    np.maximum(bolge, k, out=bolge)


def rasterle(vuruslar, en: int, boy: int) -> np.ndarray:
    """Vuruşları kalınlıklarıyla (yuvarlak uçlu) en×boy alfa görüntüsüne çizer (0..1, düz dizi)."""
    a = np.zeros((boy, en), F32)
    for v in vuruslar:
        n = v.noktalar
        tek = np.zeros((boy, en), F32)
        if len(n) == 1:
            _kapsul(tek, en, boy, n[0], n[0])
        for k in range(1, len(n)):
            _kapsul(tek, en, boy, n[k - 1], n[k])
        m = tek > F32(0)
        a[m] = np.maximum(a[m], tek[m] * F32(v.koyuluk))
    return a.reshape(-1)


def _bulaniklastir(a, en, boy):
    x = a.reshape(boy, en).astype(np.float64)
    p = np.pad(x, 1)
    w = np.pad(np.ones_like(x), 1)
    t = np.zeros_like(x)
    n = np.zeros_like(x)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            k = (2 - abs(dx)) * (2 - abs(dy))
            t += p[1 + dy: 1 + dy + boy, 1 + dx: 1 + dx + en] * k
            n += w[1 + dy: 1 + dy + boy, 1 + dx: 1 + dx + en] * k
    return (t / n).reshape(-1)


def fark(a, b, en, boy, bulanik: bool) -> float:
    x = _bulaniklastir(a, en, boy) if bulanik else np.asarray(a, np.float64)
    y = _bulaniklastir(b, en, boy) if bulanik else np.asarray(b, np.float64)
    t = float(x.sum())
    return 0.0 if t <= 0 else float(np.abs(x - y).sum()) / t


class SayfaVurusu:
    """Sayfada tek bir vuruş: noktalar sayfa pikseli (merkez tam sayıda), kalınlık, ARGB renk, koyuluk."""
    __slots__ = ("x", "y", "kalinlik", "renk", "koyuluk")

    def __init__(self, x, y, kalinlik, renk, koyuluk):
        self.x = np.asarray(x, F32)
        self.y = np.asarray(y, F32)
        self.kalinlik = np.asarray(kalinlik, F32)
        self.renk = int(renk)
        self.koyuluk = F32(koyuluk)


class Parca:
    __slots__ = ("x", "y", "kalinlik", "renk", "koyuluk")

    def __init__(self, x, y, kalinlik, renk, koyuluk):
        self.x, self.y, self.kalinlik, self.renk, self.koyuluk = x, y, kalinlik, renk, koyuluk


def _sadelestir(x, y, a, b, tol):
    tut = [False] * (b - a + 1)
    tut[0] = tut[b - a] = True
    yigin = [(a, b)]
    while yigin:
        i, j = yigin.pop()
        if j - i < 2:
            continue
        vx, vy = x[j] - x[i], y[j] - y[i]
        l = F32(math.sqrt(float(vx * vx + vy * vy)))
        en_uzak, ek = F32(-1), -1
        for k in range(i + 1, j):
            if l < F32(1e-6):
                d = F32(math.sqrt(float((x[k] - x[i]) * (x[k] - x[i]) + (y[k] - y[i]) * (y[k] - y[i]))))
            else:
                d = abs((x[k] - x[i]) * vy - (y[k] - y[i]) * vx) / l
            if d > en_uzak:
                en_uzak, ek = d, k
        if en_uzak > tol:
            tut[ek - a] = True
            yigin.append((i, ek))
            yigin.append((ek, j))
    return [k for k in range(a, b + 1) if tut[k - a]]


def parcalar(v: SayfaVurusu) -> list:
    """Vuruşu sabit kalınlıklı, yuvarlak uçlu parçalara böler (Douglas–Peucker 0,35 piksel; kalınlık %15)."""
    n = v.x.size
    if n == 0:
        return []
    if n == 1:
        return [Parca(v.x[:1], v.y[:1], v.kalinlik[0], v.renk, v.koyuluk)]
    sonuc = []
    bas = 0
    while bas < n - 1:
        son = bas + 1
        top = v.kalinlik[bas] + v.kalinlik[son]
        say = 2
        while son + 1 < n:
            ort = top / F32(say)
            if abs(v.kalinlik[son + 1] - ort) > F32(0.15) * ort:
                break
            son += 1
            top += v.kalinlik[son]
            say += 1
        secili = _sadelestir(v.x, v.y, bas, son, F32(0.35))
        sonuc.append(Parca(v.x[secili], v.y[secili], top / F32(say), v.renk, v.koyuluk))
        bas = son
    return sonuc


def _renk(p: Parca):
    r, g, b = (p.renk >> 16) & 255, (p.renk >> 8) & 255, p.renk & 255

    def k(c):
        return min(255, max(0, int(F32(255) + F32(c - 255) * F32(p.koyuluk))))

    return k(r), k(g), k(b)


def _sayi(v) -> str:
    r = math.floor(float(F32(v)) * 100.0 + 0.5) / 100.0  # Java Math.round(double) ile aynı yuvarlama
    return str(int(r)) if r == math.floor(r) else repr(r)


def svg(vuruslar, en: int, boy: int, damga: bool) -> str:
    b = ['<?xml version="1.0" encoding="UTF-8"?>\n',
         f'<svg xmlns="http://www.w3.org/2000/svg" width="{en}" height="{boy}" viewBox="0 0 {en} {boy}">\n']
    if damga:
        b.append("<metadata>Kalem ile yapay olarak üretilmiş el yazısı taklidi; gerçek bir el yazısı değildir.</metadata>\n")
    b.append(f'<rect width="{en}" height="{boy}" fill="#ffffff"/>\n')
    b.append('<g fill="none" stroke-linecap="round" stroke-linejoin="round">\n')
    for v in vuruslar:
        for p in parcalar(v):
            r, g, bb = _renk(p)
            d = " ".join(("M" if k == 0 else "L") + _sayi(p.x[k] + F32(0.5)) + " " + _sayi(p.y[k] + F32(0.5))
                         for k in range(p.x.size))
            if p.x.size == 1:
                d += " l0 0"
            b.append(f'<path stroke="#{r:02x}{g:02x}{bb:02x}" stroke-width="{_sayi(p.kalinlik)}" d="{d}"/>\n')
    b.append("</g>\n</svg>\n")
    return "".join(b)


def pdf(vuruslar, en: int, boy: int, damga: bool) -> bytes:
    """Tek sayfalık vektör PDF (A4 genişliğinde, yükseklik içeriğe göre)."""
    olcek = F32(595.28) / F32(en)
    sh = F32(boy) * olcek
    c = [f"1 1 1 rg 0 0 {_sayi(595.28)} {_sayi(sh)} re f\n1 J 1 j\n"]
    for v in vuruslar:
        for p in parcalar(v):
            r, g, bb = _renk(p)
            c.append("%.3f %.3f %.3f RG %s w\n" % (float(F32(r) / F32(255)), float(F32(g) / F32(255)), float(F32(bb) / F32(255)),
                                                   _sayi(p.kalinlik * olcek)))
            for k in range(p.x.size):
                c.append(_sayi((p.x[k] + F32(0.5)) * olcek) + " " + _sayi(sh - (p.y[k] + F32(0.5)) * olcek) + (" m " if k == 0 else " l "))
            if p.x.size == 1:
                c.append(_sayi((p.x[0] + F32(0.5)) * olcek) + " " + _sayi(sh - (p.y[0] + F32(0.5)) * olcek) + " l ")
            c.append("S\n")
    icerik = "".join(c).encode("ascii")
    bilgi = "(Kalem - yapay uretim, el yazisi taklidi)" if damga else "(Kalem)"
    nesneler = [
        "<< /Type /Catalog /Pages 2 0 R >>",
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {_sayi(595.28)} {_sayi(sh)}] /Contents 4 0 R /Resources << >> >>",
        None,
        f"<< /Producer {bilgi} /Creator (Kalem) >>",
    ]
    o = io.BytesIO()
    o.write(b"%PDF-1.4\n")
    yerler = []
    for i, n in enumerate(nesneler):
        yerler.append(o.tell())
        o.write(f"{i + 1} 0 obj\n".encode())
        if n is not None:
            o.write(n.encode("ascii"))
        else:
            o.write(f"<< /Length {len(icerik)} >>\nstream\n".encode())
            o.write(icerik)
            o.write(b"\nendstream")
        o.write(b"\nendobj\n")
    xref = o.tell()
    o.write(f"xref\n0 {len(nesneler) + 1}\n0000000000 65535 f \n".encode())
    for y in yerler:
        o.write(f"{y:010d} 00000 n \n".encode())
    o.write(f"trailer\n<< /Size {len(nesneler) + 1} /Root 1 0 R /Info 5 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode())
    return o.getvalue()
