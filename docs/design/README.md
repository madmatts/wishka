# Design hand-off (Claude Design → implementation)

Designs are made in **Claude Design** from the prompts in `designer-prompts.md`, one package per phase.
MVP is **light theme only**.

## Preferred: share the link
For each package, paste the **claude.ai link** of the design (and of the design system, once it exists) into the
Claude Code session. Claude reads the source directly (HTML/CSS, tokens, real copy). Nothing needs exporting.

## Fallback: export as HTML into the repo
If a link can't be read (permissions, closed project), export the design as **HTML (standalone / zip)** and unpack it to:

```
docs/design/exports/
  design-system/            tokens stylesheet + component overview
  package-1/                one HTML page per screen/state
  package-2/
  ...
```

Optionally add **PNG screenshots** next to the HTML (same name, `.png`) for visual comparison.

## Formats to avoid
PDF, PPTX, Canva or screenshot-only exports: they lose exact sizes, colors, spacing and text, so the
implementation would have to guess.

## Note
Standalone claude.ai/design closes on **2026-12-14**. Claude Design now lives inside Claude. Create new designs there,
or export anything made in the standalone app before that date.

## Deviations from the canvas
Deliberate differences between the implementation and the Claude Design canvas. When the canvas is updated, carry these
over, or remove the line here once the canvas matches.

**UI polish pass (2026-12-12, branch `chore/ui-polish`)**
- Weights in `frontend/src/assets/design/components.css`: `.t-display` 800 → 600; `.t-h1`, `.t-h2`, `.topbar-title`,
  `.t-price`, `.badge`, `.avatar`, `.nav-dot` and the selected `.cal-day` 700 → 600; `.cal-dow` and
  `.side-item .count` 700 → 500. The 404 heading (`NotFoundView.vue`) uses 600 instead of 700. The `.wordmark` keeps
  800, because it is the logo.
- `.t-overline` (the label above the preview in "Add item"): sentence case, weight 500 and no tracking, instead of
  uppercase, 700 and 0.06em.
- `.t-h2`: no negative tracking (it stays on `.t-display` and `.t-h1`).
- Copy without exclamation marks (PL / EN):
  - `auth.login.subtitle`: "Twoje listy czekają." / "Your lists are waiting." (the "Witaj ponownie!" / "Welcome back!"
    greeting is dropped);
  - `auth.password.strengthHint.veryGood`: "Trudne do odgadnięcia." / "Hard to guess." (was "Świetnie!" / "Great!");
  - `auth.verify.successText`: "Dziękujemy. Teraz…" / "Thank you. You can…";
  - `earlyAccess.confirm.title`: "Jesteś na liście" / "You’re on the list".

**Early-access phone mockup (2026-12-12, branch `fix/p3b-phone-mockup`)**
- `P3b-earlyaccess-{default,sent}-desktop`: the whole `<figure>` (phone and its "Podgląd aplikacji" caption) is
  `aria-hidden` and `inert`, not only the phone, because a caption under a picture that screen readers skip says
  nothing to them. The caption stays visible.
- The "Zarezerwowane przez Ciebie" badge inside the mockup may wrap (`whitespace-normal`) and the card text columns
  have `min-w-0`, so the long badge no longer pushes the third card's title past the card edge.
- The icon-only "open in shop" buttons in the mockup carry no `aria-label` (the canvas has one): the mockup is hidden
  from assistive technology, and the label text would need i18n keys nobody hears.
