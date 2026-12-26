"""Harf bankası (el yazısı profili) ve .klm dosya biçimi (Kotlin: HarfBankasi.kt).

.klm biçimi Java DataOutputStream ile birebir aynıdır (büyük uçlu):
  int SIHIR "KLM1", int SURUM (1, 2, 3 ya da 4), UTF ad, UTF onay türü, UTF kişi, long zaman, int sayfa sayısı, int glif sayısı,
  her glif için: char karakter, short en, short boy, float tabanY, float xYukseklik, short sayfa, en*boy bayt alfa.
Sürüm 2'de harflerin ardından yazma stili gelir (stil.Stil.baytlar); stilsiz profil hâlâ sürüm 1 yazılır.
Sürüm 3 (V3, bitişik yazı): harflerin ardından boolean "stil var mı" + stil, sonra yazılış sırasıyla her glif için
giriş ve çıkış bağ noktası: boolean var mı + (float x, float y, float kalınlık). Yalnızca bir glifte bağ noktası
varsa sürüm 3 yazılır; yoksa sürüm 1/2 eskisi gibi (eski uygulamalar okusun).
Sürüm 4 (1.3, kişiye özgü bağ): sürüm 3 ile aynı, her bağ noktasının kalınlığından sonra float yön (radyan).
Bir bağ noktasının yönü biliniyorsa sürüm 4 yazılır.
UTF = 2 bayt uzunluk + değiştirilmiş UTF-8 (Java writeUTF). Python'da yazılan profil Android'de açılır, tersi de.
"""
from __future__ import annotations

import io
import os
import struct
from dataclasses import dataclass

import numpy as np

from . import stil as stl
from .ornek_metin import TUM_KARAKTERLER

SIHIR = 0x4B4C4D31  # "KLM1"
SURUM = 2  # 1: yalnızca harfler. 2: harflerin ardından Stil. Stilsiz profil hâlâ sürüm 1 yazılır.
BAGLI_SURUM = 3  # 3 (V3): stil var mı + Stil, sonra her yazılış için giriş/çıkış bağ noktaları.
YONLU_SURUM = 4  # 4 (1.3): 3 ile aynı, her bağ noktasının ardından bağ yönü (radyan).
ONAY_TURLERI = ("KENDI_YAZIM", "IZINLI_BASKASI", "ORNEK_YAZI_TIPI")


class BagNoktasi:
    """Bitişik yazıda iki harfin birleştiği nokta ve oradaki kalem kalınlığı (piksel, float32 değerler)."""

    __slots__ = ("x", "y", "kalinlik", "yon")

    def __init__(self, x, y, kalinlik, yon=float("nan")):
        self.x = np.float32(x)
        self.y = np.float32(y)
        self.kalinlik = np.float32(kalinlik)
        # Bağ çizgisinin yönü (radyan, sağa doğru yükselen artı); bilinmiyorsa NaN ve bağ yatay çizilir (1.3).
        self.yon = np.float32(yon)

    def __eq__(self, o):
        if not isinstance(o, BagNoktasi):
            return False
        ayni_yon = (np.isnan(self.yon) and np.isnan(o.yon)) or self.yon == o.yon
        return (self.x, self.y, self.kalinlik) == (o.x, o.y, o.kalinlik) and bool(ayni_yon)

    def __repr__(self):
        return f"BagNoktasi({float(self.x)}, {float(self.y)}, {float(self.kalinlik)}, {float(self.yon)})"


