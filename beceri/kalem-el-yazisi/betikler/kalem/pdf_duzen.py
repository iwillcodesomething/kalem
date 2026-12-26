"""PDF sayfasındaki yazı çizgilerini ve tablo hücrelerini bulur (B2).

PDF'in kendi çizim komutlarına bakılır (çizgi, dikdörtgen). Sayfada hiç çizim yoksa ve sayfa bir resimden (taranmış
form) oluşuyorsa çizgiler resmin piksellerinden bulunur (B2.1, K-31); o zaman etiket okunamaz, imza yeri bilinmez.
Koordinatlar içeride PDF puntosudur (sol alt köşe); dışarıya sol üst köşeden milimetre olarak verilir.

- **Yazı çizgisi:** üstüne yazılacak yatay çizgi (ör. "Ad: ________"). Tablo kenarı olan çizgiler sayılmaz.
- **Hücre:** dört kenarı da çizili en küçük dikdörtgen (tablo hücresi ya da çerçeveli kutu).

Bir çizginin hemen solunda, üstünde ya da altında ya da bir hücrenin içinde "İmza", "Paraf" gibi bir etiket varsa o
yer imza alanı sayılır;
Kalem oraya yazmaz.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np
from pypdf.generic import ContentStream

MM = 72.0 / 25.4
INCE = 2.5  # pt; bundan ince dikdörtgen çizgi sayılır
ESIT = 1.5  # pt; aynı hizada sayılan fark
EN_KISA_CIZGI = 15 * MM  # yazı çizgisi en az bu uzunlukta
IMZA_SOZCUKLERI = ("imza", "signature", "paraf", "unterschrift", "firma", "sign here")


@dataclass
class Cizgi:
    x0: float
    x1: float
    y: float  # pt, sol alttan


@dataclass
class Hucre:
    x0: float
    y0: float
    x1: float
    y1: float  # pt, sol alttan; y1 üst kenar
    etiket_bitis: float | None = None  # hücre içindeki etiketin bittiği x (pt), varsa
    imza: bool = False


@dataclass
class Yapi:
    cizgiler: list[Cizgi] = field(default_factory=list)
    hucreler: list[Hucre] = field(default_factory=list)
    cizgi_imza: list[bool] = field(default_factory=list)
    cizgi_boy: list[float] = field(default_factory=list)  # çizginin üstündeki yazı yeri (pt)
    taranmis: bool = False  # çizgiler sayfa resminden bulundu: etiket ve imza yeri bilinmiyor


def _carp(a, b):
    """PDF matris çarpımı: a sonra b (a·b)."""
    return [
        a[0] * b[0] + a[1] * b[2], a[0] * b[1] + a[1] * b[3],
        a[2] * b[0] + a[3] * b[2], a[2] * b[1] + a[3] * b[3],
        a[4] * b[0] + a[5] * b[2] + b[4], a[4] * b[1] + a[5] * b[3] + b[5],
    ]


def _uygula(m, x, y):
    return m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5]


def _parcalar(icerik, kaynaklar, okuyucu, ctm, yatay, dikey, kutular, derinlik=0, resimler=None):
    """İçerik akışındaki çizgileri toplar. yatay: (x0, x1, y), dikey: (y0, y1, x), kutular: (x0, y0, x1, y1).
    resimler: verilirse çizilen resimler (nesne, dönüşüm) olarak eklenir."""
    if icerik is None or derinlik > 4:
        return
    try:
        cs = ContentStream(icerik, okuyucu)
    except Exception:  # noqa: BLE001  bozuk akış: bu parçayı atla
        return
    yigin = []
    m = list(ctm)
    yol = []  # ("cizgi", (x0,y0),(x1,y1)) ya da ("re", köşeler)
    simdi = None
    bas = None
    for isler, op in cs.operations:
        try:
            if op == b"q":
                yigin.append(list(m))
            elif op == b"Q":
                if yigin:
                    m = yigin.pop()
            elif op == b"cm":
                m = _carp([float(v) for v in isler], m)
            elif op == b"m":
                simdi = _uygula(m, float(isler[0]), float(isler[1]))
                bas = simdi
            elif op == b"l":
                p = _uygula(m, float(isler[0]), float(isler[1]))
                if simdi is not None:
                    yol.append(("cizgi", simdi, p))
                simdi = p
            elif op in (b"c", b"v", b"y"):
                simdi = _uygula(m, float(isler[-2]), float(isler[-1]))
            elif op == b"h":
                if simdi is not None and bas is not None:
                    yol.append(("cizgi", simdi, bas))
                simdi = bas
            elif op == b"re":
                x, y, w, h = (float(v) for v in isler)
                koseler = [_uygula(m, x, y), _uygula(m, x + w, y), _uygula(m, x + w, y + h), _uygula(m, x, y + h)]
                yol.append(("re", koseler))
            elif op in (b"S", b"s", b"f", b"F", b"f*", b"B", b"B*", b"b", b"b*"):
                cizgi_mi = op in (b"S", b"s", b"B", b"B*", b"b", b"b*")
                for parca in yol:
                    if parca[0] == "cizgi":
                        if cizgi_mi:
                            _segment(parca[1], parca[2], yatay, dikey)
                    else:
                        xs = [p[0] for p in parca[1]]
                        ys = [p[1] for p in parca[1]]
                        x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
                        if y1 - y0 <= INCE and x1 - x0 > INCE:
                            yatay.append((x0, x1, (y0 + y1) / 2))
                        elif x1 - x0 <= INCE and y1 - y0 > INCE:
                            dikey.append((y0, y1, (x0 + x1) / 2))
                        elif cizgi_mi:
                            # Çizilmiş (dolgu değil) dikdörtgen: dört kenarı çizgidir.
                            yatay.extend([(x0, x1, y0), (x0, x1, y1)])
                            dikey.extend([(y0, y1, x0), (y0, y1, x1)])
                            kutular.append((x0, y0, x1, y1))
                        # Dolgulu geniş dikdörtgen bir arka plandır (başlık rengi gibi); kenar sayılmaz.
                yol = []
                simdi = bas = None
            elif op == b"n":
                yol = []
                simdi = bas = None
            elif op == b"Do" and kaynaklar is not None:
                xo = kaynaklar.get("/XObject")
                if xo is None:
                    continue
                nesne = xo.get_object().get(isler[0])
                if nesne is None:
                    continue
                nesne = nesne.get_object()
                if nesne.get("/Subtype") == "/Image":
                    if resimler is not None:
                        resimler.append((nesne, list(m)))
                    continue
                if nesne.get("/Subtype") != "/Form":
                    continue
                fm = [float(v) for v in nesne.get("/Matrix", [1, 0, 0, 1, 0, 0])]
                _parcalar(nesne, nesne.get("/Resources", kaynaklar), okuyucu, _carp(fm, m), yatay, dikey, kutular,
                          derinlik + 1, resimler)
        except (ValueError, TypeError, IndexError):
            continue


def _segment(a, b, yatay, dikey):
    (x0, y0), (x1, y1) = a, b
    if abs(y1 - y0) <= ESIT and abs(x1 - x0) > INCE:
        yatay.append((min(x0, x1), max(x0, x1), (y0 + y1) / 2))
    elif abs(x1 - x0) <= ESIT and abs(y1 - y0) > INCE:
        dikey.append((min(y0, y1), max(y0, y1), (x0 + x1) / 2))


def _birlestir(parcalar):
    """Aynı hizadaki, değen ya da üst üste binen parçaları birleştirir. (bas, son, hiza) listesi."""
    sonuc = []
    for a, b, h in sorted(parcalar, key=lambda p: (round(p[2] / ESIT), p[0])):
        if sonuc and abs(sonuc[-1][2] - h) <= ESIT and a <= sonuc[-1][1] + 2.0:
            s = sonuc[-1]
            sonuc[-1] = (s[0], max(s[1], b), s[2])
        else:
            sonuc.append((a, b, h))
    return sonuc


def _kapsar(parcalar, hiza, a, b):
    """hiza'daki parçalar [a, b] aralığını (%90) kaplıyor mu?"""
    toplam = 0.0
    for p0, p1, h in parcalar:
        if abs(h - hiza) <= ESIT:
            toplam += max(0.0, min(p1, b) - max(p0, a))
    return toplam >= 0.9 * (b - a)


