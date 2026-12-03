# Spec Kit verwenden: Workflow und Artefakte

Diese Anleitung zeigt dir, wie du mit **GitHub Spec Kit** aus einer Idee eine überprüfbare Umsetzung machst. Die Beispiele passen zu MuChaBo und zur vorhandenen OpenCode-Integration.

**Stand:** 2026-12-01. Das Repository wurde laut `.specify/init-options.json` mit Spec Kit **1.2.4**, der Integration `opencode` und Bash-Skripten (`sh`) eingerichtet. Befehle und erzeugte Dateien können sich zwischen Versionen und Integrationen unterscheiden.

## 1. Was ist der Sinn von Spec Kit?

Ohne Spec Kit lautet ein Auftrag oft: „Baue mir dieses Feature.“ Der Coding-Agent muss dann Anforderungen, Architektur und Umsetzung gleichzeitig erraten.

Spec Kit trennt diese Entscheidungen:

| Ebene | Leitfrage | Ergebnis |
| --- | --- | --- |
| Projektregeln | Welche Regeln gelten immer? | `constitution.md` |
| Fachliche Spezifikation | Was brauchen die Nutzer und warum? | `spec.md` |
| Technischer Plan | Wie setzen wir das im bestehenden System um? | `plan.md` und passende Design-Artefakte |
| Aufgaben | Welche konkreten Schritte sind nötig? | `tasks.md` |
| Umsetzung und Prüfung | Erfüllt der Code tatsächlich die vereinbarten Anforderungen? | Code, Tests, Prüfergebnisse und gegebenenfalls Nacharbeiten |

**Der Nutzen:** Du kannst Fehlannahmen korrigieren, bevor daraus Code entsteht. Anforderungen, Entscheidungen und Aufgaben bleiben außerdem im Repository nachvollziehbar – auch wenn du später eine neue Agent-Sitzung beginnst.

Spec Kit ist kein eigener Coding-Agent und kein Garant für korrekten Code. Es liefert strukturierte Anweisungen, Vorlagen und Hilfsskripte für deinen Agenten. Du prüfst und verantwortest die Ergebnisse weiterhin selbst.

## 2. Wie verwende ich es hier?

### Bereits vorhandene Einrichtung

In MuChaBo ist Spec Kit schon eingerichtet:

```text
.specify/
├── init-options.json          # Einrichtung und Spec-Kit-Version
├── feature.json               # Aktuell ausgewähltes Feature
├── memory/constitution.md     # Projektweite Regeln
├── templates/                 # Vorlagen für Artefakte
└── scripts/bash/              # Hilfsskripte für die Befehle

.opencode/commands/
├── speckit.specify.md         # Anweisung hinter /speckit.specify
├── speckit.plan.md
├── speckit.tasks.md
└── ...

specs/
└── 001-specify-core-domain/   # Bestehende As-built-Dokumentation
```

Öffne OpenCode im **Repository-Stammverzeichnis**, nicht nur in `admin-backend/` oder einem anderen Teilprojekt. Gib die `/speckit.*`-Befehle in den **OpenCode-Chat** ein – nicht in PowerShell oder Bash.

Die Dateien unter `.opencode/commands/` definieren die Slash-Befehle. Beispielsweise wird `speckit.specify.md` als `/speckit.specify` aufgerufen. Der Text dahinter ist dein Auftrag an den Agenten.

> Wichtig: `/speckit.plan` ist ein Spec-Kit-Befehl, nicht der allgemeine Plan-Modus von OpenCode. Auch die Planungsphase schreibt Dokumentationsdateien und benötigt entsprechende Berechtigungen.

Unter Windows muss für diese Einrichtung **Bash**, beispielsweise aus Git for Windows, verfügbar sein. Die Agent-Befehle rufen `.specify/scripts/bash/` auf.

### Installation nur bei Bedarf

Falls dir die Specify CLI lokal fehlt, kannst du passend zur hier dokumentierten Einrichtung im Terminal installieren:

```bash
uv tool install "specify-cli==1.2.4"
specify --help
```

Voraussetzungen sind `uv` und eine für Spec Kit geeignete Python-Version; die offizielle Dokumentation nennt Python 3.11 oder neuer.

