package io.github.iwillcodesomething.kalem.arayuz

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import io.github.iwillcodesomething.kalem.veri.OrnekSayfaCizici
import io.github.iwillcodesomething.kalem.veri.ProfilDeposu
import io.github.iwillcodesomething.kalem.veri.ProfilOzeti
import kalem.cekirdek.AyristirmaSonucu
import kalem.cekirdek.Ayristirici
import kalem.cekirdek.Damga
import kalem.cekirdek.Fotograf
import kalem.cekirdek.FotografRaporu
import kalem.cekirdek.HarfBankasi
import kalem.cekirdek.Kalite
import kalem.cekirdek.Kagit
import kalem.cekirdek.Korumalar
import kalem.cekirdek.Onay
import kalem.cekirdek.OnayTuru
import kalem.cekirdek.OrnekMetin
import kalem.cekirdek.PngMetin
import kalem.cekirdek.VektorCizim
import kalem.cekirdek.YaziAyari
import kalem.cekirdek.YaziSonucu
import kalem.cekirdek.Yazici
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

sealed class Ekran {
    data object Ana : Ekran()
    data object Onay : Ekran()
    data object Ornek : Ekran()
    data object Sonuc : Ekran()
    data class Yaz(val profilId: String) : Ekran()
    /** Profildeki tüm yazılışlar; kullanıcı kötü yazdığı birini çıkarabilir (V2.1). */
    data class Harfler(val profilId: String, val yazdan: Boolean) : Ekran()
    data object Damga : Ekran()
    data object Bilgi : Ekran()
}

class YaziCiktisi(
    val bitmap: Bitmap, val png: ByteArray, val eksikler: Set<Char>, val yedekler: Set<Char>, val damgali: Boolean,
    /** V5: vuruşlar (çizim sırasıyla) ve vektör dışa aktarım için. */
    val sonuc: YaziSonucu,
)

class DamgaRaporu(val pngKaydi: String?, val guc: Double, val bulundu: Boolean, val boyut: String, val olcek: Double = 1.0)

class KalemModel(app: Application) : AndroidViewModel(app) {
    private val depo = ProfilDeposu(app)

    var ekran by mutableStateOf<Ekran>(Ekran.Ana)
    var profiller by mutableStateOf<List<ProfilOzeti>>(emptyList())
        private set
    var mesgul by mutableStateOf<String?>(null)
        private set
    var hata by mutableStateOf<String?>(null)

    // --- Yeni profil taslağı ---
    var taslak by mutableStateOf<HarfBankasi?>(null)
        private set
    var sonAyristirma by mutableStateOf<AyristirmaSonucu?>(null)
        private set
    var sonFotograf by mutableStateOf<Bitmap?>(null)
    var sonRapor by mutableStateOf<FotografRaporu?>(null)
        private set
    var taslakOnay: Onay? = null
    /** Var olan profile sayfa ekleniyorsa onun kimliği (kaydedince aynı profilin üstüne yazılır). */
    var taslakId by mutableStateOf<String?>(null)
        private set
    var taslakAd: String = ""
    var ozelMetin by mutableStateOf("")
    var ornekSayfaKullan by mutableStateOf(true)

    /** Örnek sayfa yerine doğal yazı sayfası (V2): kelime içi harf aralığını öğretir. */
    var dogalSayfa by mutableStateOf(false)

    // --- Yazma ---
    var cikti by mutableStateOf<YaziCiktisi?>(null)
        private set
    var yaziMetni by mutableStateOf("Merhaba! Bu satırları Kalem, örnek sayfadaki harflerimden yeniden yazdı.\nTürkçe harfler de var: ğ, ü, ş, ı, ö, ç.")
    var murekkepMavi by mutableStateOf(true)
    var cizgili by mutableStateOf(false)
    var boyut by mutableStateOf(32f)
    var dogallik by mutableStateOf(1f)
    private val tercihler = app.getSharedPreferences("kalem", android.content.Context.MODE_PRIVATE)

    /** Görünmez damga ve "yapay üretim" kaydı. Varsayılan açık; kullanıcı Yaz ekranından kapatabilir (K-14). */
    var damgaAcik by mutableStateOf(tercihler.getBoolean("damga", true))
        private set

    fun damgaAyarla(acik: Boolean) {
        damgaAcik = acik
        tercihler.edit().putBoolean("damga", acik).apply()
    }

    /** Öğrenilmiş yazma stili (V2): harf ve kelime aralığı, taban oynaması, satır eğimi. Varsayılan açık. */
    var stilAcik by mutableStateOf(tercihler.getBoolean("stil", true))
        private set

