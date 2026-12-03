# Hugeicons (Duotone Rounded)

The duotone icons in `android/app/.../core/designsystem/DuoIcons.kt` and in the web demo use path data from
**Hugeicons**, style *Duotone Rounded*, by Hugeicons (https://hugeicons.com).

- Source: the Figma community file "Hugeicons Pro Telegram (ui8 free)", copied by the VocaMoney team into the
  VocaMoney Figma file, page "06 . Icon".
- Changes: colours only. The dark outline (#141B34) follows the app's content colour, and the grey fill (#D4D7E0)
  and white highlights became the brand neon green (#2BEA7A) at 32% and 60% opacity. Circles and ellipses were
  rewritten as equivalent paths.

## Licence status: to confirm before release

The Duotone style belongs to Hugeicons Pro. The free MIT set from Hugeicons only covers the Stroke Rounded style.
Before shipping to the store, confirm that the licence of the ui8 file (or a Hugeicons Pro licence held by the
team) covers use inside a commercial app. If it does not, swap the path data in `DuoGlyph` for the MIT Stroke
Rounded icons or buy a Pro licence. The call sites do not need to change.