**Dieses Repository nicht erneut initialisieren.** Für ein anderes, neues Projekt wäre die Einrichtung beispielsweise:

```bash
specify init mein-projekt --integration opencode --script sh
```

Die CLI richtet Spec Kit ein; die eigentliche Feature-Arbeit erfolgt anschließend über die Chat-Befehle. Ein Upgrade der CLI ist nicht automatisch ein Upgrade aller bereits im Repository abgelegten Vorlagen und Befehle.

## 3. Der empfohlene Workflow

```text
Einmal pro Projekt: Constitution erstellen und abstimmen
                              |
Pro Feature: Issue und Feature-Branch
                              |
                           specify
                              |
                    Fachliches Review + clarify
                              |
                            plan
                              |
                 Technisches Review + ggf. checklist
                              |
                            tasks
                              |
                    analyze + Befunde beheben
                              |
                          implement
                              |
                           converge
                              |
                Lücken? -> implement -> converge
                              |
                 Tests / Qualitätschecks / Review
                              |
                         Pull Request
```

**Arbeitsregel:** Einen Befehl nach dem anderen ausführen und das Ergebnis lesen. Nicht den ganzen Ablauf ungeprüft durchlaufen lassen.

### Schritt 0: Projektregeln verstehen

Lies `.specify/memory/constitution.md`. Sie legt unter anderem Architektur, Sicherheit, Tests und den Grundsatz „Simplicity First“ fest.

Für ein neues Projekt ohne abgestimmte Regeln wäre ein Startpunkt:

```text
/speckit.constitution Formuliere verbindliche Prinzipien für einfache, wartbare Implementierungen, Sicherheit, Datenschutz, Tests und dokumentierte Schnittstellen.
```

**Hier nicht neu erzeugen:** MuChaBo hat bereits eine ausführliche Constitution. Änderungen daran brauchen eine begründete, separat geprüfte Anpassung gemäß ihrer Governance. Ein Feature darf die Regeln nicht stillschweigend abschwächen.

### Schritt 1: Feature abgrenzen und Branch anlegen

Beschreibe die Erweiterung in einem Issue mit dem Label `enhancement` und arbeite gemäß `CONTRIBUTING.md` auf einem Feature-Branch.

Beispiel im Terminal:

```bash
git status --short
git switch -c feature/bot-start-suggestions
```

Prüfe vorher vorhandene lokale Änderungen. Die aktuelle Spec-Kit-Einrichtung koppelt Feature-Verzeichnis und Git-Branch nicht zwingend aneinander; verlasse dich nicht darauf, dass `/speckit.specify` automatisch einen Branch erstellt.

Wähle ein kleines, unabhängig prüfbares Feature statt „Implementiere die gesamte Plattform“.

### Schritt 2: Das Was und Warum spezifizieren

Das folgende Beispiel ist ein **illustrativer Feature-Auftrag**, keine Aussage darüber, was schon implementiert ist:

```text
/speckit.specify Administratoren sollen Startvorschläge eines Bots bearbeiten und ihre Reihenfolge festlegen können. Chat-Nutzer sollen die Vorschläge beim Start einer neuen Unterhaltung sehen und per Auswahl als erste Nachricht senden können. Die Vorschläge gehören zur versionierten Bot-Konfiguration. Nicht Teil dieses Features sind automatische Vorschlagserzeugung oder Änderungen am Modell. Prüfe vorhandene Funktionen und beschreibe nur die benötigte Erweiterung.
```

**Ergebnis:** Ein Feature-Verzeichnis wie `specs/002-bot-start-suggestions/` mit `spec.md` und `checklists/requirements.md`. Nummer und Kurzname werden ermittelt; der konkrete Name kann abweichen. Das ausgewählte Verzeichnis wird in `.specify/feature.json` hinterlegt.

In die Spezifikation gehören Nutzerrollen, User Stories, Anforderungen, Akzeptanzszenarien, Randfälle und überprüfbare Erfolgskriterien. Frameworks und konkrete Implementierungsentscheidungen gehören grundsätzlich in den Plan.

**Dein Review:** Ist genau das gewünschte Verhalten beschrieben? Sind Grenzen und Annahmen klar? Woran erkennst du später, dass es funktioniert?

### Schritt 3: Unklarheiten klären