def _seviyeler(degerler):
    out = []
    for v in sorted(degerler):
        if not out or v - out[-1] > ESIT:
            out.append(v)
    return out


def _hucreler(yatay, dikey, kutular):
    ys = _seviyeler([h for *_, h in yatay])
    xs = _seviyeler([h for *_, h in dikey])
    adaylar = []
    for i, ya in enumerate(ys):
        for j, xa in enumerate(xs):
            bulundu = None
            for xb in xs[j + 1:]:
                if not _kapsar(yatay, ya, xa, xb):
                    break
                for yb in ys[i + 1:]:
                    if not (_kapsar(dikey, xa, ya, yb) and _kapsar(dikey, xb, ya, yb)):
                        break
                    if _kapsar(yatay, yb, xa, xb):
                        bulundu = (xa, ya, xb, yb)
                        break
                if bulundu:
                    break
            if bulundu and bulundu[2] - bulundu[0] > 3 * MM and bulundu[3] - bulundu[1] > 3 * MM:
                adaylar.append(bulundu)
    for k in kutular:
        if k[2] - k[0] > 3 * MM and k[3] - k[1] > 3 * MM:
            adaylar.append(k)
    # Aynı hücreyi bir kez al; içinde başka hücre olan büyük çerçeveyi (tablonun dış kenarı) at.
    tekil = []
    for c in adaylar:
        if not any(all(abs(c[t] - d[t]) <= ESIT for t in range(4)) for d in tekil):
            tekil.append(c)

    def icinde(a, b):
        return a is not b and b[0] >= a[0] - ESIT and b[1] >= a[1] - ESIT and b[2] <= a[2] + ESIT and b[3] <= a[3] + ESIT

    return [c for c in tekil if not any(icinde(c, d) for d in tekil)]