class Glif:
    """Örnek sayfadan kesilmiş tek bir harf görüntüsü.

    alfa: (boy, en) uint8, 0..255 mürekkep yoğunluğu (0 = boş kâğıt). taban_y: harfin oturduğu satır
    çizgisinin glif içindeki dikey konumu. x_yukseklik: harfin alındığı satırdaki küçük harf yüksekliği.
    giris / cikis (V3): bitişik yazıdan kesildiyse soldaki harfle bağın girdiği, sağdaki harfe bağın çıktığı
    nokta (glif pikseli); yoksa None.
    """

    __slots__ = ("karakter", "en", "boy", "alfa", "taban_y", "x_yukseklik", "sayfa", "giris", "cikis", "_aralik",
                 "_koyu", "konum")

    def __init__(self, karakter: str, en: int, boy: int, alfa, taban_y: float, x_yukseklik: float, sayfa: int = 0,
                 giris: BagNoktasi | None = None, cikis: BagNoktasi | None = None):
        if len(karakter) != 1:
            raise ValueError("Glif tek karakter olmalı")
        a = np.asarray(alfa, np.uint8)
        if a.size != en * boy:
            raise ValueError("alfa boyutu en*boy olmalı")
        self.karakter = karakter
        self.en = int(en)
        self.boy = int(boy)
        self.alfa = a.reshape(boy, en)
        self.taban_y = float(np.float32(taban_y))
        self.x_yukseklik = float(np.float32(x_yukseklik))
        self.sayfa = int(sayfa)
        # Yalnızca ayrıştırma sırasında: (satır no, sol, üst) işlenen sayfa görüntüsünde. Profile yazılmaz (kör test).
        self.konum = None
        self.giris = giris
        self.cikis = cikis
        self._aralik = None
        self._koyu = None

    @property
    def murekkep_araligi(self) -> tuple[int, int]:
        """Mürekkebin kapladığı yatay aralık, iki uç dahil (boş kenarlar hariç)."""
        if self._aralik is None:
            sutun = (self.alfa > 20).any(axis=0)
            idx = np.flatnonzero(sutun)
            self._aralik = (0, self.en - 1) if idx.size == 0 else (int(idx[0]), int(idx[-1]))
        return self._aralik

    @property
    def koyu_aralik(self) -> tuple[int, int]:
        """Koyu mürekkebin yatay aralığı. Fotoğrafta harf aralığı eşiklenmiş (koyu) mürekkepten ölçüldüğü için
        öğrenilmiş aralıklarla dizerken bu kullanılır; soluk kenar halesi aralığı şişirmesin."""
        if self._koyu is None:
            en_koyu = int(self.alfa.max()) if self.alfa.size else 0
            esik = max(21, en_koyu * 2 // 5)
            idx = np.flatnonzero((self.alfa >= esik).any(axis=0))
            self._koyu = self.murekkep_araligi if idx.size == 0 else (int(idx[0]), int(idx[-1]))
        return self._koyu


@dataclass(frozen=True)
class Onay:
    """Profili oluşturan kişinin beyanı. Onay alınmadan profil kaydedilmez."""
    tur: str
    kisi: str
    zaman: int

    def __post_init__(self):
        if self.tur not in ONAY_TURLERI:
            raise ValueError(f"Geçersiz onay türü: {self.tur}")


class HarfBankasi:
    """Bir kişinin el yazısı profili: her karakter için birkaç farklı yazılış."""

    def __init__(self, ad: str, onay: Onay):
        self.ad = ad
        self.onay = onay
        self.glifler: dict[str, list[Glif]] = {}
        self.sayfa_sayisi = 0
        # Yazma davranışı (V2). Eski (sürüm 1) profillerde yoktur; yazıcı o zaman varsayılanları kullanır.
        self.stil: stl.Stil | None = None
        self._stil_olcumleri: list = []

    def ekle(self, g):
        """Tek glif ekler; liste verilirse yeni bir sayfa olarak ekler (sayfa numarası atanır).
        Ayrıştırma sonucu (AyristirmaSonucu) verilirse harfleri ve yazma davranışı ölçümünü ekler."""
        if hasattr(g, "stil_olcumu") and hasattr(g, "glifler"):
            self.ekle(g.glifler)
            if g.stil_olcumu.satirlar:
                self._stil_olcumleri.append(g.stil_olcumu)
                self.stil = stl.birlestir(self._stil_olcumleri)
            return
        if isinstance(g, Glif):
            self.glifler.setdefault(g.karakter, []).append(g)
            return
        sayfa = self.sayfa_sayisi
        for x in g:
            self.ekle(Glif(x.karakter, x.en, x.boy, x.alfa, x.taban_y, x.x_yukseklik, sayfa,
                           getattr(x, "giris", None), getattr(x, "cikis", None)))
        self.sayfa_sayisi += 1

    def cikar(self, c: str, sira: int) -> bool:
        """Bir yazılışı profilden çıkarır (kullanıcı "bunu kötü yazmışım" dediğinde). sira 0'dan başlar.
        Karakterin son yazılışı çıkarılamaz; o zaman False döner."""
        liste = self.glifler.get(c)
        if liste is None or not (0 <= sira < len(liste)) or len(liste) <= 1:
            return False
        del liste[sira]
        return True

    @property
    def karakter_sayisi(self) -> int:
        return len(self.glifler)

    @property
    def glif_sayisi(self) -> int:
        return sum(len(v) for v in self.glifler.values())

    def eksikler(self, beklenen: str = TUM_KARAKTERLER) -> list[str]:
        sonuc = []
        for c in beklenen:
            if not c.isspace() and c not in self.glifler and c not in sonuc:
                sonuc.append(c)
        return sonuc

    def yaz(self, hedef):
        """Profili .klm olarak yazar (dosya yolu ya da ikili dosya nesnesi)."""
        if isinstance(hedef, (str, os.PathLike)):
            with open(hedef, "wb") as f:
                self.yaz(f)
            return
        o = io.BytesIO()
        st = self.stil
        # Kotlin sortedMapOf: karakterler UTF-16 kod birimine göre sıralı.
        hepsi = [g for c in sorted(self.glifler) for g in self.glifler[c]]
        bagli = any(g.giris is not None or g.cikis is not None for g in hepsi)
        # Bağ yönü (1.3) olan profil sürüm 4; yoksa eski sürümler (eski uygulamalar da okusun).
        yonlu = any(p is not None and not np.isnan(p.yon) for g in hepsi for p in (g.giris, g.cikis))
        surum = YONLU_SURUM if yonlu else BAGLI_SURUM if bagli else (1 if st is None else SURUM)
        o.write(struct.pack(">ii", SIHIR, surum))
        _utf_yaz(o, self.ad)
        _utf_yaz(o, self.onay.tur)
        _utf_yaz(o, self.onay.kisi)
        o.write(struct.pack(">q", int(self.onay.zaman)))
        o.write(struct.pack(">i", self.sayfa_sayisi))
        o.write(struct.pack(">i", len(hepsi)))
        for g in hepsi:
            kod = ord(g.karakter)
            if kod > 0xFFFF:
                raise ValueError(f"Desteklenmeyen karakter: {g.karakter!r}")
            o.write(struct.pack(">HHHffH", kod, g.en & 0xFFFF, g.boy & 0xFFFF, g.taban_y, g.x_yukseklik, g.sayfa & 0xFFFF))
            o.write(np.ascontiguousarray(g.alfa, np.uint8).tobytes())
        if bagli:
            o.write(b"\x01" if st is not None else b"\x00")
            if st is not None:
                o.write(st.baytlar())
            for g in hepsi:
                for p in (g.giris, g.cikis):
                    if p is None:
                        o.write(b"\x00")
                    else:
                        o.write(b"\x01" + struct.pack(">fff", p.x, p.y, p.kalinlik))
                        if yonlu:
                            o.write(struct.pack(">f", p.yon))
        elif st is not None:
            o.write(st.baytlar())
        hedef.write(o.getvalue())


def oku(kaynak) -> HarfBankasi:
    """.klm profilini okur (dosya yolu, bytes ya da ikili dosya nesnesi)."""
    if isinstance(kaynak, (str, os.PathLike)):
        with open(kaynak, "rb") as f:
            return oku(f)
    if isinstance(kaynak, (bytes, bytearray, memoryview)):
        kaynak = io.BytesIO(bytes(kaynak))
    i = _Okuyucu(kaynak)
    if i.int() != SIHIR:
        raise ValueError("Bu bir Kalem profil dosyası değil")
    surum = i.int()
    if surum not in (1, 2, 3, 4):
        raise ValueError(f"Desteklenmeyen profil sürümü: {surum}")
    ad = i.utf()
    onay = Onay(i.utf(), i.utf(), i.long())
    b = HarfBankasi(ad, onay)
    b.sayfa_sayisi = i.int()
    n = i.int()
    sirali = []
    for _ in range(n):
        c, en, boy, taban, xy, sayfa = struct.unpack(">Hhhffh", i.oku(16))
        if en < 0 or boy < 0:
            raise ValueError("Bozuk profil dosyası")
        alfa = np.frombuffer(i.oku(en * boy), np.uint8).reshape(boy, en).copy()
        sirali.append(Glif(chr(c), en, boy, alfa, taban, xy, sayfa))
    if surum == 2:
        b.stil = stl.oku(i)
    if surum >= 3:
        if i.boolean():
            b.stil = stl.oku(i)

        def bag():
            if not i.boolean():
                return None
            x, y, k = struct.unpack(">fff", i.oku(12))
            yon = struct.unpack(">f", i.oku(4))[0] if surum >= 4 else float("nan")
            return BagNoktasi(x, y, k, yon)

        for g in sirali:
            g.giris = bag()
            g.cikis = bag()
    for g in sirali:
        b.ekle(g)
    return b


class _Okuyucu:
    def __init__(self, f):
        self.f = f

    def oku(self, n: int) -> bytes:
        d = self.f.read(n)
        if len(d) != n:
            raise EOFError("Profil dosyası eksik")
        return d

    def int(self) -> int:
        return struct.unpack(">i", self.oku(4))[0]

    def boolean(self) -> bool:
        """Java readBoolean: tek bayt, sıfır değilse doğru."""
        return self.oku(1)[0] != 0

    def long(self) -> int:
        return struct.unpack(">q", self.oku(8))[0]

    def utf(self) -> str:
        n = struct.unpack(">H", self.oku(2))[0]
        return _mutf8_coz(self.oku(n))


def _utf_yaz(o, s: str):
    """Java DataOutputStream.writeUTF: değiştirilmiş UTF-8 (U+0000 iki bayt, BMP dışı vekil çiftler)."""
    b = bytearray()
    u16 = s.encode("utf-16-be")
    for k in range(0, len(u16), 2):
        c = (u16[k] << 8) | u16[k + 1]
        if 0x0001 <= c <= 0x007F:
            b.append(c)
        elif c <= 0x07FF:
            b += bytes([0xC0 | (c >> 6), 0x80 | (c & 0x3F)])
        else:
            b += bytes([0xE0 | (c >> 12), 0x80 | ((c >> 6) & 0x3F), 0x80 | (c & 0x3F)])
    if len(b) > 65535:
        raise ValueError("Metin çok uzun (UTF > 65535 bayt)")
    o.write(struct.pack(">H", len(b)))
    o.write(bytes(b))


def _mutf8_coz(b: bytes) -> str:
    birimler = []
    i = 0
    while i < len(b):
        c = b[i]
        if c < 0x80:
            birimler.append(c)
            i += 1
        elif c & 0xE0 == 0xC0:
            if i + 1 >= len(b) or b[i + 1] & 0xC0 != 0x80:
                raise ValueError("Bozuk UTF verisi")
            birimler.append(((c & 0x1F) << 6) | (b[i + 1] & 0x3F))
            i += 2
        elif c & 0xF0 == 0xE0:
            if i + 2 >= len(b) or b[i + 1] & 0xC0 != 0x80 or b[i + 2] & 0xC0 != 0x80:
                raise ValueError("Bozuk UTF verisi")
            birimler.append(((c & 0x0F) << 12) | ((b[i + 1] & 0x3F) << 6) | (b[i + 2] & 0x3F))
            i += 3
        else:
            raise ValueError("Bozuk UTF verisi")
    return b"".join(struct.pack(">H", u) for u in birimler).decode("utf-16-be", errors="surrogatepass")