```text
/speckit.clarify
```

Der Agent stellt gezielte Fragen und aktualisiert die bestehende `spec.md` mit den Antworten. Typische Fragen im Beispiel wären:

- Wie viele Vorschläge sind erlaubt, und welche Textlänge gilt?
- Was passiert bei leerer Konfiguration oder fehlender Berechtigung?
- Wann werden Änderungen für Chat-Nutzer sichtbar?

**Sinn:** Fachliche Entscheidungen werden dokumentiert statt während der Implementierung geraten. Keine widersprüchlichen oder sicherheitsrelevanten offenen Anforderungen in die Planung mitnehmen.

### Schritt 4: Die technische Umsetzung planen

```text
/speckit.plan Plane die Umsetzung im bestehenden MuChaBo-System gemäß Constitution und docs/guide/development-standards.md. Prüfe zuerst vorhandene Implementierungen und Bibliotheksfunktionen. Benenne betroffene Komponenten, Konfigurationsversionierung, Schnittstellen, Berechtigungen und erforderliche Tests. Ergänze ausdrücklich Nicht-Ziele und eine Simplicity Review. Erzeuge noch keinen Produktcode.
```

**Ergebnis:** `plan.md` sowie passende Planungsartefakte wie `research.md`, `data-model.md`, `contracts/` und `quickstart.md`.

**Dein Review:** Ist die Lösung mit den bestehenden Komponenten umsetzbar? Sind Schnittstellen und Verbraucher berücksichtigt? Ist zusätzliche Komplexität wirklich nötig? Sind Tests und gegebenenfalls Migrationen geplant?

MuChaBo verlangt im Plan ausdrücklich „Not Built“, eine Simplicity Review und die Begründung nötiger Komplexität. Die Constitution hat Vorrang vor generischen Vorlagen.

### Schritt 5: Bei Bedarf eine fokussierte Checkliste erzeugen

```text
/speckit.checklist Erstelle eine Checkliste für das Anforderungsreview mit Schwerpunkt Berechtigungen, Konfigurationsversionierung und barrierefreie Bedienung. Prüfe Vollständigkeit und Eindeutigkeit der Anforderungen, nicht die fertige Implementierung.
```

**Ergebnis:** Eine thematische Datei unter `checklists/`, beispielsweise `security.md` oder `ux.md`; der tatsächliche Name ergibt sich aus dem Fokus.

Eine Checkliste fragt zum Beispiel: „Ist festgelegt, welche Rolle Änderungen vornehmen darf?“ Sie beweist **nicht**, dass der Code die Berechtigung richtig durchsetzt. Dafür brauchst du Tests.

Diese Zusatzprüfung lohnt sich besonders bei Sicherheits-, Datenschutz-, Schnittstellen- oder UX-Risiken. Prüfe die Punkte selbst und behebe Lücken in den Anforderungen.

### Schritt 6: Konkrete Aufgaben ableiten

```text
/speckit.tasks
```

**Ergebnis:** `tasks.md` mit Aufgaben in Abhängigkeitsreihenfolge, gruppiert nach User Stories. Beispielhafte Syntax:

```markdown
- [ ] T012 [P] [US1] Ergänze die Tests in einem im Plan benannten Testpfad für die Validierungsregeln aus FR-003.
```

- `T012`: eindeutige Aufgaben-ID innerhalb dieser Aufgabenliste.
- `[P]`: parallelisierbar, sofern keine offenen Abhängigkeiten oder Dateikonflikte bestehen.
- `[US1]`: Zuordnung zu User Story 1.
- `[ ]` / `[x]`: offen / als erledigt markiert.

Echte Aufgaben müssen **konkrete vorhandene oder geplante Dateipfade** nennen; der Beispielsatz ist nur eine Syntaxillustration.

**Dein Review:** Decken die Aufgaben alle Anforderungen, Akzeptanzszenarien und Randfälle ab? Sind erforderliche Testläufe und Dokumentationsänderungen enthalten? In MuChaBo sind anwendbare Testpflichten nicht optional, auch wenn eine generische Vorlage etwas anderes suggeriert.

### Schritt 7: Dokumente auf Widersprüche prüfen

```text
/speckit.analyze
```

