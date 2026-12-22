# mini-vault

[![Tests](https://github.com/Amir786x/mini-vault/actions/workflows/tests.yml/badge.svg)](https://github.com/Amir786x/mini-vault/actions/workflows/tests.yml)

A small password vault written in Java, with its own window and an encrypted file.

This is a project for learning how password managers work. For real passwords, use an established one such as KeePassXC, which has been checked by security experts.

![The vault unlocked, with passwords hidden](docs/vault.png)

## Run it

Open the folder in IntelliJ IDEA, let it load the Maven project, then run `Main`. You need Java 17 or newer.

The vault is saved as `mini-vault/my.vault` in your home folder.

## What it does

- Saves, searches, edits and deletes logins
- Generates random 20-character passwords
- Clears a copied password from the clipboard after 20 seconds
- Locks itself after 3 minutes without use

## How your passwords are protected

| Step | Why |
|---|---|
| PBKDF2 with 600,000 rounds | Turns the master password into a key slowly, so guessing takes much longer |
| A random salt | The same master password gives a different key in every vault |
| AES-256-GCM | Hides the data and detects any change to the file |
| A new nonce for every save | Reusing one with GCM would break the encryption |

It only uses the encryption built into Java. The master password is never saved.

## How the code is organised

| Class | Job |
|---|---|
| `VaultCrypto` | Encryption and decryption |
| `Vault` | The list of logins, and saving it safely |
| `Entry` | One login |
| `PasswordGenerator` | Random passwords |
| `VaultWindow`, `LockPanel`, `VaultPanel`, `EntryDialog` | The screens |
| `SafeClipboard` | Copying, then clearing |

## Tests

Run `MiniVaultTest` in IntelliJ, or `mvn test`. They include changing single bytes of the file to prove that tampering is detected.

## Limits

- A forgotten master password cannot be recovered.
- It cannot protect you if your computer already has malware on it.
- Java may leave copies of passwords in memory until it closes.
- PBKDF2 is weaker against graphics cards than Argon2, which KeePassXC can use. Java does not include Argon2.
- Windows clipboard history (Windows + V), if turned on, may keep a copied password after it is cleared.
