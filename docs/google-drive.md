# Налаштування синхронізації з Google Drive

KiloDrop зберігає один файл `kilodrop-backup.json` у прихованій теці застосунку (`appDataFolder`).
Дозвіл `drive.appdata` не дає доступу до інших файлів. У коді немає ключів чи секретів:
Google впізнає застосунок за назвою пакета та підписом.

## Один раз у Google Cloud Console

1. https://console.cloud.google.com → створити проєкт.
2. **APIs & Services → Library** → увімкнути **Google Drive API**.
3. **Google Auth Platform** (OAuth consent screen): тип **External**, у **Audience → Test users** додати свій акаунт,
   у **Data access** додати scope `https://www.googleapis.com/auth/drive.appdata`.
4. **Clients → Create client** → тип **Android**:
   - Package name: `app.kilodrop`
   - SHA-1 release-ключа (`app-release.apk`): `2B:D8:9A:33:B4:D5:9C:D6:1B:4B:22:C1:90:02:92:E6:74:8E:CF:89`

   Щоб працювала й debug-збірка, створіть другий Android-клієнт із SHA-1
   `14:A2:06:00:8E:D0:9B:29:37:96:78:65:AC:6D:FA:47:E7:08:24:5B`.

Отримати SHA-1 на іншому компʼютері або для release-ключа:

```bash
~/Library/Android/sdk/build-tools/37.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

Для Google Play потрібен ще один Android-клієнт із SHA-1 ключа підпису з Play Console.

## У застосунку

**Копія → Увімкнути синхронізацію** і підтвердити доступ. Далі синхронізація йде після кожної зміни,
при відкритті застосунку та раз на 12 годин.

## Як зливаються дані

- Для кожного дня (і для профілю з ціллю) перемагає пізніша зміна за годинником телефону.
- Видалення теж синхронізуються.
- Пошкоджена копія або копія з новішої версії застосунку не перезаписується.
- «Вимкнути синхронізацію» зупиняє її на телефоні; файл на Drive лишається.
  Видалити його можна в Google Drive → Налаштування → Керування додатками.
