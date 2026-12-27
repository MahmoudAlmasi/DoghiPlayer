# A message to every television

DoghiPlayer's owner has a page of his own, `https://doghi-message.somitv.workers.dev`, made for a phone. A message written there shows on every television that has the app open.

1. Open the page by its private link. The link carries the key; after the first time the phone remembers it.
2. Write the text and choose how it is seen:
   - **It leaves by itself**: a banner that takes nothing from the remote, gone after 12 to 45 seconds, longer for longer texts.
   - **It stays until OK**: a window for something that has to be read.
3. Choose how long it stays active, and send it.

- An open television shows it within about two minutes, also over a film. One that is off shows it when DoghiPlayer is next opened, while the message is active.
- Each device shows a message once. "Remove" on the page takes it off the screens.
- 400 characters and 8 lines at most, and at most three messages at a time.
- Nothing is reported back: there is no list of who has seen it.
- Whoever has the link can send. If it gets into other hands, give the Worker a new `KEY_HASH`.

## Reports

What people send with "Report a problem" in the app stands on the same page, under the messages, for 30 days at most: `message/reports.js`.

## How it is made

`message/` is a small Cloudflare Worker with one small D1 database (`message/store.sql`). The televisions ask `/now` every two minutes while the app is in front and send nothing about themselves. The same Worker answers for two rows of Home: `/new`, the films that came out last anywhere in the world (`message/new.js`), and `/top`, the ten that earned most this year (`message/top.js`).

The key is not kept anywhere on the server: the secret `KEY_HASH` is its SHA-256 in hex. To make a new one: `openssl rand -base64 24 | tr '+/' '-_'`, then `printf '%s' THE_KEY | sha256sum`. The private link is the page's address, `#` and the key.

What a message has to look like is in `AnnouncementRules` in `core/`, for the app, and `announceFeed.ts`, for the web player.
