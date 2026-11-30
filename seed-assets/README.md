# Seed assets

Images used by the demo seed (`DemoDataSeeder`). Files are matched to records by name; anything
missing gets a generated placeholder and a warning in the seed log. Add or replace files and run
`seed:reset` again.

| Folder | Matched by | Notes |
|---|---|---|
| `locations/` | spot slug, e.g. `arugam-bay.jpg` | Cropped from the UI image sheets |
| `schools/` | `<school-slug>-logo.png`, `<school-slug>-cover.jpg` | Logos are generated initials badges |
| `lessons/` | lesson kind: `beginner-group`, `private-lesson`, `intermediate`, `advanced-coaching`, `kids-session`, `surf-camp`, `training-session` | |
| `equipment/` | `soft-top`, `longboard`, `shortboard`, `wetsuit`, `leash`, `wax`, `fins`, `traction-pad`, `paddle`, `helmet` | paddle/helmet missing → placeholder |
| `instructors/` | `instructor-01.jpg` … | Empty → generated initials avatars |
| `avatars/` | `avatar-01.jpg` … | Empty → generated initials avatars |
| `banners/` | page banners | |
