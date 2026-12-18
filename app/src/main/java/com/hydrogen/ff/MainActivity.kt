package com.hydrogen.ff

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.hydrogen.ff.databinding.ActivityMainBinding
import com.hydrogen.ff.model.CheatState
import com.hydrogen.ff.nativebridge.NativeBridge
import com.hydrogen.ff.security.KeyAuthManager
import com.hydrogen.ff.security.SecurityGuard
import com.hydrogen.ff.service.FloatingPanelService
import com.hydrogen.ff.service.MacroAccessibilityService
import com.hydrogen.ff.util.RootHelper

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        requestNotificationPermissionIfNeeded()

        val envSafe = SecurityGuard.isEnvironmentSafe(this) &&
            runCatching { NativeBridge.nativeCheckSecurity() }.getOrDefault(true)
        CheatState.isSecurityClean = envSafe
        binding.tvShieldBadge.text = if (envSafe) "AES+XOR ✓" else "DBG DETECTED"

        val hwid = KeyAuthManager.getHwid(this)
        binding.tvHwid.text = "HWID: $hwid (Toque para copiar)"
        binding.tvHwid.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("HWID", hwid))
            Toast.makeText(this, "HWID copiado!", Toast.LENGTH_SHORT).show()
        }

        binding.btnValidateKey.setOnClickListener {
            val key = binding.etLicenseKey.text.toString()
            if (KeyAuthManager.validateAndSaveKey(this, key)) {
                CheatState.isKeyUnlocked = true
                Toast.makeText(this, "Key VIP ativada!", Toast.LENGTH_SHORT).show()
                refreshAuthView()
            } else {
                Toast.makeText(this, "Key inválida! Use HYDROGEN-VIP-2026 ou formato FF-VIP-XXXX", Toast.LENGTH_LONG).show()
            }
        }

        binding.btnLogoutKey.setOnClickListener {
            KeyAuthManager.revokeKey(this)
            CheatState.isKeyUnlocked = false
            refreshAuthView()
        }

        binding.btnGrantOverlay.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this, "Sobreposição já permitida!", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnGrantMacro.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Ative 'HydrogenFF Macro Engine'", Toast.LENGTH_LONG).show()
        }

        binding.btnCheckRoot.setOnClickListener {
            Thread {
                val granted = RootHelper.requestRootAndCheck()
                CheatState.isRootGranted = granted
                runOnUiThread {
                    refreshStatus()
                    Toast.makeText(
                        this,
                        if (granted) "Root concedido! Modo Memória ativo." else "Sem Root — usando Modo Overlay + Macro.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.start()
        }

        binding.btnStartPanel.setOnClickListener { startOverlayService() }

        binding.btnLaunchGame.setOnClickListener {
            if (startOverlayService()) {
                launchFreeFire()
            }
        }

        refreshAuthView()
    }

    override fun onResume() {
        super.onResume()
        refreshAuthView()
        refreshStatus()
    }

    private fun refreshAuthView() {
        val unlocked = KeyAuthManager.isActivated(this)
        CheatState.isKeyUnlocked = unlocked
        if (unlocked) {
            binding.layoutKeyGate.visibility = View.GONE
            binding.layoutDashboard.visibility = View.VISIBLE
            binding.tvActiveLicense.text = "KEY: ${KeyAuthManager.getActiveKeyInfo(this)} • FREE FIRE"
        } else {
            binding.layoutKeyGate.visibility = View.VISIBLE
            binding.layoutDashboard.visibility = View.GONE
        }
    }

    private fun refreshStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        binding.tvOverlayStatus.text = if (overlayOk) "• Sobreposição: ATIVO ✓" else "• Sobreposição: PENDENTE"

        val rootBin = runCatching { NativeBridge.nativeIsRootAvailable() }.getOrDefault(false)
        CheatState.isRootAvailable = rootBin
        binding.tvRootStatus.text = when {
            CheatState.isRootGranted -> "• Acesso Root: CONCEDIDO ✓"
            rootBin -> "• Acesso Root: DISPONÍVEL"
            else -> "• Acesso Root: NÃO DETECTADO (Overlay + Macro)"
        }

        val macroOk = MacroAccessibilityService.instance != null
        binding.tvMacroStatus.text = if (macroOk) "• Macro Engine: ATIVO ✓" else "• Macro Engine: DESATIVADO"

        val installedPkg = detectFreeFirePackage()
        binding.tvGameStatus.text = if (installedPkg != null) {
            "• Free Fire: DETECTADO ($installedPkg) ✓"
        } else {
            "• Free Fire: NÃO INSTALADO NESTE APARELHO"
        }
    }

    private fun startOverlayService(): Boolean {
        if (!KeyAuthManager.isActivated(this)) {
            Toast.makeText(this, "Ative sua Key VIP primeiro!", Toast.LENGTH_SHORT).show()
            return false
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Permita a sobreposição de tela primeiro!", Toast.LENGTH_SHORT).show()
            binding.btnGrantOverlay.performClick()
            return false
        }
        ContextCompat.startForegroundService(this, Intent(this, FloatingPanelService::class.java))
        Toast.makeText(this, "Painel HydrogenFF iniciado!", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun detectFreeFirePackage(): String? {
        val pkgs = listOf("com.dts.freefireth", "com.dts.freefiremax")
        for (pkg in pkgs) {
            try {
                packageManager.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {
            }
        }
        return null
    }

    private fun launchFreeFire() {
        val pkg = detectFreeFirePackage()
        if (pkg == null) {
            Toast.makeText(this, "Free Fire não encontrado no aparelho.", Toast.LENGTH_SHORT).show()
            return
        }
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
    }
}
