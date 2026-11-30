# Kartičky — Android aplikace s widgetem

Uloží QR nebo čárový kód z fotky či snímku obrazovky a zobrazí ho ve widgetu na ploše
pro načtení v obchodě.

- Kód se z fotky rozpozná (ZXing) a uloží jako čistě vykreslený obrázek; když rozpoznání
  selže, uloží se původní fotka.
- Klepnutí na widget otevře kód přes celou obrazovku s maximálním jasem.
- Podporuje Android 7.0 a novější (minSdk 24).
- Obrázek lze do aplikace poslat i přes „Sdílet“ z Galerie.

APK se sestaví na GitHubu po každém pushi (Actions → poslední běh → Artifacts → `karticky-apk`).
Pro podepsanou release APK nastav secrets `KARTICKY_KEYSTORE_B64`, `KARTICKY_KEYSTORE_PASSWORD`,
`KARTICKY_KEY_ALIAS`, `KARTICKY_KEY_PASSWORD`.
