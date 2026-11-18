---
version: alpha
name: buy-01-market
description: |
  The design system of "Market", the buy-01 storefront. A light, airy catalogue (off-white canvas, white cards)
  with one saturated cobalt-violet brand colour, pill-shaped buttons and tight display headlines. Inspired by
  fintech marketing sites (high contrast, generous whitespace, one brand stamp), adapted to a marketplace:
  product cards, seller forms and a dark band reserved for focused moments (hero, sign-in and sign-up).
  Motion is short, calm and purposeful: things rise into place, respond to touch and never block the user.

colors:
  primary: "#494fdf"
  primary-bright: "#5b61f4"
  primary-deep: "#3a40c4"
  primary-soft: "#eeeffd"
  on-primary: "#ffffff"
  ink: "#191c1f"
  body: "#1f2226"
  charcoal: "#3a3d40"
  mute: "#505a63"
  stone: "#8d969e"
  faint: "#c9c9cd"
  on-dark: "#ffffff"
  on-dark-mute: "rgba(255,255,255,0.72)"
  canvas: "#f7f8fc"
  canvas-dark: "#0b0c10"
  surface-card: "#ffffff"
  surface-soft: "#f2f3f7"
  surface-elevated-dark: "#16181d"
  hairline: "#e4e7ec"
  hairline-dark: "rgba(255,255,255,0.12)"
  success: "#166534"
  success-soft: "#f0fdf4"
  warning: "#b45309"
  danger: "#d92d3a"
  danger-soft: "#fef2f2"
  link: "#376cd5"

typography:
  display-xl:
    fontFamily: Inter Tight
    fontSize: clamp(44px, 6vw, 72px)
    fontWeight: 600
    lineHeight: 1.0
    letterSpacing: -0.03em
  display-lg:
    fontFamily: Inter Tight
    fontSize: clamp(32px, 4vw, 48px)
    fontWeight: 600
    lineHeight: 1.1
    letterSpacing: -0.02em
  heading-lg:
    fontFamily: Inter Tight
    fontSize: 28px
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: -0.01em
  heading-md:
    fontFamily: Inter Tight
    fontSize: 20px
    fontWeight: 600
    lineHeight: 1.35
  body-lg:
    fontFamily: Inter
    fontSize: 18px
    fontWeight: 400
    lineHeight: 1.56
  body-md:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: 400
    lineHeight: 1.5
  body-sm:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: 400
    lineHeight: 1.43
  label:
    fontFamily: Inter
    fontSize: 15px
    fontWeight: 600
    lineHeight: 1.4
    letterSpacing: 0.01em
  caption:
    fontFamily: Inter
    fontSize: 13px
    fontWeight: 500
    lineHeight: 1.4
  eyebrow:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: 700
    lineHeight: 1.3
    letterSpacing: 0.08em

rounded:
  sm: 8px
  md: 12px
  lg: 18px
  xl: 28px
  full: 9999px

spacing:
  xxs: 4px
  xs: 8px
  sm: 12px
  md: 16px
  lg: 24px
  xl: 32px
  xxl: 48px
  section: 80px

