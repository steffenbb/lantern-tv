# Lantern branding

This fork ships as **Lantern** with its own name and artwork. The upstream
Silo name and logo are trademarks (see `TRADEMARK.md`); truthful references to
the server ("Silo server", "sign in to your Silo server") stay.

- `brand.py` generates the app icon (adaptive layers, monochrome layer, legacy
  PNGs), `silo_wordmark.xml`, `silo_mark.xml`, the TV banner, the notification
  icon, `silo_project_icon.png` and the two startup splash videos. File names
  are unchanged so upstream code keeps working.
  Run: `python3 -m venv /tmp/venv && /tmp/venv/bin/pip install fonttools pillow numpy`
  then `/tmp/venv/bin/python scripts/branding/brand.py . /tmp/brand-previews`
  (needs `ffmpeg` with libx264; add `--no-video` to skip the splash).
- `brand_strings.py` writes `branding/res/values*/strings_lantern.xml`: the
  strings where "Silo" names this app, renamed "Lantern", in every locale.
  Both app modules add `branding/res`, and app resources override
  android-shared's catalog, so the generated upstream catalog stays untouched.
  Re-run after each upstream merge; `--check` fails if the overrides are stale.
