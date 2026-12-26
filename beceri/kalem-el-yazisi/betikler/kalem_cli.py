#!/usr/bin/env python3
"""Kalem komut satırı: el yazısı profili çıkarır, metni o el yazısıyla PNG/PDF'e yazar.

Her şey bu bilgisayarda çalışır; internet ya da dış API kullanılmaz.

  python3 kalem_cli.py profil  --foto ornek.jpg --onay kendi --cikis profil.klm
  python3 kalem_cli.py profil  --foto ornek.jpg --dogal-foto dogal.jpg --onay kendi --cikis profil.klm
  python3 kalem_cli.py yaz     --profil profil.klm --metin "Merhaba" --cikis yazi.pdf
  python3 kalem_cli.py incele  --pdf form.pdf
  python3 kalem_cli.py doldur  --profil profil.klm --pdf form.pdf --yerlesim yerlesim.json --cikis dolu.pdf
  python3 kalem_cli.py denetle --dosya yazi.png
  python3 kalem_cli.py harfler profil.klm --cikti harfler.png   (her harfin yazılışlarını numaralı gösterir)
  python3 kalem_cli.py cikar   profil.klm l:2 a:1 [--cikti yeni.klm]   (kötü yazılmış yazılışları çıkarır)
  python3 kalem_cli.py ornek-sayfa [--dogal]   (kâğıda yazılacak örnek metni / doğal yazı sayfasını yazdırır)
"""
from __future__ import annotations

import argparse
import io
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from PIL import Image  # noqa: E402

from kalem import ayristirici, banka, damga, fotograf, kalite, korumalar, ornek_metin, yazici  # noqa: E402
from kalem import pdf as kpdf  # noqa: E402

RENKLER = {"mavi": yazici.MAVI, "siyah": yazici.SIYAH}


def _hata(mesaj: str, kod: int = 2):
    print(f"HATA: {mesaj}", file=sys.stderr)
    sys.exit(kod)


def _ayar(a) -> yazici.YaziAyari:
    return yazici.YaziAyari(
        x_yukseklik=30.0,
        murekkep=RENKLER[a.murekkep],
        kagit="CIZGILI" if a.kagit == "cizgili" else "DUZ",
        dogallik=a.dogallik,
        tohum=a.tohum if a.tohum is not None else int(time.time()) & 0x7FFFFFFF,
        damga=not a.damgasiz,
        stil_kullan=not a.stilsiz,
        en_iyi_yazilislar=not a.tum_yazilislar,
        yeni_yazilislar=a.yeni_yazilislar,
    )


def _metin(a) -> str:
    if a.metin_dosyasi:
        return Path(a.metin_dosyasi).read_text(encoding="utf-8")
    if a.metin is None:
        _hata("--metin ya da --metin-dosyasi gerekli.")
    return a.metin.replace("\\n", "\n")


def _profil_oku(yol: str) -> banka.HarfBankasi:
    try:
        return banka.oku(yol)
    except Exception as e:  # noqa: BLE001
        _hata(f"Profil okunamadı ({yol}): {e}")


def komut_profil(a):
    if a.onay == "izinli" and not (a.kisi or "").strip():
        _hata("--onay izinli için --kisi ile izin veren kişinin adı yazılmalı.")
    tur = {"kendi": "KENDI_YAZIM", "izinli": "IZINLI_BASKASI"}[a.onay]
    metin = Path(a.metin_dosyasi).read_text(encoding="utf-8") if a.metin_dosyasi else ornek_metin.METIN
    b = banka.HarfBankasi(a.ad, banka.Onay(tur, a.kisi or "", int(time.time() * 1000)))
    fotolar = [(f, metin) for f in a.foto] + [(f, ornek_metin.DOGAL) for f in (a.dogal_foto or [])]
    for foto, metin in fotolar:
        img = Image.open(foto)
        g, rapor = fotograf.hazirla(img)
        print(f"{foto}: {rapor.ozet}")
        if rapor.hata:
            print(f"  atlandı: {rapor.hata}")
            continue
        s = ayristirici.ayristir(g, metin)
        for r in s.satirlar:
            durum = "tamam" if r.basarili else "YOK"
            print(f"  satır {r.sira}: {durum} (beklenen {len(r.beklenen)}, bulunan {r.bulunan}) {r.not_}".rstrip())
        for u in s.uyarilar:
            print(f"  uyarı: {u}")
        if s.glifler:
            b.ekle(s)  # harfler ve yazma davranışı (aralıklar, taban, satır eğimi) birlikte
        print(f"  kesilen harf: {len(s.glifler)}")
    if b.glif_sayisi == 0:
        _hata("Hiç harf çıkarılamadı; profil kaydedilmedi.", 1)
    b.yaz(a.cikis)
    if b.stil is not None:
        print(b.stil.ozet())
    eksik = b.eksikler()
    print(f"Profil kaydedildi: {a.cikis} ({b.karakter_sayisi} karakter, {b.glif_sayisi} yazılış)")
    if eksik:
        print("Profilde olmayan karakterler: " + " ".join(eksik))


