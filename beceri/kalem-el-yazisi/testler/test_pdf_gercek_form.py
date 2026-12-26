"""Gerçek boş formlarda bulunan hatalar (docs/BECERI-GERCEK-FORMLAR.md). Gerçek formlar depoda değil; her hata
burada onu yeniden üreten küçük bir sahte formla sınanır."""
from __future__ import annotations

import io
import sys
from dataclasses import replace
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "betikler"))

import numpy as np  # noqa: E402
from pypdf import PdfReader, PdfWriter  # noqa: E402
from pypdf.generic import RectangleObject  # noqa: E402
from reportlab.lib.colors import Color  # noqa: E402
from reportlab.lib.pagesizes import A4  # noqa: E402
from reportlab.pdfgen import canvas  # noqa: E402

from kalem import pdf as kpdf  # noqa: E402
from kalem import yazici as yz  # noqa: E402
from kalem.yazici import YaziAyari  # noqa: E402
from test_pdf import profil  # noqa: E402

MM = 72.0 / 25.4


def _resim_kutulari(pdf_bayt: bytes, sayfa: int = 0) -> list[tuple[float, float, float, float]]:
    """Sayfaya çizilen görüntülerin sayfa koordinatlarındaki kutuları (x0, y0, x1, y1 punto)."""
    kutular = []

    def once(op, args, cm, tm):
        if op == b"Do":
            x0, y0 = cm[4], cm[5]
            kutular.append((x0, y0, x0 + cm[0], y0 + cm[3]))
    PdfReader(io.BytesIO(pdf_bayt)).pages[sayfa].extract_text(visitor_operand_before=once)
    return kutular


def _alanli_form(**alan) -> bytes:
    t = io.BytesIO()
    c = canvas.Canvas(t, pagesize=A4)
    c.drawString(60, 720, "Name:")
    c.acroForm.textfield(name="ad", x=140, y=712, width=220, height=22, **alan)
    c.showPage()
    c.save()
    return t.getvalue()


def test_sayfa_kutusu_kayik_formda_yazi_alanin_icinde():
    """Lüksemburg formu: sayfa kutusu (−12, 12)'den başlıyordu, yazı alanın 4 mm sağına ve altına düşüyordu."""
    r = PdfReader(io.BytesIO(_alanli_form()))
    w = PdfWriter(clone_from=r)
    w.pages[0].mediabox = RectangleObject([-11.96, 11.99, 583.24, 853.67])
    t = io.BytesIO()
    w.write(t)
    cikis = io.BytesIO()
    kpdf.pdfe_yaz(profil(), io.BytesIO(t.getvalue()), [kpdf.Yerlesim(metin="Deniz", alan="ad")], cikis,
                  YaziAyari(tohum=1))
    kutular = _resim_kutulari(cikis.getvalue())
    assert kutular
    for x0, y0, x1, y1 in kutular:
        assert 140 - 1 <= x0 and x1 <= 360 + 1 and 712 - 1 <= y0 and y1 <= 734 + 1, (x0, y0, x1, y1)


def _imza_formu() -> bytes:
    """Alman üyelik formu gibi: imza yazısı çizginin altında; Lüksemburg formu gibi: imza yazısı aynı satırın
    uzak bir yerinde, soldaki etiketle tek metin bloğunda."""
    t = io.BytesIO()
    c = canvas.Canvas(t, pagesize=A4)
    c.line(30 * MM, 500, 75 * MM, 500)
    c.setFontSize(7)
    c.drawString(45 * MM, 490, "Datum")
    c.line(85 * MM, 500, 175 * MM, 500)
    c.drawString(120 * MM, 490, "Unterschrift")
    # Aynı satırda: "28 G) crédit ... CIM" ve çok sağda "signature de l'employeur" (Td ile, aynı BT).
    c.line(135 * MM, 312, 170 * MM, 312)
    to = c.beginText(18 * MM, 300)
    to.setFont("Helvetica", 7)
    to.textOut("28 G) credit d'impot monoparental CIM")
    to.moveCursor(120 * MM, 0)
    to.textOut("signature de l'employeur")
    c.drawText(to)
    c.acroForm.textfield(name="CIM", x=90 * MM, y=297, width=26 * MM, height=13)
    # İspanyol formu: "(Firma)" yazısı tarih alanının 7 mm altında, imza yeri ayrı.
    c.acroForm.textfield(name="YY_FECHA", x=186 * MM, y=330, width=16 * MM, height=16)
    c.drawString(189 * MM, 330 - 7 * MM, "(Firma)")
    c.showPage()
    c.save()
    return t.getvalue()


