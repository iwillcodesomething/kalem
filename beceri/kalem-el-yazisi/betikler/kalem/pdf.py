"""El yazısını PDF'e koyar: yeni PDF üretir ya da var olan PDF'in sayfalarına, verilen konum ve
form alanlarına yazar. İnternet ya da dış hizmet kullanılmaz (pypdf + reportlab).

Koordinatlar kullanıcı için sayfanın SOL ÜST köşesinden milimetredir; PDF'in kendi sistemi (sol alt,
punto) içeride çevrilir.
"""
from __future__ import annotations

import io
from dataclasses import dataclass, replace

import numpy as np
from PIL import Image
from pypdf import PdfReader, PdfWriter, Transformation
from pypdf.errors import DependencyError, FileNotDecryptedError
from pypdf.generic import NameObject, TextStringObject
from reportlab.lib.utils import ImageReader
from reportlab.pdfgen import canvas

from . import korumalar, pdf_duzen
from . import yazici as yz
from .banka import HarfBankasi

MM = 72.0 / 25.4  # 1 mm = 2.8346 punto
A4 = (210.0, 297.0)
URETIM_KAYDI = "Bu belgedeki el yazisi Kalem ile yapay olarak uretilmistir; gercek el yazisi degildir."
IMZA_ALAN_SOZCUKLERI = ("imza", "signature", "sign", "paraf", "unterschrift", "firma")


class KalemHatasi(Exception):
    """Kullanıcıya olduğu gibi gösterilecek Türkçe hata."""


def _oku(pdf) -> PdfReader:
    """PDF'i açar. Resmî kurumların boş formları çoğu zaman yalnız sahip parolasıyla (açma parolası boş) AES ile
    şifrelidir: boş parolayla açılır. Açma parolası isteyen PDF'e Kalem yazmaz."""
    r = PdfReader(pdf)
    if r.is_encrypted:
        try:
            if not r.decrypt(""):
                raise KalemHatasi("Bu PDF açma parolasıyla korunuyor; Kalem parolalı PDF'e yazmaz.")
            r.pages[0].get_contents()  # şifre çözücü burada gerekir
        except (DependencyError, NotImplementedError) as e:
            raise KalemHatasi("Bu PDF şifreli (AES). Açmak için şu kütüphane gerekir: "
                              "python3 -m pip install -r gereksinimler.txt (cryptography).") from e
        except FileNotDecryptedError as e:
            raise KalemHatasi("Bu PDF açma parolasıyla korunuyor; Kalem parolalı PDF'e yazmaz.") from e
    return r


# ------------------------------------------------------------------ ortak

def _denetle(metin: str):
    hata = korumalar.metin_uygun_mu(metin)
    if hata:
        raise KalemHatasi(hata)


def _kirp(rgba: Image.Image, pay: int = 2) -> Image.Image | None:
    a = np.asarray(rgba)[:, :, 3]
    ys, xs = np.nonzero(a > 8)
    if len(xs) == 0:
        return None
    x0, x1 = max(0, xs.min() - pay), min(rgba.width, xs.max() + 1 + pay)
    y0, y1 = max(0, ys.min() - pay), min(rgba.height, ys.max() + 1 + pay)
    return rgba.crop((x0, y0, x1, y1))


def _meta(yazar: PdfWriter, damga: bool):
    if not damga:
        return
    yazar.add_metadata({
        "/Producer": "Kalem (yerel, acik kaynak)",
        "/KalemUretimi": URETIM_KAYDI,
        "/Subject": URETIM_KAYDI,
    })


# ------------------------------------------------------------------ yeni PDF

