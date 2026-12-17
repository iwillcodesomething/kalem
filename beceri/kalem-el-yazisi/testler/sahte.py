"""Ölçüm için sahte "yazarlar": açık lisanslı (OFL) el yazısı yazı tipleri (Kotlin: Sahte.kt).

Gerçek kişilerin el yazısı repoya girmez. Her yazı tipi bir yazar sayılır; harfler tek tek, rastgele
eğim/ölçek/taban kaymasıyla çizilir, istenirse fotoğraf bozulmaları eklenir. Yazı tipleri depodaki
core/src/test/resources/yazitipleri klasöründen okunur (kopyalanmaz).
"""
from __future__ import annotations

import io
import math
import random
import sys
from dataclasses import dataclass
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

KOK = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "betikler"))

from kalem import goruntu as gr  # noqa: E402
from kalem.banka import Glif  # noqa: E402
from kalem.fotograf import homografi  # noqa: E402
from kalem.ornek_metin import TUM_KARAKTERLER  # noqa: E402

YAZI_TIPLERI = KOK / "core" / "src" / "test" / "resources" / "yazitipleri"
YAZARLAR = ["Caveat", "Kalam", "PatrickHand", "IndieFlower", "ArchitectsDaughter", "ShadowsIntoLight"]


@dataclass(frozen=True)
class Bozulma:
    aci: float = 0.0
    golge: float = 0.0
    gurultu: float = 0.0
    bulanik: int = 0


YOK = Bozulma()
HAFIF = Bozulma(aci=1.2, golge=0.25, gurultu=4.0)
KABA = Bozulma(aci=3.0, golge=0.45, gurultu=9.0, bulanik=1)

_onbellek: dict = {}


def yazi_tipi(ad: str, boyut: float) -> ImageFont.FreeTypeFont:
    a = (ad, round(boyut, 2))
    if a not in _onbellek:
        _onbellek[a] = ImageFont.truetype(str(YAZI_TIPLERI / f"{ad}.ttf"), boyut)
    return _onbellek[a]


def _harf_katmani(font, c: str, olcek: float, aci: float):
    """Tek harfin alfa katmanı: taban çizgisi başlangıcı (ox, oy) noktasında; döndürülmüş ve ölçeklenmiş."""
    boyut = int(font.size * 3) + 20
    k = Image.new("L", (boyut, boyut), 0)
    ox = oy = boyut // 2
    ImageDraw.Draw(k).text((ox, oy), c, font=font, fill=255, anchor="ls")
    # Java AffineTransform: translate, rotate(aci), scale(olcek). Ters eşleme: hedef -> kaynak.
    r = math.radians(aci)
    cs, sn = math.cos(r), math.sin(r)
    a, b = cs / olcek, sn / olcek
    d, e = -sn / olcek, cs / olcek
    c0 = ox - a * ox - b * oy
    f0 = oy - d * ox - e * oy
    return k.transform(k.size, Image.AFFINE, (a, b, c0, d, e, f0), resample=Image.BILINEAR), ox, oy


def sayfa(yazar: str, metin: str, tohum: int, bozulma: Bozulma = YOK, boyut: float = 70.0,
          harf_boslugu: float = 0.30, satir_egimi: float = 0.0) -> Image.Image:
    """Yazarın, verilen metni harfleri ayrı ayrı yazarak doldurduğu sayfa.

    harf_boslugu: harfler arası boşluk (yazı tipi boyunun oranı). satir_egimi: satır eğimi en çok ±derece
    (yalnızca V2 ölçümünde; 0 iken eski sayfalar aynen çıkar)."""
    rnd = random.Random(tohum)
    font = yazi_tipi(yazar, boyut)
    satirlar = metin.split("\n")
    en = 2400
    satir_yuk = int(boyut * 1.9)
    boy = satir_yuk * (len(satirlar) + 1) + 120
    alfa = np.zeros((boy, en), np.float32)
    for si, satir in enumerate(satirlar):
        x = 110 + rnd.random() * 20
        taban = 90 + satir_yuk * (si + 1) - satir_yuk * 0.3
        egim = math.radians((rnd.random() - 0.5) * 2 * satir_egimi) if satir_egimi > 0 else 0.0
        x0 = x
        for c in satir:
            if c == " ":
                x += boyut * 0.18
                continue
            aci = (rnd.random() - 0.5) * 6
            olcek = 1 + (rnd.random() - 0.5) * 0.12
            dy = (rnd.random() - 0.5) * boyut * 0.05
            k, ox, oy = _harf_katmani(font, c, olcek, aci)
            px, py = int(round(x)) - ox, int(round(taban + (x - x0) * egim + dy)) - oy
            ka = np.asarray(k, np.float32) / 255
            ya, yb = max(0, py), min(boy, py + ka.shape[0])
            xa, xb = max(0, px), min(en, px + ka.shape[1])
            if xb <= xa or yb <= ya:  # sayfa dışına taşan harf (Java2D gibi) kırpılır
                x += font.getlength(c) * olcek + boyut * harf_boslugu
                continue
            parca = ka[ya - py: yb - py, xa - px: xb - px]
            bolge = alfa[ya:yb, xa:xb]
            alfa[ya:yb, xa:xb] = bolge + parca * (1 - bolge)
            x += font.getlength(c) * olcek + boyut * harf_boslugu
    kagit = np.array([250, 249, 245], np.float32)
    murekkep = np.array([28, 40, 110], np.float32)
    rgb = kagit * (1 - alfa[..., None]) + murekkep * alfa[..., None]
    img = Image.fromarray(np.clip(rgb + 0.5, 0, 255).astype(np.uint8), "RGB")
    return boz(img, bozulma, rnd)


