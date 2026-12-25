# Working on DoghiPlayer

The rules for anyone, person or coding agent, changing this repository. Agents read this file
directly or import it (`CLAUDE.md`), so it is the only copy: edit it here, never in those. Folders
have their own: [core](core/AGENTS.md), [ui](ui/AGENTS.md), [app](app/AGENTS.md),
[webapp](webapp/AGENTS.md). Open the one for the folder you edit.

## What is where

| Folder | What |
| --- | --- |
| `app/` | The Android app: one APK for Android TV, Google TV, Fire TV, phones and tablets |
| `core/` | Everything that is not a screen: Telegram (TDLib), settings, downloads, updates, messages. Its pure half also builds for the browser |
| `ui/` | Compose pieces and screens that are not the television's |
| `webapp/` | The web player, which LG and Samsung televisions run in their browser |
| `message/` | The Cloudflare Worker behind the messages to the televisions and Home's box office row |
| `docs/` | How to build and release, send a message to the televisions, install on each make |

## Rules for building and fixing

- Look first: grep for the row, the component or the rule before writing another.
- TV is a platform: every change needs its path under a remote, and a test of it.
- Everything from outside is untrusted: a name, a caption, a JSON answer. Every parser has a test
  with garbage in it, every background job a handler.
- New words for people go into `core/src/commonMain/resources/i18n/en.json`, keys sorted.

## Release notes are mandatory

The window that offers a new version lists what is in `.github/doghi-release-notes.txt`: one `- ` line
for each change people will notice, in plain words. Write it before starting the release
([docs/release.md](docs/release.md)); `scripts/check-release-notes.py` refuses an empty one.

## Writing

No em dashes or en dashes, anywhere: comments, commit messages, texts in the app. Write the sentence
with a colon, a comma or a full stop instead (`.github/workflows/style.yml` checks).