def test_imza_yazisi_cizginin_altinda_ya_da_uzakta_olsa_da_imza_yeri():
    veri = _imza_formu()
    bilgi = kpdf.incele(io.BytesIO(veri))
    cizgiler = {round(c["x"]): c for c in bilgi["cizgiler"]}
    assert cizgiler[85]["imza_alani"] is True  # Unterschrift (altında)
    assert cizgiler[30]["imza_alani"] is False  # Datum
    assert cizgiler[135]["imza_alani"] is True  # signature de l'employeur
    alanlar = {a["alan"]: a for a in bilgi["alanlar"]}
    assert alanlar["CIM"]["imza_alani"] is False  # tutar alanı kilitlenmez
    assert alanlar["YY_FECHA"]["imza_alani"] is False  # tarih alanı kilitlenmez
    for no in (cizgiler[85]["cizgi"], cizgiler[135]["cizgi"]):
        try:
            kpdf.pdfe_yaz(profil(), io.BytesIO(veri), [kpdf.Yerlesim(metin="okudum", sayfa=1, cizgi=no)], io.BytesIO())
        except kpdf.KalemHatasi:
            continue
        raise AssertionError(f"{no}. çizgi imza yeri, reddedilmeliydi")
    kpdf.pdfe_yaz(profil(), io.BytesIO(veri), [kpdf.Yerlesim(metin="2026", alan="YY_FECHA"),
                                              kpdf.Yerlesim(metin="12,50", alan="CIM")], io.BytesIO())


def test_sifreli_formlar_acilir():
    """İspanyol formu: açma parolası boş, AES ile şifreli; inceleme çöküyordu."""
    r = PdfReader(io.BytesIO(_alanli_form()))
    w = PdfWriter(clone_from=r)
    w.encrypt(user_password="", owner_password="sahip", algorithm="AES-128")
    t = io.BytesIO()
    w.write(t)
    bilgi = kpdf.incele(io.BytesIO(t.getvalue()))
    assert [a["alan"] for a in bilgi["alanlar"]] == ["ad"]
    cikis = io.BytesIO()
    kpdf.pdfe_yaz(profil(), io.BytesIO(t.getvalue()), [kpdf.Yerlesim(metin="Deniz", alan="ad")], cikis)
    assert _resim_kutulari(cikis.getvalue())
    # Açma parolası isteyen PDF'e yazılmaz; anlaşılır bir hata verilir.
    w = PdfWriter(clone_from=r)
    w.encrypt(user_password="gizli", owner_password="sahip", algorithm="AES-128")
    t = io.BytesIO()
    w.write(t)
    try:
        kpdf.incele(io.BytesIO(t.getvalue()))
    except kpdf.KalemHatasi as e:
        assert "parola" in str(e)
    else:
        raise AssertionError("parolalı PDF reddedilmeliydi")


def test_doldururken_profilde_olmayan_karakter_bildirilir():
    """Alman formunda e-posta adresindeki @ sessizce düşüyordu."""
    r = kpdf.pdfe_yaz(profil(), io.BytesIO(_alanli_form()), [kpdf.Yerlesim(metin="deniz@ornek.org", alan="ad")],
                      io.BytesIO())
    assert "@" in r["eksikler"]


def test_uzun_metin_kutuya_kucuk_harfle_yeniden_bolunur():
    """Alman formunun "Bemerkung" kutusu: uzun metin yalnız küçültülüyor, kutunun yarısı boş kalıyordu."""
    t = io.BytesIO()
    c = canvas.Canvas(t, pagesize=A4)
    c.acroForm.textfield(name="not", x=60, y=300, width=480, height=60)
    c.showPage()
    c.save()
    metin = ("Ich interessiere mich vor allem für Elektronik und Löten. Am Donnerstag kann ich leider nicht, "
             "sonst passt jeder Abend. Bitte meldet euch per E-Mail, wenn noch etwas fehlt.")
    cikis = io.BytesIO()
    kpdf.pdfe_yaz(profil(), io.BytesIO(t.getvalue()), [kpdf.Yerlesim(metin=metin, alan="not")], cikis,
                  YaziAyari(tohum=2))
    (x0, y0, x1, y1), = _resim_kutulari(cikis.getvalue())
    assert x1 - x0 >= 0.7 * 480, x1 - x0
    assert 60 - 1 <= x0 and x1 <= 540 + 1 and 300 - 1 <= y0 and y1 <= 360 + 1


