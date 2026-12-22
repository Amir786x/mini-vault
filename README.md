# mini-vault

[![Tests](https://github.com/Amir786x/mini-vault/actions/workflows/tests.yml/badge.svg)](https://github.com/Amir786x/mini-vault/actions/workflows/tests.yml)

A password manager written in Java, with its own window and an encrypted file. It makes two-factor codes, finds weak, reused and leaked passwords, and imports logins from your browser.

This is a project for learning how password managers work. For real passwords, use an established one such as KeePassXC, which has been checked by security experts.

![The vault unlocked, showing a two-factor code and which passwords need attention](docs/vault.png)

## What it does

- **Saves logins** with notes, and searches them
- **Makes two-factor codes**, the 6-digit ones that change every 30 seconds
- **Checks password health:** weak, reused, or over 3 years old
- **Checks for leaked passwords** using Have I Been Pwned, without sending the passwords
- **Imports** from Chrome, Edge, Firefox and other password managers
- **Keeps backups** for the last 7 days you used it
- **Clears the clipboard** after 20 seconds and **locks itself** after 3 minutes without use

## Run it

Open the folder in IntelliJ IDEA, let it load the Maven project, then run `Main`. You need Java 17 or newer.

The vault is saved as `mini-vault/my.vault` in your home folder.

## How your passwords are protected

| Step | Why |
|---|---|
| Argon2id, using 64 MB of memory and 3 passes | Makes every guess at the master password slow and expensive, even with graphics cards |
| A random salt | The same master password gives a different key in every vault |
| AES-256-GCM | Hides the data and detects any change to the file |
| A new nonce for every save | Reusing one with GCM would break the encryption |

The master password is never saved. AES comes with Java, and Argon2 comes from the Bouncy Castle library. I did not write any encryption myself, because that is how mistakes get made.

**Vaults from version 1** used PBKDF2. They open as normal and are moved to Argon2 the first time you unlock them.

## How the leak check stays private

1. The password is turned into a SHA-1 fingerprint on your computer.
2. Only the first 5 of its 40 characters are sent.
3. Have I Been Pwned replies with every leaked fingerprint that starts the same way.
4. The comparison happens on your computer, so the website cannot tell which password you checked.

It only runs when you ask it to. Nothing else in the app uses the internet.

## How the code is organised

| Class | Job |
|---|---|
| `VaultCrypto` | Encryption and decryption |
| `Vault`, `Entry` | The logins, and saving them safely |
| `Totp` | Two-factor codes |
| `HealthCheck`, `LeakChecker` | Finding passwords to change |
| `CsvImport`, `Backups`, `PasswordGenerator` | Importing, backups and new passwords |
| `VaultWindow`, `LockPanel`, `VaultPanel`, `EntryDialog`, `PasswordDialog` | The screens |
| `SafeClipboard` | Copying, then clearing |

## Tests

Run the 23 tests in IntelliJ, or use `mvn test`. They check:

- Argon2 and the two-factor codes against published reference answers
- that changing single bytes of the file is detected
- that a leak check never sends more than 5 characters
- that two open windows cannot overwrite each other

## Limits

- A forgotten master password cannot be recovered.
- It cannot protect you if your computer already has malware on it.
- Keeping two-factor codes next to passwords is handy, but a separate phone app is safer.
- The strength check is an estimate. It is too generous to phrases made of ordinary words.
- Java may leave copies of passwords in memory until it closes.
- Windows clipboard history (Windows + V), if turned on, may keep a copied password after it is cleared.
