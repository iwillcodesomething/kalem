@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.github.iwillcodesomething.kalem.arayuz

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import kalem.cekirdek.YaziSonucu
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import io.github.iwillcodesomething.kalem.BuildConfig
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import kalem.cekirdek.Glif
import kalem.cekirdek.OnayTuru
import kalem.cekirdek.OrnekMetin

private val MurekkepRengi = Color(0xFF1F3A8A)
private val KagitRengi = Color(0xFFF8F6F0)

@Composable
fun KalemUygulamasi(model: KalemModel) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = MurekkepRengi,
            onPrimary = Color.White,
            background = KagitRengi,
            surface = Color(0xFFFFFDF8),
            surfaceVariant = Color(0xFFEDEAE0),
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(KagitRengi)
                .safeDrawingPadding()
        ) {
            BackHandler(enabled = model.ekran != Ekran.Ana) { model.geri() }
            when (val e = model.ekran) {
                Ekran.Ana -> AnaEkran(model)
                Ekran.Onay -> OnayEkrani(model)
                Ekran.Ornek -> OrnekEkrani(model)
                Ekran.Sonuc -> SonucEkrani(model)
                is Ekran.Yaz -> YazEkrani(model, e.profilId)
                is Ekran.Harfler -> HarflerEkrani(model, e.profilId)
                Ekran.Damga -> DamgaEkrani(model)
                Ekran.Bilgi -> BilgiEkrani(model)
            }
            model.mesgul?.let { MesgulKatmani(it) }
            model.bilgi?.let { b ->
                AlertDialog(
                    onDismissRequest = { model.bilgi = null },
                    confirmButton = { TextButton(onClick = { model.bilgi = null }) { Text("Tamam") } },
                    text = { Text(b) },
                )
            }
            model.hata?.let { h ->
                AlertDialog(
                    onDismissRequest = { model.hata = null },
                    confirmButton = { TextButton(onClick = { model.hata = null }) { Text("Tamam") } },
                    text = { Text(h) },
                )
            }
        }
    }
}

@Composable
private fun MesgulKatmani(ne: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Card {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp))
                Spacer(Modifier.size(16.dp))
                Text(ne)
            }
        }
    }
}

/** Geniş ekranda (tablet, açık katlanabilir) içerik bu genişlikte ortalanır; düğmeler ekran boyu uzamaz. */
private val ICERIK_EN = 720.dp
/** Bu genişlikten büyük ekranlarda "Yaz" ekranı iki sütun olur (ayarlar solda, çıktı sağda). */
internal val IKI_SUTUN_EN = 840.dp

@Composable
private fun Sayfa(baslik: String, geri: (() -> Unit)?, icerik: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = ICERIK_EN)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SayfaBasligi(baslik, geri)
            icerik()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SayfaBasligi(baslik: String, geri: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (geri != null) TextButton(onClick = geri) { Text("‹ Geri") }
        Text(baslik, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = MurekkepRengi)
    }
}