    fun stilAyarla(acik: Boolean) {
        stilAcik = acik
        tercihler.edit().putBoolean("stil", acik).apply()
    }
    /** Kardeşlerinden açıkça ayrılan (bozuk) yazılışları kullanma (V2.1, K-18). Varsayılan açık. */
    var enIyiAcik by mutableStateOf(tercihler.getBoolean("eniyi", true))
        private set

    fun enIyiAyarla(acik: Boolean) {
        enIyiAcik = acik
        tercihler.edit().putBoolean("eniyi", acik).apply()
    }

    /**
     * V4: her harfi kişinin kendi yazılışlarından öğrenilen modelle örnekte olmayan yeni bir yazılışa çevirir
     * (K-24). Varsayılan kapalı; ilk yazışta model birkaç saniyede eğitilir.
     */
    var yeniYazilisAcik by mutableStateOf(tercihler.getBoolean("yeniyazilis", false))
        private set

    fun yeniYazilisAyarla(acik: Boolean) {
        yeniYazilisAcik = acik
        tercihler.edit().putBoolean("yeniyazilis", acik).apply()
    }

    // --- Harflerim ---
    /** Harflerim ekranında açık profil ve her yazılışın otomatik değerlendirmesi. */
    var harfProfili by mutableStateOf<HarfBankasi?>(null)
        private set
    var harfDegerlendirme by mutableStateOf<Map<Char, List<Kalite.Degerlendirme>>>(emptyMap())
        private set

    fun harflereGit(id: String, yazdan: Boolean) {
        harfProfili = null
        harfDegerlendirme = emptyMap()
        ekran = Ekran.Harfler(id, yazdan)
        calis("Harfler yükleniyor…") {
            val (b, d) = withContext(Dispatchers.Default) {
                val b = depo.yukle(id)
                b to Kalite.degerlendir(b)
            }
            harfProfili = b
            harfDegerlendirme = d
        }
    }

    /** Bir yazılışı profilden çıkarır ve profili kaydeder. Son yazılış çıkarılamaz. */
    fun yazilisCikar(id: String, c: Char, sira: Int) {
        val b = harfProfili ?: return
        if (!b.cikar(c, sira)) {
            hata = "Bu, \"$c\" harfinin son yazılışı; çıkarılamaz. Önce aynı harfi yeniden yazdığın bir sayfa ekle."
            return
        }
        calis("Kaydediliyor…") {
            val d = withContext(Dispatchers.IO) {
                depo.kaydet(b, id)
                Kalite.degerlendir(b)
            }
            harfProfili = null
            harfProfili = b
            harfDegerlendirme = d
            profiller = withContext(Dispatchers.IO) { depo.liste() }
            cikti = null
        }
    }

    private var tohum = Random.nextLong()

    // --- Damga ---
    var damgaRaporu by mutableStateOf<DamgaRaporu?>(null)
        private set

    init {
        yenile()
    }

    fun yenile() {
        viewModelScope.launch {
            profiller = withContext(Dispatchers.IO) { depo.liste() }
        }
    }

    private fun calis(ne: String, is_: suspend () -> Unit) {
        if (mesgul != null) return
        mesgul = ne
        hata = null
        viewModelScope.launch {
            try {
                is_()
            } catch (t: Throwable) {
                hata = "Bir sorun çıktı: ${t.message ?: t.javaClass.simpleName}"
            } finally {
                mesgul = null
            }
        }
    }

    // ---------------- Profil oluşturma ----------------

    fun yeniProfilBaslat() {
        taslakId = null
        taslak = null
        sonAyristirma = null
        sonFotograf = null
        sonRapor = null
        taslakOnay = null
        ekran = Ekran.Onay
    }

    fun onayVer(ad: String, tur: OnayTuru, kisi: String) {
        val onay = Onay(tur, kisi.trim(), System.currentTimeMillis())
        Korumalar.onayGecerliMi(onay)?.let { hata = it; return }
        taslakAd = ad.trim().ifEmpty { "El yazım" }
        taslakOnay = onay
        taslak = HarfBankasi(taslakAd, onay)
        ekran = Ekran.Ornek
    }

    val beklenenMetin: String get() = when {
        !ornekSayfaKullan -> ozelMetin
        dogalSayfa -> OrnekMetin.DOGAL
        else -> OrnekMetin.METIN
    }

