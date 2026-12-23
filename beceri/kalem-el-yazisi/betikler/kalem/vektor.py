"""V5: vuruşlardan ve harf dolgularından vektör çizim (SVG, PDF) ve denetim için yeniden pikselleştirme (Kotlin: VektorCizim.kt, K-25, K-27)."""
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
    __slots__ = ("x", "y", "kalinlik", "renk", "koyuluk", "bag")

    def __init__(self, x, y, kalinlik, renk, koyuluk, bag=False):
        self.bag = bool(bag)  # harfler arası bağ çizgisi
        self.x = np.asarray(x, F32)
        self.y = np.asarray(y, F32)
        self.kalinlik = np.asarray(kalinlik, F32)
        self.renk = int(renk)
        self.koyuluk = F32(koyuluk)


class SayfaDolgu:
    """Sayfada bir harfin dolu biçiminin bir katmanı: kapalı çokgenler (x y sırayla, sayfa pikseli), çift-tek kuralıyla."""
    __slots__ = ("konturlar", "renk", "koyuluk", "harf")

    def __init__(self, konturlar, renk, koyuluk, harf=0):
        self.konturlar = [np.asarray(k, F32) for k in konturlar]
        self.renk = int(renk)
        self.koyuluk = F32(koyuluk)
        self.harf = int(harf)


KATMAN = 4  # dolgu katmanı sayısı (K-27)
SADE = F32(0.1)  # kontur sadeleştirme payı (piksel)


def _sadelestir_kapali(x, y, tol):
    n = x.size
    if n < 8:
        return list(range(n))
    uzak, d = 0, F32(-1)
    for k in range(1, n):
        dd = (x[k] - x[0]) * (x[k] - x[0]) + (y[k] - y[0]) * (y[k] - y[0])
        if dd > d:
            d, uzak = dd, k
    xx = np.concatenate([x, x[:1]])
    yy = np.concatenate([y, y[:1]])
    a = _sadelestir(xx, yy, 0, uzak, tol)
    b = _sadelestir(xx, yy, uzak, n, tol)
    return a + b[1:-1]


def konturlar(g, esik) -> list:
    """Glif alfa ızgarasının esik eş-değer eğrileri (kare yürüyüşü), kapalı ve sadeleştirilmiş (Kotlin: konturlar)."""
    en, boy = g.en, g.boy
    esik = F32(esik)
    al = np.asarray(g.alfa, np.uint8).reshape(boy, en).astype(F32) / F32(255)
    p = np.zeros((boy + 2, en + 2), F32)
    p[1:-1, 1:-1] = al
    w = en + 2

    def a(x, y):
        return p[y + 1, x + 1]

    def kenar_no(x, y, dikey):
        return 2 * ((y + 1) * w + (x + 1)) + (1 if dikey else 0)

    nokta = {}
    komsu = {}

    def bagla(pp, qq):
        for u, v in ((pp, qq), (qq, pp)):
            l = komsu.get(u)
            if l is None:
                komsu[u] = [v, -1]
            elif l[1] == -1:
                l[1] = v

    def kesisim(x0, y0, x1, y1, dikey):
        k = kenar_no(x0, y0, dikey)
        if k not in nokta:
            v0, v1 = a(x0, y0), a(x1, y1)
            t = F32(0.5) if v1 == v0 else min(F32(1), max(F32(0), (esik - v0) / (v1 - v0)))
            nokta[k] = (F32(x0) + F32(x1 - x0) * t, F32(y0) + F32(y1 - y0) * t)
        return k

    for y in range(-1, boy):
        for x in range(-1, en):
            v00, v10, v11, v01 = a(x, y), a(x + 1, y), a(x + 1, y + 1), a(x, y + 1)
            kod = (1 if v00 >= esik else 0) | (2 if v10 >= esik else 0) | (4 if v11 >= esik else 0) | (8 if v01 >= esik else 0)
            if kod == 0 or kod == 15:
                continue
            ust = lambda: kesisim(x, y, x + 1, y, False)  # noqa: E731
            alt = lambda: kesisim(x, y + 1, x + 1, y + 1, False)  # noqa: E731
            sol = lambda: kesisim(x, y, x, y + 1, True)  # noqa: E731
            sag = lambda: kesisim(x + 1, y, x + 1, y + 1, True)  # noqa: E731
            if kod in (1, 14):
                bagla(sol(), ust())
            elif kod in (2, 13):
                bagla(ust(), sag())
            elif kod in (3, 12):
                bagla(sol(), sag())
            elif kod in (4, 11):
                bagla(sag(), alt())
            elif kod in (6, 9):
                bagla(ust(), alt())
            elif kod in (7, 8):
                bagla(sol(), alt())
            else:  # eyer: ortadaki ortalamaya göre
                orta = (v00 + v10 + v11 + v01) / F32(4) >= esik
                if (kod == 5) == orta:
                    bagla(sol(), alt())
                    bagla(ust(), sag())
                else:
                    bagla(sol(), ust())
                    bagla(sag(), alt())
    gezildi = set()
    sonuc = []
    for bas in sorted(komsu):
        if bas in gezildi:
            continue
        yol = []
        onceki, su = -1, bas
        while su not in gezildi:
            gezildi.add(su)
            yol.append(su)
            l = komsu[su]
            sonraki = l[0] if l[0] != onceki else l[1]
            if sonraki == -1:
                break
            onceki, su = su, sonraki
        if len(yol) < 3:
            continue
        xs = np.array([nokta[k][0] for k in yol], F32)
        ys = np.array([nokta[k][1] for k in yol], F32)
        secili = _sadelestir_kapali(xs, ys, SADE)
        if len(secili) < 3:
            continue
        o = np.empty(2 * len(secili), F32)
        o[0::2] = xs[secili]
        o[1::2] = ys[secili]
        sonuc.append(o)
    return sonuc


