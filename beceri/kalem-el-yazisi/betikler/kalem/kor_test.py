"""Kör test (1.1): gerçek el yazısı satırlarıyla Kalem'in aynı satırları yazdığı çıktıları karışık sırayla tek bir
PDF'e koyar. Hangisinin gerçek olduğu ayrı bir cevap anahtarında durur; kişi PDF'e bakıp üretilmiş sandığı
satırların numaralarını söyler, `puanla` ne kadar karıştırdığını hesaplar.

Adil olsun diye iki taraf aynı biçime getirilir: arka plan beyaza, mürekkep aynı koyu griye çevrilir, satırlar
aynı yüksekliğe ölçeklenir. Böylece renk, kâğıt dokusu ya da fotoğraf gölgesi ipucu olmaz; yalnızca yazının
kendisine bakılır. Her şey yereldir; fotoğraf ya da profil hiçbir yere gönderilmez.
"""
from __future__ import annotations

import io
import json
import random
from dataclasses import dataclass

import numpy as np
from PIL import Image
from pypdf import PdfWriter
from reportlab.lib.utils import ImageReader
from reportlab.pdfgen import canvas

from . import fotograf, korumalar
from . import yazici as yz
from .banka import HarfBankasi
from .goruntu import arka_plani_duzelt

MM = 72.0 / 25.4
A4 = (210.0, 297.0)
SATIR_YUKSEKLIGI_PX = 120  # PDF'teki her satır görüntüsünün ortak yüksekliği
MUREKKEP = 40  # ortak mürekkep tonu (0 siyah, 255 beyaz)


class KorTestHatasi(Exception):
    """Kullanıcıya olduğu gibi gösterilecek Türkçe hata."""


@dataclass
class Satir:
    metin: str
    gercek: bool
    goruntu: Image.Image  # "L", beyaz zemin üstünde koyu mürekkep


def _alfadan(alfa: np.ndarray) -> Image.Image:
    """0..1 mürekkep yoğunluğundan beyaz zemin, ortak tonlu mürekkep."""
    a = np.clip(alfa, 0.0, 1.0)
    a = np.where(a < 0.08, 0.0, a)  # kâğıt dokusu ve fotoğraf gürültüsü ipucu olmasın
    v = 255.0 - a * (255.0 - MUREKKEP)
    return Image.fromarray(np.round(v).astype(np.uint8), "L")


def _kirp(alfa: np.ndarray, pay: int = 6) -> np.ndarray | None:
    ys, xs = np.nonzero(alfa > 0.15)
    if xs.size == 0:
        return None
    y0, y1 = max(0, ys.min() - pay), min(alfa.shape[0], ys.max() + 1 + pay)
    x0, x1 = max(0, xs.min() - pay), min(alfa.shape[1], xs.max() + 1 + pay)
    return alfa[y0:y1, x0:x1]


def _ayni_boy(img: Image.Image) -> Image.Image:
    o = SATIR_YUKSEKLIGI_PX / img.height
    k = img.resize((max(1, round(img.width * o)), SATIR_YUKSEKLIGI_PX), Image.LANCZOS)
    return Image.fromarray(np.clip(np.asarray(k), MUREKKEP, 255).astype(np.uint8), "L")


