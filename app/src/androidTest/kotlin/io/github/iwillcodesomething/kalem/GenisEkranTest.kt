package io.github.iwillcodesomething.kalem

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.iwillcodesomething.kalem.arayuz.KalemModel
import io.github.iwillcodesomething.kalem.arayuz.KalemUygulamasi
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import io.github.iwillcodesomething.kalem.veri.OrnekSayfaCizici
import io.github.iwillcodesomething.kalem.veri.ProfilDeposu
import kalem.cekirdek.Ayristirici
import kalem.cekirdek.HarfBankasi
import kalem.cekirdek.Onay
import kalem.cekirdek.OnayTuru
import kalem.cekirdek.OrnekMetin
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tablet (Tab S10+ yatay ≈ 1280×800 dp) ve telefon genişliğinde "Yaz" ekranının düzeni (K-34). */
@RunWith(AndroidJUnit4::class)
class GenisEkranTest {
    @get:Rule val kural = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private var profilId: String? = null

    private fun profilHazirla(): String {
        val sayfa = OrnekSayfaCizici.ciz(app, OrnekMetin.METIN, 7L)
        val sonuc = Ayristirici.ayristir(sayfa.width, sayfa.height, Goruntuler.argb(sayfa), OrnekMetin.METIN)
        val banka = HarfBankasi("genis-ekran", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Kalam", 0L))
        banka.ekle(sonuc)
        return ProfilDeposu(app).kaydet(banka).also { profilId = it }
    }

    @After
    fun temizle() {
        profilId?.let { ProfilDeposu(app).sil(it) }
    }

    @Test
    fun tablettaAyarlarSoldaCiktiSagda() {
        val id = profilHazirla()
        val model = KalemModel(app)
        model.yaziyaGit(id)
        kural.setContent {
            Box(Modifier.requiredSize(1280.dp, 800.dp)) { KalemUygulamasi(model) }
        }
        kural.onNodeWithTag("sol-sutun").assertExists()
        kural.onNodeWithTag("sag-sutun").assertExists()
        kural.onNodeWithTag("yaz-dugmesi").performClick()
        kural.waitUntil(60_000) {
            kural.onAllNodes(hasContentDescription("Üretilen el yazısı")).fetchSemanticsNodes().isNotEmpty()
        }
        kural.onNode(hasContentDescription("Üretilen el yazısı") and hasAnyAncestor(hasTestTag("sag-sutun"))).assertExists()
    }

    @Test
    fun telefondaTekSutun() {
        val id = profilHazirla()
        val model = KalemModel(app)
        model.yaziyaGit(id)
        kural.setContent {
            Box(Modifier.requiredSize(400.dp, 800.dp)) { KalemUygulamasi(model) }
        }
        kural.onNodeWithTag("yaz-dugmesi").assertExists()
        kural.onNodeWithTag("sol-sutun").assertDoesNotExist()
        kural.onNodeWithTag("sag-sutun").assertDoesNotExist()
    }
}
