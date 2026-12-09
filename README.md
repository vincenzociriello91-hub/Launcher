# Launcher

Launcher Android minimalista per il risparmio energetico (Google Pixel 8 Pro).

- Sopra la soglia di batteria (30% di partenza, regolabile dal menu) è un launcher normale. Alla soglia o sotto passa da solo al modo risparmio: bianco e nero su nero puro, solo testo, solo le app autorizzate.
- In risparmio, a ogni sblocco o tasto Home chiude i processi in background delle app non autorizzate e svuota la propria cache. Senza root la cache delle altre app non è raggiungibile.
- App autorizzate: pressione lunga su un'app. Telefono, messaggi, fotocamera, impostazioni e tastiera sono sempre consentiti.
- Pressione lunga sulla riga della batteria: forza il modo, novità, cerca aggiornamenti.

Si installa da fonti sconosciute: scarica `Launcher.apk` dall'ultima [Release](../../releases/latest), poi in Impostazioni, App, App predefinite, App Home scegli Launcher.

Compilazione: GitHub Actions (`.github/workflows/build.yml`). Ogni nuovo `versionCode` in `app/build.gradle.kts` pubblica una Release.
Firma: la chiave è in `keystore.b64`, nel repository (repo pubblico, APK personale).
Rapporti: file JSON in `Download/Launcher_report` sul telefono (nessun token nell'app, perché l'APK è pubblico).
- Menu (pressione lunga sulla riga della batteria): soglia, rapporto diagnostico (schermo, impostazioni, batteria, memoria, app, sensori, fotocamere), novità, aggiornamenti.