def boz(img: Image.Image, b: Bozulma, rnd: random.Random) -> Image.Image:
    if b == YOK:
        return img
    a = np.asarray(img, np.float32) / 255
    boy, en = a.shape[:2]
    kanallar = []
    for k in range(3):
        g = gr.dondur(gr.GriGoruntu(en, boy, a[..., k]), -b.aci, 0.98)
        if b.bulanik > 0:
            g = gr.kutu_bulanik(g, b.bulanik)
        kanallar.append(g.v)
    ga = rnd.random() * 6.28
    xs = (np.arange(en) / en - 0.5)[None, :]
    ys = (np.arange(boy) / boy - 0.5)[:, None]
    isik = 1 - b.golge * ((xs * math.cos(ga) + ys * math.sin(ga)) + 0.5)
    np_rnd = np.random.default_rng(rnd.randrange(2 ** 32))
    n = np_rnd.standard_normal((boy, en)) * b.gurultu
    cikis = np.stack([np.clip(np.trunc(k * 255 * isik + n), 0, 255) for k in kanallar], axis=-1)
    return Image.fromarray(cikis.astype(np.uint8), "RGB")


def jpeg(img: Image.Image, kalite: int = 85) -> Image.Image:
    o = io.BytesIO()
    img.save(o, "JPEG", quality=kalite)
    o.seek(0)
    return Image.open(o).convert("RGB")


def telefon_fotografi(sayfa_img: Image.Image, tohum: int, karanlik: float = 0.0) -> Image.Image:
    """Sayfayı masa üstünde, telefonla eğik açıdan çekilmiş gibi gösterir: koyu masa, perspektif, lamba ışığı."""
    rnd = random.Random(tohum)
    en, boy = 2600, 2200
    kaynak = np.asarray(sayfa_img.convert("RGB"), np.float32)
    sh, sw = kaynak.shape[:2]

    def j():
        return (rnd.random() - 0.5) * 120

    kose = [(330 + j(), 360 + j()), (2270 + j(), 300 + j()), (2380 + j(), 1880 + j()), (220 + j(), 1820 + j())]
    h = homografi(kose, [(0, 0), (1, 0), (1, 1), (0, 1)])
    x = np.arange(en, dtype=np.float64)[None, :]
    y = np.arange(boy, dtype=np.float64)[:, None]
    w = h[6] * x + h[7] * y + 1
    u = (h[0] * x + h[1] * y + h[2]) / w
    v = (h[3] * x + h[4] * y + h[5]) / w
    icinde = (u >= 0) & (u <= 1) & (v >= 0) & (v <= 1)
    ui = np.clip((u * (sw - 1)).astype(np.int64), 0, sw - 1)
    vi = np.clip((v * (sh - 1)).astype(np.int64), 0, sh - 1)
    kagit = kaynak[vi, ui]
    dalga = 12 * np.sin(y / 23 + np.sin(x / 300) * 3)
    masa = np.stack([95 + dalga, 68 + dalga * 0.8, 48 + dalga * 0.6], axis=-1)
    renk = np.where(icinde[..., None], kagit, masa)
    isik = (1 - karanlik) * (1 - 0.35 * (x / en) * (y / boy))
    n = np.random.default_rng(tohum).standard_normal((boy, en)) * 5
    carpan = np.array([1.02, 0.97, 0.88])
    cikis = np.clip(np.trunc(renk * isik[..., None] * carpan + n[..., None]), 0, 255).astype(np.uint8)
    return jpeg(Image.fromarray(cikis, "RGB"), 85)