def komut_yaz(a):
    b = _profil_oku(a.profil)
    metin = _metin(a)
    hata = korumalar.metin_uygun_mu(metin)
    if hata:
        _hata(hata)
    ayar = _ayar(a)
    cikis = a.cikis
    if cikis.lower().endswith(".svg") or (cikis.lower().endswith(".pdf") and a.vektor):
        # V5: vuruşlardan vektör çizim (her boyutta keskin, çizim sırası korunur).
        from kalem import vektor as kvektor

        ayar.vektor = True
        s = yazici.yaz(b, metin, ayar)
        en, boy = s.goruntu.width, s.goruntu.height
        if cikis.lower().endswith(".svg"):
            Path(cikis).write_text(kvektor.svg(s.vuruslar, en, boy, ayar.damga, s.dolgular), encoding="utf-8")
            print(f"SVG yazıldı: {cikis} ({len(s.vuruslar)} vuruş)")
        else:
            Path(cikis).write_bytes(kvektor.pdf(s.vuruslar, en, boy, ayar.damga, s.dolgular))
            print(f"Vektör PDF yazıldı: {cikis} ({len(s.vuruslar)} vuruş, tek sayfa)")
        eksik, yedek = s.eksikler, s.yedekler
    elif cikis.lower().endswith(".pdf"):
        r = kpdf.yeni_pdf(b, metin, cikis, ayar)
        print(f"PDF yazıldı: {cikis} ({r['sayfa']} sayfa)")
        eksik, yedek = r["eksikler"], r["yedekler"]
    else:
        s = yazici.yaz(b, metin, ayar)
        tampon = io.BytesIO()
        s.goruntu.save(tampon, "PNG")
        veri = tampon.getvalue()
        if ayar.damga:
            veri = damga.png_kaydi_ekle(veri)
        Path(cikis).write_bytes(veri)
        print(f"PNG yazıldı: {cikis} ({s.goruntu.width}×{s.goruntu.height})")
        eksik, yedek = s.eksikler, s.yedekler
    if eksik:
        print("Profilde olmadığı için boş bırakılanlar: " + " ".join(sorted(set(eksik))))
    if yedek:
        print("Benzeriyle yazılanlar: " + " ".join(sorted(set(yedek))))
    if a.cikis.lower().endswith(".svg") or (a.cikis.lower().endswith(".pdf") and getattr(a, "vektor", False)):
        print("Vektör çıktıda görünmez damga yok; " + ("üretim kaydı da kapalı." if a.damgasiz
                                                       else "belgeye \"yapay üretim\" kaydı yazıldı."))
    else:
        print("Görünmez damga: " + ("KAPALI" if a.damgasiz else "açık"))
    if a.stilsiz:
        print("Öğrenilmiş yazma stili: KAPALI (varsayılan aralıklar)")
    if a.tum_yazilislar:
        print("Otomatik yazılış seçimi: KAPALI (profildeki tüm yazılışlar kullanıldı)")
    if a.yeni_yazilislar:
        print("Yeni yazılışlar (V4): açık")


def komut_incele(a):
    try:
        veri = kpdf.incele(a.pdf)
    except kpdf.KalemHatasi as e:
        _hata(str(e))
    print(json.dumps(veri, ensure_ascii=False, indent=1))


