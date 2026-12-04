package com.clouddroid.app.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

class MiniTermuxEngine(private val context: Context) {
    val rootDir = File(context.filesDir, "mini_termux")
    val binDir = File(rootDir, "usr/bin")
    val homeDir = File(rootDir, "home")
    val workspaceDir = File(homeDir, "projects")

    suspend fun initializeRuntime(
        githubToken: String,
        githubUsername: String,
        onLog: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        binDir.mkdirs()
        workspaceDir.mkdirs()

        onLog("[runtime] Checking embedded AArch64 Mini-Termux prefix...")
        val envFile = File(homeDir, ".clouddroid_env")
        envFile.writeText(
            """
            export HOME=${homeDir.absolutePath}
            export PREFIX=${rootDir.absolutePath}/usr
            export PATH=${binDir.absolutePath}:/system/bin:/system/xbin
            export GITHUB_TOKEN=$githubToken
            export GITHUB_USER=$githubUsername
            """.trimIndent()
        )
        onLog("[runtime] Environment prefix configured at ${rootDir.absolutePath}")

        val agyWrapper = File(binDir, "agy")
        agyWrapper.writeText(
            """
            #!/system/bin/sh
            echo "agy CLI Runtime (CloudDroid Embedded Shell)"
            echo "Workspace: ${workspaceDir.absolutePath}"
            if [ -z "$1" ]; then
              echo "Usage: agy <prompt> | agy status | agy sync"
            else
              echo "[agy-agent] Processing task: $*"
            fi
            """.trimIndent()
        )
        agyWrapper.setExecutable(true, false)
        onLog("[agy] agy CLI wrapper installed & executable in PATH.")
        onLog("[ready] Mini-Termux shell ready.")
    }

    suspend fun executeCommand(
        command: String,
        workingDir: File = workspaceDir,
        onOutputLine: (String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        try {
            if (!workingDir.exists()) workingDir.mkdirs()
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
            pb.directory(workingDir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env["HOME"] = homeDir.absolutePath
            env["PREFIX"] = "${rootDir.absolutePath}/usr"
            env["PATH"] = "${binDir.absolutePath}:${env["PATH"] ?: "/system/bin:/system/xbin"}"

            val process = pb.start()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    onOutputLine(line!!)
                }
            }
            process.waitFor()
        } catch (e: Exception) {
            onOutputLine("Error: ${e.message}")
            -1
        }
    }
}
