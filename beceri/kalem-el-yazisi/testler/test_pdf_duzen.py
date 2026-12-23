"""B2: PDF'te yazı çizgisi ve hücre bulma, yazıyı oraya oturtma. 10 farklı sahte form (reportlab ile çizilir)."""
from __future__ import annotations

import io
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "betikler"))

import pytest  # noqa: E402
from reportlab.lib.pagesizes import A4  # noqa: E402
from reportlab.pdfgen import canvas  # noqa: E402

from kalem import pdf as kpdf  # noqa: E402

MM = 72.0 / 25.4
H = A4[1]


def _ust(y_mm):
    """Sol üstten mm -> reportlab y (pt, sol alttan)."""
    return H - y_mm * MM


def form_cizgiler(c):
    """1) Etiketli alt çizgiler (stroke)."""
    hedef = []
    for i, et in enumerate(["Ad:", "Soyad:", "Adres:", "Telefon:"]):
        y = 40 + i * 15
        c.drawString(20 * MM, _ust(y) + 1, et)
        c.line(45 * MM, _ust(y), 180 * MM, _ust(y))
        hedef.append(("cizgi", (45, y, 180)))
    return hedef


def form_ince_dikdortgen(c):
    """2) Çizgiler ince dolgulu dikdörtgen olarak (birçok PDF üreticisi böyle yapar)."""
    hedef = []
    for i in range(4):
        y = 50 + i * 12
        c.rect(30 * MM, _ust(y) - 0.3, 150 * MM, 0.6, stroke=0, fill=1)
        hedef.append(("cizgi", (30, y, 180)))
    return hedef


def _izgara(c, x0, y0, sutunlar, satirlar):
    """Sol üstten mm: sütun genişlikleri ve satır yükseklikleri listesi; çizgilerle ızgara çizer."""
    xs = [x0]
    for w in sutunlar:
        xs.append(xs[-1] + w)
    ys = [y0]
    for h in satirlar:
        ys.append(ys[-1] + h)
    for y in ys:
        c.line(xs[0] * MM, _ust(y), xs[-1] * MM, _ust(y))
    for x in xs:
        c.line(x * MM, _ust(ys[0]), x * MM, _ust(ys[-1]))
    return xs, ys


def form_tablo(c):
    """3) 3 sütun x 4 satır ızgara tablo."""
    xs, ys = _izgara(c, 20, 40, [50, 60, 60], [10, 10, 10, 10])
    return [("hucre", (xs[j], ys[i], xs[j + 1], ys[i + 1])) for i in range(4) for j in range(3)]


def form_kutular(c):
    """4) Her hücre ayrı çizilmiş dikdörtgen."""
    hedef = []
    for i in range(3):
        for j in range(2):
            x, y = 20 + j * 90, 40 + i * 20
            c.rect(x * MM, _ust(y + 15), 80 * MM, 15 * MM, stroke=1, fill=0)
            hedef.append(("hucre", (x, y, x + 80, y + 15)))
    return hedef


def form_birlesik_baslik(c):
    """5) Üst satırı birleşik (tek hücre) tablo."""
    c.line(20 * MM, _ust(40), 180 * MM, _ust(40))
    c.line(20 * MM, _ust(52), 180 * MM, _ust(52))
    c.line(20 * MM, _ust(64), 180 * MM, _ust(64))
    c.line(20 * MM, _ust(76), 180 * MM, _ust(76))
    c.line(20 * MM, _ust(40), 20 * MM, _ust(76))
    c.line(180 * MM, _ust(40), 180 * MM, _ust(76))
    c.line(100 * MM, _ust(52), 100 * MM, _ust(76))
    return [("hucre", (20, 40, 180, 52)), ("hucre", (20, 52, 100, 64)), ("hucre", (100, 52, 180, 64)),
            ("hucre", (20, 64, 100, 76)), ("hucre", (100, 64, 180, 76))]


def form_donusum(c):
    """6) Ölçek ve kaydırma (cm) altında çizilmiş çizgiler."""
    c.saveState()
    c.translate(10 * MM, -20 * MM)
    c.scale(1.2, 1.0)
    hedef = []
    for i in range(3):
        y = 70 + i * 14  # dönüşümden sonra sayfada: y aynı (+20 mm aşağı), x 10 + 1.2*x
        c.line(20 * MM, _ust(y), 120 * MM, _ust(y))
        hedef.append(("cizgi", (10 + 1.2 * 20, y + 20, 10 + 1.2 * 120)))
    c.restoreState()
    return hedef


