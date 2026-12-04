package com.clouddroid.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clouddroid.app.data.SecurePrefs
import com.clouddroid.app.engine.AppReleaseInfo
import com.clouddroid.app.engine.GitHubEngine
import com.clouddroid.app.engine.MiniTermuxEngine
import com.clouddroid.app.engine.RepoInfo
import com.clouddroid.app.engine.WorkflowRunInfo
import com.clouddroid.app.ui.theme.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CloudDroidTheme {
                CloudDroidMainApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudDroidMainApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { SecurePrefs(context) }
    val termuxEngine = remember { MiniTermuxEngine(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var tokenInput by remember { mutableStateOf(prefs.githubToken) }
    var connectedUser by remember { mutableStateOf(prefs.githubUsername) }
    var selfRepoSlug by remember {
        mutableStateOf(
            prefs.selfRepoSlug.ifEmpty {
                if (prefs.githubUsername.isNotEmpty()) "${prefs.githubUsername}/CloudDroid" else ""
            }
        )
    }
    var statusMessage by remember { mutableStateOf("Ready") }

    var repos by remember { mutableStateOf<List<RepoInfo>>(emptyList()) }
    var selectedRepo by remember { mutableStateOf<RepoInfo?>(null) }
    var workflowRuns by remember { mutableStateOf<List<WorkflowRunInfo>>(emptyList()) }
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var newAppName by remember { mutableStateOf("") }
    var newPackageName by remember { mutableStateOf("com.example.composeapp") }

    var editorFilePath by remember { mutableStateOf("app/src/main/java/com/example/composeapp/MainActivity.kt") }
    var editorCode by remember {
        mutableStateOf(
            "package com.example.composeapp\n\n" +
            "import androidx.compose.material3.Text\n" +
            "import androidx.compose.runtime.Composable\n\n" +
            "@Composable\n" +
            "fun AppScreen() {\n" +
            "    Text(\"Hello from CloudDroid IDE\")\n" +
            "}"
        )
    }

    val terminalLogs = remember {
        mutableStateListOf(
            "CloudDroid Embedded Shell v1.0",
            "Type 'agy --help' or shell commands below..."
        )
    }
    var terminalCommand by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        termuxEngine.initializeRuntime(prefs.githubToken, prefs.githubUsername) { log ->
            terminalLogs.add(log)
        }
        if (prefs.githubToken.isNotEmpty()) {
            val engine = GitHubEngine(prefs.githubToken)
            engine.fetchAuthenticatedUser().onSuccess { user ->
                connectedUser = user
                prefs.githubUsername = user
                if (selfRepoSlug.isEmpty()) {
                    selfRepoSlug = "$user/CloudDroid"
                    prefs.selfRepoSlug = selfRepoSlug
                }
            }
            engine.listUserRepos().onSuccess { repos = it }
            if (selfRepoSlug.isNotEmpty()) {
                engine.checkLatestRelease(selfRepoSlug).onSuccess { rel ->
                    if (rel.isNewer && rel.apkDownloadUrl.isNotEmpty()) {
                        updateInfo = rel
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDarkSurface),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = AccentBlue)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("CloudDroid", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                            Text(
                                text = if (connectedUser.isNotEmpty()) "@$connectedUser • v${BuildConfig.VERSION_NAME}" else "Offline Mode • v${BuildConfig.VERSION_NAME}",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    if (updateInfo != null) {
                        TextButton(onClick = { selectedTab = 4 }) {
                            Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Update ${updateInfo!!.tagName}", color = AccentEmerald, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = { showNewProjectDialog = true }) {
                        Icon(Icons.Outlined.AddBox, contentDescription = "New Project", tint = AccentBlue)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = BgDarkSurface, tonalElevation = 0.dp) {
                val navItems = listOf(
                    Triple("Projects", Icons.Outlined.Folder, 0),
                    Triple("Editor", Icons.Outlined.Code, 1),
                    Triple("Terminal", Icons.Outlined.Terminal, 2),
                    Triple("Builds", Icons.Outlined.PlayCircleOutline, 3),
                    Triple("Settings", Icons.Outlined.Settings, 4)
                )
                navItems.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AccentBlue,
                            selectedTextColor = AccentBlue,
                            indicatorColor = BgDarkElevated,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDarkPrimary)
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        if (updateInfo != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = BgDarkElevated),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, AccentEmerald, RoundedCornerShape(8.dp))
                                    .padding(bottom = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("CloudDroid ${updateInfo!!.tagName} Available", color = AccentEmerald, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("New GitHub Release APK ready to install.", color = TextSecondary, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            if (!isDownloadingUpdate && updateInfo!!.apkDownloadUrl.isNotEmpty()) {
                                                isDownloadingUpdate = true
                                                scope.launch {
                                                    GitHubEngine(prefs.githubToken).downloadAndInstallApk(
                                                        context,
                                                        updateInfo!!.apkDownloadUrl
                                                    ) { pct -> downloadProgress = pct }
                                                    isDownloadingUpdate = false
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                                    ) {
                                        Text(if (isDownloadingUpdate) "$downloadProgress%" else "Install")
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("GitHub Cloud Repositories", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextPrimary)
                            Button(
                                onClick = { showNewProjectDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Compose App", fontSize = 12.sp)
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        if (connectedUser.isEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = BgDarkSurface),
                                modifier = Modifier.fillMaxWidth().border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Connect GitHub Account", fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Connect via GitHub OAuth or Personal Access Token in Settings to create repos and run cloud builds.", color = TextSecondary, fontSize = 13.sp)
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { selectedTab = 4 }) {
                                        Text("Open GitHub Login")
                                    }
                                }
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(repos) { repo ->
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (selectedRepo?.fullName == repo.fullName) BgDarkElevated else BgDarkSurface
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                1.dp,
                                                if (selectedRepo?.fullName == repo.fullName) AccentBlue else BorderHairline,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                selectedRepo = repo
                                                statusMessage = "Active Repo: ${repo.fullName}"
                                                scope.launch {
                                                    GitHubEngine(prefs.githubToken).fetchWorkflowRuns(repo.fullName)
                                                        .onSuccess { workflowRuns = it }
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(repo.name, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 14.sp)
                                                Text(repo.fullName, color = TextSecondary, fontSize = 12.sp)
                                            }
                                            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedTextField(
                                value = editorFilePath,
                                onValueChange = { editorFilePath = it },
                                label = { Text("Target File Path") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val repo = selectedRepo
                                    if (repo != null && prefs.githubToken.isNotEmpty()) {
                                        scope.launch {
                                            statusMessage = "Pushing to ${repo.fullName}..."
                                            GitHubEngine(prefs.githubToken)
                                                .uploadFile(repo.fullName, editorFilePath, editorCode, "Update $editorFilePath from CloudDroid")
                                                .onSuccess { statusMessage = "Pushed! GitHub Actions triggered." }
                                                .onFailure { statusMessage = "Push failed: ${it.message}" }
                                        }
                                    } else {
                                        statusMessage = "Select a repository in Projects tab first."
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                            ) {
                                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Push")
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(statusMessage, color = AccentBlue, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))

                        val symbols = listOf("{", "}", "(", ")", "=", "->", ".", ":", "\"", "<", ">")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .background(BgDarkSurface, RoundedCornerShape(6.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            symbols.forEach { sym ->
                                Box(
                                    modifier = Modifier
                                        .background(BgDarkElevated, RoundedCornerShape(4.dp))
                                        .clickable { editorCode += sym }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(sym, fontFamily = FontFamily.Monospace, color = TextPrimary, fontSize = 13.sp)
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = editorCode,
                            onValueChange = { editorCode = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .background(BgDarkSurface),
                            textStyle = LocalTextStyle.current.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = TextPrimary
                            )
                        )
                    }
                }

                2 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mini-Termux & agy Environment", fontWeight = FontWeight.Bold, color = AccentEmerald, fontSize = 14.sp)
                            TextButton(onClick = { terminalLogs.clear() }) {
                                Text("Clear", color = TextSecondary, fontSize = 12.sp)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(Color(0xFF0D0F12), RoundedCornerShape(8.dp))
                                .border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            items(terminalLogs) { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = if (line.startsWith("$")) AccentBlue else TextPrimary
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        val presets = listOf("agy status", "ls -la", "pwd", "env | grep GITHUB")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presets.forEach { preset ->
                                AssistChip(
                                    onClick = {
                                        terminalLogs.add("$ $preset")
                                        scope.launch {
                                            termuxEngine.executeCommand(preset) { out -> terminalLogs.add(out) }
                                        }
                                    },
                                    label = { Text(preset, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = terminalCommand,
                                onValueChange = { terminalCommand = it },
                                placeholder = { Text("agy create login screen or shell cmd...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val cmd = terminalCommand.trim()
                                    if (cmd.isNotEmpty()) {
                                        terminalLogs.add("$ $cmd")
                                        terminalCommand = ""
                                        scope.launch {
                                            termuxEngine.executeCommand(cmd) { out -> terminalLogs.add(out) }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                            ) {
                                Text("Run")
                            }
                        }
                    }
                }

                3 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("GitHub Actions Workflows", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
                                Text(selectedRepo?.fullName ?: "Select a repo in Projects tab", color = TextSecondary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val repo = selectedRepo ?: return@Button
                                    scope.launch {
                                        GitHubEngine(prefs.githubToken).fetchWorkflowRuns(repo.fullName)
                                            .onSuccess { workflowRuns = it }
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refresh")
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(workflowRuns) { runItem ->
                                val badgeColor = when (runItem.conclusion) {
                                    "success" -> AccentEmerald
                                    "failure" -> AccentError
                                    else -> AccentAmber
                                }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = BgDarkSurface),
                                    modifier = Modifier.fillMaxWidth().border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("#${runItem.runNumber} • ${runItem.name}", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                            Text("Status: ${runItem.status} (${runItem.conclusion})", color = badgeColor, fontSize = 12.sp)
                                        }
                                        if (runItem.conclusion == "success" && selectedRepo != null) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        GitHubEngine(prefs.githubToken)
                                                            .checkLatestRelease(selectedRepo!!.fullName)
                                                            .onSuccess { rel ->
                                                                if (rel.apkDownloadUrl.isNotEmpty()) {
                                                                    GitHubEngine(prefs.githubToken).downloadAndInstallApk(
                                                                        context,
                                                                        rel.apkDownloadUrl
                                                                    ) {}
                                                                }
                                                            }
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                                            ) {
                                                Text("Install APK", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("GitHub Connection (OAuth & PAT)", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)

                        Button(
                            onClick = {
                                val oauthUrl = "https://github.com/settings/tokens/new?description=CloudDroid+IDE&scopes=repo,workflow"
                                CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(oauthUrl))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BgDarkElevated),
                            modifier = Modifier.fillMaxWidth().border(1.dp, AccentBlue, RoundedCornerShape(8.dp))
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, tint = AccentBlue)
                            Spacer(Modifier.width(8.dp))
                            Text("1-Tap Generate GitHub Token in Browser", color = TextPrimary)
                        }

                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("GitHub Personal Access Token (ghp_...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                prefs.githubToken = tokenInput
                                scope.launch {
                                    val engine = GitHubEngine(tokenInput)
                                    engine.fetchAuthenticatedUser().onSuccess { user ->
                                        connectedUser = user
                                        prefs.githubUsername = user
                                        if (selfRepoSlug.isEmpty()) {
                                            selfRepoSlug = "$user/CloudDroid"
                                            prefs.selfRepoSlug = selfRepoSlug
                                        }
                                        statusMessage = "Connected as @$user"
                                        engine.listUserRepos().onSuccess { repos = it }
                                    }.onFailure {
                                        statusMessage = "Auth Error: ${it.message}"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save & Connect GitHub")
                        }

                        HorizontalDivider(color = BorderHairline)

                        Text("CloudDroid In-App Self-Updater", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)
                        OutlinedTextField(
                            value = selfRepoSlug,
                            onValueChange = {
                                selfRepoSlug = it
                                prefs.selfRepoSlug = it
                            },
                            label = { Text("CloudDroid Self Repo (owner/CloudDroid)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                if (prefs.githubToken.isNotEmpty() && selfRepoSlug.isNotEmpty()) {
                                    scope.launch {
                                        statusMessage = "Checking GitHub Releases..."
                                        GitHubEngine(prefs.githubToken).checkLatestRelease(selfRepoSlug)
                                            .onSuccess { rel ->
                                                updateInfo = rel
                                                statusMessage = if (rel.isNewer) "Update found: ${rel.tagName}" else "Already on latest (${rel.tagName})"
                                            }
                                            .onFailure { statusMessage = "Update check: ${it.message}" }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.SystemUpdate, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Check & Install App Update")
                        }

                        Text(statusMessage, color = AccentBlue, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            containerColor = BgDarkSurface,
            title = { Text("Create Jetpack Compose App", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newAppName,
                        onValueChange = { newAppName = it },
                        label = { Text("Repository / App Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPackageName,
                        onValueChange = { newPackageName = it },
                        label = { Text("Package Name") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newAppName.trim().replace(" ", "-")
                        if (name.isNotEmpty() && connectedUser.isNotEmpty() && prefs.githubToken.isNotEmpty()) {
                            showNewProjectDialog = false
                            statusMessage = "Scaffolding $name on GitHub..."
                            scope.launch {
                                val engine = GitHubEngine(prefs.githubToken)
                                engine.createComposeProjectRepo(connectedUser, name, newPackageName.trim())
                                    .onSuccess { full ->
                                        statusMessage = "Created $full & triggered cloud build!"
                                        engine.listUserRepos().onSuccess { repos = it }
                                    }
                                    .onFailure { statusMessage = "Failed: ${it.message}" }
                            }
                        }
                    }
                ) {
                    Text("Create & Build")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
