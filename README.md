# Oda Paneli (Exchange 2019, Android tablet)

Toplantı odası kapısındaki 10" tablette odanın günlük durumunu gösterir. Sunucu yok: tablet, Exchange EWS'ye doğrudan bağlanır.

- **Veri:** EWS `FindItem` + `GetItem`, NTLMv2 (MIC + kanal bağlama), 60 sn'de bir.
- **Adres:** kurumun EWS adresi, tablette ayarlardan girilir. Yalnızca TCP 443.
- **Güncelleme:** ayarlar → "Güncellemeleri denetle". Tabletin `api.github.com`, `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com` adreslerine 443 ile çıkabilmesi gerekir (SSL denetimi bu adreslerde kapalı olmalı). İndirilen APK aynı imzayla imzalı değilse kurulmaz.
- **Hesap:** ayrı bir servis hesabı; oda takviminde yalnızca Reviewer (okuma). Bilgiler yalnızca tablette (şifreli).
- **Parola:** Android Keystore (AES-GCM) ile şifreli; kodda veya depoda yok.
- **Ayarlar:** sağ alttaki çark (veya logoya 5 sn basılı tut) → PIN → ayarlar.
- **Görünüm:** `app/src/main/assets/panel.html` (tarayıcıda `#demo` ile önizlenebilir).

## Derleme
CI (`.github/workflows/ci.yml`): gitleaks → lint (uyarı=hata) → birim testleri → debug APK → emülatör ekran testi.
`main`e her push: kontroller yeşilse imza anahtarı kontrolü → release APK (R8) → imza doğrulama → GitHub Release. İndirme: https://github.com/bilkil53/exc-toplant--oda-panel/releases/latest/download/oda-panel.apk

Gerekli gizli anahtarlar (yalnız release): `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

## Bilinen sınırlar
- Exchange katılımcı yanıtlarını (kabul/ret) organizatörün takviminde tutar; odanın kopyasında bilinmeyebilir. Bu durumda panel "Davetliler" listesini gösterir.