- Gift names in the mockup carry no brands, and the thumbnails are CC0 sample photos (not the canvas's image icons),
  so the preview advertises no company: "Czytnik e-booków 6 cali, 16 GB", "Słuchawki bezprzewodowe z redukcją szumów,
  czarne", "Puzzle 1000 elementów — Kraków nocą" (EN alike). Sources and crops: `frontend/src/assets/earlyaccess/SOURCES.md`.
- `items.form.namePlaceholder` no longer names a brand: "np. Klocki konstrukcyjne — domek na drzewie" /
  "e.g. Building blocks — tree house".

**Phase 4b: account required (2026-12-21, D-45)**
- No deviation: the canvas has the 4b states on page "P4 · Kręgi", row "4b: konto wymagane (D-45)" (mobile only; the
  desktop invitation page uses the same panels in the centred auth layout).

**Phase 5: sharing and giver views (2026-12-21)**
- The canvas predates D-45: `P5-public-list-*` has "Rezerwuję" buttons and a dismissible "Masz swoje życzenia?" card.
  Built instead: no reserve button for link visitors, and a permanent card "Chcesz podarować coś z tej listy?" with
  "Załóż konto, żeby zarezerwować" / "Mam już konto". `lists.share.noLinkText` / `linkText` say that reserving needs an
  account (the canvas: "także bez konta").
- "Członkowie dostaną powiadomienie o nowej liście" was built in Phase 8 (D-48).
- `P5-public-interstitial`: skeletons instead of the items behind the question, so nothing is spoiled before the answer.
- "Lista osoby: Ania Nowak" is added under the list name (the canvas shows only initials). "Opis od: Ania Nowak" instead of
  "Opis od Ani", because names can't be declined automatically.
- The shop link on the cards has a visible label ("Otwórz w x-kom.pl") instead of an icon only.
- Sub-pages keep the shell's rule: back button, no bottom navigation on mobile.

**Phase 6: reservations and conflicts (2026-12-21)**
- "Właściciel już to ma" is an active card with buttons on the canvas. Built instead: such a reservation is under
  "Zakończone" with the banner, because the owner's action ends it (D-20).
- Dates use the browser's own date field instead of the drawn month grid, in both the reserve and the extend dialog, as
  on the list form.
- Emails have one button leading to "Moje rezerwacje" (the canvas has three in "due soon" and "Otwórz listę" in cancelled
  and expired), because actions need a logged-in session.
- Ended reservations show the name and price saved at the time, without a photo or shop link.
- The reserve button on the item page is in the content, not in a bar stuck to the bottom of the mobile screen.
- Not on the canvas: "Kupione" can be taken back with "Anuluj rezerwację"; "Ostatni dzień" badge on the due date;
  an unconfirmed account on a public list sees "Potwierdź adres e-mail, żeby zarezerwować…" instead of buttons.

**Phase 7: notifications, push and PWA (2026-12-22)**
- `P7-prefs-*` shows some switches off. Built: everything on by default, as in the plan.
- `P7-pwa-offline`: the canvas promises saved data and changes sent later. API answers are never cached (golden rule 1), so
  the text only asks to connect, and an app opened offline shows a page with that message. "Działa też offline" is
  dropped from the install card.
- Sentences avoid gendered verbs and declined names: "Ania: 2 nowe rzeczy na liście…" instead of "Ania dodała 2
  rzeczy", "dołączył(a)", "Dodaj aplikację Wishka do…".
- "Termin zakupu mija 23.12.2026" instead of "Jutro mija…": the notification is still in the list the next day.
- A conflict request also shows the message and the address to reply to, so it's useful with emails switched off.
- Not on the canvas: the card "Powiadomienia push na tym urządzeniu" above the preferences, the "Powiadomienia" card in
  the profile, "Pokaż starsze", and the settings link (below the list on mobile, a gear on desktop).

**Phase 8: account deletion, errors, privacy (2026-12-27)**
- `P8-delete-explain-*`: the notifications row also says that other people's notifications about you go (D-47). The
  reservations card shows only when there are active ones. The other steps keep the app's shell with a "Usuń konto" title.
- `P8-delete-done`: without the address and without "byłaś" (gendered).
- `P8-error-500`: no "Błąd 500" and no "Już o tym wiemy" (there is no alerting, so it wouldn't be true). It shows when
  the server can't say who is logged in; errors inside a page keep their own banner with "Ponów".
- `P8-error-link`: each expired link keeps its own page from earlier phases, with a more precise text.
- `P8-error-offline`: as built in Phase 7; no "Otwórz zapisane rzeczy", because nothing is cached (golden rule 1).
- `P8-privacy`: the contents list is there; the text is the real one and "Rezerwacje bez konta" is gone (D-45).
