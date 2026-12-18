package com.hydrogen.ff.util

import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader

object RootHelper {

    fun requestRootAndCheck(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su")
            val os = DataOutputStream(process.outputStream)
            os.writeBytes("id\nexit\n")
            os.flush()
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val out = reader.readLine() ?: ""
            process.waitFor()
            out.contains("uid=0")
        } catch (_: Exception) {
            false
        }
    }

    fun executeRootCommand(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su")
            val os = DataOutputStream(process.outputStream)
            os.writeBytes("$command\nexit\n")
            os.flush()
            process.waitFor() == 0
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Cleans Free Fire anti-cheat report logs & temp telemetry caches when rooted.
     */
    fun cleanAntiBanLogs(): Boolean {
        val pkgs = listOf("com.dts.freefireth", "com.dts.freefiremax")
        val cmds = StringBuilder()
        for (pkg in pkgs) {
            cmds.append("rm -rf /data/data/$pkg/files/MTP* 2>/dev/null; ")
            cmds.append("rm -rf /data/data/$pkg/files/anogs* 2>/dev/null; ")
            cmds.append("rm -rf /data/data/$pkg/cache/* 2>/dev/null; ")
            cmds.append("rm -rf /sdcard/Android/data/$pkg/files/il2cpp/Metadata/*.dat.bak 2>/dev/null; ")
        }
        return executeRootCommand(cmds.toString())
    }
}