**Ergebnis:** Ein Bericht im Chat zu Konsistenz und Abdeckung von `spec.md`, `plan.md`, `tasks.md` und Constitution. Der Kernbefehl ist **read-only** und erzeugt keine automatische Berichtsdatei.

Beispiel: Die Spezifikation verlangt Bearbeiten und Löschen, aber die Aufgaben enthalten nur Bearbeiten. Das ist eine Abdeckungslücke.

Lass Befunde nach deinem Review gezielt in den betroffenen Dokumenten korrigieren und führe die Analyse erneut aus. Constitution-Konflikte und kritische Lücken müssen vor der Umsetzung gelöst sein.

### Schritt 8: Implementieren

```text
/speckit.implement
```

**Ergebnis:** Produktcode, erforderliche Tests und Dokumentationsänderungen gemäß den Aufgaben. Erledigte Aufgaben werden in `tasks.md` markiert. Bei unvollständigen Checklisten kann der Agent vor dem Fortsetzen eine Entscheidung verlangen.

Prüfe Änderungen und ausgeführte Tests. Ein gesetztes Häkchen ist kein Nachweis für korrektes Verhalten. Bestehe auf konkreten Prüfbefehlen und Ergebnissen; blockierte oder nicht ausgeführte Checks müssen ausdrücklich benannt werden.

### Schritt 9: Umsetzung gegen die Vereinbarung prüfen

```text
/speckit.converge
```

Dieser Schritt erfolgt **nach einem Implementierungslauf** auf Basis einer vollständigen `tasks.md`.

**Ergebnis:** Der Agent vergleicht den aktuellen Code mit Spezifikation, Plan, Aufgaben und Constitution. Bei Lücken hängt er neue, zu ihren Anforderungen rückverfolgbare Aufgaben an `tasks.md` an. Er implementiert diese nicht selbst und schreibt `spec.md` und `plan.md` nicht um.

Bei zusätzlichen Aufgaben folgt:

```text
/speckit.implement
/speckit.converge
```

Wiederhole das nach Prüfung der Befunde, bis `Converged` gemeldet wird. Ohne Lücken bleibt `tasks.md` unverändert.

**Wichtig:** `analyze` prüft die Dokumente vor der Umsetzung; `converge` prüft danach die Umsetzung gegen diese Dokumente. Auch `Converged` ersetzt weder echte Tests noch menschliches Review und kann keine späteren Geschäftsergebnisse garantieren.

### Schritt 10: Prüfen und Pull Request erstellen

Führe die für die betroffenen Komponenten geltenden Qualitätschecks aus; siehe [Development Standards](./development-standards.md). Bei Änderungen an Bot-Specs oder Modellen sind die anwendbaren Evaluationspflichten zu beachten.

Der Pull Request sollte enthalten:

- Gewünschtes Verhalten und betroffene Komponenten.
- Verweis auf Issue und Feature-Spezifikation.
- Relevante technische Entscheidungen und Grenzen.
- Ausgeführte Tests und Qualitätschecks mit Ergebnissen.
- Kompatibilitäts-, Migrations- und gegebenenfalls Aktivierungsfolgen.

Versioniere die fachlichen und technischen Feature-Artefakte zusammen mit dem zugehörigen Code. Prüfe den Diff vor dem Commit; versehentliche Änderungen an Agent-Konfigurationen oder lokalen Zustandsdateien gehören nicht automatisch zum Feature.

## 4. Welche Artefakte entstehen – und wozu?

Die folgende Struktur zeigt einen typischen vollständigen Feature-Ablauf, **keine Pflicht, jede Datei für jeden Auftrag zu erzeugen**:

```text
specs/002-bot-start-suggestions/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── contracts/
│   └── ...
├── quickstart.md
├── tasks.md
└── checklists/
    ├── requirements.md
    └── ...
```

