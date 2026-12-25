<p align="center"><img src="webapp/public/icon-512.png" width="120" alt="DoghiPlayer"></p>

# DoghiPlayer

A video player for Telegram, made for the television. It plays the videos of your own Telegram channels and chats while they are still downloading, with a remote control in mind first.

By [Mahmoud Almasi](https://mahmoudalmasi.github.io/), Android developer in Frankfurt.

## Install it

| Your television | How |
| --- | --- |
| Sony, TCL, Philips, Xiaomi, Hisense and every other one with Android TV or Google TV, Fire TV, any Android box | [DoghiPlayer.apk](https://github.com/MahmoudAlmasi/DoghiPlayer/releases/latest/download/DoghiPlayer.apk) |
| Android phones and tablets | the same file |
| LG from 2020, Samsung from 2020 | coming soon: it will open in the television's own browser, with nothing to install |

Step by step, for each make: [docs/install.md](docs/install.md).

## What it does

- **Home made for the remote.** A catalog with covers, seasons and scores, and Continue watching, where every button answers at once.
- **Persian first.** Spoken commands in Persian, right to left throughout, and Persian subtitles read aloud on the device.
- **Subtitles.** From the chat, from a file and from subtitle services, two at a time if you like.
- **Updates itself.** A new version is offered inside the app and installs over the old one.
- **Messages.** DoghiPlayer can say something to everybody who is watching: [docs/messages.md](docs/messages.md).
- **No account of its own.** You sign in to Telegram with a code or a QR. There are no ads by DoghiPlayer and no tracking: [PRIVACY.md](PRIVACY.md).

DoghiPlayer hosts no videos and gives no access to any: it shows what your own Telegram account can already see. What you play is your responsibility ([lawful use](PRIVACY.md#lawful-use)).

## Build it

The app is built by [this workflow](.github/workflows/build-doghi-apk.yml); how a version is released is in [docs/release.md](docs/release.md). To build it yourself, put your own `TG_API_ID` and `TG_API_HASH` from [my.telegram.org](https://my.telegram.org) into `local.properties` and run `./gradlew :app:assembleRelease`. [AGENTS.md](AGENTS.md) says what is where.

## License

Free software under the [GNU General Public License](LICENSE), version 3 or later, with an [additional permission for OpenSSL](LICENSE-OPENSSL-EXCEPTION.md). Copyright and origin: [NOTICE.md](NOTICE.md), [COPYRIGHT](COPYRIGHT), [third party notices](THIRD_PARTY_NOTICES.md).

DoghiPlayer is unofficial and is not affiliated with Telegram.