def gercek_satirlar(foto: Image.Image, satirlar: list[str]) -> list[np.ndarray]:
    """Fotoğraftaki yazı satırlarını (yukarıdan aşağı) mürekkep yoğunluğu olarak keser.

    Kâğıt düzeltilir, gölge silinir; satırlar yatay mürekkep izdüşümündeki boşluklardan ayrılır. Bulunan bant
    sayısı metindeki satır sayısını tutmazsa hata verir (yanlış satırı yanlış metinle eşlememek için).
    """
    g, rapor = fotograf.hazirla(foto)
    if rapor.hata:
        raise KorTestHatasi(rapor.hata)
    n = arka_plani_duzelt(g).v.astype(np.float64)
    alfa = np.clip((0.85 - n) / 0.55, 0.0, 1.0)
    # Kenarlardaki kâğıt dışı karanlığı ve tek tük lekeleri sayma: satır izdüşümü yalnızca orta %90'dan.
    h, w = alfa.shape
    orta = alfa[:, int(w * 0.05): int(w * 0.95)]
    iz = (orta > 0.3).sum(axis=1).astype(np.float64)
    k = max(1, h // 300)
    iz = np.convolve(iz, np.ones(2 * k + 1) / (2 * k + 1), mode="same")
    esik = max(2.0, 0.08 * float(np.percentile(iz[iz > 0], 90)) if (iz > 0).any() else 2.0)
    dolu = iz > esik
    bantlar = []
    y = 0
    while y < h:
        if dolu[y]:
            b = y
            while y < h and dolu[y]:
                y += 1
            bantlar.append([b, y])
        y += 1
    if not bantlar:
        raise KorTestHatasi("Fotoğrafta yazı satırı bulunamadı.")
    # Çok yakın bantlar (i noktası, şapka, uzun kuyruk) aynı satırdır.
    boylar = sorted(b - a for a, b in bantlar)
    tipik = boylar[len(boylar) // 2]
    birlesik = [bantlar[0]]
    for a, b in bantlar[1:]:
        if a - birlesik[-1][1] < 0.35 * tipik or (b - a) < 0.3 * tipik:
            birlesik[-1][1] = b
        else:
            birlesik.append([a, b])
    if len(birlesik) != len(satirlar):
        # Kareli ya da çizgili kâğıtta kâğıdın kendi çizgileri de satır sayılır: satırlar o zaman Kalem'in kestiği
        # harflerden, sayfadaki yerlerine konarak kurulur (yalnızca yazının mürekkebi, kâğıt çizgisi yok).
        try:
            return harflerden_satirlar(foto, satirlar)
        except KorTestHatasi:
            pass
        raise KorTestHatasi(
            f"Fotoğrafta {len(birlesik)} satır bulundu ama metinde {len(satirlar)} satır var. Metni fotoğraftaki "
            "satır düzeniyle aynı yaz ya da yalnızca yazı alanını içeren bir fotoğraf kullan.")
    cikis = []
    for a, b in birlesik:
        pay = int(0.25 * (b - a))
        parca = _kirp(alfa[max(0, a - pay): min(h, b + pay)])
        if parca is None:
            raise KorTestHatasi("Bir satır boş çıktı; fotoğrafı daha net çek.")
        cikis.append(parca)
    return cikis


def _ayristir(foto: Image.Image, satirlar: list[str]):
    from . import ayristirici
    g, rapor = fotograf.hazirla(foto)
    if rapor.hata:
        raise KorTestHatasi(rapor.hata)
    s = ayristirici.ayristir(g, "\n".join(satirlar))
    if s.bulunan_satir_sayisi is not None and s.bulunan_satir_sayisi != len(satirlar):
        raise KorTestHatasi(f"Fotoğrafta {s.bulunan_satir_sayisi} yazı satırı bulundu ama metinde {len(satirlar)} satır var.")
    if len(s.satirlar) != len(satirlar) or not all(r.basarili for r in s.satirlar):
        eksik = [r.sira for r in s.satirlar if not r.basarili]
        raise KorTestHatasi(f"Fotoğraftaki satırlar metinle eşlenemedi (eşlenemeyen satırlar: {eksik}).")
    return s


def harflerden_satirlar(foto: Image.Image, satirlar: list[str]) -> list[np.ndarray]:
    """Her satırı, Kalem'in o satırdan kestiği harfleri sayfadaki yerlerine koyarak kurar (mürekkep yoğunluğu)."""
    s = _ayristir(foto, satirlar)
    cikis = []
    for ji in range(len(satirlar)):
        harfler = [g for g in s.glifler if g.konum is not None and g.konum[0] == ji]
        if not harfler:
            raise KorTestHatasi(f"{ji + 1}. satırda harf kesilemedi.")
        x0 = min(g.konum[1] for g in harfler); y0 = min(g.konum[2] for g in harfler)
        x1 = max(g.konum[1] + g.en for g in harfler); y1 = max(g.konum[2] + g.boy for g in harfler)
        tuval = np.zeros((y1 - y0, x1 - x0), np.float64)
        for g in harfler:
            x, y = g.konum[1] - x0, g.konum[2] - y0
            tuval[y:y + g.boy, x:x + g.en] = np.maximum(tuval[y:y + g.boy, x:x + g.en], g.alfa / 255.0)
        parca = _kirp(tuval)
        if parca is None:
            raise KorTestHatasi(f"{ji + 1}. satır boş çıktı.")
        cikis.append(parca)
    return cikis


def ayni_sayfa_profilleri(foto: Image.Image, satirlar: list[str], secim: list[int]) -> dict[int, HarfBankasi]:
    """Profil aynı sayfadan çıkarılacaksa: her seçilen satır için o satır dışarıda bırakılarak kurulan profil.
    Böylece üretilen satır, gerçek satırdaki yazılışın kopyası olamaz."""
    from . import stil as stl
    from .banka import Onay
    s = _ayristir(foto, satirlar)
    cikis = {}
    for ji in secim:
        b = HarfBankasi("kor-test", Onay("KENDI_YAZIM", "kor-test", 0))
        b.ekle([g for g in s.glifler if g.konum is not None and g.konum[0] != ji])
        if s.stil_olcumu.satirlar:
            b.stil = stl.birlestir([s.stil_olcumu])
        eksik = sorted({c for c in satirlar[ji].replace(" ", "") if c not in b.glifler})
        if eksik:
            raise KorTestHatasi(f"{ji + 1}. satırdaki {''.join(eksik)} sayfada başka yerde yok; bu satırı seçme.")
        cikis[ji] = b
    return cikis


def uretilmis_satir(banka: HarfBankasi, metin: str, tohum: int) -> np.ndarray:
    """Profil ile tek satır yazar ve mürekkep yoğunluğu olarak kırpar (damga açık kalır; görünmezdir)."""
    s = yz.yaz(banka, metin, yz.YaziAyari(sayfa_eni=4000, tohum=tohum))
    rgb = np.asarray(s.goruntu.convert("RGB")).astype(np.float64)
    kagit = np.median(rgb.reshape(-1, 3), axis=0)
    fark = np.clip((kagit - rgb).max(axis=2) / max(1.0, float(kagit.max() - 40)), 0.0, 1.0)
    parca = _kirp(fark)
    if parca is None:
        raise KorTestHatasi(f"Profil bu satırı yazamadı: {metin!r}")
    return parca


def hazirla(banka: HarfBankasi | None, foto: Image.Image, metin: str, tohum: int = 1,
            secim: list[int] | None = None) -> list[Satir]:
    """banka None ise profil aynı fotoğraftan, her satır için o satır dışarıda bırakılarak kurulur.
    secim: teste girecek satırların 0'dan başlayan sırası (yoksa hepsi)."""
    satirlar = [s.strip() for s in metin.replace("\r", "").split("\n") if s.strip()]
    for s in satirlar:
        hata = korumalar.metin_uygun_mu(s)
        if hata:
            raise KorTestHatasi(hata)
    secim = list(range(len(satirlar))) if secim is None else secim
    if any(not 0 <= i < len(satirlar) for i in secim):
        raise KorTestHatasi(f"Satır numaraları 1–{len(satirlar)} arasında olmalı.")
    gercek = gercek_satirlar(foto, satirlar)
    profiller = ayni_sayfa_profilleri(foto, satirlar, secim) if banka is None else {i: banka for i in secim}
    liste = [Satir(satirlar[i], True, _ayni_boy(_alfadan(gercek[i]))) for i in secim]
    liste += [Satir(satirlar[i], False, _ayni_boy(_alfadan(uretilmis_satir(profiller[i], satirlar[i], tohum + k))))
              for k, i in enumerate(secim)]
    random.Random(tohum).shuffle(liste)
    return liste


def pdf_yaz(liste: list[Satir], cikis, anahtar_yolu) -> None:
    """Numaralı satırları A4 sayfalara dizer; cevap anahtarını ayrı bir JSON dosyasına yazar."""
    tampon = io.BytesIO()
    c = canvas.Canvas(tampon, pagesize=(A4[0] * MM, A4[1] * MM))
    kenar, ust, aralik, yukseklik = 15 * MM, 20 * MM, 8 * MM, 14 * MM
    en_genis = A4[0] * MM - 2 * kenar - 12 * MM
    y = A4[1] * MM - ust
    c.setFont("Helvetica-Bold", 13)
    c.drawString(kenar, y, "Kalem kor testi: hangi satirlar uretilmis?")
    c.setFont("Helvetica", 9)
    c.drawString(kenar, y - 5 * MM, "Her satir ya gercek el yazisidir ya da Kalem'in uretimidir. Uretilmis sandiklarinin numaralarini yaz.")
    y -= 14 * MM
    for i, s in enumerate(liste, 1):
        g = s.goruntu
        h = yukseklik
        w = g.width * h / g.height
        if w > en_genis:
            h *= en_genis / w
            w = en_genis
        if y - h < 15 * MM:
            c.showPage()
            y = A4[1] * MM - ust
        c.setFont("Helvetica-Bold", 11)
        c.drawString(kenar, y - h / 2 - 3, f"{i}.")
        c.drawImage(ImageReader(g.convert("RGB")), kenar + 12 * MM, y - h, width=w, height=h)
        y -= h + aralik
    c.save()
    yazar = PdfWriter(clone_from=io.BytesIO(tampon.getvalue()))
    yazar.add_metadata({"/Producer": "Kalem (yerel, acik kaynak)",
                        "/Subject": "Kalem kor testi: gercek ve uretilmis satirlar karisik."})
    with open(cikis, "wb") as f:
        yazar.write(f)
    anahtar = {"satirlar": [{"no": i, "gercek": s.gercek, "metin": s.metin} for i, s in enumerate(liste, 1)]}
    with open(anahtar_yolu, "w", encoding="utf-8") as f:
        json.dump(anahtar, f, ensure_ascii=False, indent=2)


def puanla(anahtar: dict, uretilmis_sanilanlar: set[int]) -> dict:
    """Kişinin "üretilmiş" dediği numaralardan sonuç.

    - dogruluk: doğru sınıflanan satır oranı (yarı yarıya karışıksa %50 şans düzeyidir).
    - karisma: üretilmiş satırlardan gerçek sanılanların oranı (yol haritasındaki ölçüt).
    """
    satirlar = anahtar["satirlar"]
    numaralar = {s["no"] for s in satirlar}
    bilinmeyen = sorted(uretilmis_sanilanlar - numaralar)
    if bilinmeyen:
        raise KorTestHatasi(f"Testte olmayan numaralar: {bilinmeyen}")
    uretilmis = [s for s in satirlar if not s["gercek"]]
    dogru = sum(1 for s in satirlar if (s["no"] in uretilmis_sanilanlar) == (not s["gercek"]))
    karisan = sum(1 for s in uretilmis if s["no"] not in uretilmis_sanilanlar)
    return {
        "satir": len(satirlar),
        "dogru": dogru,
        "dogruluk": dogru / len(satirlar),
        "uretilmis": len(uretilmis),
        "gercek_sanilan_uretilmis": karisan,
        "karisma": karisan / max(1, len(uretilmis)),
    }
