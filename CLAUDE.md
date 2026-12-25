# Plan – notatki do dalszej pracy

Osobista aplikacja do zadań Piotra (zastępuje płatny Todoist). Specyfikacja:
https://claude.ai/artifact/8ER5bzwtfwzpLSv4JSEmMp · makiety wyglądu:
https://claude.ai/artifact/AVxDjANrVdNcw4Qed5vDbj

## Zasada pracy
Źródłem prawdy jest repozytorium GitHub **aipiotrlipinski/Todo** (gałąź `main`).
Nie pisać od nowa — sklonować repo, poprawić tylko to, o co prosi Piotr, sprawdzić
testy i build, zrobić commit i push na `main`. GitHub Actions samo publikuje aplikację na
**https://aipiotrlipinski.github.io/Todo/**. Po każdej zmianie zaktualizować sekcję „Stan”.
Kopia na komputerze Piotra: `[App] Todo\kod-zrodlowy` + `[App] Todo\Plan.html` (wersja offline).
Uwaga: wersja z GitHub Pages i Plan.html mają osobne dane (inny adres w przeglądarce);
przenoszenie przez Ustawienia → kopia JSON.

## Jak wznowić w nowej sesji
1. Sklonować repo aipiotrlipinski/Todo (albo skopiować `kod-zrodlowy` z komputera).
2. `npm install`
3. `npm test` (parser + powtarzanie) i `npx tsc --noEmit -p .`
4. `npx vite build` → `dist/index.html` (jeden plik, wszystko wbudowane)
5. Commit + push na `main` (publikacja automatyczna). Opcjonalnie skopiować `dist/index.html` jako `[App] Todo\Plan.html`.

## Aplikacja na Androida (APK)
- Capacitor 7 (`capacitor.config.ts`, folder `android/`), appId `pl.lipinski.plan`, nazwa „Plan”.
- Workflow `.github/workflows/apk.yml` przy każdym pushu buduje APK i publikuje je jako wydanie.
  Stały link: https://github.com/aipiotrlipinski/Todo/releases/latest/download/Plan.apk
- Podpis: `android/app/plan.keystore` (hasło w `android/app/build.gradle`). Nie zmieniać —
  inny klucz = telefon nie zainstaluje aktualizacji bez odinstalowania (utrata danych).