def katmanlar(g) -> list:
    """Harfin katmanları, açıktan koyuya: (eşik, ton, konturlar). Tonlar mürekkep değerlerinin KATMAN düzeyli en iyi
    nicemlemesi (Lloyd-Max), eşikler komşu tonların ortası, ilki en açık tonun yarısı (Kotlin: katmanlar)."""
    h = [int(c) for c in np.bincount(np.asarray(g.alfa, np.uint8).ravel(), minlength=256)]
    for v in range(9):
        h[v] = 0
    n = KATMAN
    top = sum(h)
    if top == 0:
        return []
    ton = [0.0] * n
    b, j = 0, 0
    for v in range(256):
        b += h[v]
        while j < n and b * (2 * n) >= top * (2 * j + 1):
            ton[j] = float(v)
            j += 1
    esik = [0.0] * n
    for _ in range(30):
        esik[0] = ton[0] / 2.0
        for j in range(1, n):
            esik[j] = (ton[j - 1] + ton[j]) / 2.0
        for j in range(n):
            alt = esik[j]
            ust = (ton[j] + ton[j + 1]) / 2.0 if j + 1 < n else 256.0
            t = sy = 0
            for v in range(256):
                if alt <= v < ust:
                    t += h[v]
                    sy += h[v] * v
            if t > 0:
                ton[j] = sy / t
    esik[0] = ton[0] / 2.0
    for j in range(1, n):
        esik[j] = (ton[j - 1] + ton[j]) / 2.0
    sonuc = []
    for j in range(n):
        e = F32(esik[j] / 255.0)
        sonuc.append((e, F32(ton[j] / 255.0), konturlar(g, e)))
    return sonuc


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


def _sayi1(v) -> str:
    r = int(math.floor(float(F32(v)) * 10.0 + 0.5))
    return str(r // 10) if r % 10 == 0 else repr(r / 10.0)


def _sayi(v) -> str:
    r = math.floor(float(F32(v)) * 100.0 + 0.5) / 100.0  # Java Math.round(double) ile aynı yuvarlama
    return str(int(r)) if r == math.floor(r) else repr(r)


def svg(vuruslar, en: int, boy: int, damga: bool, dolgular=None) -> str:
    b = ['<?xml version="1.0" encoding="UTF-8"?>\n',
         f'<svg xmlns="http://www.w3.org/2000/svg" width="{en}" height="{boy}" viewBox="0 0 {en} {boy}">\n']
    if damga:
        b.append("<metadata>Kalem ile yapay olarak üretilmiş el yazısı taklidi; gerçek bir el yazısı değildir.</metadata>\n")
    b.append(f'<rect width="{en}" height="{boy}" fill="#ffffff"/>\n')
    # Harfler dolu biçimleriyle (piksel çıktıyla aynı görünüm), bağ çizgileri vuruş olarak (K-27).
    for dl in dolgular or []:
        if not dl.konturlar:
            continue
        r, g, bb = _renk(Parca(None, None, F32(0), dl.renk, dl.koyuluk))
        d = " ".join("".join(("M" if j == 0 else "L") + _sayi1(k[2 * j] + F32(0.5)) + " " + _sayi1(k[2 * j + 1] + F32(0.5))
                             for j in range(k.size // 2)) + "Z" for k in dl.konturlar)
        b.append(f'<path fill="#{r:02x}{g:02x}{bb:02x}" fill-rule="evenodd" d="{d}"/>\n')
    b.append('<g fill="none" stroke-linecap="round" stroke-linejoin="round">\n')
    for v in _cizilecek(vuruslar, dolgular):
        for p in parcalar(v):
            r, g, bb = _renk(p)
            d = " ".join(("M" if k == 0 else "L") + _sayi(p.x[k] + F32(0.5)) + " " + _sayi(p.y[k] + F32(0.5))
                         for k in range(p.x.size))
            if p.x.size == 1:
                d += " l0 0"
            b.append(f'<path stroke="#{r:02x}{g:02x}{bb:02x}" stroke-width="{_sayi(p.kalinlik)}" d="{d}"/>\n')
    b.append("</g>\n</svg>\n")
    return "".join(b)


def _cizilecek(vuruslar, dolgular):
    """Dolgu varsa yalnızca bağ çizgileri vuruş olarak çizilir."""
    return [v for v in vuruslar if not dolgular or v.bag]


def pdf(vuruslar, en: int, boy: int, damga: bool, dolgular=None) -> bytes:
    """Tek sayfalık vektör PDF (A4 genişliğinde, yükseklik içeriğe göre)."""
    olcek = F32(595.28) / F32(en)
    sh = F32(boy) * olcek
    c = [f"1 1 1 rg 0 0 {_sayi(595.28)} {_sayi(sh)} re f\n1 J 1 j\n"]
    for dl in dolgular or []:
        if not dl.konturlar:
            continue
        r, g, bb = _renk(Parca(None, None, F32(0), dl.renk, dl.koyuluk))
        c.append("%.3f %.3f %.3f rg\n" % (float(F32(r) / F32(255)), float(F32(g) / F32(255)), float(F32(bb) / F32(255))))
        for k in dl.konturlar:
            for j in range(k.size // 2):
                c.append(_sayi((k[2 * j] + F32(0.5)) * olcek) + " " + _sayi(sh - (k[2 * j + 1] + F32(0.5)) * olcek) + (" m " if j == 0 else " l "))
            c.append("h ")
        c.append("f*\n")
    for v in _cizilecek(vuruslar, dolgular):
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
