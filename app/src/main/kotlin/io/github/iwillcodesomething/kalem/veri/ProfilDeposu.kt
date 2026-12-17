package io.github.iwillcodesomething.kalem.veri

import android.content.Context
import kalem.cekirdek.HarfBankasi
import java.io.File

class ProfilOzeti(val id: String, val ad: String, val karakter: Int, val glif: Int, val sayfa: Int, val ornekMi: Boolean)

/**
 * El yazısı profilleri uygulamanın özel klasöründe durur (filesDir/profiller/<id>.klm).
 * Yedeklenmez (allowBackup=false), başka uygulama okuyamaz, internete gitmez.
 */
class ProfilDeposu(ctx: Context) {
    private val dizin = File(ctx.filesDir, "profiller").apply { mkdirs() }

    fun liste(): List<ProfilOzeti> =
        (dizin.listFiles { f -> f.name.endsWith(".klm") } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
            .mapNotNull { f ->
                runCatching {
                    val b = f.inputStream().buffered().use { HarfBankasi.oku(it) }
                    ProfilOzeti(
                        f.nameWithoutExtension, b.ad, b.karakterSayisi, b.glifSayisi, b.sayfaSayisi,
                        b.onay.tur == kalem.cekirdek.OnayTuru.ORNEK_YAZI_TIPI,
                    )
                }.getOrNull()
            }

    fun yukle(id: String): HarfBankasi = File(dizin, "$id.klm").inputStream().buffered().use { HarfBankasi.oku(it) }

    fun kaydet(b: HarfBankasi, id: String? = null): String {
        val yeniId = id ?: "p${System.currentTimeMillis()}"
        val gecici = File(dizin, "$yeniId.klm.yeni")
        gecici.outputStream().buffered().use { b.yaz(it) }
        val hedef = File(dizin, "$yeniId.klm")
        if (hedef.exists()) hedef.delete()
        gecici.renameTo(hedef)
        return yeniId
    }

    fun sil(id: String) {
        File(dizin, "$id.klm").delete()
    }
}
