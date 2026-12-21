# 💊 İlaç Hatırlatıcı (Android)

Basit ilaç hatırlatma uygulaması. Hazır APK: **`IlacHatirlatici.apk`**

## Özellikler
- **＋ İlaç Ekle**: ilaç adı, miligram, not, saat
- Saatten **5 dakika önce** bildirim
- **Tam vaktinde alarm** çalar (alarm sesi + titreşim, kilit ekranında tam ekran açılır)
- Alarm ekranında **"İlacımı aldım"** / **"5 dakika ertele"**
- Tekrar: her gün, haftanın belirli günleri veya tek sefer; başlangıç ve bitiş tarihi seçilebilir
- Uygulama kapalıyken ve telefon yeniden başlatılınca da çalışır
- 5 dk boyunca alarma dokunulmazsa susar ve "İlacını aldın mı?" bildirimi bırakır

## Kurulum
1. `IlacHatirlatici.apk` dosyasını telefona indir ve aç ("Bilinmeyen kaynaklara izin ver" de).
2. Uygulamayı açınca istenen izinleri ver (bildirim, pil kısıtlaması).
3. Xiaomi/Redmi, Huawei, Oppo, Vivo, Samsung gibi telefonlarda ayrıca:
   Ayarlar → Uygulamalar → İlaç Hatırlatıcı → **Otomatik başlatma: Açık**, **Pil: Kısıtlama yok**.

## Derleme
```
./gradlew assembleRelease
```