| Artefakt | Entsteht durch | Inhalt und Sinn |
| --- | --- | --- |
| `.specify/memory/constitution.md` | `constitution` | Projektweite Regeln und feste Architekturentscheidungen. Verhindert, dass jedes Feature die grundlegenden Standards neu erfindet. |
| `spec.md` | `specify`, aktualisiert durch `clarify` | Fachliches Soll: Rollen, Stories, Anforderungen, Akzeptanzszenarien und Erfolgskriterien. Grundlage für Abnahme und Scope. |
| `checklists/requirements.md` | `specify` | Qualitätsprüfung der Spezifikation: vollständig, eindeutig, testbar und abgegrenzt? Kein Produkttest. |
| Thematische `checklists/*.md` | `checklist` | Vertiefte Prüfung der Anforderungsqualität, etwa Sicherheit oder Barrierefreiheit. Macht typische Auslassungen sichtbar. |
| `plan.md` | `plan` | Technische Umsetzung, betroffene Komponenten, Constraints, Constitution Check, Verifikation und Nicht-Ziele. Verbindet Fachlichkeit mit bestehender Architektur. |
| `research.md` | `plan` | Technische Entscheidungen mit Begründung und betrachteten Alternativen. Verhindert unbegründete Technologieentscheidungen und wiederholte Recherche. |
| `data-model.md` | `plan` | Entitäten, Beziehungen, Validierungsregeln und gegebenenfalls Zustandsübergänge. Gemeinsames Verständnis der Daten; nicht automatisch eine Datenbankmigration. |
| `contracts/*` | `plan`, bei relevanten Schnittstellen | Schnittstellenverträge in passendem Format, etwa API-Schemas. Klärt, was Anbieter und Verbraucher voneinander erwarten dürfen. |
| `quickstart.md` | `plan` | Voraussetzungen, Ausführungsschritte und erwartete Ergebnisse für die End-to-End-Validierung. Ein Run-/Prüfleitfaden, kein fertiger Implementierungscode. |
| `tasks.md` | `tasks`, aktualisiert durch `implement` und ergänzt durch `converge` | Konkreter Arbeitsplan mit IDs, Abhängigkeiten und Testaufgaben. Macht Fortschritt und Nacharbeiten nachvollziehbar. |
| Analyse- und Konvergenzbericht | `analyze`, `converge` | Befunde im Chat. Keine automatische separate Markdown-Datei; bei Bedarf ausdrücklich um ein separat gespeichertes Review-Protokoll bitten. |
| Code, Tests und Produktdokumentation | `implement` | Die eigentliche Lieferung samt Verifikation. Die Planungsdokumente allein liefern noch kein funktionierendes Feature. |
| `.specify/feature.json` | Feature-Auswahl und Hilfsskripte | Technischer Zeiger auf das aktive Feature-Verzeichnis. Kein fachlicher Teil der Spezifikation. |

**Zusammenhang:** `Anforderung → technische Entscheidung → Aufgabe → Implementierung → Test/Prüfergebnis`. Diese Nachvollziehbarkeit ist wichtiger als die Anzahl erzeugter Dateien.

Vermeide doppelte Wahrheiten: Schnittstellen und Schemas sollten an einer maßgeblichen Stelle gepflegt oder daraus generiert werden. Andere Artefakte verweisen darauf, statt unabhängige Kopien zu enthalten.

## 5. Neue Features und bestehende Specs auseinanderhalten

### Neues Feature

Starte mit `/speckit.specify` und einer neuen, abgegrenzten Beschreibung. Das erzeugt normalerweise ein neues Feature-Verzeichnis und wählt es für Folgekommandos aus.

### Bestehendes Feature fortsetzen

Kontrolliere `.specify/feature.json`, bevor du `plan`, `tasks`, `implement` oder `converge` ausführst. Ein Git-Branch-Wechsel allein wählt nicht automatisch die richtige Spec aus.

Ein eindeutiger Auftrag an den Agenten ist beispielsweise:

```text
Arbeite am bestehenden Feature specs/002-bot-start-suggestions. Wähle dieses Verzeichnis als aktiven Spec-Kit-Kontext und prüfe die vorhandenen Artefakte. Erzeuge keine neue Spezifikation und ändere noch keinen Produktcode.
```

Als explizite Auswahl unterstützen die vorhandenen Skripte auch `SPECIFY_FEATURE_DIRECTORY`. Wenn du eine Umgebungsvariable verwendest, muss sie bei den vom Agenten ausgeführten Prozessen ankommen; eine Variable in einem anderen Terminal reicht nicht.

### Anforderungen nachträglich ändern