# --- Taranmış sayfa (B2.1, K-31) ---
TARAMA_EN_KISA = 5 * MM  # resimden alınan çizgi parçası en az bu uzunlukta
TARAMA_KALIN = 1.5 * MM  # bundan kalın koyu bölge çizgi değil (dolgu, logo)


def _kosular(satir: np.ndarray, bosluk: int):
    """Bir satırdaki koyu koşular (bas, son dahil); en çok `bosluk` piksellik aralıklar kapatılır."""
    d = np.diff(np.concatenate([[0], satir.astype(np.int8), [0]]))
    bas = np.nonzero(d == 1)[0]
    son = np.nonzero(d == -1)[0] - 1
    out = []
    for a, b in zip(bas.tolist(), son.tolist()):
        if out and a - out[-1][1] - 1 <= bosluk:
            out[-1][1] = b
        else:
            out.append([a, b])
    return out


def _yatay_cizgiler(koyu: np.ndarray, en_kisa: int, en_kalin: int, bosluk: int):
    """Koyu maskede yatay çizgiler: (x0, x1, y_orta) piksel. Komşu satırlarda üst üste binen koşular (merdivenleşmiş
    hafif eğik çizgi dahil) tek parçadır; parça en_kalin'dan ince ve en_kisa'dan uzunsa çizgidir."""
    kucuk = min(en_kisa, 3 * bosluk)
    kosular = []  # (y, a, b)
    satir_bas = []
    for y in range(koyu.shape[0]):
        satir_bas.append(len(kosular))
        for a, b in _kosular(koyu[y], bosluk):
            if b - a + 1 >= kucuk:
                kosular.append((y, a, b))
    satir_bas.append(len(kosular))
    ana = list(range(len(kosular)))

    def bul(i):
        while ana[i] != i:
            ana[i] = ana[ana[i]]
            i = ana[i]
        return i

    for y in range(1, koyu.shape[0]):
        onceki = range(satir_bas[y - 1], satir_bas[y])
        for j in range(satir_bas[y], satir_bas[y + 1]):
            _, a, b = kosular[j]
            for i in onceki:
                _, c, d = kosular[i]
                if a <= d + bosluk and b >= c - bosluk:
                    ri, rj = bul(i), bul(j)
                    if ri != rj:
                        ana[rj] = ri
    gruplar: dict[int, list] = {}
    for i, (y, a, b) in enumerate(kosular):
        r = bul(i)
        g = gruplar.get(r)
        if g is None:
            gruplar[r] = [a, b, y, y]
        else:
            g[0], g[1], g[2], g[3] = min(g[0], a), max(g[1], b), min(g[2], y), max(g[3], y)
    return [(g[0], g[1], (g[2] + g[3]) / 2) for g in gruplar.values()
            if g[3] - g[2] + 1 <= en_kalin and g[1] - g[0] + 1 >= en_kisa]