def komut_doldur(a):
    b = _profil_oku(a.profil)
    try:
        veri = json.loads(Path(a.yerlesim).read_text(encoding="utf-8"))
    except Exception as e:  # noqa: BLE001
        _hata(f"Yerleşim dosyası okunamadı: {e}")
    if isinstance(veri, dict):
        veri = veri.get("yerlesimler", [])
    alanlar = set(kpdf.Yerlesim.__dataclass_fields__)
    try:
        yerlesimler = [kpdf.Yerlesim(**{k: v for k, v in d.items() if k in alanlar}) for d in veri]
    except TypeError as e:
        _hata(f"Yerleşim kaydı hatalı: {e}")
    try:
        r = kpdf.pdfe_yaz(b, a.pdf, yerlesimler, a.cikis, _ayar(a))
    except kpdf.KalemHatasi as e:
        _hata(str(e))
    print(f"PDF yazıldı: {a.cikis} ({len(r['yazilan'])} yazı)")
    if r.get("eksikler"):
        print("Profilde olmadığı için boş bırakılanlar: " + " ".join(sorted(set(r["eksikler"]))))
    if r.get("yedekler"):
        print("Benzeriyle yazılanlar: " + " ".join(sorted(set(r["yedekler"]))))
    print("Üretim kaydı (PDF bilgisi): " + ("KAPALI" if a.damgasiz else "açık"))


def komut_denetle(a):
    yol = Path(a.dosya)
    if yol.suffix.lower() == ".pdf":
        print("Kalem üretim kaydı: " + ("var" if kpdf.uretim_kaydi_var_mi(str(yol)) else "yok"))
        return
    veri = yol.read_bytes()
    guc, bulundu, olcek = damga.denetle_olcekli(Image.open(io.BytesIO(veri)))
    kayit = damga.png_kaydi_oku(veri) if veri[:8] == b"\x89PNG\r\n\x1a\n" else None
    print(f"Görünmez damga gücü: {guc:.1f} (eşik 7) → {'bulundu' if bulundu else 'bulunamadı'}")
    if bulundu and abs(olcek - 1) > 0.005:
        print(f"Görsel özgün boyutunun ≈ {olcek:.2f} katına yeniden boyutlandırılmış.")
    print(f"PNG kaydı: {kayit or 'yok'}")


def _yazi_tipi(boyut: int):
    from PIL import ImageFont

    for ad in ("DejaVuSans.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "Arial.ttf",
               "/System/Library/Fonts/Supplemental/Arial.ttf", "/Library/Fonts/Arial.ttf"):
        try:
            return ImageFont.truetype(ad, boyut)
        except OSError:
            continue
    try:
        return ImageFont.load_default(boyut)
    except TypeError:
        return ImageFont.load_default()


def _etiket(c: str, sira: int) -> str:
    """Görseldeki ad: harf ve 1'den başlayan sıra (ör. l2). Harf olmayanlarda karışmasın diye iki nokta (ör. 1:2)."""
    return f"{c}{sira}" if c.isalpha() else f"{c}:{sira}"