def yeni_pdf(banka: HarfBankasi, metin: str, cikis, ayar: yz.YaziAyari | None = None,
             sayfa_mm: tuple[float, float] = A4) -> dict:
    """Metni el yazısıyla yazıp sayfalara böler; her sayfa tam sayfa görüntü olarak gömülür
    (görünmez damga açıksa görüntünün içindedir)."""
    _denetle(metin)
    ayar = ayar or yz.YaziAyari()
    s = yz.yaz(banka, metin, ayar)
    img = s.goruntu.convert("RGB")
    en_mm, boy_mm = sayfa_mm
    sayfa_px = int(round(img.width * boy_mm / en_mm))
    parcalar = _sayfalara_bol(img, sayfa_px)
    tampon = io.BytesIO()
    c = canvas.Canvas(tampon, pagesize=(en_mm * MM, boy_mm * MM))
    for p, bosluk in parcalar:
        tam = Image.new("RGB", (img.width, sayfa_px), img.getpixel((2, 2)))
        tam.paste(p, (0, bosluk))
        b = io.BytesIO()
        tam.save(b, "PNG")  # kayıpsız: görünmez damga bozulmasın
        b.seek(0)
        c.drawImage(ImageReader(b), 0, 0, en_mm * MM, boy_mm * MM)
        c.showPage()
    c.save()
    tampon.seek(0)
    yazar = PdfWriter(clone_from=PdfReader(tampon))
    _meta(yazar, ayar.damga)
    _kaydet(yazar, cikis)
    return {"sayfa": len(parcalar), "eksikler": s.eksikler, "yedekler": s.yedekler}