- versionCode = numer uruchomienia workflow, więc nowa wersja zawsze instaluje się na starą.
- Ikony/splash wygenerowane z favicony (fiolet #6D4AFF + ptaszek) w `android/app/src/main/res`.
- Telefon ma własne dane (osobna baza); przenoszenie przez Ustawienia → kopia JSON.

## Zegarek (Wear OS, Piotr ma Galaxy Watch 8 Classic)
- Moduł `android/wear` (Kotlin, Compose for Wear OS Material 3), osobny APK z tego samego workflow:
  https://github.com/aipiotrlipinski/Todo/releases/latest/download/Plan-zegarek.apk
- applicationId i podpis takie same jak w telefonie (`pl.lipinski.plan`, `plan.keystore`) — inaczej Data Layer ich nie połączy.
- Trzy ekrany (przesuwanie w bok, lista na obrotowy pierścień): Rutyny (✓ dotknięciem wiersza, ✗ z prawej, bieżąca pora dnia na górze),
  Dziś (zaległe, na dziś, zrobione), Dodaj (dyktowanie pl-PL lub „Napisz”; parser działa po stronie telefonu, bez daty → Skrzynka).
- Synchronizacja: `src/watch.ts` (format i zasady, testy w `watch.test.ts`), `src/watchSync.ts` (kiedy), `PlanWatchPlugin.java` (Data Layer).
  Telefon pisze `/plan/snapshot` (14 dni naprzód, więc zegarek zna kolejny dzień bez otwierania telefonu). Zegarek pisze `/plan/actions/…`;
  telefon stosuje je po otwarciu aplikacji, wysyła nową listę i dopiero wtedy je kasuje. Zmiana formatu = `src/watch.ts` i `wear/.../Model.kt` razem.
- Styl kolorów zegarka = styl wybrany w telefonie. Ustawienia → Zegarek pokazują, czy zegarek jest połączony i ma aplikację.
- Kafelek „Plan – dziś” (biblioteki `wear.tiles` 1.5 + `protolayout` 1.3, rysuje go system zegarka, więc bez Compose i czcionek aplikacji):
  pierścień = postęp dnia (rutyny + zadania), pod spodem najbliższa rutyna i najbliższe zadanie (gdy jednych brak — dwa z drugich), dotknięcie wiersza odhacza,
  „cofnij” widoczne 2 min po odhaczeniu, mikrofon otwiera „Dodaj” i od razu słucha, dotknięcie nagłówka otwiera aplikację.
  `Tile.kt` = co pokazać i co znaczy dotknięcie (testy w `TileFaceTest.kt`), `TileLayout.kt` = wygląd i obrazek nagłówka, `PlanTileService.kt` = usługa, odczyt/zapis Data Layer, `PlanListener` odświeża kafelek po zmianach.
  Kolejność zadań: z godziną w ciągu najbliższej godziny → reszta na dziś → zaległe (ich liczba w nagłówku). Zmiany w ciągu doby (północ, pory dnia, godziny zadań) są w osi czasu kafelka, bez budzenia zegarka.
  Obrazek w wyborze kafelków: `res/drawable-nodpi/tile_preview.png` (zrzut z testu). Wear OS 7 zastępuje kafelki „Wear Widgets” (Glance), ale kafelki nadal działają.
- Test: push na gałąź `zegarek` uruchamia `zegarek-test.yml` (emulator Wear OS 6 + telefon); zdjęcia ekranów trafiają na gałąź `zegarek-podglad`.
- Instalacja na zegarku: Wear Installer 2 na telefonie (Custom APK) + Debugowanie bezprzewodowe w opcjach programisty zegarka.

## Decyzje (ustalone z Piotrem)
- Jedna osoba, PC, aplikacja w przeglądarce, dane lokalnie (IndexedDB przez Dexie).
- Otwierana dwuklikiem z pliku (vite-plugin-singlefile), bez serwera.
- Wygląd: dwa style do wyboru (makiety: https://claude.ai/artifact/DzSyV7bMMBmFyVkxeb9mZu, strona „Kolory”): „Granat i koniak” (domyślny)
  i „Butelkowa zieleń” (krajobraz w nagłówku zmienia się z porą dnia, tytuły DM Serif Display). Oba w wersji jasnej i ciemnej. Karty także na telefonie.
  Wybór w localStorage `plan.style`; przycisk „Zmień styl” na górze menu (na telefonie zakładka Projekty) i w Ustawieniach.
- Kolor zadania = kolor projektu (kółko, plakietka, blok na osi dnia); priorytet 1–3 = chorągiewka przy tytule.
- Motyw: domyślnie z systemu, przełącznik w menu zapamiętuje wybór (localStorage `plan.theme`).
- Planista: najpierw algorytm (bez AI), AI później.
- Zadania powtarzalne i podzadania są w MVP.
- Styl: zwykły CSS ze zmiennymi (`src/styles.css`), bez Tailwinda.

## Struktura
- `src/types.ts` – model: Task, Project (goalId), Goal (due), Routine, RoutineCheck, Stage, Label, SavedFilter, Block, Setting, View (+ review, goals, goal, routines, now)
- `src/db.ts` – schemat Dexie (baza `plan`, wersja 4: tabele routines i routineChecks; v3: goals, projects.goalId). Zmiana schematu = kolejna `this.version(n)` z `upgrade`.
- `src/planner.ts` – planowanie pod realny czas: stałe punkty dnia (ustawienie `fixed`), wolne okna, pojemność, propozycja co przenieść, „Ułóż mój dzień”, czas do następnego punktu (testy w `planner.test.ts`)
- `src/goals.ts` – cele: cel projektu (podprojekt dziedziczy), czas na cel w tym/poprzednim tygodniu z szacunków zrobionych zadań, `goalProgress` (zadania zrobione / wszystkie, ile czasu minęło do terminu, dni do terminu), `sortGoalsByDue` (testy)
- `src/routines.ts` – rutyny: czy dotyczy dnia (dni tygodnia, puste = codziennie), seria (dziś nieodhaczone jej nie przerywa), skuteczność z 30 dni, `routinesLeftToday` (testy w `routines.test.ts`). Odhaczenie = wiersz `routineChecks` o id `routineId|data`; store ładuje ostatnie 400 dni.
- `src/ai.ts` – asystent (Claude API, klucz `aiKey` tylko lokalnie, nie trafia do kopii JSON; na telefonie przez CapacitorHttp): opis/dyktowanie → zadania (narzędzie add_tasks), rozpisanie projektu (plan_project); odpowiedź zawsze czyszczona `cleanTask` (testy w `ai.test.ts`). Modele: claude-sonnet-5-5 (domyślny), claude-haiku-5-5.
- `src/parser.ts` – szybkie dodawanie po polsku (testy w `parser.test.ts`)
- `src/recurrence.ts` – powtarzanie (pierwsze/następne wystąpienie, opis)
- `src/dates.ts` – daty lokalne 'YYYY-MM-DD', formatowanie po polsku
- `src/actions.ts` – wszystkie zapisy do bazy, eksport/import kopii
- `src/selectors.ts` – filtrowanie i sortowanie list; `nowCandidates` dla widoku Teraz (testy w `selectors.test.ts`)
- `src/store.tsx` – DataProvider (useLiveQuery), UI context (openTask, openAssistant), ustawienia (okna planu dnia, stałe punkty, domyślny szacunek, godzina/dzień przeglądu, klucz i model AI)
- `src/theme.ts` – styl (granat/zielen), motyw jasny/ciemny i pora dnia; ustawia `data-style`, `data-theme`, `data-part` na `<html>` (to samo robi skrypt w `index.html` przed pierwszym rysowaniem)
- `src/themes.css` – wszystkie kolory obu stylów i krajobrazy; `src/styles.css` – układ, używa tylko zmiennych. W `.panel.header` zmienne są podmienione na paletę nagłówka
- `src/palette.ts` – kolory projektów i celów; `tone()` zamienia stare jaskrawe kolory na głębokie tylko przy wyświetlaniu (dane bez zmian) (testy w `palette.test.ts`)
- `src/App.tsx` – układ, widoki, skróty (Q, A = asystent, G+T/I/U/S/N/C/R/W/P/H; H = Rutyny), toast z „Cofnij”
- `src/components/sortable.tsx` – przeciąganie (dnd-kit): uchwyt, czujniki, komunikaty po polsku
- `src/components/BottomNav.tsx` – dolny pasek na telefonie (≤860px): Skrzynka, Dziś, Nadchodzące, Rutyny (licznik pozostałych na dziś), Cele, Projekty; „Projekty” = widok `browse` (menu na pełny ekran: projekty, etykiety, ustawienia, motyw). Na PC pasek ukryty, menu boczne bez zmian.
- `src/components/` – Sidebar (projekty i podprojekty z przeciąganiem), QuickAdd (podświetlanie przez warstwę „mirror”), TaskItem/TaskList/TaskTree, TaskEditor (okno), DayPlan (oś dnia: upuszczanie zadań z listy, przesuwanie bloków, zmiana długości dolną krawędzią; podgląd miejsca upuszczenia), icons
- `src/components/Assistant.tsx` – okno asystenta: dyktowanie (Web Speech API, pl-PL, gdy dostępne), podgląd propozycji z odznaczaniem i poprawą tytułów, dodanie z „Cofnij”
- `src/views/Review.tsx` – przegląd dnia (co się udało → niedokończone po jednym → 3 najważniejsze na jutro) i tygodnia (+ skrzynka, projekty bez kroku/bez ruchu, cele, obciążenie 7 dni); baner na Dziś od `reviewTime` / w `weeklyReviewDay`
- `src/views/Goals.tsx` – Cele: lista celów od najbliższego terminu (termin, ile dni zostało, pasek postępu zadań z kreską „ile czasu minęło”, „za czasem”), dodawanie z datą; kliknięcie → `GoalView`: wszystkie projekty celu (i podprojekty) z otwartymi zadaniami i szybkim dodawaniem, „Nowy projekt w tym celu”, „Edytuj cel” = dawna karta celu (termin, dlaczego, statystyki, przypinanie projektów); `GoalsWeek` w przeglądzie
- `src/views/Routines.tsx` – Rutyny: lista na dzień z odhaczaniem, ‹ › poprzednie dni (można odhaczyć wczoraj), grupy wg pory dnia, seria, ostatnie 7 dni, edycja po kliknięciu (nazwa, dni tygodnia, pora, usuń z „Cofnij”), „Nie w ten dzień”
- `src/components/timeDrag.tsx` – przeciąganie na oś dnia i między dniami: czujniki (mysz 4 px, dotyk przytrzymanie ~0,2 s), `minuteAt` (minuta z pozycji, co 15 min), `DraggableRow`
- `src/week.ts` – tydzień od poniedziałku, kolumna dnia (dziś zbiera zaległe), obciążenie dnia (empty/ok/busy/over), `nextPoint` (trwający/następny punkt dnia) (testy w `week.test.ts`)
- `src/views/Week.tsx` – Tablica tygodnia (G+W): kolumna „Bez terminu” (skrzynka) + 7 dni z paskiem obciążenia, przeciąganie zadań między dniami, ‹ › tygodnie; na telefonie jedna kolumna na ekran, start od dziś
- `src/views/Home.tsx` – Pulpit (G+P): 3 najważniejsze dziś, następny punkt dnia, skrzynka, cele w tygodniu, obciążenie 7 dni, asystent
- `src/views/Now.tsx` – Teraz: czas do następnego punktu dnia, zadania które się mieszczą, filtr kontekstu (etykiety)
- `src/views/` – Today, Inbox, Upcoming, ProjectView (etapy z przeciąganiem zadań, przełącznik Lista/Tablica zapamiętywany w localStorage `plan.projectLayout`, sekcja podprojektów), LabelView, Settings, TodoistImport, Header (na telefonie okrągły przycisk „+” otwiera szybkie dodawanie od dołu)
- `src/todoist.ts` – import z Todoist: API v1 (token, na telefonie przez CapacitorHttp) albo pliki CSV; projekty, sekcje→etapy, podzadania, etykiety, daty, powtarzanie; bez duplikatów (testy w `todoist.test.ts`)
- `src/native.ts` + `android/.../PlanBarsPlugin.java` – w APK: wysokość paska stanu/nawigacji (`--safe-top`, `--safe-bottom` w CSS) i kolor ikon paska zgodny z motywem

## Stan (2026-12-26, wersja 6: zegarek)
Zrobione 2026-12-26: kafelek na zegarek (odhaczanie, cofanie, dyktowanie). Sprawdzony na emulatorze w rozmiarze Galaxy Watch 8 Classic, na prawdziwym zegarku jeszcze nie.
Zrobione 2026-12-25 (wieczorem): aplikacja na zegarek z synchronizacją z telefonem. Sprawdzona na emulatorach; połączenie prawdziwego telefonu z prawdziwym zegarkiem jeszcze niepotwierdzone przez Piotra. Pomysł na dalej: widżet na tarczę.
Zrobione 2026-12-25: dwa style kolorów z przełącznikiem, kolorowy nagłówek na każdym ekranie, rutyny w kartach wg pory dnia, postęp dnia na Dziś, „Nadchodzące” na dolnym pasku = „Wkrótce”.
Odłożone: uproszczenie układu do Dziś / Jutro / Później (makiety na tej samej planszy, strona „Prostszy układ”) — Piotr: obecny układ jest w porządku. Ikona aplikacji na Androidzie nadal fioletowa.
Zrobione 2026-11-03 (później): Rutyny (nowy widok, dolny pasek + menu, kopia JSON obejmuje rutyny) i przebudowane Cele (lista po terminie, ekran celu z zadaniami projektów).
Zrobione 2026-11-03 (z 5 makiet wybrane 1, 2 i 5, makiety: https://claude.ai/artifact/8AWwmqPYQAwQycRSbSza2F):
(1) oś dnia z przeciąganiem — zadanie z listy na oś = godzina, blok przesuwany, dolna krawędź = szacunek, blok upuszczony na listę traci godzinę, „Cofnij” w toaście;
(2) tablica — widok Tydzień (7 dni + bez terminu, obciążenie, przeciąganie) i tablica etapów w projekcie (Lista/Tablica);
(5) Pulpit w menu na samej górze.
Wcześniej: 5 wyróżników (planowanie pod realny czas, przegląd, cele, asystent AI, Teraz), płaski wygląd na telefonie, import z Todoist, dolny pasek, APK, etapy 1–2, część etapu 3, podprojekty.
Nie wdrożone z makiet: tryb skupienia z licznikiem (3), macierz ważne/pilne (4).
Brakuje wg planu: zapisane filtry (4), PWA (7).
Asystent nie był jeszcze sprawdzony na prawdziwym kluczu (testy na podstawionej odpowiedzi).

Znane ograniczenia: nowa nazwa projektu/etykiety z kilku słów wymaga cudzysłowu;
przy otwartym oknie zadania kliknięcie podzadania otwiera je bez zapisu zmian rodzica.

## Poprawki zgłoszone przez Piotra
(dopisywać tutaj, odhaczać po zrobieniu)
- [x] Przesuwanie projektów w menu (uchwyt ⋮⋮ po najechaniu; podprojekt można przeciągnąć do innego projektu)
- [x] Przesuwanie zadań w projekcie (w etapie i między etapami)
- [x] Powtarzanie w wybrane dni tygodnia (okno zadania: „W wybrane dni tygodnia”; parser: „co wt, czw i pt”)
- [x] Podprojekty: widok pod głównym projektem, zagnieżdżenie w menu, „Należy do projektu” w edycji projektu
- [x] Wersja na telefon jako APK (Android)
- [x] Dolny pasek na telefonie jak w Todoist: Skrzynka, Dziś, Nadchodzące, Projekty
- [x] Treść na telefonie zaczyna się pod paskiem stanu; prostszy, czytelniejszy wygląd jak w Todoist
- [x] Import zadań z Todoist (Ustawienia → Import z Todoist)
- [x] Planowanie pod realny czas (stałe punkty, pojemność, Ułóż mój dzień)
- [x] Wieczorny i tygodniowy przegląd
- [x] Cele nad projektami
- [x] Asystent AI po polsku
- [x] Filtr „Teraz” (mam X minut)
- [x] Oś dnia z przeciąganiem, tablica tygodnia i etapów, Pulpit (makiety 1, 2, 5)
- [x] Rutyny — codzienne rzeczy do odhaczenia (dolny pasek)
- [x] Cele z terminem w dolnym pasku; kliknięcie celu → wszystkie projekty i zadania celu
- [x] Więcej kolorów, elegancko: style „Granat i koniak” i „Butelkowa zieleń” z przełączaniem
- [x] Aplikacja na zegarek Galaxy Watch 8 Classic (rutyny, dziś, dodawanie głosem)
- [x] Kafelek na zegarek (postęp dnia, najbliższa rutyna i zadanie, dyktowanie)
