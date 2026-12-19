# Kalem becerisi (yapay zekâ ajanları için)

`kalem-el-yazisi/` klasörü, Claude gibi beceri (skill) destekleyen yapay zekâ ajanlarının kullanabileceği bir
beceridir: `SKILL.md` ajana ne zaman ve nasıl kullanacağını anlatır, `betikler/` saf Python ile çalışır
(numpy, Pillow, pypdf, reportlab). İnternet ya da dış API kullanmaz.

Yapabildikleri:

- Örnek sayfa fotoğrafından el yazısı profili (`.klm`) çıkarmak. Dosya Kalem Android uygulamasıyla aynı
  biçimdedir; uygulamada çıkarılan profil beceride, becerideki profil uygulamada açılır.
- Metni o el yazısıyla PNG'ye ya da yeni bir PDF'e (A4, çok sayfa) yazmak.
- Var olan bir PDF'te form alanlarına ya da verilen konumlara yazmak; imza alanlarına yazmaz.
- Görünmez damga ve üretim kaydı (varsayılan açık, `--damgasiz` ile kapanır) ve bunların denetimi.

## Kurulum

- **Claude Code / Claude masaüstü:** klasörü `~/.claude/skills/kalem-el-yazisi/` altına kopyala
  (ya da bir projenin `.claude/skills/` klasörüne).
- **Claude.ai:** Ayarlar'daki beceriler bölümünden `kalem-beceri.zip` dosyasını yükle (Releases'ta her
  derlemeyle gelir: https://github.com/iwillcodesomething/kalem/releases/latest/download/kalem-beceri.zip).
- Elle: `python3 -m pip install -r kalem-el-yazisi/gereksinimler.txt`, sonra
  `python3 kalem-el-yazisi/betikler/kalem_cli.py --help`.

## Testler

```
cd kalem-el-yazisi && python3 -m pytest -q testler
```

Testler depodaki açık lisanslı (OFL) yazı tipleriyle sentetik sayfa üretir; gerçek kişi verisi kullanılmaz.
Python kodu Kotlin çekirdeğin (`core/`) aynı algoritmalarla aktarımıdır; iki taraf değişince birlikte güncellenir.
