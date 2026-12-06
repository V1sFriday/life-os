# LIFE OS working agreement

- For each update or patch, implement and test locally, then show actual preview screenshots and a clear change list to the user.
- Wait for explicit approval of that preview before building a distribution update APK, updating the public website or stable.json, or uploading a release. Earlier deployment permission does not authorize subsequent versions.
- Local debug preview APKs are allowed for review; use a separate package so they can coexist with the user's installed app and data.
- Preserve the approved Chinese serif typography and quiet translucent surfaces. The user is exploring blue-gray, warm sand and lavender bases. Filled buttons have no outline of any color, including white; same-surface unselected controls use a fine outline. Selected controls no longer use pale green.
- Never overwrite existing categories with new defaults. Preserve stored records, backups and schema compatibility.
- Signing keys and signing.properties stay private and must never be included in public artifacts.
- Current design priority is the clickable button face: restrained fixed micrograin, broad soft sheen, diffuse lower shading, and light press feedback. Keep text sharp and avoid adding grain to the entire page.
- Keep one canonical rounded-square LIFE OS logo: native launch, app branding and website derive from ic_life.xml. Do not introduce a circular logo base. Ordinary cold entry auto-advances after about 650 ms; background return, restored activities, notification destinations and unfinished timers skip the custom presentation.

- The Android Studio project lives at the repository root; website/ holds the download-site source and docs/ holds project documentation. APKs, local build outputs and raw test backups do not belong in Git.
- Activity and quadrant information cards use a pale translucent white/color/white wash with soft white edge highlights, as in the approved sleep-card reference. Preserve category color strength without turning the cards into uniform filled blocks. This card treatment does not apply to button outlines.
