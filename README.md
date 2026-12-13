# Ozgy Build Studio v0.30 — Android-only GitHub source

Use this archive for the public tester repository. The full archive contains the separately installed private PC companion. See RELEASE-0.30.md for the release and verification notes.

Pull before copying the archive into your local repository (`D:\Desktop\new`):

```powershell
git pull --rebase origin main
```

Extract this archive and copy its CONTENTS into that repository (including `.github` and `.gitignore`). After copying, run:

```powershell
if (Test-Path app/src/main/java/com/ozgymusic/build/AdvancedFiles.kt) { Remove-Item app/src/main/java/com/ozgymusic/build/AdvancedFiles.kt }
git add -A -- app .github .gitignore build.gradle gradle.properties settings.gradle README.md RELEASE-0.30.md
git status --short
git commit -m "Ozgy Build Studio v0.30 - simplified UI and native Codex scheduler"
git push
```

Check the GitHub Actions results. Do not use force push. Do not upload your pairing token, PC companion, live deployment endpoint, or signing keys. The APK signing key must match the existing installed APK for an in-place upgrade. See the full release notes.
