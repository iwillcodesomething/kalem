"""PDF katmanı ve komut satırı testleri. Yalnızca sentetik (OFL yazı tipi) profil kullanılır.

Çalıştırma: python3 -m pytest testler   ya da   python3 testler/test_pdf.py
"""
from __future__ import annotations

import functools
import io
import json
import subprocess
import sys
import tempfile
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402
from pypdf import PdfReader  # noqa: E402
from reportlab.lib.pagesizes import A4  # noqa: E402
from reportlab.pdfgen import canvas  # noqa: E402

import sahte  # noqa: E402
from kalem import ayristirici, banka, fotograf  # noqa: E402
from kalem import ornek_metin as om  # noqa: E402
from kalem import pdf as kpdf  # noqa: E402
from kalem.yazici import YaziAyari  # noqa: E402

CLI = Path(__file__).resolve().parent.parent / "betikler" / "kalem_cli.py"


@functools.lru_cache(maxsize=None)
def profil():
    g, _ = fotograf.hazirla(sahte.sayfa("Caveat", om.METIN, 5))
    s = ayristirici.ayristir(g, om.METIN)
    b = banka.HarfBankasi("Caveat", banka.Onay("ORNEK_YAZI_TIPI", "Caveat", 0))
    b.ekle(s)
    return b


def _form() -> bytes:
    t = io.BytesIO()
    c = canvas.Canvas(t, pagesize=A4)
    c.drawString(60, 720, "Aciklama:")
    c.acroForm.textfield(name="aciklama", x=140, y=650, width=380, height=70)
    c.drawString(60, 600, "Imza:")
    c.acroForm.textfield(name="imza", x=140, y=592, width=200, height=24)
    c.showPage()
    c.save()
    return t.getvalue()


def _murekkep_orani(pdf_bayt: bytes) -> int:
    """PDF içindeki görüntü nesnelerinin sayısı (yazı katmanları görüntü olarak gömülür)."""
    r = PdfReader(io.BytesIO(pdf_bayt))
    return sum(len(p.images) for p in r.pages)


def test_yeni_pdf_cok_sayfa_ve_uretim_kaydi():
    metin = ("Bugün sabah erkenden kalktım ve kütüphaneye gittim. " * 30)[:1500]
    cikis = io.BytesIO()
    r = kpdf.yeni_pdf(profil(), metin, cikis, YaziAyari(tohum=3))
    okuyucu = PdfReader(io.BytesIO(cikis.getvalue()))
    assert r["sayfa"] >= 2 and len(okuyucu.pages) == r["sayfa"]
    w, h = float(okuyucu.pages[0].mediabox.width), float(okuyucu.pages[0].mediabox.height)
    assert abs(w - 595.3) < 1 and abs(h - 841.9) < 1  # A4
    assert kpdf.uretim_kaydi_var_mi(io.BytesIO(cikis.getvalue()))


def test_yeni_pdf_damgasiz_kayit_yok():
    cikis = io.BytesIO()
    kpdf.yeni_pdf(profil(), "Kısa bir deneme yazısı.", cikis, YaziAyari(tohum=3, damga=False))
    assert not kpdf.uretim_kaydi_var_mi(io.BytesIO(cikis.getvalue()))


def test_form_alanina_ve_konuma_yazar_alan_kutusu_kalkar():
    cikis = io.BytesIO()
    kpdf.pdfe_yaz(profil(), io.BytesIO(_form()), [
        kpdf.Yerlesim(metin="Toplantı perşembe saat 14.00'te.", alan="aciklama"),
        kpdf.Yerlesim(metin="kahve alınacak", sayfa=1, x=30, y=120, en=80),
    ], cikis, YaziAyari(tohum=1))
    r = PdfReader(io.BytesIO(cikis.getvalue()))
    adlar = [a.get_object().get("/T") for a in r.pages[0].get("/Annots", [])]
    assert "aciklama" not in adlar and "imza" in adlar
    assert _murekkep_orani(cikis.getvalue()) >= 2


def test_imza_alanina_ve_isim_metnine_yazmaz():
    for y in (kpdf.Yerlesim(metin="Merhaba dünya", alan="imza"),
              kpdf.Yerlesim(metin="Ahmet Yılmaz", sayfa=1, x=20, y=20),
              kpdf.Yerlesim(metin="imza buraya", sayfa=1, x=20, y=20)):
        try:
            kpdf.pdfe_yaz(profil(), io.BytesIO(_form()), [y], io.BytesIO())
        except kpdf.KalemHatasi:
            continue
        raise AssertionError(f"reddedilmeliydi: {y}")


