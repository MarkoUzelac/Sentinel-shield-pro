# Set up production signing from a phone browser

Pull requests and version tags run checks without production signing. Signing is a manual workflow dispatch on `main` with **Build and verify a production-signed APK/AAB** enabled. Use the `google-play` environment with required reviewers. If the secrets or certificate pin are missing, the signed job stops. CI keeps verification records only; build the actual upload files on a [controlled host](../scripts/runner/README.md).

The private keystore stays with you. It is not in this repository, and it must not be committed.

## What to set

Open the repository on GitHub, then **Settings → Secrets and variables → Actions**.

Create these four **repository secrets**:

| Name | What to paste |
| --- | --- |
| `KEYSTORE_BASE64` | The production `.jks` file, encoded as one line of base64 text. No spaces and no line breaks. |
| `STORE_PASSWORD` | The keystore password. |
| `KEY_PASSWORD` | The key password. For a PKCS12 keystore this is usually the same as `STORE_PASSWORD`. |
| `KEY_ALIAS` | The alias of the owner's approved upload key within the keystore. |

Then open the **Variables** tab on that same page and create one **repository variable**:

| Name | What to paste |
| --- | --- |
| `PRODUCTION_CERT_SHA256` | The SHA-256 of the approved Google Play upload certificate, with or without colons. |

Check the certificate in Play Console against your existing upload key, not a debug APK or a historical document. With Play App Signing, the certificate Google uses to sign installed APKs can be different. A mismatch must be resolved by the owner before signing.

To print the alias and fingerprint from a computer that has the keystore:

```bash
keytool -list -v -keystore upload.jks
```

Use the alias shown as `Alias name` and the line `SHA256:`. Do not paste the private key, the keystore file, or either password into an issue, pull request, or chat.

`KEYSTORE_BASE64` on a computer looks like this. Keep the output for the secret, and do not commit the file it came from:

```bash
base64 -w 0 upload.jks
```

On macOS, use `base64 -i upload.jks | tr -d '\n'`.

## From a phone browser

The GitHub mobile app does not open Actions secrets. Use Chrome, Safari, or another browser, signed in as the repository owner.

1. Open [the Actions secrets page](https://github.com/MarkoUzelac/Sentinel-shield-pro/settings/secrets/actions).
2. If GitHub asks you to confirm, enter the owner password or approve the sign-in.
3. Under **Repository secrets**, tap **New repository secret**.
4. Type the name exactly, for example `KEYSTORE_BASE64`. Paste the value. Tap **Add secret**.
5. Repeat for `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`.
6. Switch to the **Variables** tab.
7. Tap **New repository variable**.
8. Name it `PRODUCTION_CERT_SHA256` and paste the certificate SHA-256. Tap **Add variable**.

After you save a secret, GitHub never shows the value again. You can replace a secret with **Update**, but you cannot read it back. A variable stays visible because the certificate fingerprint is not a password.

## After the values are saved

Open **Actions → Sentinel Shield PRO — Android CI & Signed Release → Run workflow** and select `main`. This does not submit to Play or publish binaries. Configure app pricing and country availability in Play Console before production submission.

The workflow decodes `KEYSTORE_BASE64` into a temporary file on the runner, signs the release APK and AAB, checks that both signers match `PRODUCTION_CERT_SHA256`, and then deletes the temporary keystore. It does not fall back to the debug key.

Debug and TEST builds do not use these secrets. If `debug.keystore` is missing, CI generates a throwaway debug keystore for that job and does not commit it.