/** Geniş ekran: başlık üstte, iki ayrı kaydırılan sütun yan yana. */
@Composable
private fun IkiSutunluSayfa(
    baslik: String,
    geri: (() -> Unit)?,
    sol: @Composable ColumnScope.() -> Unit,
    sag: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
        SayfaBasligi(baslik, geri)
        Row(Modifier.fillMaxSize().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(
                Modifier.weight(0.4f).fillMaxSize().verticalScroll(rememberScrollState()).testTag("sol-sutun"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { sol(); Spacer(Modifier.height(24.dp)) }
            Column(
                Modifier.weight(0.6f).fillMaxSize().verticalScroll(rememberScrollState()).testTag("sag-sutun"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { sag(); Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun BilgiKarti(metin: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(metin, Modifier.padding(14.dp), fontSize = 14.sp)
    }
}

// ------------------------------------------------------------------ Ana ekran

@Composable
private fun AnaEkran(model: KalemModel) {
    var silinecek by remember { mutableStateOf<String?>(null) }
    var aktarilacak by rememberSaveable { mutableStateOf<String?>(null) }
    val disaAktar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u ->
        val id = aktarilacak
        if (u != null && id != null) model.profilDisaAktar(id, u)
        aktarilacak = null
    }
    val iceAktar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) model.profilIceAktar(u)
    }
    Sayfa("Kalem", null) {
        Text("Kendi el yazınla yeni yazılar üretir. İnternete çıkmaz, her şey telefonda olur.", fontSize = 15.sp)
        Button(onClick = { model.yeniProfilBaslat() }, modifier = Modifier.fillMaxWidth()) { Text("Yeni el yazısı profili") }
        OutlinedButton(onClick = { model.ornekleDene() }, modifier = Modifier.fillMaxWidth()) {
            Text("Örnekle dene (kâğıt gerekmez)")
        }
        HorizontalDivider()
        Text("Profillerin", fontWeight = FontWeight.SemiBold)
        if (model.profiller.isEmpty()) {
            Text("Henüz profil yok. Bir sayfa yazıp fotoğrafını çek ya da önce örnekle dene.", fontSize = 14.sp)
        }
        for (p in model.profiller) {
            Card(Modifier.fillMaxWidth().clickable { model.yaziyaGit(p.id) }) {
                Column(Modifier.padding(14.dp)) {
                    Text(p.ad, fontWeight = FontWeight.SemiBold)
                    Text("${p.karakter} karakter · ${p.glif} yazılış · ${p.sayfa} sayfa", fontSize = 13.sp)
                    FlowRow {
                        TextButton(onClick = { model.yaziyaGit(p.id) }) { Text("Yaz") }
                        TextButton(onClick = { model.harflereGit(p.id, yazdan = false) }) { Text("Harflerim") }
                        TextButton(onClick = { model.sayfaEkleBaslat(p.id) }) { Text("Sayfa ekle") }
                        TextButton(onClick = {
                            aktarilacak = p.id
                            disaAktar.launch(dosyaAdi(p.ad))
                        }) { Text("Dışa aktar") }
                        TextButton(onClick = { silinecek = p.id }) { Text("Sil") }
                    }
                }
            }
        }
        OutlinedButton(onClick = { iceAktar.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Profil dosyası içe aktar (.klm)")
        }
        HorizontalDivider()
        Row {
            TextButton(onClick = { model.damgaRaporuTemizle(); model.ekran = Ekran.Damga }) { Text("Damga denetle") }
            TextButton(onClick = { model.ekran = Ekran.Bilgi }) { Text("Kurallar ve bilgi") }
        }
    }
    silinecek?.let { id ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            confirmButton = { TextButton(onClick = { model.profilSil(id); silinecek = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } },
            text = { Text("Bu profil ve içindeki tüm harfler telefondan silinir. Geri alınamaz.") },
        )
    }
}

/** Dışa aktarılan profil dosyasının önerilen adı: profil adından, dosya adına uygun karakterlerle. */
internal fun dosyaAdi(ad: String): String {
    val temiz = ad.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "").replace(' ', '-').take(40).ifEmpty { "profil" }
    return "$temiz.klm"
}

// ------------------------------------------------------------------ Onay

@Composable
private fun OnayEkrani(model: KalemModel) {
    var ad by rememberSaveable { mutableStateOf("") }
    var kendi by rememberSaveable { mutableStateOf(true) }
    var kisi by rememberSaveable { mutableStateOf("") }
    var soz by rememberSaveable { mutableStateOf(false) }
    Sayfa("Yeni profil", { model.geri() }) {
        OutlinedTextField(value = ad, onValueChange = { ad = it }, label = { Text("Profil adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Bu el yazısı kimin?", fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { kendi = true }) {
            RadioButton(selected = kendi, onClick = { kendi = true })
            Text("Benim el yazım")
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { kendi = false }) {
            RadioButton(selected = !kendi, onClick = { kendi = false })
            Text("Başka birinin; bana açıkça izin verdi")
        }
        if (!kendi) {
            OutlinedTextField(value = kisi, onValueChange = { kisi = it }, label = { Text("İzin veren kişinin adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.clickable { soz = !soz }) {
            Checkbox(checked = soz, onCheckedChange = { soz = it })
            Text(
                "Bu profili imza atmak, belge düzenlemek ya da birinin adına onun haberi olmadan yazı taklit etmek için kullanmayacağım.",
                fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp),
            )
        }
        BilgiKarti("Kalem imza üretmez. Çıktılara varsayılan olarak görünmez bir damga ve \"yapay üretim\" kaydı eklenir; bunu Yaz ekranından kapatabilirsin.")
        Button(
            onClick = { model.onayVer(ad, if (kendi) OnayTuru.KENDI_YAZIM else OnayTuru.IZINLI_BASKASI, if (kendi) "" else kisi) },
            enabled = soz && (kendi || kisi.isNotBlank()),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Devam") }
    }
}

// ------------------------------------------------------------------ Örnek sayfa ve fotoğraf

@Composable
private fun OrnekEkrani(model: KalemModel) {
    val ctx = LocalContext.current
    var cekimUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tamam ->
        val u = cekimUri
        if (tamam && u != null) model.fotografIsle(u)
    }
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) model.fotografIsle(u)
    }
    Sayfa("El yazısı örneği", { model.geri() }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = model.ornekSayfaKullan && !model.dogalSayfa,
                onClick = { model.ornekSayfaKullan = true; model.dogalSayfa = false },
                label = { Text("Örnek sayfa") },
            )
            FilterChip(
                selected = model.ornekSayfaKullan && model.dogalSayfa,
                onClick = { model.ornekSayfaKullan = true; model.dogalSayfa = true },
                label = { Text("Doğal yazı sayfası") },
            )
            FilterChip(selected = !model.ornekSayfaKullan, onClick = { model.ornekSayfaKullan = false }, label = { Text("Kendi metnim") })
        }
        if (model.ornekSayfaKullan && model.dogalSayfa) {
            BilgiKarti(
                "Bu sayfa, kelimelerin içindeki harf aralığını ve harflere özgü boşlukları öğretir; çıktı senin " +
                    "yazına daha çok benzer. Örnek sayfadan sonra ikinci sayfa olarak ekle.\n" +
                    "1. Aşağıdaki cümleleri her zamanki gibi, aynı satır düzeninde yaz.\n" +
                    "2. Her zamanki gibi yaz: ayrık ya da bitişik, harf aralığını kendi alışkanlığınla bırak.\n" +
                    "3. Fotoğrafı gün ışığında, kâğıdın tam üstünden çek."
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    for (s in OrnekMetin.DOGAL_SATIRLAR) Text(s, fontSize = 15.sp)
                }
            }
        } else if (model.ornekSayfaKullan) {
            BilgiKarti(
                "1. Beyaz kâğıda tükenmez ya da jel kalemle aşağıdaki satırları aynı satır düzeninde yaz.\n" +
                    "2. Ayrık ya da bitişik, her zamanki gibi yaz; uygulama bitişik satırları kendisi harflere böler.\n" +
                    "3. Fotoğrafı gün ışığında, kâğıdın tam üstünden, sayfa ekranı dolduracak biçimde çek."
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    for (s in OrnekMetin.SATIRLAR) Text(s, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                }
            }
        } else {
            BilgiKarti(
                "Elindeki bir el yazısının fotoğrafını kullan ve fotoğrafta yazanı satır satır aynen aşağıya yaz. " +
                    "Harfler ayrık ya da bitişik olabilir."
            )
            OutlinedTextField(
                value = model.ozelMetin,
                onValueChange = { model.ozelMetin = it },
                label = { Text("Fotoğraftaki yazı (satır satır)") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = {
                val u = Goruntuler.cekimUri(ctx)
                cekimUri = u
                kamera.launch(u)
            }, modifier = Modifier.weight(1f)) { Text("Fotoğraf çek") }
            OutlinedButton(onClick = {
                galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, modifier = Modifier.weight(1f)) { Text("Galeriden seç") }
        }
        val t = model.taslak
        if (t != null && t.glifSayisi > 0) {
            HorizontalDivider()
            Text("Profilde şimdiye dek ${t.sayfaSayisi} sayfa, ${t.karakterSayisi} karakter, ${t.glifSayisi} yazılış var.")
            if (t.stil?.harfAraligiVar != true) {
                Text(
                    "İstersen \"Doğal yazı sayfası\"nı da ekle: harf aralığın da öğrenilir.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(onClick = { model.taslagiKaydet() }, modifier = Modifier.fillMaxWidth()) { Text("Profili kaydet") }
        }
    }
}

// ------------------------------------------------------------------ Ayrıştırma sonucu

@Composable
private fun SonucEkrani(model: KalemModel) {
    val s = model.sonAyristirma
    val t = model.taslak
    Sayfa("Harfler", { model.geri() }) {
        model.sonFotograf?.let { b ->
            Image(
                bitmap = remember(b) { b.asImageBitmap() },
                contentDescription = "Örnek sayfa",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(260.dp).border(1.dp, Color(0x22000000)),
            )
        }
        model.sonRapor?.let { r ->
            r.hata?.let { BilgiKarti(it) }
            Text(r.ozet, fontSize = 12.sp, color = Color(0xFF6B7280))
        }
        if (s != null) {
            val beklenen = s.satirlar.sumOf { it.beklenen.length }
            Text(
                "${s.satirlar.size} satırın ${s.basariliSatir} tanesi eşlendi, ${s.glifler.size} / $beklenen harf kesildi.",
                fontWeight = FontWeight.SemiBold,
            )
            for (u in s.uyarilar) BilgiKarti(u)
            for (r in s.satirlar.filter { !it.basarili }) {
                Text("${r.sira}. satır (${r.beklenen.take(20)}…): ${r.not}", fontSize = 13.sp, color = Color(0xFF9A3412))
            }
        }
        // Taslak + bu sayfa birlikte
        val hepsi = remember(s, t?.glifSayisi) {
            val m = sortedMapOf<Char, MutableList<Glif>>()
            t?.glifler?.forEach { (c, l) -> m.getOrPut(c) { mutableListOf() }.addAll(l) }
            s?.glifler?.forEach { g -> m.getOrPut(g.karakter) { mutableListOf() }.add(g) }
            m
        }
        val eksik = OrnekMetin.TUM_KARAKTERLER.filter { it !in hepsi }
        if (eksik.isNotEmpty()) Text("Henüz olmayan karakterler: $eksik", fontSize = 13.sp)
        GlifIzgarasi(hepsi)
        Text(
            "Kaydettikten sonra \"Harflerim\" ekranında her yazılışı görebilir, kötü yazdığını düşündüğün birini çıkarabilirsin.",
            fontSize = 12.sp, color = Color(0xFF6B7280),
        )
        Button(onClick = { model.taslagiKaydet() }, modifier = Modifier.fillMaxWidth(), enabled = hepsi.isNotEmpty()) {
            Text("Kaydet ve yazmaya geç")
        }
        OutlinedButton(onClick = { model.sayfayiEkle(); model.ekran = Ekran.Ornek }, modifier = Modifier.fillMaxWidth(), enabled = (s?.glifler?.isNotEmpty() == true)) {
            Text("Bu sayfayı ekle, bir sayfa daha çek")
        }
        TextButton(onClick = { model.ekran = Ekran.Ornek }, modifier = Modifier.fillMaxWidth()) { Text("Bu sayfayı at, yeniden çek") }
    }
}

@Composable
private fun GlifIzgarasi(glifler: Map<Char, List<Glif>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((c, l) in glifler) {
            val g = l.first()
            val bmp = remember(g) { Goruntuler.glifBitmap(g).asImageBitmap() }
            Column(
                Modifier
                    .background(Color.White, RoundedCornerShape(6.dp))
                    .border(1.dp, Color(0x14000000), RoundedCornerShape(6.dp))
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(bmp, contentDescription = c.toString(), modifier = Modifier.size(38.dp), contentScale = ContentScale.Fit)
                Text("$c ×${l.size}", fontSize = 11.sp)
            }
        }
    }
}

// ------------------------------------------------------------------ Harflerim

@Composable
private fun HarflerEkrani(model: KalemModel, profilId: String) {
    val b = model.harfProfili
    val d = model.harfDegerlendirme
    var secili by remember { mutableStateOf<Pair<Char, Int>?>(null) }
    Sayfa("Harflerim", { model.geri() }) {
        Text(
            "Her harfin profildeki yazılışları. Soluk olanları Kalem otomatik olarak kullanmıyor; altında nedeni yazar. " +
                "Kötü yazdığını düşündüğün bir yazılışa dokunup profilden çıkarabilirsin.",
            fontSize = 14.sp,
        )
        if (b == null) return@Sayfa
        val ayrilan = d.values.sumOf { l -> l.count { !it.kullan } }
        Text("${b.glifSayisi} yazılış, $ayrilan tanesi otomatik ayrıldı.", fontSize = 13.sp, color = Color(0xFF6B7280))
        for ((c, l) in b.glifler) {
            val dl = d[c]
            Text(c.toString(), fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((i, g) in l.withIndex()) {
                    val de = dl?.getOrNull(i)
                    val kullan = de?.kullan != false
                    val bmp = remember(g) { Goruntuler.glifBitmap(g).asImageBitmap() }
                    Column(
                        Modifier
                            .width(64.dp)
                            .background(Color.White, RoundedCornerShape(6.dp))
                            .border(1.dp, Color(0x14000000), RoundedCornerShape(6.dp))
                            .clickable { secili = c to i }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bmp, contentDescription = "$c ${i + 1}",
                            modifier = Modifier.size(44.dp).alpha(if (kullan) 1f else 0.3f),
                            contentScale = ContentScale.Fit,
                        )
                        Text("$c${i + 1}", fontSize = 11.sp)
                        if (!kullan && de != null) {
                            Text(de.sorunlar.firstOrNull()?.aciklama ?: "", fontSize = 9.sp, color = Color(0xFF9A3412), lineHeight = 10.sp)
                        }
                    }
                }
            }
        }
    }
    secili?.let { (c, i) ->
        val tek = (b?.glifler?.get(c)?.size ?: 0) <= 1
        AlertDialog(
            onDismissRequest = { secili = null },
            confirmButton = {
                TextButton(onClick = { model.yazilisCikar(profilId, c, i); secili = null }, enabled = !tek) { Text("Çıkar") }
            },
            dismissButton = { TextButton(onClick = { secili = null }) { Text("Vazgeç") } },
            text = {
                Text(
                    if (tek) "Bu, \"$c\" harfinin tek yazılışı; çıkarılamaz. Aynı harfi yeniden yazdığın bir sayfa ekleyebilirsin."
                    else "\"$c${i + 1}\" yazılışı profilden çıkarılsın mı? Çıktıda bir daha kullanılmaz; geri almak için sayfayı yeniden eklemen gerekir."
                )
            },
        )
    }
}

// ------------------------------------------------------------------ Yazma

@Composable
private fun YazEkrani(model: KalemModel, profilId: String) {
    val profil = model.profiller.firstOrNull { it.id == profilId }
    var oynat by remember { mutableStateOf(false) }
    val svgKaydet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/svg+xml")) { u ->
        if (u != null) model.vektorKaydet(u, pdf = false)
    }
    val pdfKaydet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u ->
        if (u != null) model.vektorKaydet(u, pdf = true)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= IKI_SUTUN_EN) {
            IkiSutunluSayfa(
                "Yaz", { model.geri() },
                sol = { YazAyarlari(model, profilId, profil?.ad) },
                sag = {
                    YazCiktisi(model, oynat, { oynat = it }, { svgKaydet.launch("kalem.svg") }, { pdfKaydet.launch("kalem.pdf") })
                    if (model.cikti == null) BilgiKarti("Metni yazıp \"Yaz\"a dokun; el yazın burada görünür.")
                },
            )
        } else {
            Sayfa("Yaz", { model.geri() }) {
                YazAyarlari(model, profilId, profil?.ad)
                YazCiktisi(model, oynat, { oynat = it }, { svgKaydet.launch("kalem.svg") }, { pdfKaydet.launch("kalem.pdf") })
            }
        }
    }
}

@Composable
private fun ColumnScope.YazAyarlari(model: KalemModel, profilId: String, profilAdi: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(profilAdi ?: "Profil", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButton(onClick = { model.harflereGit(profilId, yazdan = true) }) { Text("Harflerim") }
    }
    OutlinedTextField(
        value = model.yaziMetni,
        onValueChange = { model.yaziMetni = it },
        label = { Text("Yazılacak metin") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = model.murekkepMavi, onClick = { model.murekkepMavi = true }, label = { Text("Mavi") })
        FilterChip(selected = !model.murekkepMavi, onClick = { model.murekkepMavi = false }, label = { Text("Siyah") })
        FilterChip(selected = !model.cizgili, onClick = { model.cizgili = false }, label = { Text("Düz kâğıt") })
        FilterChip(selected = model.cizgili, onClick = { model.cizgili = true }, label = { Text("Çizgili") })
    }
    Text("Boyut", fontSize = 13.sp)
    Slider(value = model.boyut, onValueChange = { model.boyut = it }, valueRange = 22f..48f)
    Text("Doğallık: ${if (model.dogallik < 0.5f) "düzgün" else if (model.dogallik < 1.4f) "doğal" else "dağınık"}", fontSize = 13.sp)
    Slider(value = model.dogallik, onValueChange = { model.dogallik = it }, valueRange = 0f..2f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { model.stilAyarla(!model.stilAcik) },
    ) {
        Column(Modifier.weight(1f)) {
            Text("Yazma stilim", fontSize = 14.sp)
            Text("Harf ve kelime aralığı, satır eğimi örnek sayfalarından öğrenilir.", fontSize = 12.sp, color = Color(0xFF6B7280))
        }
        Switch(checked = model.stilAcik, onCheckedChange = { model.stilAyarla(it) })
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { model.enIyiAyarla(!model.enIyiAcik) },
    ) {
        Column(Modifier.weight(1f)) {
            Text("En iyi yazılışlarım", fontSize = 14.sp)
            Text("Noktası kesilmiş, boyu ya da yeri çok farklı yazılışlar kullanılmaz.", fontSize = 12.sp, color = Color(0xFF6B7280))
        }
        Switch(checked = model.enIyiAcik, onCheckedChange = { model.enIyiAyarla(it) })
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { model.yeniYazilisAyarla(!model.yeniYazilisAcik) },
    ) {
        Column(Modifier.weight(1f)) {
            Text("Yeni yazılışlar", fontSize = 14.sp)
            Text("Her harf, yalnızca senin yazılışlarından öğrenilen oynamayla yeniden çizilir; aynı harf hiç iki kez aynı çıkmaz.", fontSize = 12.sp, color = Color(0xFF6B7280))
        }
        Switch(checked = model.yeniYazilisAcik, onCheckedChange = { model.yeniYazilisAyarla(it) })
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { model.damgaAyarla(!model.damgaAcik) },
    ) {
        Column(Modifier.weight(1f)) {
            Text("Görünmez damga", fontSize = 14.sp)
            Text("Çıktının Kalem ile üretildiği sonradan anlaşılabilsin.", fontSize = 12.sp, color = Color(0xFF6B7280))
        }
        Switch(checked = model.damgaAcik, onCheckedChange = { model.damgaAyarla(it) })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(onClick = { model.yaz(profilId) }, modifier = Modifier.weight(1f).testTag("yaz-dugmesi")) { Text("Yaz") }
        OutlinedButton(onClick = { model.yaz(profilId, yeniTohum = true) }, modifier = Modifier.weight(1f), enabled = model.cikti != null) {
            Text("Başka yazılış")
        }
    }
}

@Composable
private fun ColumnScope.YazCiktisi(
    model: KalemModel,
    oynat: Boolean,
    oynatAyarla: (Boolean) -> Unit,
    svg: () -> Unit,
    pdf: () -> Unit,
) {
    model.cikti?.let { c ->
        if (oynat) {
            CizimCanlandirma(c.sonuc, Modifier.fillMaxWidth().border(1.dp, Color(0x22000000))) { oynatAyarla(false) }
        } else {
            Image(
                bitmap = remember(c) { c.bitmap.asImageBitmap() },
                contentDescription = "Üretilen el yazısı",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0x22000000)),
            )
        }
        if (c.eksikler.isNotEmpty()) Text("Profilde olmadığı için boş bırakılanlar: ${c.eksikler.joinToString(" ")}", fontSize = 13.sp, color = Color(0xFF9A3412))
        if (c.yedekler.isNotEmpty()) Text("Benzeriyle yazılanlar: ${c.yedekler.joinToString(" ")}", fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { model.galeriyeKaydet() }, modifier = Modifier.weight(1f)) { Text("Galeriye kaydet") }
            OutlinedButton(onClick = { model.paylas() }, modifier = Modifier.weight(1f)) { Text("Paylaş") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { oynatAyarla(!oynat) }, modifier = Modifier.weight(1f), enabled = c.sonuc.vuruslar.isNotEmpty()) {
                Text(if (oynat) "Durdur" else "Çizimi oynat")
            }
            OutlinedButton(onClick = svg, modifier = Modifier.weight(1f)) { Text("SVG") }
            OutlinedButton(onClick = pdf, modifier = Modifier.weight(1f)) { Text("PDF") }
        }
        Text(
            if (c.damgali) "Bu görselde görünmez Kalem damgası ve \"yapay üretim\" kaydı var." else "Damga kapalı: bu görselde Kalem işareti yok.",
            fontSize = 12.sp,
        )
    }
}

