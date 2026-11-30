# Fotka — widget s fotkou na ploše

Widget, který zobrazí vybranou fotku z galerie. Funguje od Androidu 2.3 výš,
nepoužívá žádné knihovny ani oprávnění.

## Použití

1. Nainstalujte APK (v telefonu povolit *Neznámé zdroje*).
2. Podržte prst na ploše → **Widgety** → **Fotka** → přetáhněte na plochu.
   (Na některých starých telefonech: tlačítko Menu → Přidat → Widgety, nebo seznam aplikací → záložka Widgety.)
3. Otevře se galerie, vyberte fotku.

Klepnutím na widget se fotka zobrazí přes celou obrazovku; vyměnit ji jde tlačítkem **Vyměnit fotku** dole. Widgetů může být na ploše víc, každý s jinou fotkou.
Velikost widgetu lze měnit od Androidu 3.1 (podržet widget a táhnout za okraje).

Aplikace si ukládá zmenšenou kopii fotky (delší strana 1024 px), takže widget
funguje i po smazání nebo přesunutí původní fotky.

## Sestavení

- Na GitHubu: záložka **Actions** → *Build Fotka widget* → poslední běh → **Artifacts** → `fotka-widget-apk`.
- Lokálně: `cd fotka-widget && ./gradlew assembleDebug` (potřebuje Android SDK).
