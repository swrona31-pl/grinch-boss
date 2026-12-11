# GrinchBoss 🎄😈

Sezonowy, w pełni konfigurowalny custom boss na Paper/Spigot **1.20.x – 1.21.x**.
Jeden plik `.jar`, bez NMS.

## Co potrafi Grinch
- Własna nazwa + pasek życia (bossbar) widoczny dla pobliskich graczy
- Umiejętności: **prezenty-bomby** (obrażenia + odrzut), **przywołanie Maxa** (wilki-pomocnicy), **kradzież** (przyciąga gracza)
- **Faza szału** przy 50% HP: szybszy, mocniejszy, dwie umiejętności na raz
- Po śmierci: własny loot + komendy nagrody + ogłoszenie gracza z największymi obrażeniami
- Wszystko w `config.yml`, przeładowanie przez `/grinchboss reload`

## Komendy
| Komenda | Opis |
|---|---|
| `/grinchboss spawn` | przywołuje Grincha w miejscu gdzie stoisz |
| `/grinchboss killall` | usuwa bossa i jego pomocników |
| `/grinchboss reload` | przeładowuje `config.yml` |

Uprawnienie: `grinchboss.admin` (domyślnie OP). Aliasy: `/gboss`, `/grinch`.

---

## 1. Czego potrzebujesz do zbudowania
- **JDK 21** (nie JRE!): https://adoptium.net → Temurin 21
- **Apache Maven**: https://maven.apache.org/download.cgi
  (albo po prostu IntelliJ IDEA Community — ma Mavena w środku, patrz niżej)

Sprawdź w terminalu:
```
java -version    # ma pokazać 21
mvn -version
```

## 2a. Budowanie — przez IntelliJ IDEA (najłatwiej dla początkującego)
1. Pobierz **IntelliJ IDEA Community Edition** (darmowa).
2. `File → Open` → wskaż folder `grinch-boss` (ten z plikiem `pom.xml`).
3. IntelliJ sam wykryje Maven i pobierze biblioteki (chwilę to trwa).
4. Po prawej otwórz panel **Maven** → `GrinchBoss → Lifecycle → package` (dwuklik).
5. Gotowy plik pojawi się w folderze **`target/GrinchBoss-1.0.0.jar`**.

## 2b. Budowanie — przez terminal
W folderze `grinch-boss` (tam gdzie `pom.xml`):
```
mvn clean package
```
Gotowy plik: **`target/GrinchBoss-1.0.0.jar`**

---

## 3. Gdzie wgrać, żeby działało
Na serwer wgrywasz **tylko gotowy `.jar`** (nie pliki `.java`!).

1. Musisz mieć **serwer Paper**. Pobierz z https://papermc.io/downloads (wersja 1.21.x).
2. Po pierwszym uruchomieniu serwera powstaje folder **`plugins/`**.
3. Wrzuć `GrinchBoss-1.0.0.jar` do **`plugins/`**.
4. Zrestartuj serwer (`stop`, potem uruchom ponownie).
5. Powstanie `plugins/GrinchBoss/config.yml` — tam wszystko ustawiasz.
6. Wejdź na serwer jako OP i wpisz `/grinchboss spawn`.

### Szybki serwer testowy (Windows)
1. Stwórz folder np. `C:\mc-serwer`, wrzuć tam `paper-1.21.x.jar`.
2. Stwórz plik `start.bat` z treścią:
   ```
   java -Xmx2G -jar paper-1.21.4.jar nogui
   ```
   (nazwa `.jar` musi się zgadzać; wymaga JDK 21)
3. Uruchom `start.bat`. Przy pierwszym razie zaakceptuj `eula.txt` (zmień na `eula=true`).
4. Włóż plugin do `plugins/`, zrestartuj, graj.

---

## 4. Sprzedaż
- Zrób 30-60 sek filmik: spawn → walka → faza szału → loot. To sprzedaje najlepiej.
- Wystaw na **BuiltByBit / Polymart / SpigotMC**.
- Dorób 2-3 gotowe configi (łatwy / hardcore / świąteczny) jako bonus.

## Uwagi techniczne
- Pisane na czystym Paper API — jeden jar na 1.20–1.21.
- **Folia** nie jest wspierana (globalny scheduler). Da się dorobić na życzenie.
- Zero zależności zewnętrznych, zero NMS.