components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.label}"
    rounded: "{rounded.full}"
    padding: 12px 24px
    height: 48px
  button-dark:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.on-dark}"
    typography: "{typography.label}"
    rounded: "{rounded.full}"
    padding: 12px 24px
    height: 48px
  button-on-dark:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.ink}"
    typography: "{typography.label}"
    rounded: "{rounded.full}"
    padding: 12px 24px
    height: 48px
  button-soft:
    backgroundColor: "{colors.surface-soft}"
    textColor: "{colors.ink}"
    typography: "{typography.label}"
    rounded: "{rounded.full}"
    padding: 12px 24px
    height: 48px
  text-input:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.ink}"
    typography: "{typography.body-md}"
    rounded: "{rounded.md}"
    height: 56px
  role-toggle:
    backgroundColor: "{colors.surface-soft}"
    textColor: "{colors.ink}"
    typography: "{typography.label}"
    rounded: "{rounded.md}"
    padding: 16px
  auth-panel:
    backgroundColor: "{colors.canvas-dark}"
    textColor: "{colors.on-dark}"
    typography: "{typography.display-lg}"
    rounded: "{rounded.xl}"
    padding: 48px
  auth-card:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.ink}"
    typography: "{typography.body-md}"
    rounded: "{rounded.xl}"
    padding: 40px
  product-card:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.ink}"
    typography: "{typography.body-md}"
    rounded: "{rounded.lg}"
    padding: 0
  badge-stock:
    backgroundColor: "{colors.success-soft}"
    textColor: "{colors.success}"
    typography: "{typography.caption}"
    rounded: "{rounded.full}"
    padding: 4px 10px
  badge-eyebrow:
    backgroundColor: "{colors.primary-soft}"
    textColor: "{colors.primary}"
    typography: "{typography.eyebrow}"
    rounded: "{rounded.full}"
    padding: 6px 12px
  nav-bar:
    backgroundColor: "rgba(255,255,255,0.88)"
    textColor: "{colors.ink}"
    typography: "{typography.label}"
    height: 72px
  snackbar:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.on-dark}"
    typography: "{typography.body-sm}"
    rounded: "{rounded.md}"
---

## Overview

Market is a catalogue first: people come to **browse products**, and sellers come to **manage them**. The canvas is
a light off-white (`{colors.canvas}`) with white cards (`{colors.surface-card}`), so product images carry the
colour. The brand is a single **cobalt violet** (`{colors.primary}`), used for the main action on a screen, the
active state and the brand mark — never as a background for long text.

A **dark band** (`{colors.canvas-dark}`) is reserved for focused moments: the sign-in and sign-up side panel, and
later hero or empty-state highlights. Light and dark meet in clear blocks, not gradients across the page.

**Key characteristics**