Ändere zuerst die fachliche Vereinbarung und danach die betroffenen Planungs- und Aufgabenartefakte. Führe `analyze` erneut aus, bevor du weiter implementierst.

Lass `tasks` nicht blind eine schon bearbeitete Aufgabenliste neu erzeugen: Prüfe den Diff und bewahre Aufgaben-IDs, Status und nachvollziehbare Änderungen. `converge` dient dagegen der Umsetzung des bestehenden Solls, nicht dem Erfinden neuer Anforderungen.

### Sonderfall: As-built-Dokumentation

`specs/001-specify-core-domain/` dokumentiert einen bereits implementierten Zustand. Sein Plan begrenzt den Auftrag ausdrücklich und sieht keine `tasks.md` und keinen Implementierungslauf vor. Das ist hier **beabsichtigt**, kein abgebrochener Standardworkflow.

Für reine Bestandsdokumentation: vorhandenen Code als Evidenz nennen, beobachteten Ist-Zustand von neuen Anforderungen trennen und keine Produktänderungen ableiten. Fehlende Live-Daten oder nicht ausgeführte Tests nicht als geprüft darstellen.

## 6. Häufige Fehler

| Fehler | Besser so |
| --- | --- |
| Alle Befehle ohne Zwischenprüfung ausführen | Nach Spezifikation, Plan und Aufgaben jeweils ein Review einlegen. |
| „Sicher, schnell und intuitiv“ als einzige Anforderungen | Konkrete Berechtigungen, messbare Ziele und beobachtbare Szenarien festlegen. |
| Technische Details zu früh diktieren | Fachliches Verhalten in `spec.md`, technische Entscheidungen in `plan.md`. |
| Auf dem falschen Feature arbeiten | Aktives Feature-Verzeichnis vor Folgekommandos prüfen. |
| Checklisten mit Produkttests verwechseln | Anforderungsqualität und implementiertes Verhalten getrennt prüfen. |
| Tests aus dem Aufgabenplan streichen | Anwendbare Constitution-Pflichten immer berücksichtigen. |
| Jede denkbare Datei oder Abstraktion erzeugen | Nur für den aktuellen Scope nötige Artefakte und Implementierungen erstellen. |
| Häkchen oder `Converged` als Beweis akzeptieren | Code, echte Prüfergebnisse und Abnahmeszenarien kontrollieren. |
| Secrets oder personenbezogene Echtdaten in Prompts übernehmen | Anonymisierte Beispiele und Platzhalter verwenden; keine sensiblen Daten committen. |

Der vorhandene Befehl `/speckit.taskstoissues` ist **deprecated**. Die zugehörige Befehlsdatei verweist auf die `github`-Extension als Ersatz. Die Übertragung nach GitHub ist optional, benötigt passende Zugriffe und erzeugt externe Issues; sie gehört nicht zum notwendigen Feature-Ablauf.

## 7. Kurzfassung zum Nachschlagen

Nach Issue/Branch und mit bereits abgestimmter Constitution:

```text
/speckit.specify <fachliche Beschreibung, Nutzen und Nicht-Ziele>
/speckit.clarify
/speckit.plan <bestehende Architektur, Constraints und Prüfstrategie>
/speckit.checklist <optionaler, risikobasierter Review-Fokus>
/speckit.tasks
/speckit.analyze
/speckit.implement
/speckit.converge
```

Die Zeilen einzeln ausführen, Ergebnisse prüfen und Befunde vor dem nächsten Schritt beheben. Bei Konvergenzlücken erneut `implement` und `converge` ausführen. Danach Qualitätschecks und Pull-Request-Review.

**Merksatz:** Erst das **Was** vereinbaren, dann das **Wie** planen, dann die **Schritte** ableiten – und am Ende das **tatsächliche Verhalten** prüfen.

## Quellen

- [GitHub Spec Kit](https://github.com/github/spec-kit)
- [Offizielle Spec-Kit-Dokumentation](https://github.github.com/spec-kit/)
- [OpenCode: Commands](https://opencode.ai/docs/commands)
- Lokale Befehlsdefinitionen: `.opencode/commands/speckit.*.md`.
- Lokale Projektregeln: `.specify/memory/constitution.md` und `CONTRIBUTING.md`.
- [MuChaBo Development Standards](./development-standards.md)