// ------------------------------------------------------------------ Damga

@Composable
private fun DamgaEkrani(model: KalemModel) {
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) model.damgaDenetle(u)
    }
    Sayfa("Damga denetle", { model.geri() }) {
        Text("Bir görselin Kalem ile üretilip üretilmediğine bakar. Kırpılmış, sıkıştırılmış ve küçültülmüş görsellerde de çalışır; çok küçültülmüş ya da çok sıkıştırılmış görselde damga kaybolabilir.", fontSize = 14.sp)
        Button(onClick = { galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Görsel seç")
        }
        model.damgaRaporu?.let { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (r.bulundu || r.pngKaydi != null) "Kalem ile üretilmiş." else "Kalem damgası bulunamadı.",
                        fontWeight = FontWeight.SemiBold,
                        color = if (r.bulundu || r.pngKaydi != null) Color(0xFF166534) else Color(0xFF374151),
                    )
                    Text("Görünmez damga gücü: ${"%.1f".format(r.guc)} (eşik 7, ${if (r.bulundu) "bulundu" else "bulunamadı"})", fontSize = 13.sp)
                    Text("PNG içindeki kayıt: ${r.pngKaydi ?: "yok"}", fontSize = 13.sp)
                    Text("Boyut: ${r.boyut}", fontSize = 13.sp)
                    if (r.bulundu && kotlin.math.abs(r.olcek - 1.0) > 0.005) {
                        Text("Görsel özgün boyutunun ≈ ${"%.2f".format(r.olcek)} katına yeniden boyutlandırılmış.", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Bilgi

@Composable
private fun BilgiEkrani(model: KalemModel) {
    Sayfa("Kurallar ve bilgi", { model.geri() }) {
        Text("Kurallar", fontWeight = FontWeight.SemiBold)
        Text(
            "• Profil yalnızca senin el yazından ya da açıkça izin veren birinin yazısından oluşturulur.\n" +
                "• Kalem imza ve paraf üretmez; yalnızca isimden oluşan kısa metinleri yazmaz.\n" +
                "• Çıktılarda varsayılan olarak görünmez bir damga ve PNG içinde \"yapay üretim\" kaydı vardır; Yaz ekranından kapatılabilir.\n" +
                "• Resmî belge, dilekçe, sınav ya da birinin adına yazı taklidi için kullanılmaz.",
            fontSize = 14.sp,
        )
        Text("Nasıl çalışır", fontWeight = FontWeight.SemiBold)
        Text(
            "Fotoğraftaki her harf ayrı ayrı kesilir ve profilde saklanır; bitişik yazılmış satırlar harflere bölünür ve harfler " +
                "arası bağ noktaları da saklanır. Yazarken her harf için kendi yazılışlarından biri seçilir, bitişik yazıda harfler " +
                "bağ çizgisiyle birleştirilir; aralık, eğim ve satır çizgisi senin sayfandan öğrenilir. Yapay zekâ modeli ya da " +
                "internet kullanılmaz; profillerin yalnızca bu telefondadır.\n" +
                "Profil dosyasını \"Dışa aktar\" ile kaydedip başka bir telefondaki Kalem'e ya da PDF becerisine verebilirsin.",
            fontSize = 14.sp,
        )
        Text("Lisanslar", fontWeight = FontWeight.SemiBold)
        Text(
            "Kalem açık kaynaktır. \"Örnekle dene\" için Kalam yazı tipi (Indian Type Foundry, SIL Open Font License 1.1) kullanılır.",
            fontSize = 14.sp,
        )
        Text("Sürüm ${BuildConfig.VERSION_NAME}", fontSize = 12.sp)
    }
}


/**
 * V5: yazıyı vuruş vuruş, kalemle yazılıyormuş gibi çizer. Hız sabittir (sayfa pikseli/saniye); vuruşlar
 * arasında kalem kalkarken kısa bir duraklama olur.
 */
@Composable
private fun CizimCanlandirma(s: YaziSonucu, modifier: Modifier, bitti: () -> Unit) {
    // Her vuruşun başladığı zaman (sn) ve toplam süre.
    val zamanlar = remember(s) {
        val hiz = 260f
        var t = 0f
        s.vuruslar.map { v ->
            var l = 0f
            for (k in 1 until v.x.size) l += kotlin.math.hypot(v.x[k] - v.x[k - 1], v.y[k] - v.y[k - 1])
            val bas = t
            t += l / hiz + 0.12f
            bas to l
        } to t
    }
    val (liste, toplam) = zamanlar
    val ilerleme = remember(s) { Animatable(0f) }
    LaunchedEffect(s) {
        ilerleme.snapTo(0f)
        ilerleme.animateTo(toplam, tween((toplam * 1000).toInt().coerceAtLeast(1), easing = LinearEasing))
        bitti()
    }
    val en = s.goruntu.en.toFloat(); val boy = s.goruntu.boy.toFloat()
    Canvas(modifier.aspectRatio(en / boy).background(Color.White)) {
        val o = size.width / en
        val simdi = ilerleme.value
        for ((i, v) in s.vuruslar.withIndex()) {
            val (bas, uzunluk) = liste[i]
            if (simdi <= bas) break
            val renk = Color((v.renk and 0x00FFFFFF) or 0xFF000000.toInt()).copy(alpha = v.koyuluk)
            // Bu vuruşun ne kadarı çizildi (uzunluk cinsinden).
            var kalan = if (uzunluk <= 0f) 0f else (simdi - bas) * 260f
            if (v.x.size == 1) {
                drawCircle(renk, radius = v.kalinlik[0] * o / 2f, center = Offset((v.x[0] + 0.5f) * o, (v.y[0] + 0.5f) * o))
                continue
            }
            for (k in 1 until v.x.size) {
                val l = kotlin.math.hypot(v.x[k] - v.x[k - 1], v.y[k] - v.y[k - 1])
                val oran = if (kalan >= l) 1f else (kalan / l).coerceAtLeast(0f)
                val x1 = v.x[k - 1] + (v.x[k] - v.x[k - 1]) * oran; val y1 = v.y[k - 1] + (v.y[k] - v.y[k - 1]) * oran
                drawLine(renk, Offset((v.x[k - 1] + 0.5f) * o, (v.y[k - 1] + 0.5f) * o), Offset((x1 + 0.5f) * o, (y1 + 0.5f) * o),
                    strokeWidth = v.kalinlik[k] * o, cap = StrokeCap.Round)
                kalan -= l
                if (kalan <= 0f) break
            }
        }
    }
}