def form_xobject(c):
    """7) Çizgiler bir form XObject'in içinde."""
    c.beginForm("satirlar")
    for i in range(3):
        c.line(25 * MM, _ust(60 + i * 13), 170 * MM, _ust(60 + i * 13))
    c.endForm()
    c.doForm("satirlar")
    return [("cizgi", (25, 60 + i * 13, 170)) for i in range(3)]


def form_etiketli_hucre(c):
    """8) Etiketi hücrenin içinde olan kutular."""
    hedef = []
    for i, et in enumerate(["Ad Soyad:", "E-posta:", "Okul:"]):
        y = 40 + i * 14
        c.rect(20 * MM, _ust(y + 12), 160 * MM, 12 * MM, stroke=1, fill=0)
        c.drawString(22 * MM, _ust(y + 7.5), et)
        hedef.append(("hucre", (20, y, 180, y + 12)))
    return hedef


def form_karisik_imza(c):
    """9) Çizgi + tablo + imza çizgisi (imza yerine yazılmaz)."""
    c.drawString(20 * MM, _ust(30) + 1, "Tarih:")
    c.line(40 * MM, _ust(30), 100 * MM, _ust(30))
    xs, ys = _izgara(c, 20, 45, [80, 80], [12, 12])
    c.drawString(20 * MM, _ust(100) + 1, "Imza:")  # standart yazı tipinde İ yok
    c.line(40 * MM, _ust(100), 100 * MM, _ust(100))
    return [("cizgi", (40, 30, 100))] + [("hucre", (xs[j], ys[i], xs[j + 1], ys[i + 1])) for i in range(2) for j in range(2)]


def form_cizgili_sayfa(c):
    """10) Çizgili defter sayfası: 8 mm aralıklı satırlar."""
    for i in range(25):
        y = 40 + i * 8
        c.setStrokeColorRGB(0.7, 0.8, 0.9)
        c.line(15 * MM, _ust(y), 195 * MM, _ust(y))
    return [("cizgi", (15, 40 + i * 8, 195)) for i in (2, 5, 9)]


FORMLAR = [form_cizgiler, form_ince_dikdortgen, form_tablo, form_kutular, form_birlesik_baslik, form_donusum,
           form_xobject, form_etiketli_hucre, form_karisik_imza, form_cizgili_sayfa]


def _pdf(form):
    t = io.BytesIO()
    c = canvas.Canvas(t, pagesize=A4)
    c.setFont("Helvetica", 10)
    hedef = form(c)
    c.showPage()
    c.save()
    return t.getvalue(), hedef


def _eslestir(bilgi, tur, h):
    """Hedefi incele çıktısındaki numarayla eşler."""
    if tur == "cizgi":
        x0, y, x1 = h
        for c in bilgi["cizgiler"]:
            if abs(c["y"] - y) < 1 and abs(c["x"] - x0) < 1.5 and abs(c["x"] + c["en"] - x1) < 1.5:
                return c
    else:
        x0, y0, x1, y1 = h
        for c in bilgi["hucreler"]:
            if abs(c["x"] - x0) < 1 and abs(c["y"] - y0) < 1 and abs(c["x"] + c["en"] - x1) < 1 and abs(c["y"] + c["boy"] - y1) < 1:
                return c
    return None


def _yerinde(r, tur, h):
    x, y, en, boy = r["x"], r["y"], r["en"], r["boy"]
    if tur == "cizgi":
        x0, cy, x1 = h
        # Yazı çizginin üstünde: altı çizgiye yakın (kuyruklar biraz aşabilir), çizginin uçları arasında.
        return x >= x0 - 0.5 and x + en <= x1 + 0.5 and y + boy <= cy + 1.5 and y + boy >= cy - 5 and y >= cy - 12
    x0, y0, x1, y1 = h
    return x >= x0 and y >= y0 and x + en <= x1 and y + boy <= y1


@pytest.fixture(scope="module")
def profil():
    import test_cekirdek
    return test_cekirdek.bitisik()[0]