def test_yazi_kutuya_sigar():
    img, (w, h, ust), *_ = kpdf._kutuya_yazi(profil(), kpdf.Yerlesim(metin="uzun bir cümle " * 6), (0, 0, 60 * kpdf.MM, 12 * kpdf.MM), YaziAyari(tohum=2))
    assert w <= 60 * kpdf.MM + 0.01 and h <= 12 * kpdf.MM + 0.01 and ust >= 0
    assert np.asarray(img)[:, :, 3].max() > 200


def test_komut_satiri_uctan_uca():
    with tempfile.TemporaryDirectory() as d:
        d = Path(d)
        foto = d / "ornek.png"
        sahte.sayfa("PatrickHand", om.METIN, 9).save(foto)

        def calistir(*a, beklenen=0):
            p = subprocess.run([sys.executable, str(CLI), *a], capture_output=True, text=True)
            assert p.returncode == beklenen, p.stdout + p.stderr
            return p.stdout + p.stderr

        # Onay verilmeden profil çıkmaz.
        calistir("profil", "--foto", str(foto), "--cikis", str(d / "p.klm"), beklenen=2)
        cikti = calistir("profil", "--foto", str(foto), "--onay", "kendi", "--cikis", str(d / "p.klm"))
        assert "Profil kaydedildi" in cikti
        calistir("yaz", "--profil", str(d / "p.klm"), "--metin", "Merhaba, bu bir deneme.", "--cikis", str(d / "y.png"), "--tohum", "4")
        assert "bulundu" in calistir("denetle", "--dosya", str(d / "y.png"))
        calistir("yaz", "--profil", str(d / "p.klm"), "--metin", "Merhaba, bu bir deneme.", "--cikis", str(d / "y2.png"), "--damgasiz")
        assert "bulunamadı" in calistir("denetle", "--dosya", str(d / "y2.png"))
        (d / "form.pdf").write_bytes(_form())
        bilgi = json.loads(calistir("incele", "--pdf", str(d / "form.pdf")))
        assert {a["alan"] for a in bilgi["alanlar"]} == {"aciklama", "imza"}
        assert next(a for a in bilgi["alanlar"] if a["alan"] == "imza")["imza_alani"]
        (d / "y.json").write_text(json.dumps([{"alan": "aciklama", "metin": "Notlar ekte."}]), encoding="utf-8")
        calistir("doldur", "--profil", str(d / "p.klm"), "--pdf", str(d / "form.pdf"), "--yerlesim", str(d / "y.json"), "--cikis", str(d / "dolu.pdf"))
        assert "var" in calistir("denetle", "--dosya", str(d / "dolu.pdf"))
        calistir("yaz", "--profil", str(d / "p.klm"), "--metin", "İmza", "--cikis", str(d / "x.png"), beklenen=2)


def test_komut_satiri_dogal_sayfa_ve_stilsiz():
    with tempfile.TemporaryDirectory() as d:
        d = Path(d)

        def calistir(*a, beklenen=0):
            p = subprocess.run([sys.executable, str(CLI), *a], capture_output=True, text=True)
            assert p.returncode == beklenen, p.stdout + p.stderr
            return p.stdout + p.stderr

        assert calistir("ornek-sayfa", "--dogal").strip() == om.DOGAL
        assert calistir("ornek-sayfa").strip() == om.METIN
        sahte.sayfa("PatrickHand", om.METIN, 9).save(d / "ornek.png")
        sahte.sayfa("PatrickHand", om.DOGAL, 10).save(d / "dogal.png")
        cikti = calistir("profil", "--foto", str(d / "ornek.png"), "--dogal-foto", str(d / "dogal.png"),
                         "--onay", "kendi", "--cikis", str(d / "p.klm"))
        assert "kelime içi harf aralığı öğrenildi" in cikti, cikti
        assert banka.oku(str(d / "p.klm")).stil.harf_araligi_var
        ortak = ("yaz", "--profil", str(d / "p.klm"), "--metin", "Merhaba, bu bir deneme.", "--tohum", "4", "--damgasiz")
        calistir(*ortak, "--cikis", str(d / "stilli.png"))
        assert "KAPALI" in calistir(*ortak, "--stilsiz", "--cikis", str(d / "stilsiz.png"))
        a = np.asarray(Image.open(d / "stilli.png"))
        b = np.asarray(Image.open(d / "stilsiz.png"))
        assert a.shape != b.shape or not np.array_equal(a, b)


if __name__ == "__main__":
    hatali = 0
    for ad, f in list(globals().items()):
        if ad.startswith("test_") and callable(f):
            t = time.time()
            try:
                f()
                print(f"GEÇTİ  {ad} ({time.time() - t:.1f} sn)")
            except Exception as e:  # noqa: BLE001
                hatali += 1
                print(f"KALDI  {ad}: {type(e).__name__}: {e}")
    sys.exit(1 if hatali else 0)
