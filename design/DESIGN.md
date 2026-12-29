# Peke design system

The look and behaviour of Peke for Jellyfin, as decided on the design canvas
(<https://claude.ai/artifact/Qz7qEF5wga9NjR5ihsc1aq>, page "PekeTV palette"). The app draws it: the four themes and
the focus treatment live in `ui/theme/`, Nunito is bundled, and the screens below follow their boards (specs 007, 008,
019 and 021), with the differences their specs record.

Values are in canvas pixels, drawn at 1280×720. A TV renders 1920×1080 at 960×540 dp, so **1 canvas px = 0.75 dp**
(a 24 px radius is 18 dp, a 28 px title is 21 sp).

## Principles

- **Made for kids on a TV.** Children of 3 to 10, some can't read yet, sit across the room with a D-pad remote.
  Everything is big, rounded and easy to find again: avatars, colours and the mascot carry meaning, not just words.
- **Grown-ups are a short, calm detour.** Their screens use the same palette with plain lists and no mascot.
- **Friendly stops.** Running out of time, a break or bedtime is never a punishment: the mascot explains, and the
  grown-ups' way in stays small in the same corner.
- **Peke's own identity.** Never Jellyfin's logo or its purple-to-blue gradient, so Peke can't pass for an official
  Jellyfin app.

## Themes

Every screen reads colours by role, so a theme is one set of values. **PekeTV is the default**; the others are planned
themes a household or a kid can pick later. PekeTV matches the PekeTV channel logo.

| Role | PekeTV | Mandarina | Caramelo | Papel (daytime) |
|---|---|---|---|---|
| Background | `#1F2747` night | `#12202B` ink | `#1E1B18` espresso | `#FFF6E6` cream |
| Surface (cards, chips) | `#28335B` navy | `#1D3340` deep sea | `#2E2925` cocoa | `#FFFFFF` white |
| Primary (buttons, focus ring) | `#FF927E` coral | `#FF8A3D` tangerine | `#FF6B6B` coral | `#C63F1A` tomato |
| On primary | `#1F2747` | `#12202B` | `#1E1B18` | `#FFFFFF` |
| Secondary (live, TV, toggles on) | `#65D9CE` teal | `#80E2D8` aqua | `#5BD6A2` mint | `#1B5E31` forest |
| Time (time left, stars, code dots) | `#FFDA70` sunny | `#FFD23F` sun | `#FFC93C` honey | `#9A6200` amber |
| Tertiary (extras, posters) | `#B5A0EF` lilac | `#FF6F91` berry | `#8EC5FF` sky | `#2B7BC4` blue |
| Text | `#FFFFFF` | `#FFFFFF` | `#FFF7EC` | `#1E2A33` |
| Text, secondary | `#C8CDE6` | `#B9C7D0` | `#CFC3B5` | `#4F5B64` |
| Outline (mascot, icons) | `#1F2747` | `#12202B` | `#1E1B18` | `#1E2A33` |
| Focus border | `#FFFFFF` | `#FFFFFF` | `#FFFFFF` | `#1E2A33` |

Rules:
- **Text on primary uses "on primary"**, not white: white on coral doesn't reach 4.5:1.
- **Text reaches 4.5:1 and UI parts 3:1** on the background and on surfaces. Text means body text, secondary text,
  "on primary" and the time left (drawn in "time"); UI parts are the focus border and ring, toggles and badges in
  primary, secondary and tertiary.
- **Colours that must be told apart also differ in lightness** (at least 1.5:1 between primary and secondary).
  Mandarina's tangerine and teal were 1.08:1 apart, so its secondary is the lighter aqua. PekeTV keeps the channel
  logo's coral and teal (1.28:1), so in every theme focus and states never rely on hue alone.
- **Light themes use a dark focus border.** A white border disappears on Papel's cream and white, so Papel draws it in
  its text colour.
- **Papel is too bright for a dark room;** it's the daytime option, never the default.

Contrast ratios (WCAG 2), each colour on the background / on surfaces:

| Pair (minimum) | PekeTV | Mandarina | Caramelo | Papel |
|---|---|---|---|---|
| Text (4.5) | 14.59 / 12.25 | 16.57 / 13.13 | 16.13 / 13.54 | 13.65 / 14.64 |
| Text, secondary (4.5) | 9.26 / 7.77 | 9.58 / 7.59 | 9.90 / 8.31 | 6.50 / 6.97 |
| Time, as text (4.5) | 10.78 / 9.05 | 11.48 / 9.09 | 11.16 / 9.36 | 4.75 / 5.10 |
| On primary, on primary (4.5) | 6.71 | 7.07 | 6.18 | 5.09 |
| Primary, focus ring (3) | 6.71 / 5.64 | 7.07 / 5.60 | 6.18 / 5.18 | 4.74 / 5.09 |
| Secondary (3) | 8.59 / 7.21 | 10.88 / 8.62 | 9.46 / 7.93 | 7.27 / 7.80 |
| Tertiary (3) | 6.42 / 5.39 | 6.26 / 4.96 | 9.45 / 7.93 | 4.14 / 4.44 |
| Focus border (3) | 14.59 / 12.25 | 16.57 / 13.13 | 17.14 / 14.38 | 13.65 / 14.64 |
| Primary vs secondary (lightness) | 1.28 | 1.54 | 1.53 | 1.53 |

## Type

Nunito (Google Fonts, OFL), bundled in the app. Weights 700, 800 and 900 only.

| Style | Size (px) | Weight | Use |
|---|---|---|---|
| Display | 56 | 900 | Stop screens ("That's all for today!"), the wordmark |
| Title | 44–48 | 900 | Screen titles ("Who's watching?", "Watch live") |
| Headline | 32–36 | 900 | Dialog titles, kid names on profiles |
| Section | 24 | 900 | Row titles ("Keep watching") |
| Body | 20–22 | 800 | Card titles, list rows, buttons |
| Supporting | 18–19 | 800 | Hints and secondary lines, in "text, secondary" |
| Small | 15–16 | 800 | Badges, episode labels; never smaller |

Spanish runs 20 to 30% longer than English, so titles wrap to two lines rather than shrinking.

## Shape and space

- **Corners:** posters and episode cards 20–24 px, home cards 24, list rows 22, dialogs 36, buttons and chips fully
  rounded (pills), avatars round.
- **Screen padding:** Android TV's overscan-safe area (spec 028), at least 77 px (58 dp) from the left and right
  edges and 37 px (28 dp) from the top and bottom, for whatever must stay on screen on a page: titles, buttons, the
  clock, and focus rings too (`SafeArea.EdgeHorizontal`/`EdgeVertical`). Grown-up pages all take one padding,
  `SafeArea.page`: the edge plus a grown-up border and ring (about 91 by 51 px), so a focused element at the page's
  side keeps its ring inside. Rows that scroll sideways may run to the edge, and cards past it peek there, but a row
  scrolled to its end stops its last card where the card's focused scale-up, border and ring end 5 px inside the edge
  (`FocusRoom.toScreenEnd`); at its start the row keeps its first card lined up with the title, and earlier cards peek
  cut at that line. The player keeps Google's Compose playback area, 64 px (48 dp) from the sides and 36 px (27 dp)
  from the top and bottom, for its clock, title, bar and buttons. Text
  pills are at least their height, taller rather than cut when the TV's text is larger. The time-left bar shows only on
  the player (spec 022), along the top or bottom edge, and its label keeps at least 64 px from the side edges when it
  sits at the left or right; the player's time warning sits below it. The kids home holds the time left in its header,
  and no other page draws the bar, so nothing keeps room for it.
- **Gaps:** 20–24 px between cards in a row, widened where a focused card's scale-up, border and ring need it to clear
  the next card with room to spare (about 25 px between posters and 32 px between wide cards); 26–28 px between rows,
  12–16 px inside lists. Every row and grid of cards leaves the same room at its ends and above its cards, so a
  focused card is never cut and never touches a title, while unfocused cards still line up with the title above them;
  a card's title starts at its left edge, and moves with it as the card grows. Rows as wide as the page or the
  sidebar, such as the sidebar's, a seasons list's and the live guide's, don't scale up, so their ring fits the
  padding. Buttons side by side or stacked keep the same rule: their gap grows beside a wide pill, which grows more
  when focused, so a focused button's ring never touches the next one.
- **Targets:** buttons are at least 52 px tall, main actions 72 px.
- **TalkBack:** every button says what it does, icon-only ones included, in English and Spanish; Play and Pause
  follow the state.

## Focus

The focused element must be obvious from the sofa:
- a **6 px border in the theme's "focus border"** (white in the dark themes, dark `#1E2A33` in Papel), then
- an **8 px ring in the primary colour** (coral in PekeTV), and
- a **6–8% scale-up** for cards and avatars.

Never colour alone. In the grown-up screens the scale-up is dropped and only the border and ring remain. Text fields
take the same border and ring, not an underline. Motion is transform and opacity only, no blur, so cheap TV boxes keep
up; when the TV removes animations, endless motion (the Skip Intro pulse, the screensaver's float) stays still.

## The PekeTV buddy

A rounded TV with a face: a teal frame, a sunny screen, two ear-like teal antennas, a `#1F2747` night outline, rosy
cheeks (`assets/mascot/`). Every mood and the app icon use the same outline colour. It's the app icon, the logo and
the narrator of the stop screens:

| Mood | Where |
|---|---|
| `peke-tv-buddy` | Logo, starting up, grown-up setup header |
| `-waving` | Time's up for today |
| `-sleeping` (lilac frame, moon) | Outside allowed hours |
| `-puzzled` | Something won't play |
| `-searching` (antennas looking for a signal) | Can't reach the server |
| `-cheering` | Episodes in a row reached |

The logo, the app icon and the banners draw the buddy as the **buddy mark** (see Logo), a bolder version for small
sizes. The moods stay as drawn.

## Logo

The buddy mark and the "peke" wordmark, in `assets/logo/`. Text is Nunito Black converted to paths, so the files render
without Nunito installed and convert to vector drawables, which drop `<text>`. Only `peke-wordmark-text.svg` keeps the
wordmark as editable text, with the same letter positions. The set, the banners and the app icon are generated by
`design/tools/` and regenerated with `peke-logo all` (`bin/`, see `design/tools/README.md`), so change the scripts'
constants rather than the SVGs.

**The pieces:**
- **Buddy mark:** the buddy with a 12 outline on its 200-wide body (the moods use 8) and the ears 12 thick. A lighter
  outline blurs to 1 px at 32 px. The icons' 3.5 on 48 would be 18 here, and that shrinks the screen until the face is
  crowded. The teal band between the two outlines stays 16, as in the moods.
- **Wordmark:** "peke" in Nunito Black, one colour per letter: sunny, coral, teal, lilac. Tracked −10/1000 and k–e
  kerned −40/1000 (the k's diagonal leaves a gap), so the gaps look even: e–k, the round-straight pair, is the widest.
  The letters sit on a **night rim**, a 10 stroke under them with 5 showing, so the sunny p and the teal k hold on
  cream and white (on their own they're about 1.2:1 and 1.5:1 on cream). On night the rim merges into the background,
  as the buddy's outline does. On near-black, such as GitHub dark, it shows as a thin navy edge.
- **Horizontal lockup:** the buddy's body, outline included, is 2.25 x-heights tall and centred on the x-height band.
  Then a gap of half an x-height, then the wordmark.
- **Stacked lockup:** the buddy 1.25 times as large, centred over the wordmark, half an x-height above the k.
- **"for Jellyfin":** Nunito Black at 0.36 of the wordmark's x-height, 0.42 x-heights under the p's descender. In the
  horizontal lockup it lines up with the p's left edge and the buddy centres on the whole text block; in the stacked
  lockup it's centred. White on dark, night on light. Jellyfin's rules: Peke is "Peke for Jellyfin", the sub-line is
  only ever text, smaller than "peke" and under it, and it never uses the Jellyfin logo or its purple-to-blue gradient.

**Files** (each viewBox is the ink box rounded out to whole units; a one-colour file has the same box as its colour
file, so either one swaps in):

| File | Use |
|---|---|
| `peke-horizontal.svg` | The logo: the setup header (`logo_peke`), the README banner's base |
| `peke-stacked.svg` | Square-ish spaces: splash, About, a store tile |
| `peke-wordmark.svg` | Where the buddy is already on screen |
| `peke-mark.svg` | Favicons and small square spots; the app icon puts it on coral |
| `peke-for-jellyfin-{horizontal,stacked}-on-dark.svg` | Outside the app, on night or another dark background: the README, the TV banner, the social preview |
| `peke-for-jellyfin-{horizontal,stacked}-on-light.svg` | The same on cream or white |
| `*-mono.svg` | One colour, `currentColor`: tinted icons, embossing, print. The buddy is drawn as outlines without fills |
| `peke-wordmark-text.svg` | Editable source of the wordmark's outlines |

**Clear space:** keep one x-height of "peke" (the height of an e) empty around a lockup or the wordmark. That is 37%
of the horizontal lockup's height and 17% of the stacked one's. Around the mark on its own, a quarter of its width.
Nothing else goes inside it: text, edges or other logos.

**Minimum size** (screen px, height): horizontal 32, horizontal with "for Jellyfin" 48, stacked 64, stacked with "for
Jellyfin" 96, wordmark 24, mark 24. At these sizes the outline is still about 2 px and the sub-line about 11 px. Under
24 px the mark keeps its shape but loses the face, so at 16 px it's a teal TV.

**Don't:** recolour the letters or the buddy (only the mono files take one colour), stretch, rotate, outline again,
add shadows or gradients, put the colour lockups on coral, teal, sunny or lilac (use mono; the app icon's mark on
coral is the one exception), or set "for Jellyfin" larger than it is.

**Where it's used:** the README banner (`docs/assets/banner.svg`, 1280×400): the horizontal "for Jellyfin" lockup
and the tagline on a night card with rounded corners. It's transparent outside the card, so it reads as a card on
GitHub light and dark. The social preview (`docs/assets/social-preview.png`, 1280×640, from the same layout): full
bleed night, with everything inside GitHub's 40 px edge. The Android TV launcher banner (`assets/tv-banner.svg`,
320×180, `ic_banner`): the same lockup, full bleed, since the launcher rounds the corners. The app icon
(`assets/app-icon.svg`, `ic_launcher` and its adaptive layers): the mark on coral, never text.

## Avatars

Six kawaii kids (`assets/avatars/`): Leo, Max and Nico; Lucy, Sara and Mia. They share the buddy's style (big round
head, navy outline, shiny eyes, rosy cheeks) and differ by hair, accessories, skin tone and background colour, so a
child who can't read finds their own. A kid's avatar is a field of their profile in the Jellyfin Kids plugin
(0.0.8.0 and later), picked by a grown-up, so every TV shows the same one.

Each avatar sits on a round background in its own PekeTV colour:

| Avatar | Background |
|---|---|
| Leo | `#FF927E` coral |
| Max | `#FFDA70` sunny |
| Nico | `#65D9CE` teal |
| Lucy | `#B5A0EF` lilac |
| Sara | `#C8CDE6` mist |
| Mia | `#FFFFFF` white |

## Icons

Twenty-two icons on a 48 grid (filter, the sliders on search and grids, and download, on the update page, joined the
first twenty in spec 008), used at 48, 32 and 24 dp and converted to Android vector drawables, in two sets:
- **Two-tone** (`assets/icons/`): filled shapes in the PekeTV colours with a navy `#1F2747` outline. The colours are
  baked in, so this set is **PekeTV only**, and it is **only ever drawn on a light surface**, a chip or a pill: its
  outline is the PekeTV background and disappears on it. No screen has such a surface yet, so the app doesn't use the
  set (`IconSpecTest` fails if code outside `PekeArt.kt` does).
- **Outline** (`assets/icons/outline/`): the same icons as single-colour strokes in `currentColor`, tinted at runtime.
  Every dark screen uses this set. The collapsed sidebar draws icons that aren't selected in "text, secondary", so the
  rail stays quiet.

The other themes use the outline set tinted with their own roles, or a two-tone set recoloured with their values at
build time.

Both sets follow the same rules (`IconSpecTest` checks them on the SVGs):
- **Grid and live area:** a `0 0 48 48` viewBox, and nothing outside 4–44, strokes included. Round shapes may reach
  3.5–44.5 so they look as big as the square ones: play, pause, next episode, settings, time left, favourites, bedtime
  and search. Wide shapes (back, switch kid, subtitles) span the width and leave the extra space above
  and below, so they keep the same weight as the square ones.
- **Stroke:** 3.5 everywhere. 3 only for the small white triangles where 3.5 would clog: in play, next episode and on
  episodes' front card. Bars (pause, next episode), hands and text lines are 3.5 lines, not outlined rects, so they
  stay bars at 24 dp.
- **Caps and joins:** `stroke-linecap="round"` and `stroke-linejoin="round"`, set once on the root `<svg>`.
- **Fills:** every shape has an explicit `fill`: a PekeTV colour or `none` in two-tone, `none` or `currentColor` in
  outline. Two-tone strokes are navy; outline strokes are `currentColor`. Small solid marks (the bedtime star, the
  keyhole) are filled, not stroked, in both sets.
- **Corners:** rect radii from the scale 4 (small parts: the door, the time-left button), 7 (medium: cards, the lock,
  the microphone) and 9 (large: the TV, subtitles, the juice box, the watched badge), never more than half the
  short side.
- **Highlight:** two-tone only, one white circle of radius 2.5 at the upper left of a large round filled object:
  favourites, search, time left and voice. Not on the transport buttons, whose glyph fills the circle, the gear, which
  has its hub, people, or the shapes that aren't round.
- **One composition:** an icon's two sets draw the same picture with the same bounds; the outline set only drops the
  fills and the highlight, and hides lines the two-tone set covers (the back card in episodes, the gear's petals
  behind its body).
- **The circle** is only for the player's transport buttons: play, pause and next episode. Back is a free shape, a
  fat U-turn arrow like the Back key on a remote; watched is a check on a rounded-square badge, a ticked box.
- **Player buttons:** play/pause is a 76 px circle in primary with a 36 px icon (47%), the other transport buttons
  62 px with a 26 px icon (42%), so the big one never reads smaller. The play triangle stays as drawn: its centroid
  already sits just right of the centre.
- **Ink:** in the outline set, icons with inner parts cover 22–28% of the 48 square (21–28% measured, back and
  watched about 25%). A single closed shape that already fills the live area can't reach that with a 3.5 stroke:
  favourites and picks sit at 17–19%, and the open bedtime and search at about 19%.

## Screens

The canvas holds every screen and state the app has today; board names are in brackets.

- **Kid's path:** who's watching, with avatars (1b); home with the sidebar closed and open (2b, 2c); show details (3);
  player with the time warning (4); live TV (5, now the "B revisada" boards P031LiveB2*); voice search, results, favourites, a library, seasons (13–17); next
  episode countdown and the episodes-in-a-row end screen (18, 19); channel not available (20).
- **Stops and the parent gate:** time's up, break, outside allowed hours, can't play (6a–6d); parent gate (7).
- **Grown-ups:** parent menu, add time, a kid's settings, grown-up setup, Peke settings (8–12).
- **First setup:** select server, add server, select user, sign in, Quick Connect, administrator sign-in (21–26).
- **States:** starting up, home loading, can't reach the server, empty states, messages and gate errors (S1–S5).
- **Other:** screensaver, update available, microphone permission (27–29).

## Behaviour

Decided while testing the app:
- **Sidebar:** the kids' home keeps Wholphin's nav drawer. It holds the kid's avatar, Search (if allowed), Home,
  Favourites, Live TV (if the kid has channels) and Grown-ups at the bottom. Libraries never show for kids.
- **Watch live (spec 036, P031LiveB2*):** the home's live card is 320×180 with 24 px corners, like keep watching, and
  shows what is on: the episode's still, or the series' poster in the middle of a dark card, or the channel's logo in a
  navy pill on teal, or Peke's TV on lilac, in that order. Over the still or the poster the channel's logo sits in a
  40 px navy pill at the top left; a channel without a logo has no pill, its name is in the line under the card. Inside
  the bottom edge, 14 px in, a 10 px bar of what has aired, "time" yellow on see-through navy. Under the card: the
  series (20 px, 900, one line with "…") and "PekeTV · 12 min left" (19 px, 800; the channel in "text, secondary", the
  time in "time"). No "LIVE" mark anywhere: the row's title, the bar and the time left say it. Time texts: "12 min
  left", "1 min left", "ending now" in the last minute, "1 h 20 min left" from an hour ("quedan 12 min", "queda 1 min",
  "acaba ya", "quedan 1 h 20 min"); they move once a minute. A channel without a guide shows its logo and its name
  alone, without the bar; every channel of the kid has a card, airing or not. TalkBack reads "PekeTV: Hey Duggee, 12
  minutes left". The Live page has one full-width navy row per channel, 220 px tall, with the ring and no scale: now
  on the left (the still at 320×180 with the pill and the bar), then the series at 32 px on up to two lines, the
  episode ("Ep. 12 · The cake badge", 20 px, "text, secondary") and the channel with the time left; on the right
  "Later · 19:55" (18 px, 900), its picture at 200×113 and its series (19 px).
- **Back:** as in Wholphin, following Google's Android TV guidance (spec 035). On the home with the sidebar closed,
  Back opens it with focus on Home, and a second Back quits Peke: no question, no parent code. On other pages Back
  goes back a page, and an open sidebar closes with it; Back never just closes the sidebar. Left opens the sidebar and
  Right closes it, focus returning where it was on the page. The parent gate opens only on purpose: Grown-ups in the sidebar or on a stop screen. Inner screens go back step by step.
- **Launch:** a set-up TV always opens on the kids' side, from what the TV stores, without waiting for the server.
  With one kid, their home opens (or their stop screen); with several, the kids picker ("Who's watching?") shows this
  TV's kids only, then Grown-ups, which is never focused first. A TV with no kids says so, with only Grown-ups. There
  is no list of servers or users.
- **The picker and a stopped kid:** picking is free, except that while the last kid is stopped (time's up, a break,
  outside allowed hours, or a stop the TV can't read) picking a sibling asks for the parent code first, so a kid can't
  carry on as a sibling. Picking the stopped kid again just shows their stop screen. A kid whose session no longer
  works shows "Needs a grown-up" and goes through the gate and the administrator.
- **Switching kids:** the avatar in the sidebar asks for the parent code, then opens the picker. Once a kid is
  chosen, the grown-up's code stops counting, so the new kid can't open grown-up pages with it.
- **Kids never type a code:** codes are for grown-ups only. A kid picks a picture; the parent code is asked only when
  a grown-up has to decide.
- **After the parent code:** the parent menu, in a fixed order: the kid and their status, Add time (or a line that
  says why not: a break, with "Keep watching now" when the plugin can end it; bedtime; no daily limit; offline),
  Rules, Stats, Switch kid (2+ kids) and Settings, never the user list. From the picker the code opens Settings
  straight away. Settings holds Household (change the parent code), This TV (Kids on this TV, voice search, the timer
  bar and where its time sits, screensaver, clock, language, subtitles), playback, Advanced, About with the license,
  and Reset this TV last. Leaving the menu ends the code's grant.
- **Grown-up pages (8–12):** pages over the whole screen, never dialogs (spec 021). The parent menu is board 8: the
  kid's avatar and name, their time left in a "time" pill, then the menu's items as big cards in its fixed order; Add
  time that can't be used stays in its place as a card that says why and takes no focus. Grown-up pages have no
  mascot, except the buddy in Settings' header without a kid (board 11). Unlike boards 7–9, no pill names the Back
  key: the remote already says how to go back (spec 023). Back always goes up one level: Add time, the menu, the kid.
  Rules, Stats and Settings opened from the menu go back to it, focused on their item (the code first if the grant
  ran out); Back on that menu goes straight to the kid, the menu covering until the page under it has gone (spec 027).
  Without a kid, Settings goes back to the picker. Messages that were toasts ("Parent code changed", a failed
  "Keep watching now", Undo's result) are S5 pills on the page.
- **Settings (12):** two columns: "Settings" and its sections on the left (Household, This TV, Playback, Advanced,
  About, Reset this TV), the focused section's rows on the right, under a line about it. Right or OK enters the rows,
  Left returns; Back from the rows returns to their section, Back from the sections leaves. Rows are board 12's: on
  surface, 22 px corners, a switch 64 by 36 in "secondary" when on. From the picker the same page has board 11's
  header: the buddy, "Set up this TV", what it's for and the Kids plugin's state.
- **Add time:** a stepper (5, 10, 15, 20, 30, 45 min, 1 h, 1 h 30, 2 h; no wrap-around, the arrow at each end
  dimmed) that opens on the last amount given on this TV, with who gets it and "Can watch until 19:15". OK adds,
  Back returns to the menu; then "15 more minutes for Leo · until 19:15" with Undo for 10 seconds, and back to the kid.
  Board 9's layout: one wide tile with ‹ amount ›, the forecast in a box under it.
- **Rules:** "Rules" ("Normas"), only what is changed on the TV, for any kid of this TV (spec 033): Daily time,
  Breaks (when the plugin has the sitting limit), Next episode by itself ("Siguiente episodio solo": Off, 1–10
  episodes, or No limit when the plugin has `unlimitedAutoplay`) and Search, each a full-width stepper row with its
  icon, its name and one sentence that follows the value shown ("Can watch 1 hour each day", "Rests 15 min every 30
  min in a row", "Stops after 3 episodes in a row") and its value ("1 h", "3 in a row", "Yes"); "No limit" is the one
  word for no limit; "Saved" shows by the rule's name. ‹ 1 h ›: Left and
  Right change the value, OK saves, moving away or Back leaves it as it was; Up and Down go between them. Nothing on
  the page is read only: what Jellyfin decides, live TV, picks and the dashboard's address stay off the TV. The header
  names the kid shown ("Lucy's rules", "Normas de Lucy", "They apply on every TV at home") and, with two kids or more,
  holds the kid switch: one avatar chip per kid, the kid watching first shown; Up from the first rule reaches it,
  OK shows that kid's rules, Down returns (variant a; the canvas also has a "Change" button, b). Marking or unmarking
  kids is done in the dashboard only.
- **Stats:** "Stats" ("Estadísticas"), every kid of this TV, read only (spec 033): one card per kid with the avatar,
  the name and a pill (on a break with the minutes left, time's up, or "Watching now"), today's watched, left (or No
  limit) and extra time, then, with the plugin's `stats`, the last 7 days as bars (today in "time", a day over its
  limit in "primary", the rest "secondary", each day's allowance a dashed mark, day letters under) and, with the
  household's advanced stats on, "Most watched this week" (two). A legend by the title; an over-limit day says by how
  much above its bar. Two cards in view, more scroll sideways, one kid gets a wider card; focus walks the cards. A line
  at the end: more detail is on the plugin's dashboard page, or how to turn advanced stats on, or that the week needs a
  newer plugin, or that it couldn't be loaded. With no answer from the server one card says it can't be reached; a kid
  the server didn't answer for shows the last cached figures with an "Offline" pill, and so does every kid when the
  plugin is gone or too old, the menu's notice as the line. Boards: "Zona de adultos" (ZAStats and its states).
- **The parent code:** one name, "parent code" ("código de padres"). OK with no code opens "Forgot the code?", where
  an administrator signs in with a password or Quick Connect.
- **The parent gate (7):** a page over the whole screen, not a dialog (spec 019). The right side draws the keys the
  household's code uses: the D-pad cross with OK for remote arrows, a number pad with OK for number buttons. A code
  is one kind of key, only the four arrows or only digits, so nothing else is drawn (D11). The entry
  is the only thing focused, since the arrows type the code; Back always leaves, and no pill names it (spec 023,
  unlike board 7). Errors stay on the page (S5): a wrong code empties the entry and shows the dots and "Wrong code"
  in primary; too many tries and can't reach the server are pills; each goes at the next key. Changing the parent code
  asks for the current one on the same page, without "Forgot it?".
- **Reset this TV:** the only way out of kids mode. After a confirmation it signs every kid out (as far as the server
  can be reached), erases the server, the kids and this TV's setup, and starts setup again at the server step.
- **Time left:** while a video plays (the player, with its controls or on Next Up) a bar in "time" runs along the
  top or bottom edge with a pill of the minutes left, at the left, in the middle (the default) or at the right, as set
  in This TV. Pausing hides it until the video plays again (the owner's decision, spec 022 D1); "Hidden" removes it,
  and the home's pill with it. Browsing, details, search, grown-up pages and the stop screens show no bar: the home
  keeps its pill, and warnings and stops work everywhere as before.
- **Opening videos:** items in "Continue watching" play straight away, resuming. Everywhere else a kid gets the
  details page first: a series shows its seasons and episodes, a film shows Play.
- **Details pages for kids:** no More button, delete, playlists, remote trailers (they open another app) or people
  rows (cast & crew, guest stars).
- **Relaunch:** on a set-up TV, opening the app, coming back to it or leaving the screensaver always follows the
  launch rule above, never server selection. A link or search from outside Peke opens as the current kid, with their
  rules, or is dropped; it never switches kid.

## Words

Short, warm, and about what happens next. No blame ("You watched all your time", not "Time limit exceeded"), no
technical errors for kids ("Oops, this one won't play"); details such as HTTP statuses and log sending are for
grown-ups only. Every string ships in English and Spanish.

On grown-up pages a rule has a plain name and one sentence that says what its value means for the kid, never how
it works: "Breaks" ("Descansos") rather than "Time in a row, then a break", "Next episode by itself" ("Siguiente
episodio solo") rather than "Autoplay". "No limit" ("Sin límite") is the only word for no limit. The pages are
"Rules" ("Normas") and "Stats" ("Estadísticas") (spec 033).

## Mapping to Compose

| Design | Compose (`androidx.tv.material3`) |
|---|---|
| Theme roles | one `ColorScheme` per theme: background, surface, primary, onPrimary, secondary, tertiary, onBackground, onSurfaceVariant (text, secondary), plus "time" as an extra theme colour |
| Type styles | `Typography`: displayLarge (display), headlineLarge (title), headlineMedium (headline), titleLarge (section), bodyLarge (body), bodyMedium (supporting), labelMedium (small) |
| Corners | `Shapes`: small 16 px, medium 22–24 px, large 36 px; pills via `CircleShape` |
| Focus | the components' focus border and scale (`Border`, `ClickableSurfaceScale`) set once in shared defaults |
| Themes | Wholphin's `ThemeColors`/`AppThemeColors` gain PekeTV, Mandarina, Caramelo and Papel; the Wholphin themes leave the picker, but their `AppThemeColors` proto values stay reserved (never renumbered or reused) and a saved one migrates to PekeTV |
