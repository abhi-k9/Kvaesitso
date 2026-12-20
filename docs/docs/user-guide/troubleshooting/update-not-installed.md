# Android refuses the update

First check that you downloaded the launcher APK and that the version code is newer.
Android also checks the signing certificate. An upstream build and this fork can show
the same version name and still have different signers. Compare the downloaded APK with
[the fork certificate](../index.md#verify-the-download).

If you are switching signing keys, make a complete backup in Settings > Backup and restore.
Save a copy outside the app. Uninstall the old build only after checking the backup, then
install the new build and restore your data. Avoid restoring newer backups to older builds.

## Check the backup before switching builds

Keep your previous complete backup until you have verified the new one. If the launcher
reports an incomplete backup, keep the original installation and retry before uninstalling.
The restore screen warns when a backup was saved with missing components. Restoring can also
report a partial result if an individual component fails. Check your favorites, widgets and
settings afterwards. Plugin files and Android folder grants belong to their respective apps
and may need to be set up separately.