def _egiklik(koyu: np.ndarray) -> float:
    """Taramanın eğikliği (derece, -2..2): yatay izdüşümü en keskin yapan açı."""
    ys, xs = np.nonzero(koyu)
    if xs.size < 100:
        return 0.0
    if xs.size > 200000:
        sec = np.linspace(0, xs.size - 1, 200000).astype(np.int64)
        ys, xs = ys[sec], xs[sec]
    en_iyi, en_iyi_p = 0.0, -1.0
    for d20 in range(-40, 41):
        a = math.radians(d20 / 20)
        yy = np.round(ys * math.cos(a) - xs * math.sin(a)).astype(np.int64)
        h = np.bincount(yy - yy.min())
        p = float((h.astype(np.float64) ** 2).sum())
        if p > en_iyi_p:
            en_iyi_p, en_iyi = p, d20 / 20
    return en_iyi


def _resim_cizgileri(nesne, m, yatay, dikey):
    """Taranmış sayfa resminden yatay ve dikey çizgileri bulur, eğikliği giderilmiş çerçevede sayfa puntosuna çevirip
    ekler. Dönüş: o çerçeveden özgün sayfaya kaydırma işlevi (ya da resim kullanılamazsa None)."""
    if abs(m[1]) > 1e-6 or abs(m[2]) > 1e-6 or m[0] <= 0 or m[3] == 0:
        return None  # döndürülmüş resim desteklenmiyor
    try:
        img = nesne.decode_as_image().convert("L")
    except Exception:  # noqa: BLE001  çözülemeyen resim biçimi
        return None
    W, H = img.size
    px_pt_x = m[0] / W  # bir pikselin punto karşılığı
    px_pt_y = abs(m[3]) / H
    g = np.asarray(img, np.float32)
    zemin = float(np.percentile(g, 90))
    # Açık renkli çizgiler (defter satırı) de sayılsın: zeminden belirgin koyu her piksel.
    esik = zemin - max(30.0, 0.12 * zemin)
    koyu = g < esik
    aci = _egiklik(koyu)
    if abs(aci) >= 0.05:
        img = img.rotate(aci, resample=0, fillcolor=255)  # Image.NEAREST; düzeltilmiş resimde ara
        koyu = np.asarray(img, np.float32) < esik
    cx, cy = W / 2, H / 2
    ra = math.radians(aci)

    def geri(x, y):
        """Düzeltilmiş resimdeki pikselden özgün resim pikseline (PIL rotate saat yönünün tersine döndürür)."""
        dx, dy = x - cx, y - cy
        return cx + dx * math.cos(ra) + dy * math.sin(ra), cy - dx * math.sin(ra) + dy * math.cos(ra)

    def sayfaya(x, y):
        u, v = (x + 0.5) / W, 1 - (y + 0.5) / H
        return m[0] * u + m[2] * v + m[4], m[1] * u + m[3] * v + m[5]

    # Çizgiler düzeltilmiş (eğikliği giderilmiş) resmin çerçevesinde sayfa puntosuna çevrilir; hücreler de bu
    # çerçevede bulunur. Sonra her çizgi ve hücre merkezinden özgün (eğik) yerine kaydırılır.
    bosluk = max(2, round(0.5 * MM / px_pt_x))
    for x0, x1, y in _yatay_cizgiler(koyu, max(3, round(TARAMA_EN_KISA / px_pt_x)), max(1, round(TARAMA_KALIN / px_pt_y)), bosluk):
        (ax, ay), (bx, by) = sayfaya(x0, y), sayfaya(x1 + 1, y)
        yatay.append((min(ax, bx), max(ax, bx), (ay + by) / 2))
    for y0, y1, x in _yatay_cizgiler(koyu.T, max(3, round(TARAMA_EN_KISA / px_pt_y)), max(1, round(TARAMA_KALIN / px_pt_x)), bosluk):
        (ax, ay), (bx, by) = sayfaya(x, y0), sayfaya(x, y1 + 1)
        dikey.append((min(ay, by), max(ay, by), (ax + bx) / 2))

    def kaydirma(X, Y):
        """Düzeltilmiş çerçevedeki sayfa noktasının özgün sayfadaki yerine kayması (dx, dy) punto."""
        x = (X - m[4]) / m[0] * W - 0.5
        y = (1 - (Y - m[5]) / m[3]) * H - 0.5
        X2, Y2 = sayfaya(*geri(x, y))
        return X2 - X, Y2 - Y

    return kaydirma


