# NexCut permanent Android signing

The release workflow signs the APK with a stable PKCS12 keystore. Never commit the keystore, its Base64 contents, or its password to this repository.

Create these two repository Actions secrets in **Settings → Secrets and variables → Actions**:

- `NEXCUT_SIGNING_KEY_BASE64`: the complete one-line Base64 text from `NEXCUT_SIGNING_KEY_BASE64.txt`.
- `NEXCUT_SIGNING_PASSWORD`: the keystore password supplied with the private NexCut release keystore.

The keystore alias is `nexcut-release`. The workflow decodes the key only during the signing job, signs the APK, then deletes the temporary keystore file.

Keep at least two private backups of the original `NexCut-release.p12` and its password. Losing either means future APKs cannot update installs signed with this key. Do not regenerate or replace this key for routine releases.