    fun fotografIsle(uri: Uri) {
        val metin = beklenenMetin
        if (metin.isBlank()) {
            hata = "Önce fotoğrafta ne yazdığını yaz."; return
        }
        calis("Harfler ayrılıyor…") {
            val ctx = getApplication<Application>()
            val (bmp, rapor, sonuc) = withContext(Dispatchers.Default) {
                val b = Goruntuler.oku(ctx, uri)
                val h = Fotograf.hazirla(b.width, b.height, Goruntuler.argb(b))
                if (h.rapor.hata != null) {
                    Triple(b, h.rapor, null)
                } else {
                    Triple(Goruntuler.griBitmap(h.goruntu), h.rapor, Ayristirici.ayristir(h.goruntu, metin))
                }
            }
            sonFotograf = bmp
            sonRapor = rapor
            sonAyristirma = sonuc
            ekran = Ekran.Sonuc
        }
    }

    /** Sonuç ekranında "Ekle": son sayfanın harflerini taslak profile katar. */
    fun sayfayiEkle() {
        val t = taslak ?: return
        val s = sonAyristirma ?: return
        if (s.glifler.isEmpty()) {
            hata = "Bu sayfadan harf çıkmadı."; return
        }
        t.ekle(s)
        taslak = t
        sonAyristirma = null
        sonFotograf = null
        sonRapor = null
    }

    fun taslagiKaydet() {
        val t = taslak ?: return
        if (sonAyristirma != null) sayfayiEkle()
        if (t.glifSayisi == 0) {
            hata = "Profilde hiç harf yok."; return
        }
        calis("Kaydediliyor…") {
            val id = withContext(Dispatchers.IO) { depo.kaydet(t, taslakId) }
            profiller = withContext(Dispatchers.IO) { depo.liste() }
            taslak = null
            taslakId = null
            cikti = null
            ekran = Ekran.Yaz(id)
        }
    }

    /** Yazı tipinden sahte örnek sayfa çizer ve gerçek fotoğraf gibi aynı hattan geçirir. */
    fun ornekleDene() {
        calis("Örnek sayfa yazılıyor ve harfler ayrılıyor…") {
            val ctx = getApplication<Application>()
            val onay = Onay(OnayTuru.ORNEK_YAZI_TIPI, "Kalam yazı tipi (OFL)", System.currentTimeMillis())
            val (bmp, sonuc) = withContext(Dispatchers.Default) {
                val b = OrnekSayfaCizici.ciz(ctx, OrnekMetin.METIN, Random.nextLong())
                val h = Fotograf.hazirla(b.width, b.height, Goruntuler.argb(b))
                b to Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
            }
            sonRapor = null
            taslakAd = "Örnek: Kalam yazı tipi"
            taslakOnay = onay
            taslak = HarfBankasi(taslakAd, onay)
            ornekSayfaKullan = true
            dogalSayfa = false
            sonFotograf = bmp
            sonAyristirma = sonuc
            ekran = Ekran.Sonuc
        }
    }

    /** Var olan profile yeni sayfa (ör. doğal yazı sayfası) eklemeye başlar. */
    fun sayfaEkleBaslat(id: String) {
        calis("Profil açılıyor…") {
            val b = withContext(Dispatchers.IO) { depo.yukle(id) }
            taslak = b
            taslakId = id
            taslakAd = b.ad
            taslakOnay = b.onay
            sonAyristirma = null
            sonFotograf = null
            sonRapor = null
            ornekSayfaKullan = true
            dogalSayfa = b.stil?.harfAraligiVar != true
            ekran = Ekran.Ornek
        }
    }

    fun profilDisaAktar(id: String, uri: Uri) {
        calis("Profil dışa aktarılıyor…") {
            val ctx = getApplication<Application>()
            withContext(Dispatchers.IO) {
                val cikis = ctx.contentResolver.openOutputStream(uri) ?: error("Dosya açılamadı")
                cikis.use { depo.disaAktar(id, it) }
            }
            bilgi = "Profil kaydedildi. Bu dosyayı başka bir telefondaki Kalem'e ya da PDF becerisine verebilirsin."
        }
    }

    fun profilIceAktar(uri: Uri) {
        calis("Profil içe aktarılıyor…") {
            val ctx = getApplication<Application>()
            val sonuc = withContext(Dispatchers.IO) {
                runCatching {
                    val giris = ctx.contentResolver.openInputStream(uri) ?: error("Dosya açılamadı")
                    giris.use { depo.iceAktar(it) }
                }
            }
            if (sonuc.isFailure) {
                hata = "Bu dosya bir Kalem profili değil ya da bozuk (${sonuc.exceptionOrNull()?.message ?: "okunamadı"})."
            } else {
                profiller = withContext(Dispatchers.IO) { depo.liste() }
                bilgi = "Profil eklendi."
            }
        }
    }