def _imza_mi(metin: str) -> bool:
    t = metin.lower().replace("İ".lower(), "i")
    return any(s in t for s in IMZA_SOZCUKLERI)


def imza_etiketleri(etiketler, yalniz_bastaki: bool = False) -> list[tuple[float, float]]:
    """İmza sözcüğü geçen etiketlerde sözcüğün yaklaşık konumu (x, y) punto. pypdf aynı satırdaki uzak metinleri
    tek parça verebilir ("28 G) ... CIM signature de l'employeur"): sözcüğün yeri parçadaki sırasından kestirilir
    (kaba bir kestirim). yalniz_bastaki: yalnız sözcükle başlayan etiketler ("Unterschrift", "(Firma)"); yeri kesin
    bilinir, form alanı ve hücre için bunlar kullanılır ki kestirim yüzünden yanlış alan kilitlenmesin."""
    out = []
    for x, y, metin, gen in etiketler:
        t = metin.lower().replace("İ".lower(), "i")
        for s in IMZA_SOZCUKLERI:
            k = t.find(s)
            if k >= 0:
                if k <= 3:
                    out.append((x, y))
                elif not yalniz_bastaki:
                    out.append((x + gen * k / max(1, len(t)), y))
                break
    return out


def islem_parcalari(sayfa) -> list[tuple[float, float, str, float]]:
    """Her metin gösterme işleminin (Tj, TJ) kendi başlangıç konumuyla metni. pypdf aynı satırdaki parçaları
    birleştirdiğinde bir imza yazısının gerçek yeri buradan bilinir. Metin yalnız basit kodlamalarda okunur."""
    out = []

    def once(op, args, cm, tm):
        if op not in (b"Tj", b"TJ", b"'", b'"') or not args:
            return
        def metin(e):
            if isinstance(e, bytes):
                return e.decode("latin-1")
            return e if isinstance(e, str) else ""
        a = args[-1]
        parca = "".join(metin(e) for e in a) if isinstance(a, list) else metin(a)
        parca = parca.strip()
        if not parca:
            return
        x = cm[0] * tm[4] + cm[2] * tm[5] + cm[4]
        y = cm[1] * tm[4] + cm[3] * tm[5] + cm[5]
        olcek = (tm[0] ** 2 + tm[1] ** 2) ** 0.5 * (cm[0] ** 2 + cm[1] ** 2) ** 0.5
        out.append((x, y, parca, len(parca) * 10 * olcek * 0.52))
    try:
        sayfa.extract_text(visitor_operand_before=once)
    except Exception:  # noqa: BLE001
        pass
    return out


def imza_konumlari(sayfa, etiketler=None, yalniz_bastaki: bool = False) -> list[tuple[float, float]]:
    """Sayfadaki imza yazılarının konumları: birleşik metin parçalarından ve tek tek metin işlemlerinden."""
    if etiketler is None:
        etiketler = sayfa_etiketleri(sayfa)
    return imza_etiketleri(list(etiketler) + islem_parcalari(sayfa), yalniz_bastaki)


def alan_imza_mi(rect, imzalar) -> bool:
    """Form alanının (x0, y0, x1, y1 punto) hemen solunda, üstünde ya da altında imza etiketi var mı?"""
    x0, y0, x1, y1 = rect
    orta = (y0 + y1) / 2
    for ex, ey in imzalar:
        if x0 - 60 * MM <= ex <= x0 + 2 and abs(ey - orta) <= 6 * MM:
            return True
        if x0 - 2 <= ex <= x1 and y0 - 5 * MM <= ey <= y1 + 8 * MM:
            return True
    return False


