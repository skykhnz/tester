# Keep pairing across APK updates

The app already saves the server URL in private phone storage and encrypts the
pairing token with Android Keystore. Both survive normal in-place updates.
Uninstalling the app or clearing its data removes the saved pairing.

The supplied APK is signed with this PC's existing local debug key:
`%USERPROFILE%\.android\debug.keystore`. That private file is not in either ZIP.
Do not replace or delete it. Future APKs must use the same application ID and key.

GitHub Actions now requires `OZGY_DEBUG_KEYSTORE_BASE64` and validates its debug
key alias/password before building. Missing or invalid keys stop the workflow;
there is no fallback to a new temporary signing identity.

## One-time GitHub setup

On this PC, install GitHub CLI and sign in with `gh auth login`, then run:

```powershell
.\SETUP-SIGNING.ps1 -Repository YOUR-OWNER/YOUR-REPOSITORY
```

The script uploads the existing key directly as a GitHub Actions repository
secret without printing it or writing an intermediate file. Run this only for
your private/trusted Android build repository. Commit the updated workflow and
source, then build future APKs there. Do not put signing keys in source control.

Install APKs over the existing app. If Android reports a signature conflict, the
installed app used another key. Recover that original key if available; this new
configuration cannot recover pairing already lost through a previous uninstall.
The repository secret is configured for `skykhnz/tester`. Reuse that secret for
all future builds; changing it changes the APK signing identity.