- One brand colour (`{colors.primary}`); everything else is ink, greys and white.
- Display headlines in **Inter Tight 600**, tight line-height and negative tracking; body in **Inter 400**.
- Every button is a **pill** (`{rounded.full}`), 48px tall. Cards use `{rounded.lg}`, inputs `{rounded.md}`.
- Depth is quiet: hairlines (`{colors.hairline}`) and soft shadows on cards; a stronger shadow only while hovered.
- Motion is part of the system (see [Motion](#motion)): short, eased, and switched off for reduced-motion users.
- Angular Material provides the form fields, toggles and snackbar; its theme uses the same violet.

## Colors

### Brand

| Token | Value | Use |
|---|---|---|
| `{colors.primary}` | `#494fdf` | Main button, active nav link, focus ring, brand dot |
| `{colors.primary-bright}` | `#5b61f4` | Hover of primary surfaces, gradients in the brand dot |
| `{colors.primary-deep}` | `#3a40c4` | Pressed state |
| `{colors.primary-soft}` | `#eeeffd` | Eyebrow badges, selected role tile, subtle highlights |
| `{colors.on-primary}` | `#ffffff` | Text on `{colors.primary}` |

### Surfaces

| Token | Value | Use |
|---|---|---|
| `{colors.canvas}` | `#f7f8fc` | Page background |
| `{colors.surface-card}` | `#ffffff` | Cards, forms, nav bar (88% with blur) |
| `{colors.surface-soft}` | `#f2f3f7` | Soft buttons, unselected role tiles, nav hover |
| `{colors.canvas-dark}` | `#0b0c10` | Auth side panel, dark highlights |
| `{colors.surface-elevated-dark}` | `#16181d` | Cards inside the dark band |
| `{colors.hairline}` | `#e4e7ec` | 1px borders and dividers on light |
| `{colors.hairline-dark}` | `rgba(255,255,255,0.12)` | Dividers on dark |

### Text

| Token | Value | Use |
|---|---|---|
| `{colors.ink}` | `#191c1f` | Headlines, primary text |
| `{colors.body}` | `#1f2226` | Long text |
| `{colors.mute}` | `#505a63` | Supporting text, descriptions |
| `{colors.stone}` | `#8d969e` | Metadata, placeholders |
| `{colors.faint}` | `#c9c9cd` | Disabled text |
| `{colors.on-dark}` / `{colors.on-dark-mute}` | white / 72% white | Text on the dark band |

### Semantic

| Token | Value | Use |
|---|---|---|
| `{colors.success}` / `{colors.success-soft}` | `#166534` / `#f0fdf4` | "In stock", success messages |
| `{colors.warning}` | `#b45309` | Low stock, pending states |
| `{colors.danger}` / `{colors.danger-soft}` | `#d92d3a` / `#fef2f2` | Errors, "Out of stock", destructive actions |
| `{colors.link}` | `#376cd5` | Inline links in text |

## Typography

- **Inter Tight** (display and headings, weight 600) and **Inter** (everything else, 400 / 500 / 600 / 700). Both
  are free (Google Fonts, SIL Open Font License) and loaded in `frontend/src/index.html`.
- Display sizes use `clamp()`, so one token works from phone to desktop.

| Token | Size | Weight | Line height | Tracking | Use |
|---|---|---|---|---|---|
| `{typography.display-xl}` | 44–72px | 600 | 1.0 | -0.03em | Home hero, one per page |
| `{typography.display-lg}` | 32–48px | 600 | 1.1 | -0.02em | Page titles, auth panel headline |
| `{typography.heading-lg}` | 28px | 600 | 1.2 | -0.01em | Form titles, section titles |
| `{typography.heading-md}` | 20px | 600 | 1.35 | 0 | Card titles |
| `{typography.body-lg}` | 18px | 400 | 1.56 | 0 | Intro paragraphs |
| `{typography.body-md}` | 16px | 400 | 1.5 | 0 | Default text, inputs |
| `{typography.body-sm}` | 14px | 400 | 1.43 | 0 | Helper text, snackbar |
| `{typography.label}` | 15px | 600 | 1.4 | 0.01em | Buttons, nav, form labels |
| `{typography.caption}` | 13px | 500 | 1.4 | 0 | Badges, metadata |
| `{typography.eyebrow}` | 12px | 700 | 1.3 | 0.08em, uppercase | Small label above a title |

**Rules:** headlines tighten as they grow; body text never goes below 14px; one display-xl per page.

## Layout

- **Container:** `min(100% - 2rem, 1200px)`, centred. Auth pages: `min(100% - 2rem, 1040px)`.
- **Spacing scale:** 4 · 8 · 12 · 16 · 24 · 32 · 48 · 80px (`{spacing.xxs}` … `{spacing.section}`).
- **Product grid:** `repeat(auto-fill, minmax(260px, 1fr))`, gap `{spacing.lg}`.
- **Auth layout:** two columns at ≥ 900px (dark panel left, form card right), one column below (panel hidden on
  small phones, the form comes first).
- Whitespace is generous: sections breathe at 48–80px; cards keep 24–40px inside.

## Elevation & Depth

| Level | Treatment | Use |
|---|---|---|
| 0 | No border, no shadow | Page canvas, dark band |
| 1 | `1px {colors.hairline}` + `0 2px 8px rgb(16 24 40 / 8%)` | Cards, form card at rest |
| 2 | `0 12px 32px rgb(16 24 40 / 12%)` | Hovered card, open menus |
| Focus | `0 0 0 3px rgb(73 79 223 / 35%)` ring | Every focusable element (keyboard) |

Shadows are soft and neutral (never coloured, except the brand button's own glow).

## Shapes

| Token | Value | Use |
|---|---|---|
| `{rounded.sm}` | 8px | Small chips, image thumbnails |
| `{rounded.md}` | 12px | Inputs, role tiles, snackbar |
| `{rounded.lg}` | 18px | Product cards, state cards |
| `{rounded.xl}` | 28px | Auth panel and auth card |
| `{rounded.full}` | 9999px | Buttons, badges, pills |

## Components

### Buttons

- **`button-primary`** — violet pill, white label. One per view: "Sign in", "Create account", "Save product".
- **`button-dark`** — ink pill. Secondary strong action on light surfaces.
- **`button-on-dark`** — white pill with ink label, the loudest action inside the dark band.
- **`button-soft`** — `{colors.surface-soft}` pill. Tertiary actions ("Cancel", "Try again").
- All buttons: 48px tall, `{typography.label}`, disabled = 50% opacity and no hover motion. While a request runs,
  the label stays and a small spinner appears; the button is disabled to prevent double submits.

### Forms (Angular Material)

- **`text-input`** — `mat-form-field` with `appearance="outline"`, 56px tall, `{rounded.md}`.
- Labels always visible (floating label); placeholder only for examples.
- **Inline errors** under the field in `{colors.danger}`, shown after the field is touched or on submit:
  "Email is required", "Enter a valid email", "At least 6 characters".
- **Server errors** (wrong password, email already used, too many attempts) appear in a form-level alert above the
  submit button, `{colors.danger-soft}` background, and are announced to screen readers (`role="alert"`).
- **`role-toggle`** — the sign-up role choice: two large tiles (Client / Seller) with an icon, a title and one line
  of explanation; the selected tile gets a `{colors.primary}` border and `{colors.primary-soft}` background.
- Password fields have a show/hide icon button.

### Auth pages (sign-in, sign-up)

- **`auth-panel`** — dark band (`{colors.canvas-dark}`), `{rounded.xl}`: eyebrow, a `{typography.display-lg}`
  headline, one sentence, and 2–3 short benefit lines. A soft violet glow sits behind the text.
- **`auth-card`** — white card, `{rounded.xl}`, `{spacing.xl}`–40px padding: title (`{typography.heading-lg}`),
  one line of help, the form, then a link to the other page ("New here? Create an account").

### Product card

- **`product-card`** — white, `{rounded.lg}`, level-1 elevation; image area on top (cover image or the product's
  initial on a violet gradient), name + price, description clamped to 2 lines, stock line.
- **`badge-stock`** — "In stock" (`{colors.success}`) or "Out of stock" (`{colors.danger}`), top-right of the image.

### Navigation

- **`nav-bar`** — sticky, 72px (64px on phones), white at 88% with `backdrop-filter: blur(16px)`, hairline bottom.
- Left: brand dot + "Market". Right: links; the active link is `{colors.primary}`; "Sign up" is a small
  `button-primary`.

### Feedback

- **`snackbar`** — Angular Material snackbar, ink background, white text, bottom centre, 4 s. Used for success
  ("Account created") and for errors not tied to one field (upload failed, forbidden action).
- **Skeletons** — grey blocks with a moving shimmer while lists load; same size as the real content.

## Motion

Motion explains what changed and where the user is. It is **short** (under 400 ms), **eased** (never linear),
and **never blocks** input. Everything below is defined once as CSS custom properties in
`frontend/src/styles.scss`.

### Tokens

| Token | Value | Use |
|---|---|---|
| `--motion-fast` | 120ms | Colour and opacity changes, press feedback |
| `--motion-base` | 200ms | Hover lifts, focus rings, small reveals |
| `--motion-slow` | 320ms | Page content entering, panels |
| `--motion-page` | 420ms | Route change (view transition) |
| `--motion-stagger` | 50ms | Delay between items of a list |
| `--ease-standard` | `cubic-bezier(0.2, 0, 0, 1)` | Most transitions |
| `--ease-out` | `cubic-bezier(0.05, 0.7, 0.1, 1)` | Things entering the screen (decelerate) |
| `--ease-in` | `cubic-bezier(0.3, 0, 0.8, 0.15)` | Things leaving the screen (accelerate) |
| `--ease-spring` | `cubic-bezier(0.34, 1.56, 0.64, 1)` | Small playful overshoot (selected tile, brand dot) |

### Patterns

| Pattern | What moves | How |
|---|---|---|
| **Route change** | The whole page | Angular router view transitions (`withViewTransitions()`): old page fades out, new page fades in and rises 8px, `--motion-page` |
| **Page enter** | Main blocks of a page | Fade in + rise 16px, `--motion-slow`, `--ease-out`; second block 80ms later |
| **List stagger** | Product cards | Each card fades and rises in, delayed by `--motion-stagger` × index (capped at 8 items) |
| **Card hover** | Product card | Lift 4px, shadow level 1 → 2, image scales to 1.04, `--motion-base` |
| **Button hover / press** | Buttons, nav links | Hover: lift 1px + brighter colour; press: scale 0.98, `--motion-fast` |
| **Focus** | Any focusable element | Focus ring fades in, `--motion-base` |
| **Form error** | Form-level alert | Expands from 0 height and fades in, `--motion-base`; the form card nudges 6px left-right once (`--motion-slow`) on a failed submit |
| **Role tile select** | Sign-up role tile | Border and background crossfade; the check icon pops in with `--ease-spring` |
| **Auth panel** | Dark panel glow | A slow 12 s drift of the violet glow (ambient, very low contrast) |
| **Loading** | Skeletons, submit spinner | Shimmer 1.4 s loop; spinner fades in after 150 ms so fast requests don't flash |
| **Snackbar** | Notification | Material default: slides up and fades in |

### Rules

- Animate only `transform` and `opacity` (plus colours); never `width`, `height` or `top`, which cause jank.
- One entrance per element: content animates when it appears, not again on every re-render.
- Hover effects only on devices that hover (`@media (hover: hover)`).
- **Reduced motion:** under `@media (prefers-reduced-motion: reduce)` all durations drop to ~0, entrances, stagger,
  shake and ambient drift are disabled, and route changes are instant. The page must be fully usable without motion.

## Responsive behaviour

| Name | Width | Changes |
|---|---|---|
| Desktop | ≥ 1024px | Product grid 3–4 up; auth layout 2 columns |
| Tablet | 768–1023px | Product grid 2–3 up; auth layout 2 columns from 900px |
| Phone | < 768px | Product grid 1–2 up; nav 64px with compact links; auth panel hidden below 600px |

- Touch targets are at least 44px (buttons 48px, inputs 56px).
- Display type scales with `clamp()`; no separate mobile tokens.

## Do's and Don'ts

**Do**

- Use `{colors.primary}` for the single most important action on a screen.
- Keep buttons as 48px pills, inputs as 56px Material outline fields.
- Show validation inline, next to the field, in plain words.
- Keep motion under 400 ms and respect `prefers-reduced-motion`.
- Use the product's own image as the strongest colour on a card.

**Don't**

- Don't use a second brand colour or coloured shadows on cards.
- Don't animate layout properties or loop animations on content (only the ambient glow and loaders loop).
- Don't hide errors in a snackbar when they belong to a field.
- Don't put long text on `{colors.primary}`.

## Iteration guide

1. New pages start from the tokens in `frontend/src/styles.scss` (colours, radii, motion) and Material components.
2. Reference tokens by name in reviews (`{colors.primary}`, `{component.auth-card}`, `--motion-base`).
3. Add new component variants as separate entries (`-hover`, `-disabled`), not as prose.
4. When adding motion, pick a pattern from the table above before inventing a new one.

## Known gaps

- Seller dashboard, product form, image manager and avatar upload are not designed in detail yet; they follow the
  form and card rules above.
- Dark mode is not planned; the dark band is a surface, not a theme.
