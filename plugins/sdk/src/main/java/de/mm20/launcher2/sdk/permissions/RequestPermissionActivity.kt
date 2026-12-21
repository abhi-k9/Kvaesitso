package de.mm20.launcher2.sdk.permissions

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Html
import android.text.TextUtils
import de.mm20.launcher2.sdk.R
import de.mm20.launcher2.sdk.databinding.ActivityRequestPermissionBinding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.IOException

internal class RequestPermissionActivity : Activity() {
    private val scope = MainScope()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val callingPackage = callingPackage
        if (callingPackage == null) {
            finish()
            return
        }
        val callingPackageInfo = try {
            packageManager.getApplicationInfo(callingPackage, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            finish()
            return
        }

        val permissionManager = PluginPermissionManager(this)

        val binding = ActivityRequestPermissionBinding.inflate(layoutInflater)
        // App labels are controlled by the respective app, escape them so that they can't inject
        // markup into the permission prompt.
        val text = getString(
            R.string.request_permission_message,
            TextUtils.htmlEncode(callingPackageInfo.loadLabel(packageManager).toString()),
            TextUtils.htmlEncode(applicationInfo.loadLabel(packageManager).toString())
        )
        binding.textView.text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY)
        binding.grantButton.isEnabled = false
        binding.denyButton.isEnabled = false
        setContentView(binding.root)

        fun decide(grant: Boolean) {
            binding.grantButton.isEnabled = false
            binding.denyButton.isEnabled = false
            scope.launch {
                try {
                    permissionManager.setPermission(callingPackage, grant)
                    setResult(if (grant) RESULT_OK else RESULT_CANCELED)
                } catch (_: IOException) {
                    setResult(RESULT_CANCELED)
                }
                finish()
            }
        }

        binding.grantButton.setOnClickListener { decide(true) }
        binding.denyButton.setOnClickListener { decide(false) }
        scope.launch {
            try {
                if (permissionManager.hasPermission(callingPackage).first()) {
                    setResult(RESULT_OK)
                    finish()
                } else {
                    binding.grantButton.isEnabled = true
                    binding.denyButton.isEnabled = true
                }
            } catch (_: IOException) {
                finish()
            }
        }
    }
}