def test_doldurulan_alanin_cercevesi_korunur():
    """Alman formunda doldurulan alanların basılı çerçevesi kayboluyordu."""
    veri = _alanli_form(borderColor=Color(0.1, 0.1, 0.1), fillColor=Color(0.93, 0.93, 0.93), borderWidth=1)
    cikis = io.BytesIO()
    kpdf.pdfe_yaz(profil(), io.BytesIO(veri), [kpdf.Yerlesim(metin="Deniz", alan="ad")], cikis)
    dikdortgenler = []

    def once(op, args, cm, tm):
        if op == b"re":
            x, y, w, h = (float(v) for v in args)
            dikdortgenler.append((cm[4] + x, cm[5] + y, w, h))
    PdfReader(io.BytesIO(cikis.getvalue())).pages[0].extract_text(visitor_operand_before=once)
    assert any(abs(x - 140) < 2 and abs(y - 712) < 2 and abs(w - 220) < 3 and abs(h - 22) < 3
               for x, y, w, h in dikdortgenler), dikdortgenler


def test_buyutulen_satir_sayfadan_tasip_kesilmez():
    """Satırdan satıra boyut oynaması bir satırı büyütünce son kelimeler sayfanın (form kutusunun) dışına
    taşıp kesiliyordu ("leider nicht," kayboluyordu)."""
    b = profil()
    eski = b.stil
    b.stil = replace(eski, olcek_sapma=0.6)
    try:
        metin = ("Am Donnerstag kann ich leider nicht, sonst passt jeder Abend. " * 6).strip()
        kesik = 0
        for tohum in range(1, 9):
            s = yz.yaz(b, metin, YaziAyari(tohum=tohum, sayfa_eni=900, damga=False))
            alfa = np.asarray(s.murekkep_katmani)[..., 3]
            kesik += int(alfa[:, -2:].max() > 0)
        assert kesik == 0, f"{kesik} sayfada yazı sağ kenarda kesildi"
    finally:
        b.stil = eski


def test_tarak_alanda_her_karakter_kendi_kutusunda():
    """Fransız sağlık formu: tarih ve numara alanları karakter kutulu (tarak) alanlardı; yazı kutulara oturmuyordu."""
    t = io.BytesIO()
    c = canvas.Canvas(t, pagesize=A4)
    c.acroForm.textfield(name="tarih", x=100, y=500, width=200, height=20, maxlen=10, fieldFlags="comb")
    c.showPage()
    c.save()
    bilgi = kpdf.incele(io.BytesIO(t.getvalue()))
    assert bilgi["alanlar"][0]["karakter_kutusu"] == 10
    cikis = io.BytesIO()
    kpdf.pdfe_yaz(profil(), io.BytesIO(t.getvalue()), [kpdf.Yerlesim(metin="01 01 2025", alan="tarih")], cikis)
    kutular = sorted(_resim_kutulari(cikis.getvalue()))
    assert len(kutular) == 8  # iki boşluk boş kalır
    hucreler = [j for j, ch in enumerate("01 01 2025") if ch != " "]
    for (x0, y0, x1, y1), j in zip(kutular, hucreler):
        orta = (x0 + x1) / 2
        assert 100 + j * 20 <= orta <= 100 + (j + 1) * 20, (j, orta)
        assert 500 - 1 <= y0 and y1 <= 520 + 1
    try:
        kpdf.pdfe_yaz(profil(), io.BytesIO(t.getvalue()), [kpdf.Yerlesim(metin="01.01.20255", alan="tarih")], io.BytesIO())
    except kpdf.KalemHatasi as e:
        assert "10" in str(e)
    else:
        raise AssertionError("fazla karakter reddedilmeliydi")
