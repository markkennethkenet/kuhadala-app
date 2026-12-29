# Design system

The Android app follows the conventions people already know from delivery apps (a branded header with the delivery address and search, big store cards, an add button on each dish, a floating cart bar, a live order strip, a step-by-step tracker) while keeping its own look.

The code lives in `android/app/src/main/java/ph/kuhadala/app/ui/theme/` (tokens) and `ui/components/` (shared pieces).

## Color

| Token | Hex | Used for |
|---|---|---|
| Dahon (leaf green) | `#0A6B47` | The brand: home header, primary buttons, cart bar, selected navigation |
| Mangga (mango) | `#FFB627` | Things that need a second look: the live order strip, unread badges, the current tracker step. Text on it is always ink. |
| Canvas | `#F2F4F2` | Screen background behind cards |
| Paper | `#FFFFFF` | Cards, sheets, the store menu |
| Ink / Ink muted | `#17201B` / `#5B6660` | Text |
| Sili (chili) | `#C0312B` | Errors and declined orders |

Order and payment states each have a tint and a text color (`StatusPalette`), used for status pills and the bar on dashboard tiles.

## Type

One variable family, **Roboto Flex** (SIL Open Font License 1.1, bundled as `res/font/roboto_flex.ttf`, with the license embedded in the font file).

- **Display cut** (weight 800–900, large optical size): screen titles, store names, the order status, totals. This heavy setting is the app's main visual signature.
- **Text cut** (weight 400–700, text optical sizes): everything else.
- Money uses tabular figures so amounts line up.

Sentence case everywhere; no all-caps labels.

## Shape and spacing

Radius follows hierarchy: 8–12 dp for chips and thumbnails, 16 dp for fields and dish photos, 22 dp for cards, 28 dp for sheets. Buttons, search, steppers and tabs are full pills. Cards have no border or shadow; only floating things (cart bar, add buttons, pinned store bar) cast one. Spacing uses the `Spacing` scale (4, 8, 12, 16, 24, 32 dp).

## Images without photos

Stores and dishes without a photo get **name art** (`NameArt`): the first word of a store, or the first letter of a dish, set in the display cut and cropped by the tile's edge, on one of six tone-on-tone pairs (leaf, mango, chili, ube, calamansi, sea). The pair is chosen from the name, so a store always gets the same colors. A real photo replaces it as soon as one is uploaded.

## Key screens

- **Home** (`customer/BrowseScreens.kt`): curved green hero header with the delivery address, pill search bar, and welcome banner; a quick-filter category icon strip; a mango strip for each order still in progress; a horizontal "Popular stores" carousel; soft-tinted featured store dish shelves with horizontal product cards; and the full open/closed store list below.
- **Navigation** (`navigation/RoleShell.kt`): floating pill bottom navigation bar with active capsule highlight and cart count badge.
- **Store menu**: full-width cover under the status bar, store facts as chips (open now, delivery fee, cash on delivery), category tabs that pin under a compact title bar and follow scrolling, dish rows with an add button that turns into a stepper, and a floating cart bar.
- **Order status** (`components/OrderViews.kt`): status icon and headline, one sentence on what is happening (customers only, for example "Rey is bringing your order. Have ₱235.00 in cash ready."), and a six-step progress bar with the next step named.

## Rules worth keeping

- Show only real data. There are no ratings or delivery-time estimates because the system does not have them.
- Successful adds to the cart show no message: the stepper and the cart bar change, and the cart bar is announced to screen readers.
- Screens that draw under the status bar use `KScreen(header = …)`, which leaves the top inset to the screen; the green home header switches the status bar icons to light with `LightStatusBarIcons()`.