def test_on_formda_yazilar_yerine_oturur(profil, tmp_path):
    toplam, yerinde, bulunan = 0, 0, 0
    imza_reddedildi = False
    for fi, form in enumerate(FORMLAR):
        veri, hedefler = _pdf(form)
        yol = tmp_path / f"form{fi}.pdf"
        yol.write_bytes(veri)
        bilgi = kpdf.incele(str(yol))
        yerlesimler = []
        for tur, h in hedefler:
            toplam += 1
            e = _eslestir(bilgi, tur, h)
            if e is None:
                continue
            bulunan += 1
            yerlesimler.append((tur, h, kpdf.Yerlesim(metin="Ali Veli 123", sayfa=1, **{tur: e[tur]})))
        if yerlesimler:
            r = kpdf.pdfe_yaz(profil, str(yol), [y for *_, y in yerlesimler], tmp_path / f"cikti{fi}.pdf")
            for (tur, h, _), ry in zip(yerlesimler, r["yazilan"]):
                yerinde += _yerinde(ry, tur, h)
        if form is form_karisik_imza:
            imza = [c for c in bilgi["cizgiler"] if c["imza_alani"]]
            assert len(imza) == 1
            try:
                kpdf.pdfe_yaz(profil, str(yol), [kpdf.Yerlesim(metin="x", sayfa=1, cizgi=imza[0]["cizgi"])],
                              tmp_path / "imza.pdf")
            except kpdf.KalemHatasi:
                imza_reddedildi = True
    print(json.dumps({"hedef": toplam, "bulunan": bulunan, "yerinde": yerinde}))
    assert imza_reddedildi
    assert bulunan / toplam >= 0.95, (bulunan, toplam)
    assert yerinde / toplam >= 0.95, (yerinde, toplam)


def test_tablo_disi_cizgi_hucre_kenari_sayilmaz():
    veri, _ = _pdf(form_tablo)
    bilgi = kpdf.incele(io.BytesIO(veri))
    assert bilgi["cizgiler"] == []
    assert len(bilgi["hucreler"]) == 12


# --- B2.1: taranmış (resim) formlar (K-31) ---

class PilTuval:
    """Formların kullandığı reportlab tuval çağrılarını bir PIL resmine çizer (taranmış form üretmek için)."""

    def __init__(self, dpi=200):
        from PIL import Image, ImageDraw
        self.o = dpi / 72.0
        self.img = Image.new("L", (round(A4[0] * self.o), round(A4[1] * self.o)), 255)
        self.d = ImageDraw.Draw(self.img)
        self.m = [1, 0, 0, 1, 0, 0]
        self.yigin = []
        self.formlar = {}
        self.kayit = None
        self.renk = 0

    def _p(self, x, y):
        a, b, c, d, e, f = self.m
        X, Y = a * x + c * y + e, b * x + d * y + f
        return X * self.o, (A4[1] - Y) * self.o

    def setFont(self, *_):
        pass

    def setStrokeColorRGB(self, r, g, b):
        self.renk = round(255 * (0.299 * r + 0.587 * g + 0.114 * b))

    def line(self, x0, y0, x1, y1):
        if self.kayit is not None:
            self.kayit.append(("line", x0, y0, x1, y1))
            return
        self.d.line([self._p(x0, y0), self._p(x1, y1)], fill=self.renk, width=max(1, round(0.8 * self.o)))

    def rect(self, x, y, w, h, stroke=1, fill=0):
        if self.kayit is not None:
            self.kayit.append(("rect", x, y, w, h, stroke, fill))
            return
        a, b = self._p(x, y), self._p(x + w, y + h)
        kutu = [min(a[0], b[0]), min(a[1], b[1]), max(a[0], b[0]), max(a[1], b[1])]
        if fill:
            self.d.rectangle(kutu, fill=self.renk)
        if stroke:
            self.d.rectangle(kutu, outline=self.renk, width=max(1, round(0.8 * self.o)))

    def drawString(self, x, y, t):
        X, Y = self._p(x, y)
        self.d.text((X, Y - 10 * self.o), t, fill=0, font_size=round(10 * self.o))

    def saveState(self):
        self.yigin.append(list(self.m))

    def restoreState(self):
        self.m = self.yigin.pop()

    def translate(self, x, y):
        a, b, c, d, e, f = self.m
        self.m = [a, b, c, d, a * x + c * y + e, b * x + d * y + f]

    def scale(self, sx, sy):
        a, b, c, d, e, f = self.m
        self.m = [a * sx, b * sx, c * sy, d * sy, e, f]

    def beginForm(self, ad):
        self.kayit = []
        self._ad = ad

    def endForm(self):
        self.formlar[self._ad], self.kayit = self.kayit, None

    def doForm(self, ad):
        for k in self.formlar[ad]:
            getattr(self, k[0])(*k[1:])


