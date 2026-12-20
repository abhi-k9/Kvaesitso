# Install the fork

Kvaesitso requires Android 8.0 or newer. Download the launcher APK from
[the latest fork release](https://github.com/abhi-k9/Kvaesitso/releases/latest).
The four [plugin APKs](./concepts/plugins.md) are optional. Install only the ones you use,
then enable them in Settings > Plugins.

## Verify the download

If you have Android SDK Build Tools, run `apksigner verify --print-certs path/to/file.apk`.
The SHA-256 digest of the **signing certificate** for the fork is

```text
a969369f308cb4e11c5fb0c89dab59f16979394a2e2501e00eeee650deae7be2
```

The APK file digest changes with each build. Check that separately against the GitHub
release asset digest. If the signer is unexpected, stop before installing.

## Switch from another build

Upstream and F-Droid builds have different signing keys. Before switching,
[check your backup](./troubleshooting/update-not-installed.md). Install subsequent updates
from this fork over the existing installation.
