# Release a version

1. Write what people will notice into [.github/doghi-release-notes.txt](../.github/doghi-release-notes.txt), one line each, beginning with `- `. The app shows these lines when it offers the version.
2. GitHub, Actions, **Build DoghiPlayer APK**, Run workflow, switch **release** on.

The version number counts up by itself. Every installed DoghiPlayer finds it within a day, or at once under Settings, Check for updates.

## What a release holds

| File | For |
| --- | --- |
| `DoghiPlayer.apk` | everybody: all processors. Its address never changes |
| `DoghiPlayer-armeabi-v7a.apk`, `DoghiPlayer-arm64-v8a.apk` | the app's own updates, a smaller download for one kind of processor |
| `latest.json` | what installed apps ask for (`scripts/release-feed.py`) |

## Secrets (Settings, Secrets and variables, Actions)

| Name | What | Without it |
| --- | --- | --- |
| `TG_API_ID`, `TG_API_HASH` | the app's numbers from my.telegram.org | nobody can sign in |
| `DOGHI_KEY` | the signing key: its password, a colon, the keystore in base64 (alias `doghi`) | the release stays a draft and no app is offered it |
| `CLOUDFLARE_API_TOKEN` | publishes the page for LG and Samsung (template "Edit Cloudflare Workers") | those televisions keep the version they have |

Keep a copy of the key somewhere safe. Android installs an update only when it is signed with the same key: if it is lost, everybody has to uninstall and start again.

## Try it first

The same workflow with **smoke** on opens the app on an emulated television, walks through it with a remote and keeps the pictures. **Android check** runs the unit tests, **Web player** the page's own tests in Chromium and WebKit.