def _taranmis_pdf(form, aci=0.4, kalite=75, tohum=0):
    """Formu 200 dpi resim olarak çizer, hafif eğer, gürültü ve JPEG ekler, tam sayfa resim PDF'i yapar."""
    import numpy as np
    from PIL import Image
    from reportlab.lib.utils import ImageReader

    t = PilTuval()
    hedef = form(t)
    img = t.img.rotate(aci, resample=Image.BILINEAR, fillcolor=255)
    r = np.random.default_rng(tohum)
    a = np.asarray(img, np.float32) * 0.93 + 8 + r.normal(0, 6, (img.height, img.width))
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    b = io.BytesIO()
    img.save(b, "JPEG", quality=kalite)
    b.seek(0)
    o = io.BytesIO()
    c = canvas.Canvas(o, pagesize=A4)
    c.drawImage(ImageReader(b), 0, 0, A4[0], A4[1])
    c.showPage()
    c.save()
    return o.getvalue(), hedef


def _eslestir_tarama(bilgi, tur, h):
    """Taramada konumlar biraz oynar: çizgide 1,5 mm, hücrede 1,5 mm pay."""
    if tur == "cizgi":
        x0, y, x1 = h
        for c in bilgi["cizgiler"]:
            if abs(c["y"] - y) < 1.5 and abs(c["x"] - x0) < 2.5 and abs(c["x"] + c["en"] - x1) < 2.5:
                return c
    else:
        x0, y0, x1, y1 = h
        for c in bilgi["hucreler"]:
            if abs(c["x"] - x0) < 1.5 and abs(c["y"] - y0) < 1.5 and abs(c["x"] + c["en"] - x1) < 1.5 and abs(c["y"] + c["boy"] - y1) < 1.5:
                return c
    return None


def test_taranmis_formlarda_cizgi_ve_hucre_bulunur(profil, tmp_path):
    toplam = bulunan = yerinde = fazla = 0
    for fi, form in enumerate(FORMLAR):
        veri, hedefler = _taranmis_pdf(form, aci=(-0.5, 0.3, 0.6)[fi % 3], tohum=fi)
        yol = tmp_path / f"tarama{fi}.pdf"
        yol.write_bytes(veri)
        bilgi = kpdf.incele(str(yol))
        assert bilgi["sayfalar"][0]["taranmis"]
        yerlesimler = []
        eslesen = set()
        for tur, h in hedefler:
            toplam += 1
            e = _eslestir_tarama(bilgi, tur, h)
            if e is None:
                print("bulunamadı", form.__name__, tur, h)
                continue
            bulunan += 1
            eslesen.add((tur, e[tur]))
            yerlesimler.append((tur, h, kpdf.Yerlesim(metin="Ali Veli 123", sayfa=1, **{tur: e[tur]})))
        # Form çizgili defter sayfası değilse fazladan bulunan çizgi/hücre olmamalı.
        if form is not form_cizgili_sayfa:
            fazla += len(bilgi["cizgiler"]) + len(bilgi["hucreler"]) - len(eslesen)
        if yerlesimler:
            r = kpdf.pdfe_yaz(profil, str(yol), [y for *_, y in yerlesimler], tmp_path / f"tcikti{fi}.pdf")
            for (tur, h, _), ry in zip(yerlesimler, r["yazilan"]):
                ok = _yerinde_tarama(ry, tur, h)
                yerinde += ok
                if not ok:
                    print("yerinde değil", form.__name__, tur, h, ry)
        assert all(c["imza_alani"] is None for c in bilgi["cizgiler"] + bilgi["hucreler"])
    print(json.dumps({"hedef": toplam, "bulunan": bulunan, "yerinde": yerinde, "fazla": fazla}))
    assert bulunan / toplam >= 0.95, (bulunan, toplam)
    assert yerinde / toplam >= 0.95, (yerinde, toplam)


def _yerinde_tarama(r, tur, h):
    x, y, en, boy = r["x"], r["y"], r["en"], r["boy"]
    if tur == "cizgi":
        x0, cy, x1 = h
        return x >= x0 - 2 and x + en <= x1 + 2 and y + boy <= cy + 2 and y + boy >= cy - 5 and y >= cy - 12
    x0, y0, x1, y1 = h
    return x >= x0 - 1 and y >= y0 - 1 and x + en <= x1 + 1 and y + boy <= y1 + 1


def test_vektor_sayfada_taranmis_degil():
    veri, _ = _pdf(form_cizgiler)
    bilgi = kpdf.incele(io.BytesIO(veri))
    assert not bilgi["sayfalar"][0]["taranmis"]