def yapi_bul(sayfa, okuyucu=None, etiketler=None) -> Yapi:
    """Sayfanın yazı çizgilerini ve hücrelerini bulur. etiketler: [(x_pt, y_pt, metin, genişlik_pt)] sayfadaki
    metinler (etiket ve imza alanı tespiti için)."""
    yatay, dikey, kutular, resimler = [], [], [], []
    _parcalar(sayfa.get_contents(), sayfa.get("/Resources"), okuyucu, [1, 0, 0, 1, 0, 0], yatay, dikey, kutular,
              resimler=resimler)
    taranmis = False
    kaydirma = None
    if not yatay and not dikey and not kutular and resimler:
        # Çizim yok: sayfanın çoğunu kaplayan en büyük resim taranmış formdur (K-31).
        mb = sayfa.mediabox
        alan = float(mb.width) * float(mb.height)
        nesne, m = max(resimler, key=lambda r: abs(r[1][0] * r[1][3] - r[1][1] * r[1][2]))
        if abs(m[0] * m[3] - m[1] * m[2]) >= 0.5 * alan:
            kaydirma = _resim_cizgileri(nesne, m, yatay, dikey)
            taranmis = kaydirma is not None
    yatay = _birlestir(yatay)
    dikey = _birlestir(dikey)
    hucreler = [Hucre(*c) for c in _hucreler(yatay, dikey, kutular)]
    etiketler = etiketler or []
    parcalar = islem_parcalari(sayfa) if etiketler else []
    imzalar = imza_etiketleri(etiketler + parcalar)
    kesin = imza_etiketleri(etiketler + parcalar, yalniz_bastaki=True)
    for h in hucreler:
        icerde = [e for e in etiketler if h.x0 - 1 <= e[0] <= h.x1 and h.y0 - 1 <= e[1] <= h.y1]
        if icerde:
            h.etiket_bitis = max(e[0] + e[3] for e in icerde)
        h.imza = any(h.x0 - 1 <= ex <= h.x1 and h.y0 - 1 <= ey <= h.y1 for ex, ey in kesin)

    def hucre_kenari(c):
        for h in hucreler:
            if (abs(c[2] - h.y0) <= ESIT or abs(c[2] - h.y1) <= ESIT) and c[0] <= h.x1 and c[1] >= h.x0:
                return True
        return False

    yapi = Yapi(hucreler=hucreler, taranmis=taranmis)
    for c in yatay:
        if c[1] - c[0] < EN_KISA_CIZGI or hucre_kenari(c):
            continue
        yapi.cizgiler.append(Cizgi(c[0], c[1], c[2]))
    if kaydirma is not None:
        # Eğik taramada her çizgi ve hücre merkezinden özgün yerine kaydırılır (boyları aynı kalır).
        for c in yapi.cizgiler:
            dx, dy = kaydirma((c.x0 + c.x1) / 2, c.y)
            c.x0, c.x1, c.y = c.x0 + dx, c.x1 + dx, c.y + dy
        for h in hucreler:
            dx, dy = kaydirma((h.x0 + h.x1) / 2, (h.y0 + h.y1) / 2)
            h.x0, h.x1, h.y0, h.y1 = h.x0 + dx, h.x1 + dx, h.y0 + dy, h.y1 + dy
    yapi.cizgiler.sort(key=lambda c: (-c.y, c.x0))  # yukarıdan aşağı, soldan sağa
    for c in yapi.cizgiler:
        # Üstündeki en yakın çizgi ya da metin: yazının sığacağı yükseklik.
        ust = [d.y for d in yapi.cizgiler if d.y > c.y + ESIT and d.x0 < c.x1 and d.x1 > c.x0]
        bosluk = (min(ust) - c.y) if ust else 12 * MM
        yapi.cizgi_boy.append(max(4 * MM, min(9 * MM, bosluk - 1 * MM)))
        # Çizginin hemen solunda, hemen üstünde ya da hemen altında (çizginin altındaki "İmza / Unterschrift"
        # yazısı) imza etiketi var mı?
        yapi.cizgi_imza.append(any(
            (c.x0 - 60 * MM <= ex <= c.x0 + 2 and -2 * MM <= ey - c.y <= 6 * MM)
            or (c.x0 - 2 <= ex <= c.x1 and -5 * MM <= ey - c.y <= 8 * MM)
            for ex, ey in imzalar))
    return yapi


def sayfa_etiketleri(sayfa) -> list[tuple[float, float, str, float]]:
    """Sayfadaki metin parçaları: (x, y, metin, yaklaşık genişlik) punto, sol alttan."""
    out = []

    def ziyaret(t, cm, tm, font, boyut):
        t = t.strip()
        if not t:
            return
        x = cm[0] * tm[4] + cm[2] * tm[5] + cm[4]
        y = cm[1] * tm[4] + cm[3] * tm[5] + cm[5]
        olcek = (tm[0] ** 2 + tm[1] ** 2) ** 0.5 * (cm[0] ** 2 + cm[1] ** 2) ** 0.5
        out.append((x, y, t, len(t) * float(boyut or 10) * olcek * 0.52))
    try:
        sayfa.extract_text(visitor_text=ziyaret)
    except Exception:  # noqa: BLE001
        pass
    return out