def _sayfalara_bol(img: Image.Image, sayfa_px: int) -> list[tuple[Image.Image, int]]:
    """Görüntüyü sayfalara, satırların arasındaki boş yerlerden keser. Döner: (parça, sayfadaki üst boşluk)."""
    if img.height <= sayfa_px:
        return [(img, 0)]
    gri = np.asarray(img.convert("L"), dtype=np.int16)
    zemin = np.median(gri[:, :8])
    dolu = (np.abs(gri - zemin) > 80).sum(axis=1) > 0  # mürekkep olan satırlar (çizgili kâğıdın çizgileri sayılmaz)
    ust_pay = int(sayfa_px * 0.06)  # ikinci sayfadan sonra üst boşluk
    parcalar, y = [], 0
    while True:
        bosluk = 0 if not parcalar else ust_pay
        sinir = y + sayfa_px - bosluk - int(sayfa_px * 0.04)
        if img.height <= sinir:
            parcalar.append((img.crop((0, y, img.width, img.height)), bosluk))
            return parcalar
        kes = sinir
        for k in range(sinir, y + sayfa_px // 3, -1):
            if not dolu[max(0, k - 6):k + 6].any():
                kes = k
                break
        parcalar.append((img.crop((0, y, img.width, kes)), bosluk))
        y = kes
        while y < img.height and not dolu[y]:
            y += 1  # sonraki sayfa boşlukla değil yazıyla başlasın
        if y >= img.height:
            return parcalar


# ------------------------------------------------------------------ var olan PDF

@dataclass
class Yerlesim:
    """Var olan PDF'e konacak bir yazı. Ya alan (form alanı adı) ya da sayfa+x+y verilir."""
    metin: str
    sayfa: int = 1  # 1'den başlar
    x: float | None = None  # mm, sayfanın sol kenarından
    y: float | None = None  # mm, sayfanın üst kenarından (kutunun üstü)
    en: float | None = None  # mm; verilmezse sayfa sağ kenarına 15 mm kalana kadar
    boy: float | None = None  # mm; verilirse yazı bu kutuya sığdırılır
    alan: str | None = None  # form alanı adı
    cizgi: int | None = None  # B2: sayfadaki yazı çizgisinin numarası (incele'deki "cizgiler")
    hucre: int | None = None  # B2: sayfadaki tablo hücresinin numarası (incele'deki "hucreler")
    x_yukseklik: float | None = None  # mm; küçük harf yüksekliği (verilmezse 2.6 mm ya da kutuya göre)


def incele(pdf) -> dict:
    """Sayfa boyutlarını (mm), form alanlarını ve metin parçalarının konumlarını döker; yapay zekâ
    nereye yazacağını buna bakarak seçer."""
    r = _oku(pdf)
    sayfalar, alanlar, metinler, cizgiler, hucreler = [], [], [], [], []
    for i, p in enumerate(r.pages):
        mb = p.mediabox
        en, boy = float(mb.width) / MM, float(mb.height) / MM
        sayfalar.append({"sayfa": i + 1, "en_mm": round(en, 1), "boy_mm": round(boy, 1), "dondurme": int(p.get("/Rotate", 0) or 0)})
        for a in _alanlar(p, imzalar=pdf_duzen.imza_konumlari(p, yalniz_bastaki=True)):
            x0, y0, x1, y1 = a["rect"]
            alanlar.append({
                "alan": a["ad"], "sayfa": i + 1, "tur": a["tur"],
                "x": round((x0 - float(mb.left)) / MM, 1), "y": round((float(mb.top) - y1) / MM, 1),
                "en": round((x1 - x0) / MM, 1), "boy": round((y1 - y0) / MM, 1),
                "imza_alani": a["imza"],
                **({"karakter_kutusu": a["tarak"]} if a["tarak"] else {}),
            })
        parcalar = []

        def ziyaret(t, cm, tm, *_):
            t = t.strip()
            if not t:
                return
            x = cm[0] * tm[4] + cm[2] * tm[5] + cm[4]
            y = cm[1] * tm[4] + cm[3] * tm[5] + cm[5]
            parcalar.append({"sayfa": i + 1, "metin": t[:80], "x": round((x - float(mb.left)) / MM, 1),
                             "y": round((float(mb.top) - y) / MM, 1)})
        try:
            p.extract_text(visitor_text=ziyaret)
        except Exception:  # bozuk içerik akışı: konumlar olmadan devam
            pass
        metinler.extend(parcalar[:400])
        yapi = pdf_duzen.yapi_bul(p, r, pdf_duzen.sayfa_etiketleri(p))
        # Taranmış sayfada etiket okunamaz: imza yeri bilinmez (None); yapay zekâ sayfanın görüntüsüne bakmalı.
        sayfalar[-1]["taranmis"] = yapi.taranmis
        for no, c in enumerate(yapi.cizgiler, 1):
            cizgiler.append({"sayfa": i + 1, "cizgi": no, "x": round((c.x0 - float(mb.left)) / MM, 1),
                             "y": round((float(mb.top) - c.y) / MM, 1), "en": round((c.x1 - c.x0) / MM, 1),
                             "imza_alani": None if yapi.taranmis else yapi.cizgi_imza[no - 1]})
        for no, h in enumerate(yapi.hucreler, 1):
            hucreler.append({"sayfa": i + 1, "hucre": no, "x": round((h.x0 - float(mb.left)) / MM, 1),
                             "y": round((float(mb.top) - h.y1) / MM, 1), "en": round((h.x1 - h.x0) / MM, 1),
                             "boy": round((h.y1 - h.y0) / MM, 1), "imza_alani": None if yapi.taranmis else h.imza})
    return {"sayfalar": sayfalar, "alanlar": alanlar, "metinler": metinler, "cizgiler": cizgiler[:300],
            "hucreler": hucreler[:300]}


def _yapi_kutusu(sayfa, okuyucu, y: "Yerlesim"):
    """Yazı çizgisi ya da hücre numarasından yazının kutusu: (x, y_üst, en, boy) punto, sayfanın sol üstünden."""
    mb = sayfa.mediabox
    sol, ust = float(mb.left), float(mb.top)
    yapi = pdf_duzen.yapi_bul(sayfa, okuyucu, pdf_duzen.sayfa_etiketleri(sayfa))
    if y.cizgi is not None:
        if not 1 <= y.cizgi <= len(yapi.cizgiler):
            raise KalemHatasi(f"{y.sayfa}. sayfada {y.cizgi}. yazı çizgisi yok ({len(yapi.cizgiler)} çizgi var). "
                              "Çizgileri görmek için: incele")
        if yapi.cizgi_imza[y.cizgi - 1]:
            raise KalemHatasi(f"{y.cizgi}. çizgi bir imza yeri. Kalem imza yerlerine yazmaz.")
        c = yapi.cizgiler[y.cizgi - 1]
        h = yapi.cizgi_boy[y.cizgi - 1]
        # Yazı çizginin üstüne oturur: kutunun altı çizginin hemen üstü.
        return (c.x0 - sol + 1 * MM, ust - c.y - h, max(10 * MM, c.x1 - c.x0 - 2 * MM), h - 0.4 * MM)
    if not 1 <= y.hucre <= len(yapi.hucreler):
        raise KalemHatasi(f"{y.sayfa}. sayfada {y.hucre}. hücre yok ({len(yapi.hucreler)} hücre var). Hücreleri görmek için: incele")
    hc = yapi.hucreler[y.hucre - 1]
    if hc.imza:
        raise KalemHatasi(f"{y.hucre}. hücre bir imza yeri. Kalem imza yerlerine yazmaz.")
    pay = 1.2 * MM
    x0 = hc.x0 + pay
    ust_kenar = hc.y1 - pay
    if hc.etiket_bitis is not None:
        kalan = hc.x1 - pay - (hc.etiket_bitis + pay)
        if kalan >= 0.35 * (hc.x1 - hc.x0) and kalan >= 12 * MM:
            x0 = hc.etiket_bitis + pay  # etiketin sağına
        else:
            # Etiket hücreyi enlemesine kaplıyor: etiketin altına yaz.
            etiketler = [e for e in pdf_duzen.sayfa_etiketleri(sayfa)
                         if hc.x0 - 1 <= e[0] <= hc.x1 and hc.y0 - 1 <= e[1] <= hc.y1]
            ust_kenar = min(e[1] for e in etiketler) - 1.0 * MM
    en = hc.x1 - pay - x0
    boy = ust_kenar - (hc.y0 + pay)
    if en < 5 * MM or boy < 2.5 * MM:
        raise KalemHatasi(f"{y.hucre}. hücrede yazacak yer kalmamış.")
    return (x0 - sol, ust - ust_kenar, en, boy)


def _alanlar(sayfa, imzalar=None):
    for ann in sayfa.get("/Annots", []) or []:
        a = ann.get_object()
        if a.get("/Subtype") != "/Widget":
            continue
        ad = a.get("/T")
        ust = a.get("/Parent")
        if ad is None and ust is not None:
            ad = ust.get_object().get("/T")
        tur = a.get("/FT") or (ust.get_object().get("/FT") if ust is not None else None)
        rect = [float(v) for v in a.get("/Rect", [0, 0, 0, 0])]
        x0, x1 = sorted((rect[0], rect[2]))
        y0, y1 = sorted((rect[1], rect[3]))
        ad = str(ad or "")
        ust_n = ust.get_object() if ust is not None else {}
        ff = int(a.get("/Ff", ust_n.get("/Ff", 0)) or 0)
        en_cok = a.get("/MaxLen", ust_n.get("/MaxLen"))
        # Tarak alan (her karakter kendi kutusunda: kimlik numarası, tarih): bayrak 25 ve en çok karakter sayısı.
        tarak = int(en_cok) if (ff >> 24) & 1 and en_cok else None
        imza = (str(tur) == "/Sig" or any(s in ad.lower() for s in IMZA_ALAN_SOZCUKLERI)
                or (imzalar is not None and str(tur) == "/Tx" and pdf_duzen.alan_imza_mi((x0, y0, x1, y1), imzalar)))
        yield {"ad": ad, "tur": str(tur or ""), "rect": (x0, y0, x1, y1), "imza": imza, "nesne": a, "tarak": tarak}


def pdfe_yaz(banka: HarfBankasi, pdf, yerlesimler: list[Yerlesim], cikis,
             ayar: yz.YaziAyari | None = None) -> dict:
    """Var olan PDF'in üstüne el yazısı koyar. Form alanına yazılan yazı, alanın kutusuna sığdırılır ve
    alanın kendi (makine) değeri boş bırakılır; böylece iki yazı üst üste binmez."""
    ayar = ayar or yz.YaziAyari()
    for y in yerlesimler:
        _denetle(y.metin)
    okuyucu = _oku(pdf)
    yazar = PdfWriter(clone_from=okuyucu)
    alan_sozlugu = {}
    for i, p in enumerate(yazar.pages):
        for a in _alanlar(p, imzalar=pdf_duzen.imza_konumlari(p, yalniz_bastaki=True)):
            alan_sozlugu.setdefault(a["ad"], (i, a))
    eksikler, yedekler = [], []
    cerceveler: dict[int, list] = {}  # doldurulan alanların basılı çerçevesi (kutu kaldırılınca kaybolmasın)
    katmanlar: dict[int, list] = {}
    kaldirilacak = []  # el yazısıyla doldurulan form alanları: kutuları yazıyı örtmesin diye kaldırılır
    rapor = []
    for k, y in enumerate(yerlesimler):
        if y.alan:
            if y.alan not in alan_sozlugu:
                raise KalemHatasi(f"PDF'te \"{y.alan}\" adlı form alanı yok. Alanları görmek için: incele")
            si, a = alan_sozlugu[y.alan]
            if a["imza"]:
                raise KalemHatasi(f"\"{y.alan}\" bir imza alanı. Kalem imza alanlarına yazmaz.")
            mb = yazar.pages[si].mediabox
            x0, y0, x1, y1 = a["rect"]
            kutu = ((x0 - float(mb.left)), (float(mb.top) - y1), x1 - x0, y1 - y0)  # punto, sol üstten
            kaldirilacak.append((si, a["nesne"]))
            cerceveler.setdefault(si, []).append((a["rect"], a["nesne"]))
            if a["tarak"]:
                # Her karakter kendi kutusuna, kutunun ortasına (boşluk da bir kutu sayılır, PDF'teki gibi).
                if len(y.metin) > a["tarak"]:
                    raise KalemHatasi(f"\"{y.alan}\" alanı en çok {a['tarak']} karakter alır ({len(y.metin)} verildi).")
                ke = (x1 - x0) / a["tarak"]
                for j, ch in enumerate(y.metin):
                    if not ch.strip():
                        continue
                    hk = (kutu[0] + j * ke, kutu[1], ke, kutu[3])
                    tek = replace(y, metin=ch, x_yukseklik=y.x_yukseklik or min(3.2, (y1 - y0) / MM * 0.42, ke / MM * 0.62))
                    img, ob, s_eksik, s_yedek = _kutuya_yazi(banka, tek, hk, replace(ayar, tohum=ayar.tohum + k * 31 + j))
                    eksikler += s_eksik
                    yedekler += s_yedek
                    if img is not None:
                        w_pt, h_pt, ust_pt = ob
                        orta = (hk[0] + (ke - w_pt) / 2, hk[1], ke, hk[3])  # kutuda yatayda ortala
                        katmanlar.setdefault(si, []).append((img, orta, ob))
                rapor.append({"metin": y.metin[:40], "sayfa": si + 1, "x": round(kutu[0] / MM, 2),
                              "y": round(kutu[1] / MM, 2), "en": round(kutu[2] / MM, 2), "boy": round(kutu[3] / MM, 2)})
                continue
        elif y.cizgi is not None or y.hucre is not None:
            si = y.sayfa - 1
            if not 0 <= si < len(okuyucu.pages):
                raise KalemHatasi(f"PDF'te {y.sayfa}. sayfa yok ({len(okuyucu.pages)} sayfa var).")
            kutu = _yapi_kutusu(okuyucu.pages[si], okuyucu, y)
        else:
            si = y.sayfa - 1
            if not 0 <= si < len(yazar.pages):
                raise KalemHatasi(f"PDF'te {y.sayfa}. sayfa yok ({len(yazar.pages)} sayfa var).")
            if y.x is None or y.y is None:
                raise KalemHatasi("Konum için hem x hem y (mm, sol üst köşeden) gerekir, ya da bir form alanı adı verilmeli.")
            mb = yazar.pages[si].mediabox
            sayfa_en = float(mb.width)
            en = y.en * MM if y.en else max(20 * MM, sayfa_en - y.x * MM - 15 * MM)
            kutu = (y.x * MM, y.y * MM, en, y.boy * MM if y.boy else None)
        img, olcek_bilgisi, s_eksik, s_yedek = _kutuya_yazi(banka, y, kutu, replace(ayar, tohum=ayar.tohum + k))
        eksikler += s_eksik
        yedekler += s_yedek
        if img is None:
            continue
        katmanlar.setdefault(si, []).append((img, kutu, olcek_bilgisi))
        w_pt, h_pt, ust_pt = olcek_bilgisi
        # Yazının sayfadaki kutusu (mm, sol üstten): denetim ve ölçüm için.
        rapor.append({"metin": y.metin[:40], "sayfa": si + 1, "x": round(kutu[0] / MM, 2),
                      "y": round((kutu[1] + ust_pt) / MM, 2), "en": round(w_pt / MM, 2), "boy": round(h_pt / MM, 2)})
    for si in sorted(set(katmanlar) | set(cerceveler)):
        liste = katmanlar.get(si, [])
        sayfa = yazar.pages[si]
        mb = sayfa.mediabox
        tampon = io.BytesIO()
        c = canvas.Canvas(tampon, pagesize=(float(mb.width), float(mb.height)))
        for rect, nesne in cerceveler.get(si, []):
            _cerceve_ciz(c, rect, nesne, float(mb.left), float(mb.bottom))
        for img, (kx, ky, _ke, _kb), (w_pt, h_pt, ust_pt) in liste:
            b = io.BytesIO()
            img.save(b, "PNG")
            b.seek(0)
            x = float(mb.left) + kx
            yy = float(mb.top) - ky - ust_pt - h_pt
            c.drawImage(ImageReader(b), x - float(mb.left), yy - float(mb.bottom), w_pt, h_pt, mask="auto")
        c.save()
        tampon.seek(0)
        # Katman (0, 0)'dan başlar; sayfanın kutusu başka bir noktadan başlıyorsa (ör. -12, 12) oraya taşınır.
        sayfa.merge_transformed_page(PdfReader(tampon).pages[0],
                                     Transformation().translate(float(mb.left), float(mb.bottom)))
    _alanlari_kaldir(yazar, kaldirilacak)
    _meta(yazar, ayar.damga)
    _kaydet(yazar, cikis)
    return {"yazilan": rapor, "eksikler": eksikler, "yedekler": yedekler}


def _renk(dizi):
    """/MK renk dizisi (gri, RGB ya da CMYK, 0–1) → reportlab rengi; boşsa None."""
    from reportlab.lib.colors import CMYKColor, Color
    v = [float(x) for x in (dizi or [])]
    if len(v) == 1:
        return Color(v[0], v[0], v[0])
    if len(v) == 3:
        return Color(*v)
    if len(v) == 4:
        return CMYKColor(*v)
    return None


def _cerceve_ciz(c, rect, nesne, sol, alt):
    """Doldurulan alanın kutusu kaldırılınca formun basılı görünümü (arka plan ve çerçeve) kaybolmasın: /MK'deki
    renklerle el yazısının altına çizilir."""
    mk = nesne.get("/MK")
    mk = mk.get_object() if mk is not None else {}
    arka, kenar = _renk(mk.get("/BG")), _renk(mk.get("/BC"))
    if arka is None and kenar is None:
        return
    bs = nesne.get("/BS")
    kalinlik = float((bs.get_object().get("/W", 1)) if bs is not None else 1)
    x0, y0, x1, y1 = rect
    c.saveState()
    if arka is not None:
        c.setFillColor(arka)
    if kenar is not None and kalinlik > 0:
        c.setStrokeColor(kenar)
        c.setLineWidth(kalinlik)
    yari = kalinlik / 2 if kenar is not None else 0
    c.rect(x0 - sol + yari, y0 - alt + yari, x1 - x0 - 2 * yari, y1 - y0 - 2 * yari,
           stroke=1 if (kenar is not None and kalinlik > 0) else 0, fill=1 if arka is not None else 0)
    c.restoreState()


def _alanlari_kaldir(yazar: PdfWriter, liste):
    """Doldurulan alanın kutusu (widget) sayfanın üstünde çizildiği için el yazısını örter; alan, sayfadan ve
    formun alan listesinden çıkarılır. Yazı sayfaya kalıcı olarak işlenmiş olur (düzleştirme)."""
    if not liste:
        return
    hedefler = {id(n) for _, n in liste}
    adlar = set()
    for si, n in liste:
        adlar.add(str(n.get("/T") or ""))
        sayfa = yazar.pages[si]
        annots = sayfa.get("/Annots")
        if annots is None:
            continue
        annots = annots.get_object()
        kalan = [r for r in annots if id(r.get_object()) not in hedefler]
        from pypdf.generic import ArrayObject
        sayfa[NameObject("/Annots")] = ArrayObject(kalan)
    af = yazar._root_object.get("/AcroForm")
    if af is not None:
        af = af.get_object()
        alanlar = af.get("/Fields")
        if alanlar is not None:
            from pypdf.generic import ArrayObject
            af[NameObject("/Fields")] = ArrayObject(
                [r for r in alanlar.get_object() if id(r.get_object()) not in hedefler and str(r.get_object().get("/T") or "") not in adlar]
            )


def _kutuya_yazi(banka, y: Yerlesim, kutu, ayar: yz.YaziAyari):
    """Yazıyı kutunun enine göre satırlara bölerek çizer, mürekkebi kırpar ve kutuya oturtur. Kutunun boyu
    yetmezse yazı yalnız küçültülmez, daha küçük harfle yeniden satırlara bölünür (kutunun eni boşa gitmesin).
    Döner: (RGBA görüntü, (genişlik pt, yükseklik pt, kutunun üstünden boşluk pt), eksikler, yedekler)."""
    kx, ky, ken, kboy = kutu
    # İstenen x yüksekliği (pt). Form alanında, verilmemişse, kutu boyunun ~%38'i.
    if y.x_yukseklik:
        xy_pt = y.x_yukseklik * MM
    elif kboy:
        xy_pt = max(1.6 * MM, min(3.2 * MM, kboy * 0.38))
    else:
        xy_pt = 2.6 * MM
    en_iyi = None
    for _ in range(5):
        px_per_pt = ayar.x_yukseklik / xy_pt  # yazıcıdaki x yüksekliği (px) karşılığı
        sayfa_eni = int(ken * px_per_pt) + 2 * int(ayar.x_yukseklik * 2)
        s = yz.yaz(banka, y.metin, replace(ayar, sayfa_eni=max(200, sayfa_eni), kagit="DUZ"))
        img = _kirp(s.murekkep_katmani)
        if img is None:
            return None, None, s.eksikler, s.yedekler
        w_pt, h_pt = img.width / px_per_pt, img.height / px_per_pt
        # Kutuya sığmıyorsa küçült (oranı koruyarak).
        olcek = min(1.0, ken / w_pt, (kboy / h_pt) if kboy else 1.0)
        aday = (xy_pt * olcek, img, w_pt * olcek, h_pt * olcek, s)
        if en_iyi is None or aday[0] > en_iyi[0] * 1.01:
            en_iyi = aday
        # Boy yetmiyor ve en boşa gidiyorsa harfi küçültüp yeniden böl.
        if not kboy or olcek >= 0.97 or w_pt * olcek >= 0.85 * ken or y.x_yukseklik:
            break
        xy_pt *= max(0.6, olcek ** 0.5)
    _, img, w_pt, h_pt, s = en_iyi
    ust_pt = ((kboy - h_pt) / 2) if kboy else 0.0  # kutuda dikeyde ortala
    return img, (w_pt, h_pt, ust_pt), s.eksikler, s.yedekler


def _kaydet(yazar: PdfWriter, cikis):
    if hasattr(cikis, "write"):
        yazar.write(cikis)
    else:
        with open(cikis, "wb") as f:
            yazar.write(f)


def uretim_kaydi_var_mi(pdf) -> bool:
    meta = PdfReader(pdf).metadata or {}
    return "/KalemUretimi" in meta
