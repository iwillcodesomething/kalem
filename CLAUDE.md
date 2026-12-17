# Kalem — çalışma kuralları

- Belgeler, arayüz metinleri ve kod adları Türkçe.
- Uygulama internete çıkmaz: INTERNET izni eklenmez, dış API/bulut/analitik kütüphanesi eklenmez.
  CI her derlemede izinleri denetler.
- Depoya gerçek bir kişinin el yazısı, fotoğrafı ya da profil dosyası (`*.klm`) konmaz.
  Örnekler ve testler açık lisanslı yazı tiplerinden üretilir.
- Kurallar kaldırılmaz, gevşetilmez: izin adımı, imza engeli (`Korumalar`). Görünmez damga ve PNG kaydı
  varsayılan olarak açıktır; yalnızca kullanıcının açık ayarıyla kapanır (K-14).
- Her sürüm kendi dalında (`v1-...`) taslak PR olarak açılır; ana dala onaysız birleştirilmez.
- Karar değişirse `docs/KARARLAR.md`'ye yeni madde eklenir; ölçüm değişirse `docs/DEGERLENDIRME.md` güncellenir.
- Çekirdek (`core/`) saf Kotlin/JVM'dir, Android bağımlılığı almaz; telefonsuz test edilir.
- APK'yı GitHub Actions derler ve Release'e koyar; sabit bağlantı:
  https://github.com/iwillcodesomething/kalem/releases/latest/download/kalem.apk
