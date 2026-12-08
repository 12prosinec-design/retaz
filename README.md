# Svetelná reťaz

Android aplikácia na ovládanie svetelných reťazí a závesov **Hello Fairy** cez Bluetooth – náhrada pôvodnej aplikácie s oveľa väčším výberom.

## Inštalácia

1. Otvor v telefóne stránku **Releases** tohto repozitára a stiahni najnovší súbor `RetazStudio-N.apk`.
2. Otvor ho a povoľ inštaláciu z neznámych zdrojov.
   Ak sa objaví okno **Play Protect** („Neznáma aplikácia“), klepni na **Ďalšie podrobnosti → Napriek tomu nainštalovať**.
3. Pôvodnú aplikáciu Hello Fairy **zatvor** (reťaz sa vie spojiť len s jednou aplikáciou naraz).
4. V aplikácii klepni hore na „Klepni a pripoj reťaz“ a vyber svoju reťaz.

Novšie verzie sa inštalujú priamo cez staršiu, nastavenia ostanú zachované.

## Čo aplikácia vie

- **Farby** – farebný kruh, sýtosť, rýchly výber, obľúbené farby, teplá/studená biela.
  Farba môže **svietiť, blikať, stmievať sa** alebo plynule pulzovať – všetko beží priamo v reťazi.
- **Efekty bez telefónu** – stmievanie, pulzovanie, blikanie, prelínanie farieb, dúha, Vianoce, majáky,
  oceán, polárna žiara, sviečka, srdce, trblietanie. Uložia sa do reťaze a bežia aj po vypnutí Bluetooth.
- **Efekty z telefónu** (zastavia sa po vypnutí Bluetooth) – dúha, prelínanie obľúbených farieb, náhodné farby, sviečka, tlkot srdca,
  majáky, búrka, vianočné farby, oceán, polárna žiara, disko, východ slnka (budík), usínanie,
  farba podľa času dňa, farba podľa teploty vonku, hudba cez mikrofón telefónu.
- **Vstavané efekty reťaze** (1–130) a **hudobný režim** s mikrofónom reťaze.
- **Obrázky** – viac ako 170 pohyblivých obrázkov v kategóriách Vianoce, Zima, Láska, Párty, Príroda,
  Zvieratká, Sviatky, Zábava, Vzory, Pohyb, Živé (plazma, hra života, láva, kaleidoskop) a Text.
  Každý obrázok môže stáť, posúvať sa, ísť dookola, blikať alebo sa stmievať.
- **Vlastné obrázky a GIFy** z galérie, **kreslenie** po bodoch a **vlastný text** (aj bežiaci a po slovách).
- **Hodiny** (veľké, dúhové, analógové, binárne, s dátumom, s teplotou…), **dátum**, **meniny**.
- **Počasie** (teraz, ikona, teplota, teplomer, zajtra, dážď, po hodinách) – mesto alebo poloha telefónu.
- **Odpočty** do Vianoc, Silvestra a vlastného dátumu, **minútka**.
- **Playlist** – obrázky, hodiny a efekty sa striedajú za sebou (aj náhodne).
- **Vypnúť o…** (časovač v reťazi), **automatické zapínanie a vypínanie** podľa času.

### Čo beží samo a čo potrebuje telefón

- Obrázky, animácie z 2 obrázkov, vstavané efekty a hudobný režim **bežia priamo v reťazi** – telefón
  môžeš potom vypnúť.
- Hodiny, počasie, odpočty, dlhé texty, živé obrázky a efekty z telefónu **počíta telefón** – aplikácia
  musí bežať (stačí na pozadí, so zhasnutou obrazovkou) a telefón musí byť v dosahu Bluetooth.

## Pre vývojárov

Kotlin + Jetpack Compose, minSdk 26. Každý push do `main` zostaví APK cez GitHub Actions a zverejní ho v Releases.

Poďakovanie: protokol podľa projektov nzrutman/hello_fairy_ble, rvanderp3/vanderlights a ESPHome konfigurácie
pre Hello Fairy; pixelové písmo podľa luma.core; počasie [Open-Meteo](https://open-meteo.com); slovenské meniny
podľa slovak-name-days.