def harf_sayfasi(b: banka.HarfBankasi):
    """Her karakter için bir satır, her yazılış için bir hücre: üstte etiket (l1, l2...), altta otomatik ayrılmışsa
    nedeni. Ayrılan yazılışlar soluk çizilir. Satırlar sütunlara dizilir (görsel çok uzamasın).
    (görsel, [(karakter, sıra, Degerlendirme)]) döndürür."""
    import math
    import textwrap

    from PIL import Image, ImageDraw

    X_YUK = 28.0  # her yazılış x yüksekliği bu kadar piksel olacak biçimde ölçeklenir
    HUCRE_EN = 112
    GLIF_AZAMI = 110
    ARA = 6
    SOL = 46  # satır başındaki karakter için
    yazi = _yazi_tipi(14)
    kucuk = _yazi_tipi(11)
    baslik = _yazi_tipi(26)
    degerler = kalite.degerlendir_banka(b)
    ayrilanlar = []
    bloklar = []  # (karakter, görsel)
    for c in sorted(b.glifler):
        parcalar = []
        for i, (g, d) in enumerate(zip(b.glifler[c], degerler[c])):
            olcek = min(X_YUK / max(g.x_yukseklik, 1e-3), (HUCRE_EN - 10) / max(g.en, 1), GLIF_AZAMI / max(g.boy, 1))
            w, h = max(1, round(g.en * olcek)), max(1, round(g.boy * olcek))
            nedenler = [] if d.kullan else [s.aciklama for s in d.sorunlar]
            metin = "\n".join(textwrap.fill(n, 17) for n in nedenler)
            if metin:
                ayrilanlar.append((c, i + 1, d))
            parcalar.append((g, d, w, h, metin))
        glif_yuk = max(40, max(h for _, _, _, h, _ in parcalar))
        alt_yuk = max([14 * (m.count("\n") + 1) + 4 if m else 0 for *_, m in parcalar])
        hucre_yuk = 20 + glif_yuk + 6 + alt_yuk
        n = len(parcalar)
        sutun = min(n, 6)  # bir satırda en çok 6 yazılış; fazlası alt satırda sürer
        satir_n = math.ceil(n / sutun)
        blok = Image.new("RGB", (SOL + sutun * (HUCRE_EN + ARA), satir_n * (hucre_yuk + ARA)), (255, 255, 255))
        ciz = ImageDraw.Draw(blok)
        ciz.text((SOL // 2, 20 + glif_yuk // 2), c, font=baslik, fill=(0, 0, 0), anchor="mm")
        for k, (g, d, w, h, metin) in enumerate(parcalar):
            x = SOL + (k % sutun) * (HUCRE_EN + ARA)
            y = (k // sutun) * (hucre_yuk + ARA)
            ciz.rectangle((x, y, x + HUCRE_EN - 1, y + hucre_yuk - 1),
                          outline=(215, 215, 215) if d.kullan else (230, 170, 160))
            ciz.text((x + HUCRE_EN // 2, y + 2), _etiket(c, k + 1), font=yazi,
                     fill=(20, 60, 160) if d.kullan else (175, 175, 175), anchor="ma")
            alfa = Image.fromarray(g.alfa, "L").resize((w, h), Image.LANCZOS)
            murekkep = (31, 58, 138) if d.kullan else (200, 206, 222)  # soluk: otomatik kullanılmıyor
            blok.paste(Image.new("RGB", (w, h), murekkep), (x + (HUCRE_EN - w) // 2, y + 20 + glif_yuk - h), alfa)
            if metin:
                ciz.multiline_text((x + HUCRE_EN // 2, y + 20 + glif_yuk + 5), metin, font=kucuk, fill=(185, 60, 50),
                                   anchor="ma", align="center", spacing=3)
        bloklar.append(blok)

    # Karakter satırları sütunlara dizilir; her sütun yaklaşık aynı yükseklikte.
    toplam = sum(bl.height + 9 for bl in bloklar)
    sutun_en = max(bl.width for bl in bloklar) + 16
    sutun_say = max(1, min(max(1, 1800 // sutun_en), math.ceil(toplam / 2000)))
    hedef = toplam / sutun_say
    sutunlar, y = [[]], 0
    for bl in bloklar:
        if y > 0 and y + bl.height / 2 > hedef and len(sutunlar) < sutun_say:
            sutunlar.append([])
            y = 0
        sutunlar[-1].append(bl)
        y += bl.height + 9
    ust = 44
    baslik_metni = (f"{b.ad}: {b.karakter_sayisi} karakter, {b.glif_sayisi} yazılış. Soluk olanlar otomatik "
                    f"kullanılmıyor ({len(ayrilanlar)}).")
    en = max(len(sutunlar) * sutun_en + 10, round(ImageDraw.Draw(Image.new("L", (1, 1))).textlength(baslik_metni, font=yazi)) + 24)
    boy = ust + max(sum(bl.height + 9 for bl in s) for s in sutunlar) + 6
    sayfa = Image.new("RGB", (en, boy), (255, 255, 255))
    ciz = ImageDraw.Draw(sayfa)
    ciz.text((12, 14), baslik_metni, font=yazi, fill=(0, 0, 0))
    for k, s in enumerate(sutunlar):
        x, y = 10 + k * sutun_en, ust
        if k:
            ciz.line((x - 9, ust, x - 9, boy - 6), fill=(225, 225, 225))
        for bl in s:
            sayfa.paste(bl, (x, y))
            y += bl.height + 4
            ciz.line((x, y, x + sutun_en - 20, y), fill=(232, 232, 232))
            y += 5
    return sayfa, ayrilanlar


def komut_harfler(a):
    b = _profil_oku(a.profil)
    if b.glif_sayisi == 0:
        _hata("Profilde hiç yazılış yok.", 1)
    sayfa, ayrilanlar = harf_sayfasi(b)
    sayfa.save(a.cikti)
    print(f"Görsel yazıldı: {a.cikti} ({b.karakter_sayisi} karakter, {b.glif_sayisi} yazılış)")
    if ayrilanlar:
        print("Otomatik kullanılmayan yazılışlar:")
        for c, sira, d in ayrilanlar:
            print(f"  {_etiket(c, sira)}: " + ", ".join(s.aciklama for s in d.sorunlar))
    print(f"Otomatik ayrılan: {len(ayrilanlar)} / {b.glif_sayisi} yazılış")
    print("Kötü yazılmış bir yazılışı çıkarmak için: kalem_cli.py cikar PROFIL.klm l:2 (görseldeki harf ve numara)")


def _yazilis_coz(s: str) -> tuple[str, int]:
    c, ayrac, n = s.rpartition(":")
    if not ayrac and len(s) >= 2 and s[0].isalpha() and s[1:].isdigit():
        c, ayrac, n = s[0], ":", s[1:]  # görseldeki yazımla da olur: l2 = l:2
    if not ayrac or len(c) != 1:
        _hata(f"'{s}' anlaşılamadı: HARF:SIRA biçiminde yazın, ör. l:2 ya da l2 (sıra 1'den başlar).")
    try:
        sira = int(n)
    except ValueError:
        _hata(f"'{s}' içindeki sıra bir sayı değil.")
    if sira < 1:
        _hata(f"'{s}': sıra 1'den başlar.")
    return c, sira


def komut_cikar(a):
    b = _profil_oku(a.profil)
    istek: dict[str, set[int]] = {}
    for s in a.yazilislar:
        c, sira = _yazilis_coz(s)
        istek.setdefault(c, set()).add(sira)
    # Önce hepsi denetlenir; bir hata varsa profile hiç dokunulmaz.
    for c, siralar in istek.items():
        liste = b.glifler.get(c)
        if not liste:
            _hata(f"Profilde '{c}' harfi yok.")
        fazla = sorted(x for x in siralar if x > len(liste))
        if fazla:
            _hata(f"'{c}' harfinin {len(liste)} yazılışı var; {', '.join(_etiket(c, x) for x in fazla)} yok.")
        if len(siralar) >= len(liste):
            _hata(f"'{c}' harfinin son yazılışı çıkarılamaz: {len(liste)} yazılışın hepsi istendi. "
                  f"En az birini bırakın (ya da önce yeni bir örnek sayfa ekleyin).")
    # Numaralar görseldeki gibi kalsın diye her harfte büyükten küçüğe çıkarılır.
    for c, siralar in istek.items():
        for sira in sorted(siralar, reverse=True):
            if not b.cikar(c, sira - 1):
                _hata(f"{_etiket(c, sira)} çıkarılamadı.")
    hedef = Path(a.cikti or a.profil)
    gecici = hedef.with_name(hedef.name + ".yaziliyor")
    b.yaz(str(gecici))
    gecici.replace(hedef)
    for c, siralar in istek.items():
        print(f"'{c}': çıkarılan {', '.join(_etiket(c, x) for x in sorted(siralar))}; kalan {len(b.glifler[c])} yazılış")
    print(f"Profil kaydedildi: {hedef} ({b.karakter_sayisi} karakter, {b.glif_sayisi} yazılış)")
    print("Not: kalan yazılışların numaraları değişti; yeniden bakmak için harfler komutunu çalıştırın.")


def komut_kor_test(a):
    from PIL import Image

    from kalem import kor_test

    if a.ayni_sayfa and a.profil:
        _hata("--ayni-sayfa ile --profil birlikte verilmez: profil fotoğraftan kurulur.")
    if not a.ayni_sayfa and not a.profil:
        _hata("--profil ya da --ayni-sayfa gerekli.")
    b = None if a.ayni_sayfa else _profil_oku(a.profil)
    metin = _metin(a)
    secim = None
    if a.satirlar:
        try:
            secim = [int(x) - 1 for x in a.satirlar.split(",") if x.strip()]
        except ValueError:
            _hata("--satirlar virgülle ayrılmış satır numaraları olmalı, ör. 1,2,7")
    try:
        liste = kor_test.hazirla(b, Image.open(a.foto), metin, a.tohum, secim)
        kor_test.pdf_yaz(liste, a.cikis, a.anahtar)
    except kor_test.KorTestHatasi as e:
        _hata(str(e))
    print(f"Kör test PDF'i yazıldı: {a.cikis} ({len(liste)} satır, yarısı gerçek)")
    print(f"Cevap anahtarı: {a.anahtar} (test bitene kadar açma)")
    print("Puanlamak için: kor-test-puanla --anahtar ANAHTAR --uretilmis 2,5,7")


def komut_kor_test_puanla(a):
    import json

    from kalem import kor_test

    anahtar = json.loads(Path(a.anahtar).read_text(encoding="utf-8"))
    try:
        sanilan = {int(x) for x in a.uretilmis.replace(" ", "").split(",") if x}
        r = kor_test.puanla(anahtar, sanilan)
    except (ValueError, kor_test.KorTestHatasi) as e:
        _hata(f"Numaralar okunamadı: {e}")
    print(f"Doğru sınıflanan: {r['dogru']}/{r['satir']} (%{100 * r['dogruluk']:.0f}; %50 şans düzeyidir)")
    print(f"Gerçek sanılan üretilmiş satır: {r['gercek_sanilan_uretilmis']}/{r['uretilmis']} "
          f"(karışma %{100 * r['karisma']:.0f}; hedef ≥ %40)")


def main(argv=None):
    p = argparse.ArgumentParser(prog="kalem", description="Yerel el yazısı taklidi (imza üretmez).")
    alt = p.add_subparsers(dest="komut", required=True)

    pr = alt.add_parser("profil", help="örnek sayfa fotoğraflarından profil (.klm) çıkarır")
    pr.add_argument("--foto", action="append", required=True, help="örnek sayfa fotoğrafı (birden çok verilebilir)")
    pr.add_argument("--dogal-foto", action="append",
                    help="isteğe bağlı doğal yazı sayfası fotoğrafı (ornek-sayfa --dogal); harf aralığını öğretir")
    pr.add_argument("--onay", choices=["kendi", "izinli"], required=True,
                    help="kendi: yazı benim; izinli: yazı sahibinden açık izin aldım")
    pr.add_argument("--kisi", help="--onay izinli ise izin veren kişinin adı")
    pr.add_argument("--ad", default="Profil", help="profilin adı")
    pr.add_argument("--metin-dosyasi", help="--foto fotoğraflarında yazılı metin (verilmezse örnek sayfa)")
    pr.add_argument("--cikis", required=True)
    pr.set_defaults(f=komut_profil)

    def yazi_secenekleri(q):
        q.add_argument("--profil", required=True)
        q.add_argument("--murekkep", choices=list(RENKLER), default="mavi")
        q.add_argument("--kagit", choices=["duz", "cizgili"], default="duz")
        q.add_argument("--dogallik", type=float, default=1.0, help="0 düzgün, 1 doğal, 2 dağınık")
        q.add_argument("--tohum", type=int, help="aynı tohum aynı yazılışı verir")
        q.add_argument("--damgasiz", action="store_true", help="görünmez damgayı ve üretim kaydını kapatır")
        q.add_argument("--stilsiz", action="store_true",
                       help="profilde öğrenilmiş yazma stilini (aralıklar, satır eğimi) kullanmaz")
        q.add_argument("--tum-yazilislar", action="store_true",
                       help="otomatik seçimi kapatır: kardeşlerinden açıkça ayrılan (bozuk) yazılışlar da kullanılır")
        q.add_argument("--yeni-yazilislar", action="store_true",
                       help="V4: her harfi kişinin kendi yazılışlarından öğrenilen modelle yeni bir yazılışa çevirir")

    yz = alt.add_parser("yaz", help="metni el yazısıyla PNG, SVG ya da yeni PDF olarak yazar")
    yazi_secenekleri(yz)
    yz.add_argument("--vektor", action="store_true",
                    help="V5: PDF'i piksel yerine kalem vuruşlarından vektör çizer (tek sayfa); .svg çıkış zaten vektördür")
    yz.add_argument("--metin")
    yz.add_argument("--metin-dosyasi")
    yz.add_argument("--cikis", required=True, help=".png, .svg ya da .pdf")
    yz.set_defaults(f=komut_yaz)

    inc = alt.add_parser("incele", help="PDF'in sayfa boyutlarını, form alanlarını ve metin konumlarını döker")
    inc.add_argument("--pdf", required=True)
    inc.set_defaults(f=komut_incele)

    dl = alt.add_parser("doldur", help="var olan PDF'e verilen konumlara/form alanlarına el yazısıyla yazar")
    yazi_secenekleri(dl)
    dl.add_argument("--pdf", required=True)
    dl.add_argument("--yerlesim", required=True, help="JSON: [{\"metin\":..., \"alan\":...}, {\"metin\":..., \"sayfa\":1, \"cizgi\":3}, "
                    "{\"metin\":..., \"sayfa\":1, \"hucre\":5} ya da {\"metin\":..., \"sayfa\":1, \"x\":20, \"y\":40}]")
    dl.add_argument("--cikis", required=True)
    dl.set_defaults(f=komut_doldur)

    dn = alt.add_parser("denetle", help="bir görselde Kalem damgası ya da PDF'te üretim kaydı var mı")
    dn.add_argument("--dosya", required=True)
    dn.set_defaults(f=komut_denetle)

    hf = alt.add_parser("harfler", help="her harfin yazılışlarını numaralı bir görselde gösterir (otomatik ayrılanlar soluk)")
    hf.add_argument("profil", help="profil dosyası (.klm)")
    hf.add_argument("--cikti", "--cikis", dest="cikti", required=True, help="yazılacak görsel (.png)")
    hf.set_defaults(f=komut_harfler)

    ck = alt.add_parser("cikar", help="kötü yazılmış yazılışları profilden çıkarır (numaralar harfler görselindeki gibi)")
    ck.add_argument("profil", help="profil dosyası (.klm)")
    ck.add_argument("yazilislar", nargs="+", metavar="HARF:SIRA",
                    help="çıkarılacak yazılışlar, ör. l:2 a:1 (sıra 1'den başlar, harfler görselindeki numara)")
    ck.add_argument("--cikti", "--cikis", dest="cikti",
                    help="yeni profil dosyası; verilmezse girdi profilinin üzerine yazılır")
    ck.set_defaults(f=komut_cikar)

    kt = alt.add_parser("kor-test", help="gerçek ve üretilmiş satırları karışık bir PDF'e koyar; cevap anahtarı ayrı dosyada")
    kt.add_argument("--profil")
    kt.add_argument("--ayni-sayfa", action="store_true",
                    help="profili bu fotoğraftan kur; her satır, o satır dışarıda bırakılmış profille yazılır")
    kt.add_argument("--satirlar", help="teste girecek satırlar (1'den başlar), ör. 1,2,7,8")
    kt.add_argument("--foto", required=True, help="kişinin gerçek el yazısı sayfasının fotoğrafı")
    kt.add_argument("--metin")
    kt.add_argument("--metin-dosyasi", help="fotoğrafta yazılı metin, satır satır (aynı satırlar Kalem'le de yazılır)")
    kt.add_argument("--cikis", required=True, help="test PDF'i")
    kt.add_argument("--anahtar", required=True, help="cevap anahtarı (JSON); test bitene kadar açılmamalı")
    kt.add_argument("--tohum", type=int, default=1)
    kt.set_defaults(f=komut_kor_test)

    kp = alt.add_parser("kor-test-puanla", help="kör testte üretilmiş sanılan numaralardan sonucu hesaplar")
    kp.add_argument("--anahtar", required=True)
    kp.add_argument("--uretilmis", required=True, help="üretilmiş sanılan satır numaraları, virgülle: 2,5,7 (hiçbiri ise boş)")
    kp.set_defaults(f=komut_kor_test_puanla)

    os_ = alt.add_parser("ornek-sayfa", help="kâğıda elle yazılacak örnek metni gösterir")
    os_.add_argument("--dogal", action="store_true",
                     help="isteğe bağlı ikinci sayfa: doğal yazı (kelimeler her zamanki gibi, harfler birbirine değmeden)")
    os_.set_defaults(f=lambda a: print(ornek_metin.DOGAL if a.dogal else ornek_metin.METIN))

    a = p.parse_args(argv)
    a.f(a)


if __name__ == "__main__":
    main()
