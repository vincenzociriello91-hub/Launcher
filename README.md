# Launcher

Launcher Android minimalista per il risparmio energetico (Google Pixel 8 Pro).

- Risparmio adattivo: scatta quando la carica residua, al consumo del momento, basta per meno di 2 ore e mezza (mai sopra il 40%, sempre sotto il 15%). Soglie fisse nel menu. Parte anche col risparmio energetico di Android o con caldo forte, e in risparmio chiede 60 Hz. Sopra la soglia è un launcher normale: in risparmio bianco e nero su nero puro, solo testo, solo le app autorizzate.
- In risparmio, a ogni sblocco o tasto Home chiude i processi in background delle app non autorizzate e svuota la propria cache. Senza root la cache delle altre app non è raggiungibile.
- App autorizzate: pressione lunga su un'app. Telefono, messaggi, fotocamera, impostazioni e tastiera sono sempre consentiti.
- Pressione lunga sulla riga della batteria: forza il modo, novità, cerca aggiornamenti.

Si installa da fonti sconosciute: scarica `Launcher.apk` dall'ultima [Release](../../releases/latest), poi in Impostazioni, App, App predefinite, App Home scegli Launcher.

Compilazione: GitHub Actions (`.github/workflows/build.yml`). Ogni nuovo `versionCode` in `app/build.gradle.kts` pubblica una Release.
Firma: la chiave è in `keystore.b64`, nel repository (repo pubblico, APK personale).
Rapporti: file JSON in `Download/Launcher_report` sul telefono (nessun token nell'app, perché l'APK è pubblico).
- Menu (pressione lunga sulla riga della batteria): soglia, rapporto diagnostico (schermo, impostazioni, batteria, memoria, app, sensori, fotocamere), novità, aggiornamenti.
- Rapporti: scritti in Download/Launcher_report e inviati al Worker Cloudflare launcher-rapporti (KV, 90 giorni), a ogni chiusura, errore, aggiornamento e una volta al giorno.
- Aggiornamento automatico: controllo giornaliero (JobScheduler); a schermo spento scarica e installa con PackageInstaller senza conferma (permesso UPDATE_PACKAGES_WITHOUT_USER_ACTION). Se Android chiede conferma, il launcher la propone al prossimo avvio.
