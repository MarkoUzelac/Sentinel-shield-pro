# Set up production signing from a phone browser

Sentinel Shield PRO can build a debug TEST APK without any secrets. A signed production APK and AAB is different. The release workflow runs only when you push a `v*` tag, or when you start it by hand with **Run workflow**. It does not run on ordinary pushes or pull requests. If the secrets or the certificate variable below are missing, that release run stops and does not publish anything.

The private keystore stays with you. It is not in this repository, and it must not be committed.

## What to set

Open the repository on GitHub, then **Settings → Secrets and variables → Actions**.

Create these four **repository secrets**:

| Name | What to paste |
| --- | --- |
| `KEYSTORE_BASE64` | The production `.jks` file, encoded as one line of base64 text. No spaces and no line breaks. |
| `STORE_PASSWORD` | The keystore password. |
| `KEY_PASSWORD` | The key password. For a PKCS12 keystore this is usually the same as `STORE_PASSWORD`. |
| `KEY_ALIAS` | The alias inside the keystore. The key generated for this UZY LABS identity uses `sentinelshieldpro-release`. |

Then open the **Variables** tab on that same page and create one **repository variable**:

| Name | What to paste |
| --- | --- |
| `PRODUCTION_CERT_SHA256` | The production certificate SHA-256, with or without colons. The recorded fingerprint for the UZY LABS key is `AEC65B73CD4065461A934C17C43F588776F129300FE0AE4309D530C6C4C9B4D5`. |

Use that alias and fingerprint only if you still have the keystore that was created for them. If you use a different keystore, set `KEY_ALIAS` and `PRODUCTION_CERT_SHA256` from that file instead. The release workflow rejects a build whose signer does not match `PRODUCTION_CERT_SHA256`.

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

Do not create a tag until you intend to sign a release. Pushing a tag such as `v1.0.0` starts the release workflow. You can also open **Actions → Sentinel Shield PRO - Signed Production Release → Run workflow** from the same phone browser, choose the tag name, and leave **Publish the verified signed release** off until the signed artifacts have been checked.

The workflow decodes `KEYSTORE_BASE64` into a temporary file on the runner, signs the release APK and AAB, checks that both signers match `PRODUCTION_CERT_SHA256`, and then deletes the temporary keystore. It does not fall back to the debug key.

Debug and TEST builds do not use these secrets. If `debug.keystore` is missing, CI generates a throwaway debug keystore for that job and does not commit it.
