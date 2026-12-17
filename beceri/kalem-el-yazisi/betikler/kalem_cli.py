#!/usr/bin/env python3
"""Kalem komut satırı: el yazısı profili çıkarır, metni o el yazısıyla PNG/PDF'e yazar.

Her şey bu bilgisayarda çalışır; internet ya da dış API kullanılmaz.

  python3 kalem_cli.py profil  --foto ornek.jpg --onay kendi --cikis profil.klm
  python3 kalem_cli.py profil  --foto ornek.jpg --dogal-foto dogal.jpg --onay kendi --cikis profil.klm
  python3 kalem_cli.py yaz     --profil profil.klm --metin "Merhaba" --cikis yazi.pdf
  python3 kalem_cli.py incele  --pdf form.pdf
  python3 kalem_cli.py doldur  --profil profil.klm --pdf form.pdf --yerlesim yerlesim.json --cikis dolu.pdf
  python3 kalem_cli.py denetle --dosya yazi.png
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

from kalem import ayristirici, banka, damga, fotograf, korumalar, ornek_metin, yazici  # noqa: E402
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
    if cikis.lower().endswith(".pdf"):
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
    print("Görünmez damga: " + ("KAPALI" if a.damgasiz else "açık"))
    if a.stilsiz:
        print("Öğrenilmiş yazma stili: KAPALI (varsayılan aralıklar)")


def komut_incele(a):
    print(json.dumps(kpdf.incele(a.pdf), ensure_ascii=False, indent=1))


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
    print("Üretim kaydı (PDF bilgisi): " + ("KAPALI" if a.damgasiz else "açık"))


def komut_denetle(a):
    yol = Path(a.dosya)
    if yol.suffix.lower() == ".pdf":
        print("Kalem üretim kaydı: " + ("var" if kpdf.uretim_kaydi_var_mi(str(yol)) else "yok"))
        return
    veri = yol.read_bytes()
    guc, bulundu = damga.denetle(Image.open(io.BytesIO(veri)))
    kayit = damga.png_kaydi_oku(veri) if veri[:8] == b"\x89PNG\r\n\x1a\n" else None
    print(f"Görünmez damga gücü: {guc:.1f} (eşik 7) → {'bulundu' if bulundu else 'bulunamadı'}")
    print(f"PNG kaydı: {kayit or 'yok'}")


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

    yz = alt.add_parser("yaz", help="metni el yazısıyla PNG ya da yeni PDF olarak yazar")
    yazi_secenekleri(yz)
    yz.add_argument("--metin")
    yz.add_argument("--metin-dosyasi")
    yz.add_argument("--cikis", required=True, help=".png ya da .pdf")
    yz.set_defaults(f=komut_yaz)

    inc = alt.add_parser("incele", help="PDF'in sayfa boyutlarını, form alanlarını ve metin konumlarını döker")
    inc.add_argument("--pdf", required=True)
    inc.set_defaults(f=komut_incele)

    dl = alt.add_parser("doldur", help="var olan PDF'e verilen konumlara/form alanlarına el yazısıyla yazar")
    yazi_secenekleri(dl)
    dl.add_argument("--pdf", required=True)
    dl.add_argument("--yerlesim", required=True, help="JSON: [{\"metin\":..., \"alan\":...} ya da {\"metin\":..., \"sayfa\":1, \"x\":20, \"y\":40}]")
    dl.add_argument("--cikis", required=True)
    dl.set_defaults(f=komut_doldur)

    dn = alt.add_parser("denetle", help="bir görselde Kalem damgası ya da PDF'te üretim kaydı var mı")
    dn.add_argument("--dosya", required=True)
    dn.set_defaults(f=komut_denetle)

    os_ = alt.add_parser("ornek-sayfa", help="kâğıda elle yazılacak örnek metni gösterir")
    os_.add_argument("--dogal", action="store_true",
                     help="isteğe bağlı ikinci sayfa: doğal yazı (kelimeler her zamanki gibi, harfler birbirine değmeden)")
    os_.set_defaults(f=lambda a: print(ornek_metin.DOGAL if a.dogal else ornek_metin.METIN))

    a = p.parse_args(argv)
    a.f(a)


if __name__ == "__main__":
    main()
