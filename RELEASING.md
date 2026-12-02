# Signed releases

Configure the public repository to use **GitHub Actions** as its Pages source. Create an environment named `android-release` and restrict deployment to approved tags where the repository plan supports it. Keep a controlled copy and backup of the permanent signing key before the first public release.

In the environment, populate the secrets `MOJI_KEYSTORE_BASE64`, `MOJI_STORE_PASSWORD` and `MOJI_KEY_PASSWORD`. Set the variables `MOJI_KEY_ALIAS` and `MOJI_CERT_SHA256` to the signing alias and lowercase SHA-256 certificate fingerprint. Keep signing secrets out of Git, issue attachments and build logs.

Update the app version code, version name and changelog, then push the matching approved tag (`v0.1.0`, for example). Tags ending in `-beta.N` publish prereleases. The workflow signs and verifies the APK, publishes its checksum and metadata, and refreshes the Pages site. A local preview signed with a different key needs to be uninstalled before installing a release, which clears its local settings and restore history.