def kareli_defter_fotografi(sayfa_img: Image.Image, tohum: int) -> Image.Image:
    """Kareli defter sayfasının ekranı dolduran fotoğrafı: kare çizgileri, spiral delikleri, kablo, soluk kalem."""
    rnd = random.Random(tohum)
    kaynak = np.asarray(sayfa_img.convert("RGB"), np.float32)[..., 2]
    sh, sw = kaynak.shape
    pay = int(sw * 0.10)
    en, boy = sw + pay, sh
    kare = max(12, sw // 40)
    x = np.arange(en)[None, :]
    y = np.arange(boy)[:, None]
    v = np.full((boy, en), 235.0)
    v[((x - pay) % kare == 0) | (y % kare == 0)] = 214.0
    serit = [(rnd.randrange(boy), rnd.randrange(boy // 30, boy // 12)) for _ in range(4)]
    mur = np.zeros((boy, en))
    mur[:, pay:] = 1 - kaynak / 255
    sx = x - pay
    soluk = np.zeros((boy, en), bool)
    for u, k in serit:
        soluk |= (y >= u) & (y < u + k) & (sx % 7 < 4)
    koyuluk = np.where(soluk, 0.38, 0.85)
    v = np.where(sx >= 0, np.minimum(v, 235 * (1 - koyuluk * mur)), v)
    dx = (x - pay * 0.35) / (pay * 0.18)
    dy = ((y % (kare * 2)) - kare) / (kare * 0.45)
    v[(dx * dx + dy * dy) < 1] = 25.0
    kx = en * 0.82 + 60 * np.sin(y / 140)
    kablo = np.abs(x - kx) < 9
    v = np.where(kablo, 18 + 10 * np.abs(x - kx) / 9, v)
    isik = 1 - 0.4 * (x / en) * (y / boy)
    n = np.random.default_rng(tohum).standard_normal((boy, en)) * 4
    g = np.clip(np.trunc(v * isik + n), 0, 255).astype(np.uint8)
    return jpeg(Image.fromarray(np.stack([g, g, g], -1), "RGB"), 85)


# --- Doğru atanma ölçümü (Kotlin: Benzerlik + dogruAtanan) --------------------

BOYUT = 32


def vektor(g: Glif) -> np.ndarray:
    a = g.alfa.astype(np.float32) / 255
    yy, xx = np.nonzero(a > 0.1)
    v = np.zeros((BOYUT, BOYUT), np.float32)
    if yy.size == 0:
        return v
    x0, x1, y0, y1 = xx.min(), xx.max(), yy.min(), yy.max()
    w, h = x1 - x0 + 1, y1 - y0 + 1
    olcek = (BOYUT - 4) / max(w, h)
    ox = (BOYUT - w * olcek) / 2
    oy = (BOYUT - h * olcek) / 2
    adim = max(1, int(1 / olcek))
    t = np.zeros((BOYUT, BOYUT), np.float32)
    X = np.arange(BOYUT)[None, :]
    Y = np.arange(BOYUT)[:, None]
    sx0 = x0 + (X - ox) / olcek
    sy0 = y0 + (Y - oy) / olcek
    for j in range(adim):
        for i in range(adim):
            sx = np.trunc(sx0 + (i + 0.5) / olcek / adim).astype(int) * np.ones_like(Y)
            sy = np.trunc(sy0 + (j + 0.5) / olcek / adim).astype(int) * np.ones_like(X)
            ic = (sx >= x0) & (sx <= x1) & (sy >= y0) & (sy <= y1)
            t += np.where(ic, a[np.clip(sy, 0, g.boy - 1), np.clip(sx, 0, g.en - 1)], 0)
    v = t / (adim * adim)
    # Hafif bulanıklaştırma (merkez ağırlığı 2).
    p = np.pad(v, 1)
    say = np.pad(np.ones_like(v), 1)
    top = v * 2
    n = np.full_like(v, 2)
    for dy in range(3):
        for dx in range(3):
            if dy == 1 and dx == 1:
                continue
            top = top + p[dy: dy + BOYUT, dx: dx + BOYUT]
            n = n + say[dy: dy + BOYUT, dx: dx + BOYUT]
    return (top / n).reshape(-1)


def ncc(a: np.ndarray, b: np.ndarray) -> float:
    da = a - a.mean()
    db = b - b.mean()
    aa, bb = float((da * da).sum()), float((db * db).sum())
    if aa <= 1e-9 or bb <= 1e-9:
        return 0.0
    return float((da * db).sum() / math.sqrt(aa * bb))


def temiz_glif(yazar: str, c: str) -> Glif:
    k = Image.new("L", (200, 200), 0)
    ImageDraw.Draw(k).text((60, 130), c, font=yazi_tipi(yazar, 70.0), fill=255, anchor="ls")
    return Glif(c, 200, 200, np.asarray(k, np.uint8), 130.0, 30.0, 0)


_AILELER = ["oO0", "cC", "sS", "uU", "vV", "wW", "xX", "zZ", "çÇ", "şŞ", "öÖ", "üÜ", "pP", "kK", "lI1|ı", ".,'",
            "jJ", "(", ")"]
_temiz_onbellek: dict = {}


def dogru_atanan(yazar: str, glifler) -> int:
    """Kesilen her harfi yazı tipinin temiz glifleriyle karşılaştırır; en benzeri atanan karakterse doğru sayar."""
    if yazar not in _temiz_onbellek:
        karakterler = list(dict.fromkeys(c for c in TUM_KARAKTERLER if not c.isspace()))
        _temiz_onbellek[yazar] = {c: vektor(temiz_glif(yazar, c)) for c in karakterler}
    temiz = _temiz_onbellek[yazar]
    dogru = 0
    for g in glifler:
        v = vektor(g)
        en_iyi = max(temiz, key=lambda c: ncc(v, temiz[c]))
        if en_iyi == g.karakter or any(en_iyi in a and g.karakter in a for a in _AILELER):
            dogru += 1
    return dogru
