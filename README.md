# Sinyal Tarayıcı

Android **4.4.2 (API 19)** ve üzeri tabletlerde çalışan Wi‑Fi + Bluetooth tarayıcı.
Sınav salonunda yakındaki verici / hotspot / kulaklık benzeri cihazları listeler.
Açılır açılmaz otomatik tarar; durdurma tuşu yoktur.

> Yalnızca cihaz keşfi yapılır. Haberleşme içeriği dinlenmez.

## APK

Hazır paket: `Sinyal-Tarayici-v1.0.5.apk`

### İlk kurulum (bir kez)

1. APK’yı tablete kopyalayın.
2. Ayarlar → Güvenlik → **Bilinmeyen kaynaklar** açık olsun.
3. Kurun. Tabletin interneti olsun.

### Sonraki güncellemeler (otomatik)

Uygulama açılınca GitHub’daki sürümü kontrol eder.
Yeni sürüm varsa indirir ve kurulum ekranını açar — bir kez **Kur**’a basmanız yeterli.

Yeni sürüm yayınlamak:

```powershell
.\publish-update.ps1
```

## Ne yapar?

- Wi‑Fi ağlarını listeler (SSID, sinyal, BSSID, frekans)
- Klasik Bluetooth + BLE cihazları listeler
- Şüpheli isim / güçlü sinyal / gizli SSID gibi durumlarda **ŞÜPHELİ** işareti
- Yeni şüpheli cihazda titreşim uyarısı

## Sınırlar

- Wi‑Fi / Bluetooth dışı frekanslardaki düzenekleri görmez
- Kapalı veya yayını olmayan telefonu bulamaz
- Tespit = şüphe; kesin kopya kanıtı değildir — gözlemci kontrolü gerekir

## Yeniden derleme

```bat
set JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
gradle assembleDebug
```

Çıktı: `app\build\outputs\apk\debug\app-debug.apk`