    /** Bilgi iletisi (hata değil): ör. dışa aktarma tamamlandı. */
    var bilgi by mutableStateOf<String?>(null)

    fun profilSil(id: String) {
        calis("Siliniyor…") {
            withContext(Dispatchers.IO) { depo.sil(id) }
            profiller = withContext(Dispatchers.IO) { depo.liste() }
        }
    }

    // ---------------- Yazma ----------------

    fun yaziyaGit(id: String) {
        cikti = null
        ekran = Ekran.Yaz(id)
    }

    fun yaz(profilId: String, yeniTohum: Boolean = false) {
        Korumalar.metinUygunMu(yaziMetni)?.let { hata = it; return }
        if (yeniTohum || cikti == null) tohum = Random.nextLong()
        val ayar = YaziAyari(
            sayfaEni = 1600,
            xYukseklik = boyut,
            murekkep = if (murekkepMavi) YaziAyari.MAVI else YaziAyari.SIYAH,
            kagit = if (cizgili) Kagit.CIZGILI else Kagit.DUZ,
            dogallik = dogallik,
            tohum = tohum,
            damga = damgaAcik,
            stilKullan = stilAcik,
            enIyiYazilislar = enIyiAcik,
            yeniYazilislar = yeniYazilisAcik,
            vektor = true,
        )
        val metin = yaziMetni
        calis("Yazılıyor…") {
            cikti = withContext(Dispatchers.Default) {
                val banka = depo.yukle(profilId)
                val s = Yazici.yaz(banka, metin, ayar)
                val bmp = Goruntuler.bitmap(s.goruntu)
                YaziCiktisi(bmp, Goruntuler.etiketliPng(bmp, ayar.damga), s.eksikler, s.yedekler, ayar.damga, s)
            }
        }
    }

    fun galeriyeKaydet() {
        val c = cikti ?: return
        calis("Kaydediliyor…") {
            val uri = withContext(Dispatchers.IO) { Goruntuler.galeriyeKaydet(getApplication(), c.png) }
            hata = if (uri != null) "Galeriye kaydedildi (Resimler/Kalem)." else "Kaydedilemedi."
        }
    }

    /** V5: yazıyı SVG ya da vektör PDF olarak kaydeder (çizgiler vuruşlardan, her boyutta keskin). */
    fun vektorKaydet(uri: Uri, pdf: Boolean) {
        val c = cikti ?: return
        calis("Kaydediliyor…") {
            val ctx = getApplication<Application>()
            withContext(Dispatchers.IO) {
                val bayt = if (pdf) VektorCizim.pdf(c.sonuc, c.damgali) else VektorCizim.svg(c.sonuc, c.damgali).toByteArray()
                val cikis = ctx.contentResolver.openOutputStream(uri) ?: error("Dosya açılamadı")
                cikis.use { it.write(bayt) }
            }
            bilgi = if (pdf) "Vektör PDF kaydedildi." else "SVG kaydedildi."
        }
    }

    fun paylas() {
        val c = cikti ?: return
        Goruntuler.paylas(getApplication(), c.png)
    }

    // ---------------- Damga denetimi ----------------

    fun damgaRaporuTemizle() {
        damgaRaporu = null
    }

    fun damgaDenetle(uri: Uri) {
        calis("Damga aranıyor…") {
            val ctx = getApplication<Application>()
            damgaRaporu = withContext(Dispatchers.Default) {
                val bayt = Goruntuler.bayt(ctx, uri)
                val kayit = bayt?.let { PngMetin.oku(it) }
                val b = Goruntuler.oku(ctx, uri, enUzun = 6000)
                val d = Damga.denetle(b.width, b.height, Goruntuler.argb(b))
                DamgaRaporu(kayit, d.guc, d.bulundu, "${b.width}×${b.height}", d.olcek)
            }
        }
    }

    fun geri() {
        val e = ekran
        ekran = when (e) {
            Ekran.Ornek -> if (taslakId != null) Ekran.Ana else Ekran.Onay
            Ekran.Sonuc -> Ekran.Ornek
            is Ekran.Harfler -> if (e.yazdan) Ekran.Yaz(e.profilId) else Ekran.Ana
            else -> Ekran.Ana
        }
        if (ekran == Ekran.Ana) yenile()
    }
}
