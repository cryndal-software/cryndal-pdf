# Cryndal PDF

Scan documents with your camera, read PDFs smoothly, and write, sign, or annotate PDF files directly on your phone.

A lightweight, privacy-friendly PDF app for Android built by **Cryndal Software**.

## Features

- **Scan** — Convert paper documents into crisp PDFs using your camera
- **Read** — Open and view any PDF file on your phone
- **Write** — Create brand new PDF documents from scratch
- **Annotate & Sign** — Add annotations and signatures to PDF files
- **Privacy First** — Works offline, no cloud upload, your documents stay on your device
- **Update Check** — Automatically checks for new versions on app open

## About

**Cryndal Software** — Better software for everyone.

Cryndal PDF is designed to be simple, fast, and privacy-respecting. No account required, no tracking, no unnecessary permissions.

## Screenshots

স Caribbean App Store বা গিঠুব রিলিজ পেইজ থেকে অ্যাপটি ইনস্টল করতে পারেন।

স্ক্রিনশটগুলো `screenshots/` ফোল্ডারে যোগ করুন:

- `screenshots/screenshot-1-home.png` — হোম স্ক্রিন (স্ক্যান, রাইটার, ওপেন PDF)
- `screenshots/screenshot-2-write.png` — রাইট PDF স্ক্রিন
- `screenshots/screenshot-3-about.png` — সেটিংস অ্যান্ড অ্যাবাউট (ব্র্যান্ড ডিটেইলস)

```markdown
![Home Screen](screenshots/screenshot-1-home.png)
![Write PDF](screenshots/screenshot-2-write.png)
![About Screen](screenshots/screenshot-3-about.png)
```

## Download

Get the latest APK from the [Releases](https://github.com/cryndal-software/cryndal-pdf/releases) page.

## Build

This project uses Gradle with the Android Gradle Plugin.

```bash
./gradlew :app:assembleRelease
```

Signing is configured via environment variables:
- `KEYSTORE_PATH` — Path to the release keystore
- `STORE_PASSWORD` — Keystore password
- `KEY_PASSWORD` — Key password
- `KEY_ALIAS` — Key alias (default: `upload`)

## License

MPL-2.0

---

Made with ❤️ by Cryndal Software
