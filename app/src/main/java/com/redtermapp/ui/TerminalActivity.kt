package com.redtermapp.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.os.Looper
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.view.GravityCompat
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.drawerlayout.widget.DrawerLayout
import com.redtermapp.R
import com.redtermapp.ui.filelist.SftpBrowserActivity
import com.redtermapp.mosh.MoshBootstrap
import com.redtermapp.mosh.MoshClient
import com.redtermapp.mosh.MoshNative
import com.redtermapp.util.AppLog
import com.redtermapp.util.SshClient
import com.redtermapp.util.api.ApiHelper
import com.redtermapp.distro.DistroInstaller
import com.redtermapp.distro.ProotLaunch
import com.redtermapp.service.TerminalService
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import java.io.File

class TerminalActivity : AppCompatActivity() {

    private lateinit var distroName: String
    private lateinit var terminalView: TerminalView
    private lateinit var searchHighlight: SearchHighlightOverlay
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var sessionListContainer: LinearLayout

    private var terminalBackend: TerminalBackend? = null
    private var currentFontSize = 20

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private var searchMatches = mutableListOf<SearchMatch>()
    private var searchIndex = -1

    companion object {
        /** Lets the shell finish booting before the command is typed. */
        private const val POST_COMMAND_DELAY_MS = 900L

        /** Settings preference; reopening killed sessions can be turned off. */
        const val KEY_RESTORE_SESSIONS = "restore_sessions"

        private val UNSAFE_FILENAME_CHARS = Regex("[^A-Za-z0-9._-]+")

        const val EXTRA_DISTRO = "distro"
        const val EXTRA_START_DIR = "start_dir"

        const val EXTRA_COMMAND = "command"

        /** Opens the device's own shell: no distro, no install, nothing to check first. */
        const val EXTRA_DEVICE_SHELL = "device_shell"

        const val EXTRA_SSH_SERVER_ID = "ssh_server_id"
        const val EXTRA_SSH_LABEL = "ssh_label"
        const val EXTRA_SSH_HOST = "ssh_host"
        const val EXTRA_SSH_PORT = "ssh_port"
        const val EXTRA_SSH_USER = "ssh_user"
        const val EXTRA_SSH_KEY_ID = "ssh_key_id"
        const val EXTRA_SSH_USE_MOSH = "ssh_use_mosh"

        /** Opens every session a saved workspace names, in one tap. */
        const val EXTRA_WORKSPACE_ID = "workspace_id"

        /** Text to type into the focused session once it is attached. */
        const val EXTRA_TYPE_TEXT = "type_text"

        /**
         * Opens a new terminal session for a saved server.
         *
         * The connection details travel as individual extras rather than as a
         * ready-made argument vector: the session needs to know which server and
         * key it belongs to, and an argv tells it neither. It also never needs a
         * distro, so this works on a device with none installed.
         */
        /**
         * Which of two descriptions of the same server to believe.
         *
         * The saved record, when there is one: it is the thing the user edited, and the
         * intent's copy is a hand-maintained subset of it. The key override still wins,
         * because choosing a key for one connection is the entire reason the caller can
         * pass one.
         */
        fun resolveSshServer(
            saved: SshStore.Server?,
            carried: SshStore.Server,
            keyId: String?,
        ): SshStore.Server {
            val base = saved ?: carried
            return if (keyId != null) base.copy(keyId = keyId) else base
        }

        fun launchSsh(context: Context, server: SshStore.Server, keyId: String? = null) {
            context.startActivity(
                Intent(context, TerminalActivity::class.java).apply {
                    putExtra(EXTRA_SSH_SERVER_ID, server.id)
                    putExtra(EXTRA_SSH_LABEL, server.label)
                    putExtra(EXTRA_SSH_HOST, server.host)
                    putExtra(EXTRA_SSH_PORT, server.port)
                    putExtra(EXTRA_SSH_USER, server.user)
                    putExtra(EXTRA_SSH_KEY_ID, keyId ?: server.keyId ?: "")
                    putExtra(EXTRA_SSH_USE_MOSH, server.useMosh)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }

        /** Opens a session with a command already typed, for example `ssh host`. */
        fun launchWithCommand(
            context: Context,
            distroName: String,
            startDir: String? = null,
            command: String
        ) {
            context.startActivity(
                Intent(context, TerminalActivity::class.java).apply {
                    putExtra(EXTRA_DISTRO, distroName)
                    if (startDir != null) putExtra(EXTRA_START_DIR, startDir)
                    putExtra(EXTRA_COMMAND, command)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }
        fun launch(context: Context, distroName: String, startDir: String? = null) {
            context.startActivity(
                Intent(context, TerminalActivity::class.java).apply {
                    putExtra(EXTRA_DISTRO, distroName)
                    if (startDir != null) putExtra(EXTRA_START_DIR, startDir)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }

        /** Open the device's own shell, with nothing installed and nothing to check. */
        fun launchDevice(context: Context, startDir: String? = null) {
            context.startActivity(
                Intent(context, TerminalActivity::class.java).apply {
                    putExtra(EXTRA_DEVICE_SHELL, true)
                    if (startDir != null) putExtra(EXTRA_START_DIR, startDir)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }
    }

    private val sessionModel: TerminalViewModel by lazy { TerminalViewModel.get(application) }
    private val sessions: List<TerminalSession> get() = sessionModel.sessions.value
    private val currentIndex: Int get() = sessionModel.currentIndex.value

    /**
     * What to open a new session for.
     *
     * The two variants are the whole of the local-versus-SSH distinction: there
     * used to be an Intent extra holding a ready-made argument vector instead,
     * which meant the activity had no idea which host or key it had just
     * connected to and could not restore, rename or close the session properly.
     */
    private sealed class SessionRequest {
        /** A command to type into the session once it is running. */
        abstract val command: String?

        data class Local(
            val distro: String,
            val startDir: String? = null,
            override val command: String? = null
        ) : SessionRequest()

        /**
         * The device's own shell. No distro and no install, so it has no distro
         * field at all: anything that would branch on it is a branch that must
         * not exist, and the start directory is a device path, not a rootfs
         * one.
         */
        data class Device(
            val startDir: String? = null,
            override val command: String? = null
        ) : SessionRequest()

        data class Ssh(
            val server: SshStore.Server,
            val keyId: String? = null,
            val startDir: String? = null,
            override val command: String? = null,
            /**
             * Force a transport for this one session, or null to follow the server's
             * saved preference.
             *
             * Needed because the two are not the same question. "Reconnect using mosh" has
             * to work on a server whose saved preference is ssh — that is the entire point
             * of the action — and a server that fell back to ssh because mosh-server was
             * missing has to be retryable without going back to the server list first.
             */
            val forceTransport: Transport? = null
        ) : SessionRequest()
    }

    /** How an SSH session reaches its host. */
    private enum class Transport { Mosh, Ssh }

    private val nightReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (isFinishing || isDestroyed) return
            val prefs = getSharedPreferences("settings", MODE_PRIVATE)
            applyTerminalTheme(NightModeReceiver.effectiveTheme(prefs), notifyOthers = false)
        }
    }

    private val titleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val titleRunnable = object : Runnable {
        override fun run() {
            updateCwdTitle()
            titleHandler.postDelayed(this, 1000)
        }
    }

    private fun wireBackend(backend: TerminalBackend) {
        backend.onSessionFinished = { finishedSession -> handleSessionFinished(finishedSession) }
        backend.onChildOutput = { session -> onConnectWatchOutput(session) }
        backend.onLinkTap = { link, isPath -> handleLinkTap(link, isPath) }
        backend.onDeadSessionEnter = { session -> openSshAfterFailedMosh(session) }
        backend.onFrame = { session -> onRecordFrame(session) }
    }

    private fun handleLinkTap(link: String, isPath: Boolean) {
        if (isPath) {
            // A path in an SSH session is on the *server*. Resolving it against
            // the local rootfs — which is what this used to do unconditionally —
            // lands in a directory that exists for entirely unrelated reasons, so
            // "Open in Files" showed the user's own filesystem instead of the
            // remote one they asked about.
            if (sessionModel.currentDescriptor is SessionDescriptor.Ssh) {
                offerRemotePath(link)
                return
            }
            if (sessionModel.currentDescriptor is SessionDescriptor.Device) {
                // A device shell's paths are host paths, and the file browsers
                // read distro rootfses, so the only thing they can do with the
                // path is hand it back.
                copyText(link)
                return
            }
            val rootfs = DistroInstaller(applicationContext).getRootfsDir(distroName)
            val hostPath = when {
                link.startsWith("~/") -> File(rootfs, link.removePrefix("~/"))
                link.startsWith("/") -> File(rootfs, link.removePrefix("/"))
                else -> File(rootfs, link)
            }
            val exists = hostPath.exists()
            val options = mutableListOf(getString(R.string.copy_path))
            if (exists) options.add(0, getString(R.string.open_in_files))
            android.app.AlertDialog.Builder(this)
                .setTitle(link)
                .setItems(options.toTypedArray()) { _, which ->
                    when (options[which]) {
                        getString(R.string.open_in_files) -> {
                            val target = if (hostPath.isDirectory) hostPath else hostPath.parentFile
                            if (target != null) {
                                startActivity(Intent(this, FileBrowserActivity::class.java).apply {
                                    putExtra("distro", distroName)
                                    putExtra("path", target.absolutePath)
                                })
                            }
                        }
                        else -> copyText(link)
                    }
                }
                .show()
        } else {
            android.app.AlertDialog.Builder(this)
                .setTitle(link)
                .setItems(arrayOf("Open in browser", "Copy link")) { _, which ->
                    when (which) {
                        0 -> {
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, (if (link.startsWith("http")) link else "https://$link").toUri()))
                            } catch (_: Exception) {
                                Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show()
                            }
                        }
                        else -> copyText(link)
                    }
                }
                .show()
        }
    }

    private fun copyText(text: String) {
        val clip = getSystemService(android.content.ClipboardManager::class.java)
        clip.setPrimaryClip(android.content.ClipData.newPlainText("terminal", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    /**
     * Offers what to do with a path that lives on an SSH server.
     *
     * Browsing it needs the transfer UI, which needs a key; with none there is
     * nothing to offer but the path itself, and pretending otherwise would open
     * an empty browser.
     */
    private fun offerRemotePath(link: String) {
        val descriptor = sessionModel.currentDescriptor as? SessionDescriptor.Ssh
            ?: return
        val canBrowse = SshClient.hasTransferTools(this) && descriptor.keyId != null
        val options = mutableListOf(getString(R.string.copy_path))
        if (canBrowse) options.add(0, getString(R.string.open_in_remote_files))
        android.app.AlertDialog.Builder(this)
            .setTitle(link)
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0 && options.size > 1) {
                    startActivity(
                        Intent(this, SftpBrowserActivity::class.java).apply {
                            putExtra(SftpBrowserActivity.EXTRA_SERVER_ID, descriptor.serverId)
                            // Null for an unbound server, and the browser then tries
                            // every key on the device rather than refusing to open.
                            putExtra(
                                SftpBrowserActivity.EXTRA_KEY_ID,
                                descriptor.keyId ?: ""
                            )
                            putExtra(SftpBrowserActivity.EXTRA_PATH, remotePathOf(link))
                        }
                    )
                } else {
                    copyText(link)
                }
            }
            .show()
    }

    /**
     * Expands a shell-style path against the remote home.
     *
     * The app has no notion of the remote home directory, so `~/src` becomes
     * `/root/src`, which is what the overwhelming majority of servers use for a
     * root login and is at least an honest guess rather than a literal directory
     * called "~".
     */
    private fun remotePathOf(link: String): String = when {
        link.startsWith("~/") -> "/root/${link.removePrefix("~/")}"
        link.startsWith("/") -> link
        else -> link
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_terminal)
        applyKeyboardInsets()

        if (!com.redtermapp.util.StoragePermission.isAccessible(this)) {
            Toast.makeText(
                this,
                "RedTerm needs All files access to use /storage/emulated/0 in the terminal",
                Toast.LENGTH_LONG
            ).show()
            com.redtermapp.util.StoragePermission.requestAccess(this)
        }
        // Only as a fallback. The permission is asked for once during setup, where
        // there is a screen that can explain it; this catches an install that skipped
        // that, and stays quiet once the user has answered either way.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val notifPrefs = getSharedPreferences("settings", MODE_PRIVATE)
            if (!notifPrefs.getBoolean("asked_notifications", false)) {
                notifPrefs.edit { putBoolean("asked_notifications", true) }
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }

        distroName = intent?.getStringExtra(EXTRA_DISTRO) ?: "alpine"
        val pendingStartDir = intent?.getStringExtra(EXTRA_START_DIR)
        val pendingCommand = intent?.getStringExtra(EXTRA_COMMAND)?.trim()?.takeIf { it.isNotEmpty() }
        val pendingServer = intent?.sshServerRequest()
        val deviceRequest = intent?.getBooleanExtra(EXTRA_DEVICE_SHELL, false) ?: false
        // Only when the request names a distro. An SSH launch has none, and
        // storing the fallback here would point the quick-settings tile and the
        // widget at a distribution that may not be installed.
        intent?.getStringExtra(EXTRA_DISTRO)?.let { requested ->
            getSharedPreferences("settings", MODE_PRIVATE)
                .edit { putString("last_distro", requested) }
        }
        terminalView = findViewById(R.id.terminal_view)
        // The backend and the view's client are attached here, not lazily on the first
        // session. TerminalView dereferences its client in onCreateInputConnection, and
        // Android starts input on window-focus-gain — so a view that exists, is visible
        // and has focus but no client is a crash on a null pointer inside the library,
        // before any of our code runs.
        //
        // That window used to be zero-width because a session was attached
        // synchronously. mosh made it real: its bootstrap opens an SSH connection, runs
        // mosh-server and reads back a port and a key, so the session is attached some
        // seconds later. In between, the activity is up and focused with a client-less
        // terminal view, and the device crashed on entry and again on every retry.
        terminalBackend = TerminalBackend(terminalView, this).also {
            terminalView.setTerminalViewClient(it)
            wireBackend(it)
        }
        searchHighlight = findViewById(R.id.search_highlight_overlay)
        searchHighlight.attachTerminalView(terminalView)
        drawerLayout = findViewById(R.id.drawer_layout)
        sessionListContainer = findViewById(R.id.session_list_container)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeAsUpIndicator(R.drawable.ic_back_chip)
        supportActionBar?.title =
            if (deviceRequest) getString(R.string.device_shell_title)
            else distroName.replaceFirstChar { it.uppercase() }

        setupExtraKeysRow1()
        setupExtraKeysRow2()
        setupSearchPanel()

        val prefs = getSharedPreferences("settings", MODE_PRIVATE)

        // Only meaningful for a distro session. On an SSH launch distroName is the
        // "alpine" fallback, so this used to measure (and then kick off a
        // background walk of) a distribution the user may not even have.
        val rootfsDir = DistroInstaller(applicationContext).getRootfsDir(distroName)
        if (pendingServer == null && rootfsDir.exists()) {
            renderDistroSize(rootfsDir)
        }

        setupQuickPanel(prefs)
        if (prefs.getBoolean("autohide_keys", false)) {
            toggleExtraKeys(false)
        }

        findViewById<TextView>(R.id.new_session_button).setOnClickListener {
            promptForNewSession()
        }

        findViewById<TextView>(R.id.export_btn).setOnClickListener {
            exportCurrentOutput()
        }

        findViewById<TextView>(R.id.copy_selected_btn).setOnClickListener {
            copySelectedText()
        }

        findViewById<TextView>(R.id.paste_btn).setOnClickListener {
            pasteClipboard()
        }

        androidx.core.content.ContextCompat.registerReceiver(
            this, nightReceiver,
            android.content.IntentFilter(NightModeReceiver.ACTION_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        // An explicit ssh request has to be honoured even when sessions are
        // already open: otherwise the intent is dropped and the activity
        // silently re-attaches whatever session was in front.
        if (pendingServer != null) {
            createSession(SessionRequest.Ssh(pendingServer.server, pendingServer.keyId))
        } else if (sessions.isEmpty()) {
            val workspaceId = intent?.getStringExtra(EXTRA_WORKSPACE_ID)
            if (workspaceId != null) {
                openWorkspaceSessions(workspaceId)
            } else {
                val intentDistro = intent?.getStringExtra(EXTRA_DISTRO)
                if (intentDistro != null) {
                    createSession(SessionRequest.Local(intentDistro, pendingStartDir, pendingCommand))
                } else if (deviceRequest) {
                    // Explicitly asked for the device shell: it needs no distro and
                    // no install, so nothing below it may run for this launch.
                    createSession(SessionRequest.Device(pendingStartDir, pendingCommand))
                } else if (!restoreSessions()) {
                    // Nothing was running and nothing was remembered, so there is
                    // genuinely nothing to show. Alpine is the app's default target
                    // and the error screen explains what to do about it.
                    createSession(SessionRequest.Local(distroName))
                }
            }
        } else {
            // A resumed session must still get a refreshed .startup, because it used to
            // be written only when a session was created: any session that outlived an app
            // update kept running the script from the day its rootfs was created, so no
            // repository or package-manager fix ever reached it.
            //
            // The file is only written, never acted on. An earlier version restarted the
            // activity when the script had changed, which hung the app on back
            // navigation: if the write did not take effect the next resume saw a "stale"
            // script again and restarted again, forever. A running shell also cannot be
            // re-fitted, so the new script is picked up the next time a session is
            // actually created, which is the normal, predictable behaviour.
            //
            // Only distro sessions have a .startup; an SSH session's home lives in
            // the client rootfs, which has none and must not be given one.
            val resumedDistro = (sessionModel.currentDescriptor as? SessionDescriptor.Local)?.distro
            if (resumedDistro != null) {
                try {
                    writeShellConfigs(DistroInstaller(applicationContext).getRootfsDir(resumedDistro))
                } catch (_: Exception) {
                    // Never block re-attaching an existing terminal on this.
                }
            }
            val backend = TerminalBackend(terminalView, this).also {
                terminalBackend = it
                terminalView.setTerminalViewClient(it)
                wireBackend(it)
            }
            for (s in sessions) {
                s.updateTerminalSessionClient(backend)
            }
            currentFontSize = prefs.getInt("font_size", 20)
            terminalView.setTextSize(currentFontSize)
            applyFontFromPrefs(prefs)
            applyTerminalColours(terminalFg, terminalBg, terminalView)
            terminalView.attachSession(sessions[currentIndex])
            terminalView.onScreenUpdated()
            terminalView.post {
                showImeWhenTerminalTapped(terminalView)
                terminalView.requestFocus()
                terminalView.isFocusableInTouchMode = true
            }
            // Focus the session the request was actually about. The old code
            // compared mSessionName against the distro name, which for an SSH
            // launch was the "alpine" fallback and so matched nothing.
            val requested = intent?.getStringExtra(EXTRA_DISTRO)
            val target = sessions.indexOfFirst { s ->
                val d = sessionModel.descriptorFor(s)
                when {
                    d is SessionDescriptor.Local -> requested != null && d.distro.equals(requested, true)
                    d is SessionDescriptor.Ssh -> requested == null && s === sessionModel.currentSession
                    else -> false
                }
            }
            if (target >= 0 && target != currentIndex) {
                switchToSession(target)
            } else {
                supportActionBar?.title = currentSessionLabel()
                updateDrawer()
            }
        }
        // A snippet library "send" hands the text here; type it into the focused
        // session once it is attached and laid out, so it lands in the prompt.
        intent?.getStringExtra(EXTRA_TYPE_TEXT)?.takeIf { it.isNotEmpty() }?.let { text ->
            terminalView.post {
                focusedSession()?.write(text.toByteArray(), 0, text.length)
            }
        }
        startForegroundService()
    }

    /**
     * Reopens the sessions that were running when the process was last killed.
     *
     * The ViewModel keeps sessions across an activity restart, so this only has
     * anything to do after the process itself was reclaimed in the background.
     * The stored list is cleared as soon as the last session is closed, so a
     * normal exit leaves nothing here to restore.
     *
     * @return whether anything was restored.
     */
    private fun restoreSessions(): Boolean {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_RESTORE_SESSIONS, true)) {
            SessionStore.clear(this)
            return false
        }
        val stored = SessionStore.load(this)
        if (stored.isEmpty()) return false
        val wantedId = SessionStore.currentId(this)

        val backend = terminalBackend ?: TerminalBackend(terminalView, this).also {
            terminalBackend = it
            terminalView.setTerminalViewClient(it)
            wireBackend(it)
        }

        var restored = 0
        var focusIndex = -1
        for (descriptor in stored) {
            // Each session gets a fresh id. The object it described died with the
            // process, so carrying the id over would only suggest it still exists.
            val id = SessionDescriptor.newId()
            val prepared = when (val request = descriptor.asRequest()) {
                is SessionRequest.Local -> prepareLocal(request, id)
                is SessionRequest.Ssh -> prepareSsh(request, id)
                is SessionRequest.Device -> prepareDevice(request, id)
            } ?: continue
            // Added straight to the model rather than through createSession, so
            // focus and the view are set up once at the end instead of once per
            // session.
            val session = TerminalSession(
                prepared.shell, prepared.cwd,
                prepared.args, prepared.env, prepared.scrollback, backend
            )
            session.mSessionName = prepared.descriptor.label
        sessionModel.addSession(session, prepared.descriptor)

        // A workspace that asked for split opens here: when the second live
        // session lands and the flag is set, enter the two-pane view. Posted
        // so it runs after this whole attach (and both sessions) are done,
        // once the split views are laid out.
        if (pendingWorkspaceSplit && sessionModel.sessions.value.size >= 2) {
            terminalView.post {
                if (pendingWorkspaceSplit && !splitActive) {
                    pendingWorkspaceSplit = false
                    enterSplit()
                }
            }
        }

            if (descriptor.id == wantedId) focusIndex = sessions.size - 1
            restored++
        }
        if (restored == 0) return false

        if (focusIndex >= 0 && focusIndex != currentIndex) sessionModel.switchToSession(focusIndex)
        currentFontSize = prefs.getInt("font_size", 20)
        terminalView.setTextSize(currentFontSize)
        applyFontFromPrefs(prefs)
        applyTerminalColours(terminalFg, terminalBg, terminalView)
        terminalView.attachSession(sessions[currentIndex])
        terminalView.onScreenUpdated()
        terminalView.post {
            showImeWhenTerminalTapped(terminalView)
            terminalView.requestFocus()
            terminalView.isFocusableInTouchMode = true
        }
        supportActionBar?.title = currentSessionLabel()
        updateDrawer()
        return true
    }

    /** Re-requests a session that was recorded, using the values it was stored with. */
    private fun SessionDescriptor.asRequest(): SessionRequest = when (this) {
        is SessionDescriptor.Local -> SessionRequest.Local(distro, startDir)
        is SessionDescriptor.Ssh -> SessionRequest.Ssh(
            SshStore.Server(serverId, label, host, port, user, keyId, useMosh = useMosh),
            keyId = keyId,
            startDir = startDir
        )
        is SessionDescriptor.Device -> SessionRequest.Device(startDir)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /**
     * The saved server an intent refers to, or null if it is not an SSH request.
     *
     * The saved record wins over whatever the intent carries, and that is the whole
     * point. The extras are a hand-copied subset of `SshStore.Server`, so every field
     * added to the server has to be remembered here as well — and the one time it was
     * not, a server whose card said *mosh* opened over ssh while the session title said
     * *· ssh*, on two different screens, so neither half looked wrong on its own. The
     * extras are now a fallback for a server that is not in the list at all, which is
     * the only case they are actually needed for.
     */
    private fun Intent?.sshServerRequest(): SshServerRequest? {
        if (this == null) return null
        val host = getStringExtra(EXTRA_SSH_HOST)?.takeIf { it.isNotBlank() } ?: return null
        val id = getStringExtra(EXTRA_SSH_SERVER_ID).orEmpty().ifBlank { host }
        val keyId = getStringExtra(EXTRA_SSH_KEY_ID)?.takeIf { it.isNotBlank() }
        val carried = SshStore.Server(
            id = id,
            label = getStringExtra(EXTRA_SSH_LABEL)?.takeIf { it.isNotBlank() } ?: host,
            host = host,
            port = getIntExtra(EXTRA_SSH_PORT, 22).coerceIn(1, 65535),
            user = getStringExtra(EXTRA_SSH_USER).orEmpty(),
            keyId = keyId,
            useMosh = getBooleanExtra(EXTRA_SSH_USE_MOSH, false)
        )
        val saved = SshStore.load(this@TerminalActivity).firstOrNull { it.id == id }
        return SshServerRequest(
            server = resolveSshServer(saved, carried, keyId),
            keyId = keyId
        )
    }

    private data class SshServerRequest(val server: SshStore.Server, val keyId: String?)

    /** The saved server behind a session, or null if it has since been deleted. */
    private fun serverOf(descriptor: SessionDescriptor.Ssh): SshStore.Server? =
        SshStore.load(this).firstOrNull { it.id == descriptor.serverId }

    /**
     * What the session drawer and the title show for [session]: the label the user
     * gave it, falling back to what it actually is.
     */
    private fun sessionLabel(session: TerminalSession?): String {
        session?.mSessionName?.takeIf { it.isNotBlank() }?.let { return it }
        return when (val d = sessionModel.descriptorFor(session)) {
            is SessionDescriptor.Local -> d.distro.replaceFirstChar { it.uppercase() }
            is SessionDescriptor.Ssh -> d.label.ifBlank { d.host }
            is SessionDescriptor.Device -> d.label.ifBlank { getString(R.string.device_shell_title) }
            else -> distroName.replaceFirstChar { it.uppercase() }
        }
    }

    /**
     * The action-bar title: the label plus the transport, when the transport is a choice.
     *
     * Deliberately not folded into `sessionLabel`, which is the session's *identity* and
     * feeds the exported transcript's filename. A suffix that changes when a session
     * reconnects would give the same session two different file names.
     */
    private fun currentSessionLabel(): String {
        val base = sessionLabel(session)
        return base + transportSuffixOf(sessionModel.descriptorFor(session))
    }

    /**
     * Filesystem-safe stem for an exported transcript.
     *
     * Session labels are free text, and one containing a slash would otherwise
     * make the export path point somewhere else entirely.
     */
    private fun exportStem(session: TerminalSession): String =
        sessionLabel(session).replace(UNSAFE_FILENAME_CHARS, "_").trim('_').ifEmpty { "session" }

    /**
     * Renames a session.
     *
     * Goes through the descriptor as well as the terminal's own session name, so
     * the new name survives a restart. A label that only lived on the
     * `TerminalSession` was forgotten the moment Android reclaimed the process,
     * which is exactly when the user is most likely to be checking the list.
     */
    private fun renameSession(index: Int) {
        val target = sessions.getOrNull(index) ?: return
        val input = android.widget.EditText(this).apply {
            setText(sessionLabel(target))
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.rename_session)
            .setView(input)
            .setPositiveButton(R.string.ssh_rename_key) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isEmpty()) return@setPositiveButton
                target.mSessionName = newName
                sessionModel.relabel(target, newName)
                if (index == currentIndex) supportActionBar?.title = newName
                updateDrawer()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun tc(attr: Int, default: Int): Int {
        val ta = theme.obtainStyledAttributes(intArrayOf(attr))
        val c = ta.getColor(0, default)
        ta.recycle()
        return c
    }

    private val repeatHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var repeatAction: (() -> Unit)? = null

    private fun createKeyButton(label: String, action: () -> Unit): Button {
        val textColor = tc(R.attr.terminalText, 0xFFCDD6F4.toInt())
        val repeatable = label in listOf(
            "\u25B2", "UP", "\u25BC", "DOWN", "\u25C0", "LEFT", "\u25B6", "RIGHT",
            "\u232B", "BACKSPACE", "DEL", "INS"
        )
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 12f
            setBackgroundResource(0)
            setPadding(4, 4, 4, 4)
            minWidth = 0
            minimumWidth = 0
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT
            ).apply { weight = 1f; setMargins(2, 4, 2, 4); gravity = Gravity.CENTER }
            setOnTouchListener { v, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        setBackgroundColor(0xFF45475A.toInt())
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        if (repeatable) {
                            action()
                            startKeyRepeat(action)
                        }
                        false
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        setBackgroundColor(0)
                        stopKeyRepeat()
                        if (!repeatable) v.performClick()
                        true
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> {
                        setBackgroundColor(0)
                        stopKeyRepeat()
                        true
                    }
                    else -> false
                }
            }
            if (repeatable) {
                setOnClickListener { }
            } else {
                setOnClickListener { action() }
            }
        }
    }

    private fun startKeyRepeat(action: () -> Unit) {
        stopKeyRepeat()
        repeatAction = action
        repeatRunnable = object : Runnable {
            override fun run() {
                repeatAction?.invoke()
                repeatHandler.postDelayed(this, 50)
            }
        }
        repeatHandler.postDelayed(repeatRunnable!!, 400)
    }

    private fun stopKeyRepeat() {
        repeatRunnable?.let { repeatHandler.removeCallbacks(it) }
        repeatRunnable = null
        repeatAction = null
    }

    private fun extraKeyLabels(): Pair<List<String>, List<String>> {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val d1 = "\u2630 ESC TAB CTRL ALT \u25B2 HOME END"
        val d2 = "INS DEL && | \u25C0 \u25BC \u25B6 \u232B"
        val split = { s: String -> s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() } }
        return split(prefs.getString("extra_keys_row1", d1)!!) to
            split(prefs.getString("extra_keys_row2", d2)!!)
    }

    private fun focusedTerminalView(): com.termux.view.TerminalView =
        focusedSplitView() ?: terminalView

    private fun focusedSession(): TerminalSession? {
        val view = focusedTerminalView()
        return view.mTermSession ?: splitViewSession[view] ?: session
    }

    private fun extraKeyMetaState(): Int {
        var metaState = 0
        if (ctrlActive) metaState = metaState or com.termux.terminal.KeyHandler.KEYMOD_CTRL
        if (altActive) metaState = metaState or com.termux.terminal.KeyHandler.KEYMOD_ALT
        return metaState
    }

    private fun sendSpecialKey(keyCode: Int) {
        val view = focusedTerminalView()
        if (!view.handleKeyCode(keyCode, extraKeyMetaState())) {
            focusedSession()?.writeCodePoint(false, keyCode)
        }
        Unit
    }

    private fun keyAction(label: String): () -> Unit {
        val actions: List<Pair<String, () -> Unit>> = listOf(
            "\u2630" to { drawerLayout.openDrawer(GravityCompat.START) },
            "MENU" to { drawerLayout.openDrawer(GravityCompat.START) },
            "ESC" to { sendSpecialKey(KeyEvent.KEYCODE_ESCAPE) },
            "TAB" to { sendSpecialKey(KeyEvent.KEYCODE_TAB) },
            "CTRL" to { toggleCtrl() },
            "ALT" to { toggleAlt() },
            "\u25B2" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, 0); Unit },
            "UP" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, 0); Unit },
            "\u25BC" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, 0); Unit },
            "DOWN" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, 0); Unit },
            "\u25C0" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, 0); Unit },
            "LEFT" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, 0); Unit },
            "\u25B6" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0); Unit },
            "RIGHT" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0); Unit },
            "HOME" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_MOVE_HOME, 0); Unit },
            "END" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_MOVE_END, 0); Unit },
            "INS" to { focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_INSERT, 0); Unit },
            "DEL" to {
                if (isSearchPanelVisible()) searchInputKey(KeyEvent.KEYCODE_FORWARD_DEL)
                else focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_FORWARD_DEL, 0)
                Unit
            },
            "\u232B" to {
                if (isSearchPanelVisible()) searchInputKey(KeyEvent.KEYCODE_DEL)
                else focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DEL, 0)
                Unit
            },
            "BACKSPACE" to {
                if (isSearchPanelVisible()) searchInputKey(KeyEvent.KEYCODE_DEL)
                else focusedTerminalView().handleKeyCode(KeyEvent.KEYCODE_DEL, 0)
                Unit
            },
            "&&" to { focusedSession()?.write("&&"); Unit },
            "|" to { focusedSession()?.write("|"); Unit },
        )
        return actions.firstOrNull { it.first == label }?.second
            ?: { focusedSession()?.write(label) }
    }

    private fun setupExtraKeysRow1() {
        val container = findViewById<LinearLayout>(R.id.extra_keys_container)
        for (label in extraKeyLabels().first) {
            container.addView(createKeyButton(label, keyAction(label)))
        }
    }

    private fun setupExtraKeysRow2() {
        val container = findViewById<LinearLayout>(R.id.extra_keys_container_row2)
        for (label in extraKeyLabels().second) {
            container.addView(createKeyButton(label, keyAction(label)))
        }
    }

    private var ctrlActive = false
    private var altActive = false

    private fun toggleCtrl() {
        ctrlActive = !ctrlActive
        focusedBackend()?.setCtrl(ctrlActive)
        updateModifierButtons()
    }

    private fun toggleAlt() {
        altActive = !altActive
        focusedBackend()?.setAlt(altActive)
        updateModifierButtons()
    }

    private fun updateModifierButtons() {
        val row1 = findViewById<LinearLayout>(R.id.extra_keys_container)
        for (i in 0 until row1.childCount) {
            val btn = row1.getChildAt(i) as? Button ?: continue
            when (btn.text) {
                "CTRL" -> btn.setBackgroundColor(if (ctrlActive) 0xFF45475A.toInt() else 0)
                "ALT" -> btn.setBackgroundColor(if (altActive) 0xFF45475A.toInt() else 0)
            }
        }
    }

    private fun toggleExtraKeys(show: Boolean) {
        val vis = if (show) android.view.View.VISIBLE else android.view.View.GONE
        // The outer HorizontalScrollViews are what occupy space, each a fixed 40dp.
        // Hiding only the inner container left an empty 40dp strip behind, and that gap
        // is one of the things that squeezes the second row out on a landscape screen.
        findViewById<android.view.View>(R.id.extra_keys).visibility = vis
        findViewById<android.view.View>(R.id.extra_keys_row2).visibility = vis
        findViewById<LinearLayout>(R.id.extra_keys_container).visibility = vis
        findViewById<LinearLayout>(R.id.extra_keys_container_row2).visibility = vis
    }

    private fun updateExtraKeysVisibility() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (!prefs.getBoolean("autohide_keys", false)) return
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        val showing = imm.isActive(terminalView)
        toggleExtraKeys(showing)
    }

    private val session: TerminalSession?
        get() = if (currentIndex in sessions.indices) sessions[currentIndex] else null

    private fun writeShellConfigs(rootfsDir: File) {
        try {
            val osRelease = try { File(rootfsDir, "etc/os-release").readText() } catch (_: Exception) { "" }
            // Match the ID field, not a substring anywhere in the file. Rocky and
            // AlmaLinux both declare ID_LIKE="rhel centos fedora", so a
            // contains("Fedora") test matched them and sent both to Fedora's plan,
            // which wrote Fedora's repositories into their rootfs.
            val osId = Regex("""(?m)^ID="?([^"\n]+)"?""")
                .find(osRelease)?.groupValues?.getOrNull(1)?.trim()?.lowercase()
                .orEmpty()
            // ID is only usable once it is a key plan() actually knows. Arch Linux ARM
            // reports ID="archlinuxarm" and openSUSE reports "opensuse-leap", so using ID
            // verbatim missed every key and fell through to the `else` fallback, which is
            // an empty plan: no mirror setup, no download command, no repair and no
            // system update. That produced a .startup containing `update_ok=1` and
            // `then : bash`, i.e. an instant and entirely fake "Setup complete."
            val canonical = com.redtermapp.distro.DistroSetup.canonicalize(osId)
            val distro: String = when {
                canonical != null -> canonical
                osRelease.contains("Alpine", ignoreCase = true) -> "alpine"
                osRelease.contains("Ubuntu", ignoreCase = true) -> "ubuntu"
                osRelease.contains("Kali", ignoreCase = true) -> "kali"
                osRelease.contains("openSUSE", ignoreCase = true) -> "opensuse"
                osRelease.contains("Manjaro", ignoreCase = true) -> "manjaro"
                osRelease.contains("Alma", ignoreCase = true) -> "almalinux"
                osRelease.contains("Rocky", ignoreCase = true) -> "rocky"
                osRelease.contains("Arch", ignoreCase = true) -> "arch"
                osRelease.contains("Void", ignoreCase = true) -> "void"
                // Amazon Linux's ID ("amzn") is canonicalized now, but if that ever misses,
                // its os-release carries ID_LIKE="centos rhel fedora" and the next line
                // would send it to Fedora's plan, overwriting its working amzn2-* repos.
                // Catch it first and leave its repositories untouched.
                osRelease.contains("Amazon", ignoreCase = true) -> "amzn"
                osRelease.contains("Fedora", ignoreCase = true) -> "fedora"
                File(rootfsDir, "etc/fedora-release").exists() -> "fedora"
                File(rootfsDir, "etc/debian_version").exists() -> "debian"
                osRelease.contains("Debian", ignoreCase = true) -> "debian"
                else -> "unknown"
            }

            val bashrc = com.redtermapp.distro.ShellConfig.bashrc()

            val rootDir = File(rootfsDir, "root")
            rootDir.mkdirs()

            // Written when missing, and refreshed when the existing file is one we
            // wrote. Skipping every existing file meant a corrected prompt could never
            // reach an install that had already been set up; overwriting every existing
            // file would destroy a hand-written .bashrc. The marker tells them apart.
            val bashrcFile = File(rootDir, ".bashrc")
            val existingBashrc = try {
                if (bashrcFile.exists()) bashrcFile.readText() else null
            } catch (_: Exception) {
                null
            }
            // Every write into /root goes through BashrcWriter. Four published images
            // ship /root as 0550 -- oracle, fedora, almalinux, rocky -- and this whole
            // function is wrapped in a catch that only reaches android.util.Log, which is
            // invisible in Diagnostics. So on those four the managed .bashrc, the
            // .bash_profile and .startup were all failing with EACCES in silence: no
            // prompt, and no first-time setup at all, with nothing on screen or in the
            // log the user can read.
            val homeWrites = mutableListOf<String>()
            fun writeHome(name: String, content: String): Boolean {
                val r = com.redtermapp.distro.BashrcWriter.write(rootfsDir, content, name)
                if (r is com.redtermapp.distro.BashrcWriter.Result.Failed) {
                    homeWrites += "$name: ${r.reason}"
                    return false
                }
                return true
            }

            if (com.redtermapp.distro.ShellConfig.shouldWrite(existingBashrc)) {
                writeHome(".bashrc", bashrc)
                if (existingBashrc != null) {
                    android.util.Log.i(
                        "TerminalActivity",
                        "refreshed our .bashrc for $distro with the current prompt"
                    )
                }
            }
            val bashProfileFile = File(rootDir, ".bash_profile")
            if (!bashProfileFile.exists()) {
                writeHome(".bash_profile", "[ -f /root/.bashrc ] && . /root/.bashrc\n")
            }
            val startupMarker = com.redtermapp.distro.DistroSetup.MARKER
            val startupFile = File(rootDir, ".startup")
            val startupScript = com.redtermapp.distro.DistroSetup.buildStartupScript(distro)
            // Compared by content, not by marker. The marker is a constant, so a
            // marker-only check meant an existing .startup was never refreshed: every
            // repository fix shipped afterwards was invisible to installs that
            // already existed, so a broken rootfs stayed broken forever. .startup is
            // generated by the app (unlike .bashrc below, which is never
            // overwritten), so keeping it in step with the generator is the point.
            val needsStartupWrite = try {
                !startupFile.exists() || startupFile.readText() != startupScript
            } catch (_: Exception) {
                true
            }
            if (needsStartupWrite) {
                writeHome(".startup", startupScript)
                android.util.Log.i(
                    "TerminalActivity",
                    "refreshed .startup for $distro ($startupMarker)"
                )
            }

            // openSUSE's repositories are fixed here rather than in .startup.
            //
            // `sed -i` writes a temporary file and renames it over the target, and
            // under proot as the app's uid that rename is where it stops -- silently,
            // so the block ran and changed nothing while every session still reported
            // the original error. This is the same filesystem access the installer
            // already uses to write /etc/passwd into a rootfs, and it says what it did.
            if (distro == "opensuse") {
                com.redtermapp.distro.OpenSuseRepositories.prepareAndLog(
                    this, rootfsDir, distro
                )
            }

            // AppLog, not android.util.Log. A session that comes up with no prompt and
            // no first-time setup, silently, is a failure nobody can diagnose from the
            // app; Diagnostics is where a user goes looking for exactly this.
            if (homeWrites.isNotEmpty()) {
                com.redtermapp.util.AppLog.w(
                    applicationContext,
                    "TerminalActivity",
                    "$distro: could not write into /root: " +
                        homeWrites.joinToString("; ")
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("TerminalActivity", "writeShellConfigs failed: ${e.message}")
            com.redtermapp.util.AppLog.w(
                applicationContext, "TerminalActivity", "writeShellConfigs: ${e.message}"
            )
        }
    }

    private fun repairRootfsOffMainThread(rootfsDir: File) {
        Thread({
            try {
                val repairLog = DistroInstaller(applicationContext).repairRootfs(rootfsDir)
                if (repairLog.contains("WARN") || repairLog.contains("missing")) {
                    android.util.Log.w("TerminalActivity", "Rootfs issues:\n$repairLog")
                }
            } catch (e: Throwable) {
                android.util.Log.w("TerminalActivity", "Rootfs repair skipped", e)
            }
        }, "redterm-rootfs-repair").apply { isDaemon = true }.start()
    }

    private fun renderDistroSize(rootfsDir: File) {
        val label = findViewById<TextView>(R.id.distro_size_label)
        val installer = DistroInstaller(applicationContext)
        val cached = installer.cachedSizeBytes(distroName)
        if (cached >= 0L) {
            label.text = getString(
                R.string.distro_size_format,
                distroName,
                DistroInstaller.formatSize(cached)
            )
        } else {
            label.text = getString(R.string.distro_size_calculating, distroName)
        }
        if (cached < 0L || installer.isSizeCacheStale(distroName)) {
            installer.refreshSizeCache(distroName) { bytes ->
                if (bytes < 0L) return@refreshSizeCache
                runOnUiThread {
                    label.text = getString(
                        R.string.distro_size_format,
                        distroName,
                        DistroInstaller.formatSize(bytes)
                    )
                }
            }
        }
    }

    /**
     * The terminal screen's size label is set when a distro session opens, before any install
     * in that session has grown the tree, so it holds the pre-install figure. After the exit
     * scan writes the new cache, re-read it for this activity's own distro so the on-screen
     * number matches what is actually on disk. A session for a different distro (or an SSH
     * host) never touches this label.
     */
    private fun reRenderDistroSizeIfOurs(distro: String) {
        if (distro != distroName) return
        renderDistroSize(DistroInstaller(applicationContext).getRootfsDir(distroName))
    }

    /**
     * Everything a new session needs, independent of how it is launched.
     *
     * Produced by [prepareLocal] or [prepareSsh] and consumed by
     * [attachSession], so the part that decides *what* to run and the part that
     * wires it to the view cannot drift apart. It used to be one function with an
     * SSH branch at the top that returned early, so every feature added after it
     * — font, theme, widget refresh, pending command — was reachable for a
     * distro session and silently skipped for an SSH one.
     */
    private data class PreparedSession(
        val shell: String,
        val cwd: String,
        val args: Array<String>,
        val env: Array<String>,
        val scrollback: Int,
        val descriptor: SessionDescriptor
    )

    /** Opens a session for a saved server, always as a new one. */
    private fun prepareSsh(request: SessionRequest.Ssh, id: String): PreparedSession? {
        // The key can be overridden for one connection without changing what the
        // server is saved with, which is what the new-session chooser does.
        val server = request.server.copy(keyId = request.keyId ?: request.server.keyId)
        // Rebuilding the options from the server keeps this the one place that
        // decides how a connection is secured, shared with the transfer tools.
        val args = mutableListOf("/bin/ssh")
        args.addAll(SshLaunchOptions.forServer(server, SshKeyStore.identitiesFor(this, server)))
        // The client lives in app storage, which is mounted noexec on Android
        // 12+, so it is launched through proot's -L loader exactly like the
        // distro binaries.
        val command = args.joinToString(" ") { ProotLaunch.quoteForShell(it) }
        AppLog.i(this, "ssh", "session requested: $command")
        val launcher = com.redtermapp.util.SshClient.launcher(this, command, launcherName(id))
        if (launcher == null) {
            AppLog.e(this, "ssh", "no usable ssh rootfs")
            showError(getString(R.string.ssh_client_unavailable))
            return null
        }
        val home = com.redtermapp.util.SshClient.homeDir(applicationContext)
        return PreparedSession(
            shell = "/system/bin/sh",
            cwd = home.absolutePath,
            args = arrayOf("-c", launcher),
            env = arrayOf(
                "HOME=${home.absolutePath}",
                "TERM=xterm-256color",
                "PATH=/system/bin"
            ),
            scrollback = scrollbackRows(getSharedPreferences("settings", MODE_PRIVATE)),
            descriptor = SessionDescriptor.Ssh(
                id = id,
                label = server.label,
                serverId = server.id,
                host = server.host,
                port = server.port,
                user = server.user,
                keyId = server.keyId,
                startDir = request.startDir
            )
        )
    }

    private fun prepareLocal(request: SessionRequest.Local, id: String): PreparedSession? {
        val distro = request.distro
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val startInner = request.startDir
        val rootfsDir = DistroInstaller(applicationContext).getRootfsDir(distro)
        if (!rootfsDir.exists()) {
            showError(getString(R.string.session_distro_not_installed, distro))
            return null
        }

        DistroInstaller(applicationContext).refreshSizeCache(distro)
        DistroInstaller(applicationContext).refreshNetworkConfig(distro)
        repairRootfsOffMainThread(rootfsDir)
        // Must run before the launcher is written: it creates /root/.bashrc and
        // /root/.startup, and the launcher points ENV at the latter. Without this
        // the shell starts with no setup and no bash.
        writeShellConfigs(rootfsDir)
        // Ensure /tmp and executable binaries in rootfs (proot needs both)
        File(rootfsDir, "tmp").mkdirs()
        val busybox = File(rootfsDir, "bin/busybox")
        if (busybox.exists() && !busybox.canExecute()) {
            busybox.setExecutable(true, true)
        }
        // Also set bin/sh etc.
        for (name in listOf("sh", "ash", "bash")) {
            val f = File(rootfsDir, "bin/$name")
            if (f.exists() && !f.canExecute()) {
                f.setExecutable(true, true)
            }
        }

        val startHost = startInner
            ?.let { File(rootfsDir, it.removePrefix("/")) }?.absolutePath
            ?: filesDir.absolutePath

        // The termux:API bridge: the helper binary extracted into app storage
        // is bound into the guest, and the guest's scripts find it at the
        // bound path. Off on an ABI with no shipped helper, which is the
        // same as before the bridge existed rather than a new failure. Either
        // way the state is logged, so a session with a dead bridge says so.
        val apiDir = com.redtermapp.util.api.ApiHelper.ensureInstalled(applicationContext)
        val scriptsOk = com.redtermapp.util.api.ApiHelper.installGuestScripts(applicationContext, rootfsDir)
        if (apiDir != null) {
            if (scriptsOk) {
                com.redtermapp.util.AppLog.i(applicationContext, "api-bridge", "on: helper bound at ${com.redtermapp.util.api.ApiHelper.GUEST_BIND_TARGET} (session $id)")
            } else {
                com.redtermapp.util.AppLog.w(applicationContext, "api-bridge", "partial: helper bound at ${com.redtermapp.util.api.ApiHelper.GUEST_BIND_TARGET} but guest scripts could not all be written (session $id)")
            }
        } else {
            com.redtermapp.util.AppLog.w(applicationContext, "api-bridge", "off: no API helper available; the bridge is disabled for session $id")
        }

        val launchSh = ProotLaunch.writeLauncher(
            context = this,
            rootfsDir = rootfsDir,
            startInner = startInner,
            command = null,
            scriptName = launcherName(id),
            apiHostDir = apiDir?.absolutePath
        )
        // Read the bind back out of the file that was actually written, with
        // the state of both ends of the bridge: if the guest still cannot
        // see the helper, this line is the evidence of what proot received.
        if (apiDir != null) {
            val target = com.redtermapp.util.api.ApiHelper.GUEST_BIND_TARGET
            val bindLine = launchSh.readLines().firstOrNull { it.contains(target) }
            val helperFile = File(apiDir, com.redtermapp.util.api.ApiHelper.BINARY_NAME)
            com.redtermapp.util.AppLog.i(
                applicationContext, "api-bridge",
                "launcher: '${bindLine?.trim() ?: "NO BIND LINE"}'; host helper present=${helperFile.isFile}, guest target present=${File(rootfsDir, "usr/local/redterm").isDirectory} (session $id)"
            )
        }

        return PreparedSession(
            shell = "/system/bin/sh",
            cwd = startHost,
            args = arrayOf("-c", launchSh.absolutePath),
            // The launcher script exports everything the distro needs.
            env = emptyArray(),
            scrollback = scrollbackRows(prefs),
            descriptor = SessionDescriptor.Local(
                id = id,
                label = distro.replaceFirstChar { it.uppercase() },
                distro = distro,
                startDir = startInner
            )
        )
    }

    /**
     * The device's own shell: a plain native spawn of [DeviceShellLauncher.SHELL],
     * no rootfs, no proot, no install and no distro guard of any kind. The
     * environment is the process's own (which carries the PATH the platform
     * gave it) plus TERM and HOME, because a child with neither is a terminal
     * the user can open but not use.
     *
     * With no explicit start directory the shell starts in the app's own
     * [android.content.Context.getFilesDir]: `/` is read-only and the app's uid
     * cannot write to `/data/local/tmp` or `/system`, so a shell that starts
     * there cannot create a single file. `filesDir` always exists, is always
     * writable by the app, and needs no permission.
     *
     * When the optional toolkit is installed, the spawn goes through its
     * launcher instead: proot's loader execs bash out of app storage, which is
     * noexec on Android 12+. The toolkit is optional the way sftp and scp are:
     * a missing extraction falls back to the system shell and is logged, never
     * shown as an error, because the shell works either way.
     */
    private fun prepareDevice(request: SessionRequest.Device, id: String): PreparedSession {
        val cwd = if (request.startDir.isNullOrBlank()) {
            applicationContext.filesDir.absolutePath
        } else {
            DeviceShellLauncher.cwdFor(request.startDir)
        }
        val env = DeviceShellLauncher.envFor(
            System.getenv(),
            mapOf("TERM" to DeviceShellLauncher.TERM, "HOME" to cwd)
        )
        val descriptor = SessionDescriptor.Device(
            id = id,
            label = getString(R.string.device_shell_title),
            startDir = request.startDir
        )
        val scrollback = scrollbackRows(getSharedPreferences("settings", MODE_PRIVATE))
        val toolkitLauncher = com.redtermapp.util.DeviceToolkit.writeLauncher(applicationContext, id, cwd)
        return if (toolkitLauncher != null) {
            // The distro's proven shape: `sh -c <launcher>` with an empty
            // environment, the launcher exporting everything the child needs.
            // Passing the process environment instead left the child's PATH to
            // whatever the app happened to hold, and the exec of proot never
            // took over on device.
            AppLog.i(this, "device-shell", "session $id: bash via ${toolkitLauncher.name} in $cwd")
            PreparedSession(
                shell = DeviceShellLauncher.SHELL,
                cwd = cwd,
                args = arrayOf("-c", toolkitLauncher.absolutePath),
                env = emptyArray(),
                scrollback = scrollback,
                descriptor = descriptor
            )
        } else {
            AppLog.i(this, "device-shell", "session $id: ${DeviceShellLauncher.SHELL} in $cwd (no toolkit, system shell)")
            PreparedSession(
                shell = DeviceShellLauncher.SHELL,
                cwd = cwd,
                args = arrayOf(),
                env = env,
                scrollback = scrollback,
                descriptor = descriptor
            )
        }
    }

    /**
     * One launcher script per session.
     *
     * The name used to be fixed (`launch.sh`, `ssh-session.sh`), so opening a
     * second session rewrote the script the first one's `sh -c` was still
     * reading — a race that only shows up once two sessions overlap, and then the
     * older session runs whatever the newer one wanted.
     */
    private fun launcherName(sessionId: String): String = "launch-$sessionId.sh"

    /** The theme's terminal colours, for the paths that are not a theme switch. */
    private val terminalBg: Int
        get() = tc(R.attr.terminalBg, 0xFF1E1E2E.toInt())
    private val terminalFg: Int
        get() = tc(R.attr.terminalText, 0xFFCDD6F4.toInt())

    /**
     * Puts the theme onto the terminal.
     *
     * The view's background is not enough on its own: a session draws its text with
     * colours held in its own palette, inside the terminal library, and nothing the
     * layout sets reaches them. So the light theme set a light background under text
     * that was still light — a blank-looking terminal — and every other theme showed
     * the default palette whatever the app was themed to.
     *
     * Applied after every attach rather than once, because a palette belongs to a
     * session: switching to one that was started before the theme changed would
     * otherwise keep the colours it was launched with.
     */
    /**
     * Puts the current theme's palette onto [views].
     *
     * The view's background is not enough on its own: a session draws its text with
     * colours held in its own palette inside the terminal library, and nothing the
     * layout sets reaches them. So the light theme set a light background under text
     * that was still light — a blank-looking terminal — and every other theme kept the
     * library's default palette whatever the app was themed to.
     *
     * Takes the colours rather than reading them, because the theme-switch path
     * resolves them from a wrapped theme and from the custom-colour preferences, not
     * from this activity's own theme.
     */
    private fun applyTerminalColours(
        @androidx.annotation.ColorInt foreground: Int,
        @androidx.annotation.ColorInt background: Int,
        vararg views: com.termux.view.TerminalView
    ) {
        TerminalTheming.applyTerminalColours(foreground, background, *views)
    }

    /**
     * The recorders with a session in front of them and files with output in them.
     *
     * One recorder per recorded session: recording follows the session it was
     * started on, so a second session can be recorded at the same time and a
     * finished session leaves a finished file behind. Keys are identity, because
     * sessions are not compared by value.
     */
    private val recorders = java.util.IdentityHashMap<TerminalSession, FrameRecorder>()

    private val recorder by lazy { SessionRecorder(applicationContext) }

    /**
     * Starts or stops recording the session currently on screen.
     *
     * Recording used to be something armed for the *next* session, because the
     * capture ran inside the guest (`script`) and could not join a shell that was
     * already running. The capture is the emulator snapshot now, which needs
     * nothing from the session's insides, so the button does what every terminal
     * with a record button does: it records what is on screen, right now.
     */
    private fun toggleRecording() {
        val session = terminalView.mTermSession
        if (session == null) {
            Toast.makeText(this, R.string.record_no_session, Toast.LENGTH_SHORT).show()
            return
        }
        val button = findViewById<TextView>(R.id.panel_record)
        val recording = recorders[session]
        if (recording != null) {
            stopRecording(session, "stopped by hand")
            setCardButtonBg(button, false)
            Toast.makeText(this, R.string.recording_stopped_toast, Toast.LENGTH_SHORT).show()
            return
        }
        startRecording(session)
        setCardButtonBg(button, recorders[session] != null)
    }

    /**
     * Opens the recording file and captures the first frame immediately.
     *
     * The on-screen state at the moment recording starts belongs in the recording:
     * a prompt shown before any keystroke is still session output, and waiting for
     * a frame that may never come would leave an empty file behind when a session
     * ends before drawing anything. A screen with nothing on it encodes as no frame,
     * which is fine: the next drawn frame writes the whole screen.
     */
    private fun startRecording(session: TerminalSession) {
        val emulator = session.emulator ?: run {
            Toast.makeText(this, R.string.record_no_session, Toast.LENGTH_SHORT).show()
            return
        }
        val file = recorder.newFile(recordingLabel(session))
        val recording = try {
            FrameRecorder(file)
        } catch (e: java.io.IOException) {
            // The directory always exists (SessionRecorder.dir creates it); this is
            // a full volume or a denied filesystem, either of which the user should
            // hear about in words and this app should hear about in the log.
            AppLog.e(this, "recording", "could not open ${file.path}: ${e.message}")
            Toast.makeText(this, R.string.record_storage_unwritable, Toast.LENGTH_SHORT).show()
            return
        }
        recorders[session] = recording
        if (!recording.write(TerminalFrameEncoder.encode(emulator))) {
            stopRecording(session, "first frame failed: ${recording.lastError}")
            Toast.makeText(this, R.string.record_storage_unwritable, Toast.LENGTH_SHORT).show()
            return
        }
        AppLog.i(this, "recording", "started: ${file.name} (${recordingLabel(session)}); first frame written")
        Toast.makeText(this, R.string.recording_started_toast, Toast.LENGTH_SHORT).show()
    }

    /** The backend's per-frame hook for recording the session it is about to draw. */
    private fun onRecordFrame(session: TerminalSession) {
        val recording = recorders[session] ?: return
        val emulator = session.emulator ?: return
        if (recording.write(TerminalFrameEncoder.encode(emulator))) return
        // A recording that cannot write is stopped, not left spinning: the frames
        // already in the file stay usable...
        stopRecording(session, "frame write failed: ${recording.lastError}")
        setCardButtonBg(findViewById(R.id.panel_record), false)
        Toast.makeText(this, R.string.recording_stopped_toast, Toast.LENGTH_SHORT).show()
    }

    /** Where a recording's name comes from: the descriptor, not the editable name. */
    private fun recordingLabel(session: TerminalSession): String {
        val descriptor = sessionModel.descriptorFor(session)
        return when (descriptor) {
            is SessionDescriptor.Local -> descriptor.distro
            is SessionDescriptor.Ssh -> descriptor.host
            is SessionDescriptor.Device -> descriptor.label.ifBlank { "device-shell" }
            null -> session.mSessionName ?: "session"
        }
    }

    /**
     * Closes [session]'s recording, naming the reason in the log.
     *
     * A recording that captured nothing is deleted: an empty file in the
     * RecordingActivity list is a worse thing than no file, and "started, then
     * nothing ever drew" is a state the user never asked to keep.
     */
    private fun stopRecording(session: TerminalSession, why: String) {
        val recording = recorders.remove(session) ?: return
        recording.close()
        if (recording.frames == 0) {
            recorder.delete(recording.file)
            AppLog.d(this, "recording", "dropped ${recording.file.name}: no frames written ($why)")
            return
        }
        AppLog.i(
            this, "recording",
            "stopped: ${recording.file.name} (${recording.frames} frames, ${recording.bytes} bytes) — $why"
        )
    }

    private fun scrollbackRows(prefs: android.content.SharedPreferences): Int =
        intArrayOf(500, 1000, 2000, 3000, 5000, 7500, 10000, 15000, 20000, 30000)[
            prefs.getInt("scrollback", 4).coerceIn(0, 9)
        ]

    /**
     * Starts a session, whatever kind it is.
     *
     * This is the only path that adds a session, so an SSH session gets the same
     * font, theme, widget refresh and command handling a distro one does.
     */
    private fun createSession(request: SessionRequest) {
        val id = SessionDescriptor.newId()
        // Read before the branch: a smart cast does not survive a `when` that
        // assigns, so `request.command` would not resolve afterwards.
        val command = request.command
        when (request) {
            is SessionRequest.Local ->
                prepareLocal(request, id)?.let { attachSession(it, command) }
            is SessionRequest.Ssh -> createSshOrMoshSession(request, id, command)
            is SessionRequest.Device -> attachSession(prepareDevice(request, id), command)
        }
    }

    /**
     * Open every session a saved workspace names, in one tap: one distro shell
     * per distro key, one SSH session per saved server. A workspace is a
     * bundle, not a gate — a distro that was since uninstalled or a server that
     * was since deleted is skipped rather than failing the whole launch, and a
     * workspace that names nothing falls back to the default distro.
     */
    private fun openWorkspaceSessions(workspaceId: String) {
        val workspace = WorkspaceStore.get(this, workspaceId)
        if (workspace == null) {
            createSession(SessionRequest.Local(distroName))
            return
        }
        val servers = SshStore.load(this).associateBy { it.id }
        // A split launch is decided up front, on what the workspace *plans* to
        // open: exactly two live sessions, and the user asked for split. It is
        // consumed in attachSession once the second one is actually live.
        val planned = workspace.cleanDistros.size + workspace.serverIds.count { it in servers }
        pendingWorkspaceSplit = workspace.split && planned == 2
        var opened = 0
        for (distro in workspace.cleanDistros) {
            createSession(SessionRequest.Local(distro))
            opened++
        }
        for (serverId in workspace.serverIds) {
            val server = servers[serverId] ?: continue
            createSession(SessionRequest.Ssh(server, server.keyId))
            opened++
        }
        if (opened == 0) createSession(SessionRequest.Local(distroName))
    }

    /**
     * The size a mosh session is told about before the pty exists.
     *
     * TerminalView in v0.118.3 exposes no column/row getter -- `mEmulator` is package
     * private on the session and there is nothing on the view -- and there is no honest
     * way to measure a cell from here. So this is a seed, not an answer: the client asks
     * the pty for its real size on every SIGWINCH, and `TerminalSession` sends one as
     * soon as the view is laid out, so the first frame is corrected almost immediately.
     * Getting this exactly right would mean the emulator drawing at one size and then
     * reflowing, which is worse than starting from a conventional size.
     */
    private val MOSH_SEED_COLS = 80
    private val MOSH_SEED_ROWS = 24

    /**
     * Starts an SSH session, preferring mosh when the server asks for it.
     *
     * mosh's bootstrap opens an SSH connection of its own, runs `mosh-server new` on the
     * far end and reads back a port and a key, so it is seconds of blocking network work
     * and it may ask for a passphrase on the way. That cannot happen on the thread that
     * called this, so the session is attached when the answer arrives rather than before.
     *
     * **Falling back is not a failure path, it is the design.** mosh needs `mosh-server`
     * on the host and UDP 60000-61000 open to it, neither of which the app can arrange or
     * even see. A server that cannot do mosh still does ssh, and a user whose session
     * opened over the other protocol should be told which and why rather than left to
     * wonder why their phone never roamed.
     */
    private fun createSshOrMoshSession(request: SessionRequest.Ssh, id: String, command: String?) {
        val server = request.server.copy(keyId = request.keyId ?: request.server.keyId)

        // Asked for nothing, so go straight to ssh.
        //
        // This has to be its own check rather than one case in the `when` below. That
        // expression answers "if mosh is in play and cannot be had, say why" and returns
        // null both when the server never asked for mosh and when it asked and mosh is
        // fine — so a server with the toggle off could not be told apart from a ready
        // one, fell through to the bootstrap anyway, and every plain SSH session paid a
        // multi-second delay and could be handed a mosh session it never asked for.
        val wantsMosh = request.forceTransport == Transport.Mosh ||
            (request.forceTransport == null && server.useMosh)

        if (!wantsMosh) {
            // Same words as the mosh path. A session is not ready when the tap lands:
            // keys are read out of the store and the launcher is written on first use,
            // and none of that used to happen silently. But the slow part of an ssh
            // connect is none of that: the session does its TCP, key exchange and
            // authentication after it starts, and until then the terminal is blank.
            // So the overlay outlives the attach and the session's first drawn output
            // is what ends it — the same way a listing ends an SFTP overlay and a
            // handshake ends a mosh bootstrap's.
            val token = showConnecting(getString(R.string.ssh_connecting, server.label))
            Thread({
                val prepared = prepareSsh(request, id)
                runOnUiThread {
                    // A newer attempt superseded this one, or the user cancelled it:
                    // what this worker prepared belongs to a request that is no
                    // longer on screen, and hiding the overlay from here would hide
                    // the newer attempt's.
                    if (token != attemptGeneration) {
                        AppLog.i(this@TerminalActivity, "session", "discarding a cancelled attempt to reach ${server.label}")
                        return@runOnUiThread
                    }
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (prepared == null) {
                        // prepareSsh showed the failure before returning null.
                        hideConnecting()
                        return@runOnUiThread
                    }
                    watchConnect(attachSession(prepared, command))
                }
            }, "ssh-prepare").start()
            return
        }

            val token = showConnecting(getString(R.string.mosh_connecting, server.label))

        val moshUnavailableReason = when {
            !MoshNative.ensureLoaded(this) -> MoshNative.loadError ?: "mosh is not available"
            !MoshClient.ensureInstalled(this) -> MoshClient.installError ?: "mosh is not installed"
            else -> null
        }

        if (moshUnavailableReason != null) {
            AppLog.i(this, "mosh", "using ssh for ${server.label}: $moshUnavailableReason")
            // The ssh session the server is falling back to connects the way every
            // other one does, so it gets the same output-watched wait.
            prepareSsh(request, id)?.let { watchConnect(attachSession(it, command)) }
                ?: hideConnecting()
            return
        }

        Thread({
            val outcome = MoshBootstrap.connect(this, applicationContext, server, MOSH_SEED_COLS, MOSH_SEED_ROWS)
            runOnUiThread {
                // A newer attempt superseded this one, or the user cancelled it: the
                // bootstrap result belongs to a request that is no longer on screen,
                // and hiding the overlay from here would hide the newer attempt's.
                if (token != attemptGeneration) {
                    AppLog.i(this@TerminalActivity, "mosh", "discarding a cancelled attempt to reach ${server.label}")
                    return@runOnUiThread
                }
                if (isFinishing || isDestroyed) return@runOnUiThread
                when (outcome) {
                    is MoshBootstrap.Outcome.Ready -> {
                        AppLog.i(this, "mosh", "started a mosh session to ${server.host}:${outcome.endpoint.port}")
                        // The overlay covers the attach the same way it covers a plain
                        // ssh one, and ends on the session's first drawn output. There
                        // is no in-terminal progress line to cover this any more: the
                        // client used to print one and print nothing else until the
                        // first frame, which for a blocked UDP path is 20 s of blank
                        // screen saying neither "trying" nor hung.
                        val moshSession = prepareMosh(outcome.endpoint, request, id)
                        if (moshSession != null) {
                            watchConnect(attachSession(moshSession, command))
                        } else {
                            // The fallback is a plain ssh session again.
                            prepareSsh(request, id)?.let { watchConnect(attachSession(it, command)) }
                                ?: hideConnecting()
                        }
                    }
                    is MoshBootstrap.Outcome.Unavailable -> {
                        // Reported, because a silent fallback is indistinguishable from
                        // the preference having been ignored.
                        AppLog.i(this, "mosh", "using ssh for ${server.label}: ${outcome.reason}")
                        if (outcome.detail.isNotBlank()) {
                            AppLog.i(this, "mosh", "detail: ${outcome.detail.takeLast(600)}")
                        }
                        // Said out loud as well as logged. The session is about to look
                        // perfectly normal, and "mosh is not available on this server"
                        // arriving three seconds after the tap is the only chance to say
                        // why it is not being used.
                        android.widget.Toast.makeText(
                            this,
                            getString(R.string.mosh_fell_back, server.label, outcome.reason),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        // And the ssh session it falls back to is a connecting ssh
                        // session like any other.
                        prepareSsh(request, id)?.let { watchConnect(attachSession(it, command)) }
                            ?: hideConnecting()
                    }
                }
            }
        }, "mosh-bootstrap").start()
    }

    /**
     * Builds the session that runs the mosh client executable.
     *
     * The endpoint and the key go into the subprocess *environment*, never into the
     * command: the launcher is a file in app storage that gets written to a script and
     * logged on its way past, and the key is the one thing in this session that must
     * never reach a file.
     */
    private fun prepareMosh(
        endpoint: MoshBootstrap.Endpoint,
        request: SessionRequest.Ssh,
        id: String,
    ): PreparedSession? {
        val server = request.server.copy(keyId = request.keyId ?: request.server.keyId)
        val launcher = MoshClient.launcher(this, launcherName(id))
        if (launcher == null) {
            AppLog.e(this, "mosh", "no usable mosh launcher")
            return null
        }
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        return PreparedSession(
            shell = "/system/bin/sh",
            cwd = SshClient.homeDir(applicationContext).absolutePath,
            args = arrayOf("-c", launcher),
            env = MoshClient.environmentFor(
                applicationContext, endpoint, MOSH_SEED_COLS, MOSH_SEED_ROWS,
            ),
            scrollback = scrollbackRows(prefs),
            descriptor = SessionDescriptor.Ssh(
                id = id,
                label = server.label,
                serverId = server.id,
                host = server.host,
                port = server.port,
                user = server.user,
                keyId = server.keyId,
                startDir = request.startDir,
                useMosh = true,
            ),
        )
    }

    private fun attachSession(prepared: PreparedSession, command: String?): TerminalSession {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val backend = terminalBackend ?: TerminalBackend(terminalView, this).also {
            terminalBackend = it
            terminalView.setTerminalViewClient(it)
            wireBackend(it)
        }
        wireBackend(backend)

        val session = TerminalSession(
            prepared.shell, prepared.cwd,
            prepared.args, prepared.env,
            prepared.scrollback,
            backend
        )
        session.mSessionName = prepared.descriptor.label

        sessionModel.addSession(session, prepared.descriptor)

        // Font and colours before the attach, not after. TerminalView's renderer is
        // created by setTextSize() and setTypeface() and by nothing else, and
        // attachSession() calls updateSize() unconditionally — which reads the
        // renderer's font width, guarded only on the view having a width and height and
        // a session, and not on the renderer existing.
        //
        // That guard is what hid this. Attaching during onCreate happened before the
        // first layout, so getWidth() was 0, updateSize() returned immediately and a
        // null renderer was harmless. The other two attach paths in this file have
        // always set the font first for exactly that reason. mosh's bootstrap attaches
        // seconds after layout, the width is real by then, the guard passes, and the
        // renderer is read — so the latent ordering bug became a crash on entry.
        currentFontSize = prefs.getInt("font_size", 20)
        terminalView.setTextSize(currentFontSize)
        applyFontFromPrefs(prefs)
        applyTerminalColours(terminalFg, terminalBg, terminalView)

        terminalView.attachSession(session)
        terminalView.onScreenUpdated()
        supportActionBar?.title = prepared.descriptor.label

        terminalView.post {
            showImeWhenTerminalTapped(terminalView)
            terminalView.requestFocus()
            terminalView.isFocusableInTouchMode = true
        }

        updateDrawer()
        RedTermWidgetProvider.updateAll(this)
        if (command != null) runCommand(command)
        return session
    }

    /**
     * Offers a new session for a distro *or* a saved server.
     *
     * Picking one that is already open still starts a second, independent
     * session; that is what makes concurrent sessions possible, and it is why the
     * open count is shown next to each entry rather than the entry being hidden.
     */
    private fun promptForNewSession() {
        val installed = DistroInstaller(applicationContext).getInstalledDistros()
        val servers = SshStore.load(this)
        if (installed.isEmpty() && servers.isEmpty()) {
            // Nothing installed and no server to reach: the device shell is the
            // one thing that is always there, so go straight to it.
            createSession(SessionRequest.Device())
            return
        }
        // With nothing to choose between there is no question to ask. Skipping the
        // dialog is only safe when the single option is unambiguous.
        if (installed.isEmpty() && servers.size == 1) {
            startServerSession(servers.first())
            return
        }

        val options = mutableListOf<SessionRequest>()
        val labels = mutableListOf<String>()
        val openDevice = sessions.count { sessionModel.descriptorFor(it) is SessionDescriptor.Device }
        labels.add(
            if (openDevice > 0) {
                resources.getQuantityString(R.plurals.session_option_with_open, openDevice, getString(R.string.device_shell_title), openDevice)
            } else {
                getString(R.string.session_option_device_shell)
            }
        )
        options.add(SessionRequest.Device())
        for (name in installed) {
            val open = sessions.count { sessionModel.descriptorFor(it) is SessionDescriptor.Local &&
                (sessionModel.descriptorFor(it) as SessionDescriptor.Local).distro.equals(name, true) }
            labels.add(
                if (open > 0) {
                    resources.getQuantityString(R.plurals.session_option_with_open, open, name, open)
                } else {
                    name.replaceFirstChar { it.uppercase() }
                }
            )
            options.add(SessionRequest.Local(distro = name))
        }
        for (server in servers) {
            val open = sessions.count { sessionModel.descriptorFor(it) is SessionDescriptor.Ssh &&
                (sessionModel.descriptorFor(it) as SessionDescriptor.Ssh).serverId == server.id }
            val key = SshKeyStore.boundKey(this, server)
            val suffix = getString(
                if (key != null) R.string.ssh_server_key else R.string.ssh_server_no_key,
                key?.label ?: ""
            )
            labels.add(
                if (open > 0) {
                    resources.getQuantityString(
                        R.plurals.session_option_with_open_and_key, open, server.label, suffix, open
                    )
                } else {
                    getString(R.string.session_option_with_key, server.label, suffix)
                }
            )
            options.add(SessionRequest.Ssh(server))
        }

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.new_session)
            .setItems(labels.toTypedArray()) { _, which -> createSession(options[which]) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * Starts a session for [server], asking which key to use when the answer is
     * ambiguous.
     *
     * A server with no key bound still has an obvious choice when exactly one key
     * exists, and none at all when there are none: a password server works fine
     * without a key, so that case connects straight away.
     */
    private fun startServerSession(server: SshStore.Server, keyId: String? = null) {
        val bound = keyId ?: server.keyId
        if (bound != null) {
            createSession(SessionRequest.Ssh(server, keyId = bound))
            return
        }
        val keys = SshKeyStore.load(this)
        if (keys.size != 1) {
            if (keys.isEmpty()) {
                createSession(SessionRequest.Ssh(server, keyId = null))
                return
            }
            val labels = keys.map { it.label } + getString(R.string.ssh_key_none)
            val ids: List<String?> = keys.map { it.id } + null
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(getString(R.string.ssh_choose_key_for, server.label))
                .setItems(labels.toTypedArray()) { _, which ->
                    createSession(SessionRequest.Ssh(server, keyId = ids[which]))
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        createSession(SessionRequest.Ssh(server, keyId = keys.first().id))
    }

    /**
     * Types a command into the freshly attached session. The trailing newline is
     * left off so the user can read it before it runs.
     */
    private fun runCommand(command: String) {
        val session = sessions.getOrNull(currentIndex) ?: return
        terminalView.postDelayed({
            // The session may have been closed in the meantime.
            if (session in sessions) TerminalBackend.pasteToSession(session, command)
        }, POST_COMMAND_DELAY_MS)
    }

    private fun switchToSession(index: Int) {
        if (index !in sessions.indices || index == currentIndex) return
        sessionModel.switchToSession(index)
        terminalView.attachSession(sessions[index])
        terminalView.onScreenUpdated()
        supportActionBar?.title = sessionLabel(sessions[index])
        updateDrawer()
        // A visible quick panel keeps its record button truthful: each session is
        // recorded separately or not at all, so the button tracks the switch.
        findViewById<TextView>(R.id.panel_record).let { setCardButtonBg(it, isRecordingCurrentSession()) }
    }

    private fun handleSessionFinished(finishedSession: TerminalSession) {
        // A connect-watched session that died without producing a line — a refused TCP
        // connect can arrive as a process exit with no output at all — must not leave
        // the overlay up waiting for output that is never coming.
        if (finishedSession === connectWatchSession) {
            stopConnectWatch()
            hideConnecting()
        }
        // A recording ends with the session that made it, so the file is closed
        // before the session leaves the list and stops being reachable.
        stopRecording(finishedSession, "ended with its session")
        // A local session closed from the drawer: removeSession already dropped it from
        // [sessions], so the indexOf below would return -1 and skip the refresh. Its distro
        // was captured in closeSession, and its process has now exited here, so refresh it
        // now and update the widget once the background scan has written the new size.
        closedLocalDistros.remove(finishedSession)?.let { distro ->
            DistroInstaller(applicationContext).refreshSizeCache(distro) {
                runOnUiThread {
                    RedTermWidgetProvider.updateAll(applicationContext)
                    reRenderDistroSizeIfOurs(distro)
                }
            }
        }
        val idx = sessions.indexOf(finishedSession)
        if (idx < 0) return
        // Read before the session is dropped: this is the only place its descriptor is
        // known, and branching on the display name instead is how the warning below
        // ended up unreachable for every saved server.
        val descriptor = sessionModel.descriptorFor(finishedSession)
        val status = try {
            finishedSession.exitStatus
        } catch (_: Exception) {
            -1
        }
        sessionModel.removeSession(idx)

        // A distro session is where packages get installed, so when its process exits the
        // rootfs may have grown: refresh that distro's size cache, or Home, settings and
        // the widget keep showing the pre-session figure until the next session start.
        (descriptor as? SessionDescriptor.Local)?.let { local ->
            DistroInstaller(applicationContext).refreshSizeCache(local.distro) {
                runOnUiThread {
                    RedTermWidgetProvider.updateAll(applicationContext)
                    reRenderDistroSizeIfOurs(local.distro)
                }
            }
        }

        // A session we closed on purpose is not a session that failed.
        //
        // TerminalSession.finishIfRunning() kills the process, so closing one arrives here
        // with status -9, and every deliberate close — reconnecting over the other
        // transport, closing a pane — turned into an error dialog reporting the kill the
        // user had just asked for. The entry is consumed here, so it can only ever
        // suppress the one exit it was created for.
        var holdOpen = false
        if (descriptor != null && deliberatelyClosed.remove(descriptor.id)) {
            AppLog.d(this, "session", "closed \"${descriptor.label}\" on purpose; not an error")
        } else if (descriptor is SessionDescriptor.Ssh && status != 0) {
            if (descriptor.useMosh && status == MOSH_EXIT_NO_REPLY) {
                // The session never functioned, so there is nothing for the user to be
                // doing and the question is how a working one opens instead. The
                // dialog decides that; the activity must not fold up behind it.
                explainMoshNoReply(descriptor, finishedSession)
                holdOpen = true
            } else {
                reportSshExit(descriptor, status)
            }
        }
        if (splitActive) {
            exitSplit()
        }
        if (sessions.isEmpty()) {
            // holdOpen skips only the close: the split teardown, the drawer and the
            // widget above run either way, and a hung-up session that stays out of
            // every list is the point of them.
            if (!holdOpen) {
                finish()
            }
        } else {
            terminalView.attachSession(sessions[currentIndex])
            terminalView.onScreenUpdated()
            supportActionBar?.title = currentSessionLabel()
            updateDrawer()
        }
        RedTermWidgetProvider.updateAll(this)
    }

    /**
     * Says why an ssh session ended, because the terminal it was running in is
     * usually gone by the time it does and "it just closed" tells the user nothing.
     */
    /** The shim's exit code for "nothing ever came back". See redterm_mosh_main.cpp. */
    private val MOSH_EXIT_NO_REPLY = 4

    /**
     * mosh-server started, and no UDP reply ever arrived.
     *
     * This is what a blocked UDP path looks like, and it is the common one: a cloud
     * server's firewall allows TCP 22 for ssh and nothing else, so the bootstrap
     * succeeds perfectly and the session that follows is silent. Tailscale or any other
     * overlay network makes the same server work, which is exactly why it is confusing
     * enough to be worth naming rather than reporting as an exit status.
     *
     * A working terminal is opened either way. The only question left for the user is
     * whether to keep asking for mosh next time.
     */
    private fun explainMoshNoReply(descriptor: SessionDescriptor.Ssh, failedSession: TerminalSession) {
        val server = SshStore.load(this).firstOrNull { it.id == descriptor.serverId }
        val host = server?.host ?: descriptor.host
        // The report on screen promises "Press Enter ... and open one over SSH". Enter
        // is answered by openSshAfterFailedMosh, armed here for every dismissal that
        // did not already open a working session — cancel, back, or tapping outside.
        // Taking no action leaves a dead terminal that eats keys, which is exactly the
        // expectation the user read.
        var opensSsh = false
        val baseMessage = getString(R.string.mosh_no_reply, host)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.mosh_no_reply_title)
            .setMessage(baseMessage)
            // Opens a working session now, and stops asking for mosh on this server.
            .setPositiveButton(R.string.mosh_stop_trying) { _, _ ->
                opensSsh = true
                setServerMosh(descriptor, false)
                reopenOverSsh(descriptor)
            }
            // Opens a working session but leaves the preference alone, for a network
            // that blocks UDP today and may not tomorrow.
            .setNeutralButton(R.string.mosh_use_ssh_this_time) { _, _ ->
                opensSsh = true
                reopenOverSsh(descriptor)
            }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener {
                if (!opensSsh) {
                    failedMoshSession = failedSession
                    failedMoshDescriptor = descriptor
                }
            }
            .show()

        // While the user reads, probe the UDP path in the background. The two
        // causes above are a guess until the probe says which one is real; the
        // remedy for a blocked path is not the one for an open one, so the
        // verdict is appended to the message that is already on screen.
        Thread({
            val signal = com.redtermapp.util.UdpHoleProbe.probe(host, 2_500L)
            val verdict = com.redtermapp.util.MoshUdpProbe.classify(signal)
            runOnUiThread {
                if (dialog.isShowing) {
                    dialog.setMessage(
                        baseMessage + "\n\n" +
                            com.redtermapp.util.MoshUdpProbe.suggestion(verdict, host)
                    )
                }
            }
        }, "mosh-udp-probe").apply { isDaemon = true }.start()
    }

    /** The dead mosh session still on screen, and the answer Enter owes it. */
    private var failedMoshSession: TerminalSession? = null
    private var failedMoshDescriptor: SessionDescriptor.Ssh? = null

    /**
     * The "press Enter" of the failure report.
     *
     * Armed only when the dialog was dismissed without opening a working session, and
     * answered only by a keypress aimed at the session the report belongs to: a live
     * session must keep behaving like a terminal, and a session replaced in the view
     * must not inherit the dead one's promise.
     */
    private fun openSshAfterFailedMosh(session: TerminalSession): Boolean {
        if (session !== failedMoshSession || session.isRunning) return false
        val descriptor = failedMoshDescriptor ?: return false
        failedMoshSession = null
        failedMoshDescriptor = null
        AppLog.i(this, "mosh", "enter on the failed session; opening ${descriptor.host} over ssh")
        reopenOverSsh(descriptor)
        return true
    }

    private fun setServerMosh(descriptor: SessionDescriptor.Ssh, useMosh: Boolean) {
        val servers = SshStore.load(this).toMutableList()
        val index = servers.indexOfFirst { it.id == descriptor.serverId }
        if (index < 0) return
        servers[index] = servers[index].copy(useMosh = useMosh)
        SshStore.save(this, servers)
        AppLog.i(this, "mosh", "mosh turned ${if (useMosh) "on" else "off"} for ${servers[index].label}")
    }

    /** Opens the same server over ssh, without changing its saved preference. */
    private fun reopenOverSsh(descriptor: SessionDescriptor.Ssh) {
        val server = SshStore.load(this).firstOrNull { it.id == descriptor.serverId }
            ?: SshStore.Server(
                descriptor.serverId, descriptor.label, descriptor.host,
                descriptor.port, descriptor.user, descriptor.keyId,
            )
        createSession(
            SessionRequest.Ssh(
                server = server,
                keyId = descriptor.keyId,
                forceTransport = Transport.Ssh,
            )
        )
    }

    private fun reportSshExit(descriptor: SessionDescriptor.Ssh, status: Int) {
        val server = SshStore.load(this).firstOrNull { it.id == descriptor.serverId }
        val reason = when {
            status == 255 -> getString(R.string.ssh_session_refused)
            descriptor.useMosh -> getString(R.string.mosh_session_ended, status)
            else -> getString(R.string.ssh_session_ended, status)
        }
        val where = server?.let { getString(R.string.ssh_session_where, it.label) } ?: ""
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            AlertDialog.Builder(this@TerminalActivity)
                .setTitle(R.string.ssh_session_ended_title)
                .setMessage("$reason\n\n$where")
                .setPositiveButton(R.string.ok, null)
                .show()
        }
    }

    /**
     * Descriptor ids of sessions this activity closed on purpose.
     *
     * Bounded by the number of sessions in flight and consumed on the exit that follows
     * each one, so it cannot grow and cannot mask a later genuine failure.
     */
     private val deliberatelyClosed = HashSet<String>()

     /**
      * Distro of a local session closed from the drawer, keyed by the session. Its process is
      * killed by removeSession before its exit callback can find it in [sessions], so the distro
      * is captured here and the size cache refreshed in handleSessionFinished instead.
      */
     private val closedLocalDistros = HashMap<TerminalSession, String>()

    /**
     * The connecting overlay. Built against the drawer so the scrim also covers the
     * navigation drawer; the shared class owns the details.
     */
    private val connecting by lazy { ConnectingOverlay(this, drawerLayout) }

    /**
     * Bumped at the start of every connect attempt and again by Cancel; a worker
     * attaches only when the token it took is still the newest.
     *
     * The thread doing the work cannot be interrupted usefully -- it is inside a
     * blocking ssh call -- so cancelling is about the *result*, not the attempt.
     * A single shared abandoned-flag cannot tell attempts apart: a stalled attempt
     * cancelled by the user goes on to pass the reset flag a newer attempt began,
     * and no later callback exists to consume it then. The server's own
     * `mosh-server` times out on its side if no client ever arrives, which is the
     * same thing that happens when the phone goes to sleep mid-connect.
     */
    private var attemptGeneration = 0

    /** Returns the token this attempt's worker must still see to attach. */
    private fun showConnecting(message: String): Int {
        val token = ++attemptGeneration
        // A fresh attempt starts with nothing being watched: the previous wait has
        // no later callback that would consume it, and its watched session's first
        // output would end an overlay that now belongs to a different attempt —
        // as would cancelling, which would otherwise end a session from an
        // attempt the user is not looking at.
        stopConnectWatch()
        connecting.show(message) {
            // Invalidate this attempt only; a newer one has already superseded it.
            if (attemptGeneration == token) attemptGeneration++
            // Cancelling the wait also ends a session the overlay already sits on,
            // so cancelling cannot leave one running behind the scrim. It is closed
            // on purpose — the kill arrives as status -9, which without the entry
            // becomes a failure dialog for the cancel the user just chose.
            connectWatchSession?.let { watched ->
                stopConnectWatch()
                sessionModel.descriptorFor(watched)?.let { deliberatelyClosed.add(it.id) }
                watched.finishIfRunning()
            }
            AppLog.i(this@TerminalActivity, "session", "connection attempt abandoned")
        }
        return token
    }

    private fun hideConnecting() {
        connecting.hide()
    }

    // The session whose first drawn output stops the connecting overlay, and the cap
    // that stops it instead when nothing ever arrives. A plain ssh connect does its
    // real work — TCP, key exchange, authentication — after the session process starts,
    // during which the terminal is blank; prepareSsh only picks keys and writes a
    // launcher, so an overlay that ends there covers the wrong interval. The library's
    // onTextChanged fires only when the process appends to the emulator, so the first
    // one after attach is the banner, the prompt, or ssh's own question — and an ssh
    // session may prompt in the terminal for a passphrase, which the overlay must not
    // be covering by then, which is the same reason the cap is needed: a connect that
    // produces no output must not trap the user behind a message for ever.
    private var connectWatchSession: TerminalSession? = null
    private val connectWatchTimedOut = Runnable {
        connectWatchSession = null
        hideConnecting()
    }

    private fun watchConnect(session: TerminalSession) {
        stopConnectWatch()
        connectWatchSession = session
        // Bounded: a TCP connect itself usually times out in ssh's own window and does
        // report, but nothing here guarantees the session will ever say anything.
        terminalView.postDelayed(connectWatchTimedOut, 30_000L)
    }

    private fun stopConnectWatch() {
        connectWatchSession = null
        terminalView.removeCallbacks(connectWatchTimedOut)
    }

    // Rewritten in place on the same callback. The overlay swallows touches, so nothing
    // the user does — no paste, no keystroke — can produce this while the wait is on.
    private fun onConnectWatchOutput(session: TerminalSession) {
        if (session === connectWatchSession) {
            stopConnectWatch()
            hideConnecting()
        }
    }

    private var splitActive = false
    private var splitBackend: TerminalBackend? = null
    private var splitLeftBackend: TerminalBackend? = null
    private val splitViewSession = mutableMapOf<com.termux.view.TerminalView, TerminalSession>()

    /**
     * A workspace asked to open split: set before its sessions are created and
     * consumed when the last one attaches. Checked in [attachSession] rather
     * than watched from a coroutine, because that is the exact moment a
     * session is live — the same moment a split needs two of them.
     */
    private var pendingWorkspaceSplit = false

    private fun toggleSplit() {
        if (splitActive) {
            exitSplit()
            return
        }
        if (sessions.size < 2) {
            Toast.makeText(this, "Open a second session to use split view", Toast.LENGTH_SHORT).show()
            return
        }
        enterSplit()
    }

    /** Puts the two current sessions side by side. No-ops unless both exist. */
    private fun enterSplit() {
        if (splitActive || sessions.size < 2) return
        splitActive = true
        val container = findViewById<LinearLayout>(R.id.split_container)
        val left = findViewById<com.termux.view.TerminalView>(R.id.terminal_view_left)
        val right = findViewById<com.termux.view.TerminalView>(R.id.terminal_view_right)
        val secondaryIdx = (currentIndex + 1) % sessions.size

        terminalView.visibility = View.GONE
        findViewById<View>(R.id.search_highlight_overlay).visibility = View.GONE
        container.visibility = View.VISIBLE

        val lb = TerminalBackend(left, this).also {
            splitLeftBackend = it
            wireBackend(it)
            it.onTap = { splitSelect(left) }
        }
        val rb = TerminalBackend(right, this).also {
            splitBackend = it
            wireBackend(it)
            it.onTap = { splitSelect(right) }
        }
        sessions[currentIndex].updateTerminalSessionClient(lb)
        sessions[secondaryIdx].updateTerminalSessionClient(rb)
        left.setTerminalViewClient(lb)
        right.setTerminalViewClient(rb)
        TerminalBackend.splitViews.clear()
        TerminalBackend.splitViews.add(left)
        TerminalBackend.splitViews.add(right)
        splitViewSession[left] = sessions[currentIndex]
        splitViewSession[right] = sessions[secondaryIdx]

        val bg = tc(R.attr.terminalBg, 0xFF1E1E2E.toInt())
        for (view in listOf(left, right)) {
            view.attachSession(splitViewSession[view])
            view.onScreenUpdated()
            view.setTextSize(currentFontSize)
            view.setBackgroundColor(bg)
            applyFontToView(view, getSharedPreferences("settings", MODE_PRIVATE))
            // Without this the panes are unreachable by touch: tapping one does
            // nothing, so the keyboard could only ever be raised for the main
            // view and a split session could not be typed into at all.
            showImeWhenTerminalTapped(view)
        }
        left.requestFocus()
        updateSplitButton()
    }

    private fun exitSplit() {
        if (!splitActive) return
        splitActive = false
        val container = findViewById<LinearLayout>(R.id.split_container)
        splitViewSession.clear()
        TerminalBackend.splitViews.clear()
        splitBackend = null
        splitLeftBackend = null
        for (s in sessions) {
            terminalBackend?.let { s.updateTerminalSessionClient(it) }
        }
        container.visibility = View.GONE
        terminalView.visibility = View.VISIBLE
        findViewById<View>(R.id.search_highlight_overlay).visibility = View.VISIBLE
        if (sessions.isNotEmpty()) {
            terminalView.attachSession(sessions[currentIndex])
            terminalView.onScreenUpdated()
        }
        terminalView.requestFocus()
        updateSplitButton()
    }

    private fun splitSelect(view: com.termux.view.TerminalView) {
        val s = splitViewSession[view] ?: return
        val idx = sessions.indexOf(s)
        if (idx < 0 || idx == currentIndex) return
        sessionModel.switchToSession(idx)
        supportActionBar?.title = sessionLabel(s)
        updateDrawer()
    }

    private fun updateSplitButton() {
        setCardButtonBg(findViewById<TextView>(R.id.panel_split), splitActive)
    }

    private fun focusedSplitView(): com.termux.view.TerminalView? {
        if (!splitActive) return null
        val left = findViewById<com.termux.view.TerminalView>(R.id.terminal_view_left)
        val right = findViewById<com.termux.view.TerminalView>(R.id.terminal_view_right)
        return if (right.hasFocus()) right else left
    }

    /** Every terminal view on screen, split panes included. */
    private fun allTerminalViews(): List<com.termux.view.TerminalView> {
        val views = mutableListOf(terminalView)
        if (splitActive) {
            views.add(findViewById<com.termux.view.TerminalView>(R.id.terminal_view_left))
            views.add(findViewById<com.termux.view.TerminalView>(R.id.terminal_view_right))
        }
        return views.filter { it.id != View.NO_ID }
    }

    private fun focusedBackend(): TerminalBackend? {
        if (!splitActive) return terminalBackend
        val right = findViewById<com.termux.view.TerminalView>(R.id.terminal_view_right)
        return if (right.hasFocus()) splitBackend else splitLeftBackend
    }

    private fun closeSession(index: Int) {
        if (sessions.size <= 1) return
        val descriptor = sessionModel.descriptorFor(sessions.getOrNull(index))
        descriptor?.let { deliberatelyClosed.add(it.id) }
        (descriptor as? SessionDescriptor.Local)?.let { local ->
            sessions.getOrNull(index)?.let { closedLocalDistros[it] = local.distro }
        }
        sessionModel.removeSession(index)
        if (currentIndex >= 0) {
            terminalView.attachSession(sessions[currentIndex])
            terminalView.onScreenUpdated()
        }
        updateDrawer()
    }

    private fun updateDrawer() {
        findViewById<TextView>(R.id.session_count).text = getString(R.string.session_count_format, sessions.size)
        sessionListContainer.removeAllViews()
        if (sessions.isEmpty()) {
            sessionListContainer.addView(TextView(this).apply {
                text = getString(R.string.no_sessions)
                setTextColor(0xFF6C7086.toInt())
                textSize = 13f
                setPadding(16, 20, 16, 20)
            })
            return
        }
        for (i in sessions.indices) {
            val bgColor = if (i == currentIndex)
                tc(R.attr.extraKeysBg, 0xFF181825.toInt())
            else 0
            // Two sessions of the same distro or the same server are normal now,
            // so the row says which one is which: a distro name or a host under
            // the user's label.
            val detail = when (val d = sessionModel.descriptorFor(sessions[i])) {
                is SessionDescriptor.Local -> d.distro
                is SessionDescriptor.Ssh -> "${SshLaunchOptions.target(d.host, d.user)}:${d.port}"
                is SessionDescriptor.Device -> d.startDir.orEmpty()
                else -> distroName
            }
            val card = com.google.android.material.card.MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(4, 4, 4, 4) }
                setCardBackgroundColor(bgColor)
                radius = 10f
                cardElevation = 0f
                setOnClickListener { switchToSession(i); drawerLayout.closeDrawers() }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(12, 10, 8, 10)
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                        addView(TextView(context).apply {
                            text = sessionLabel(sessions[i]).ifBlank { "session ${i + 1}" }
                            setTextColor(tc(R.attr.terminalText, 0xFFCDD6F4.toInt()))
                            textSize = 13f
                        })
                        addView(TextView(context).apply {
                            text = detail
                            setTextColor(0xFF6C7086.toInt())
                            textSize = 11f
                        })
                        setOnLongClickListener { renameSession(i); true }
                    })
                    val dotSize = dp(12)
                    addView(android.view.View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                            gravity = Gravity.CENTER
                            setMargins(0, 0, dp(12), 0)
                        }
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            if (i == currentIndex) {
                                setColor(0xFFA6E3A1.toInt())
                            } else {
                                setColor(0x00000000)
                                setStroke(dp(2), 0xFF6C7086.toInt())
                            }
                        }
                    })
                    addView(ImageView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply { gravity = Gravity.CENTER }
                        setImageDrawable(
                            androidx.appcompat.content.res.AppCompatResources.getDrawable(
                                context, android.R.drawable.ic_menu_close_clear_cancel
                            )
                        )
                        imageTintList = android.content.res.ColorStateList.valueOf(0xFF6C7086.toInt())
                        setOnClickListener { closeSession(i) }
                        setPadding(0, 0, 0, 0)
                    })
                })
            }
            sessionListContainer.addView(card)
        }
    }

    private fun exportCurrentOutput() {
        // The focused pane, not the current session: with split view open those
        // can be different, and exporting the other one is not what "export" means.
        val s = focusedSession() ?: return
        drawerLayout.closeDrawers()
        Thread {
            try {
                val text = s.emulator.getScreen().getTranscriptText()
                var dir = File(
                    android.os.Environment.getExternalStorageDirectory(), "RedTerm/exports"
                )
                dir.mkdirs()
                if (!dir.exists()) dir = File(filesDir, "exports").apply { mkdirs() }
                // Named after the session, which for an SSH session used to come
                // out as "alpine-<millis>.txt" because distroName was the fallback.
                val f = File(dir, "${exportStem(s)}-${System.currentTimeMillis()}.txt")
                f.writeText(text)
                runOnUiThread {
                    Toast.makeText(this, "Exported: ${f.absolutePath}", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun copySelectedText() {
        if (terminalView.isSelectingText) {
            val text = terminalView.getSelectedText()
            if (!text.isNullOrEmpty()) {
                val clip = getSystemService(android.content.ClipboardManager::class.java)
                clip.setPrimaryClip(android.content.ClipData.newPlainText("terminal", text))
                terminalView.stopTextSelectionMode()
                Toast.makeText(this, "Copied ${text.length} chars", Toast.LENGTH_SHORT).show()
                return
            }
        }
        session?.let {
            val text = it.emulator.getScreen().getTranscriptText()
            val clip = getSystemService(android.content.ClipboardManager::class.java)
            clip.setPrimaryClip(android.content.ClipData.newPlainText("terminal", text))
            Toast.makeText(this, "Copied entire output (${text.length} chars)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pasteClipboard() {
        val clip = getSystemService(android.content.ClipboardManager::class.java)
        val text = clip.primaryClip?.getItemAt(0)?.text?.toString() ?: return
        TerminalBackend.pasteToSession(focusedSession() ?: session, text)
    }

    private fun showError(msg: String) {
        // The ssh session is prepared on a worker, and a failure there surfaces path:
        // every reader of this method touches the terminal view, which belongs to the
        // main thread. Hopping here keeps a worker's failure looking like any other.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread { showError(msg) }
            return
        }
        val errorFile = File(cacheDir, "opencode_error.txt")
        errorFile.writeText(msg)

        terminalView.setTextSize(14)
        applyTerminalColours(terminalFg, terminalBg, terminalView)
        val backend = TerminalBackend(terminalView, this)
        terminalView.setTerminalViewClient(backend)
        val s = TerminalSession(
            "/system/bin/toybox", filesDir.absolutePath,
            arrayOf("cat", errorFile.absolutePath), emptyArray(),
            TerminalEmulator.DEFAULT_TERMINAL_TRANSCRIPT_ROWS, backend
        )
        s.mSessionName = "Error"
        terminalView.attachSession(s)
        terminalView.onScreenUpdated()
        terminalView.post { terminalView.requestFocus() }
    }

    /**
     * Starts the service that keeps sessions alive — but only when the user has asked
     * for that. With the switch off the app must behave like an ordinary app, so no
     * foreground service and no notification, and the process is reclaimed whenever
     * Android feels like reclaiming it.
     */
    private fun startForegroundService() {
        if (sessions.isEmpty()) return
        if (!com.redtermapp.service.SessionKeepAwake.shouldRunPersistent(this)) return
        try {
            ContextCompat.startForegroundService(this, Intent(this, TerminalService::class.java))
        } catch (e: Exception) {
            android.util.Log.e("TerminalActivity", "Foreground service failed", e)
        }
    }

    override fun onResume() {
        super.onResume()
        startForegroundService()
        if (!com.redtermapp.util.StoragePermission.isAccessible(this)) {
            val prefs = getSharedPreferences("settings", MODE_PRIVATE)
            val lastAsk = prefs.getLong("storage_ask_time", 0L)
            if (System.currentTimeMillis() - lastAsk > 8000) {
                prefs.edit { putLong("storage_ask_time", System.currentTimeMillis()) }
                com.redtermapp.util.StoragePermission.requestAccess(this)
            }
        }
        terminalView.requestFocus()
        terminalView.onScreenUpdated()
        titleHandler.postDelayed(titleRunnable, 1000)
        RedTermWidgetProvider.updateAll(this)
    }

    override fun onPause() {
        titleHandler.removeCallbacks(titleRunnable)
        super.onPause()
    }

    private fun updateCwdTitle() {
        val s = session ?: return
        // currentSessionLabel, not sessionLabel: this runs on every cwd poll, so the
        // transport suffix has to be part of what it compares or the title silently
        // loses it the first time the remote changes directory.
        val title = currentSessionLabel()
        if (supportActionBar?.title != title) {
            supportActionBar?.title = title
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A saved-server request always starts another session: the point of
        // pressing Connect on a server that is already open is to get a second
        // one, and the first keeps running.
        intent.sshServerRequest()?.let { request ->
            createSession(SessionRequest.Ssh(request.server, keyId = request.keyId))
            terminalView.requestFocus()
            return
        }
        val deviceShell = intent.getBooleanExtra(EXTRA_DEVICE_SHELL, false)
        val newDir = intent.getStringExtra(EXTRA_START_DIR)
        if (deviceShell) {
            // The same reuse rule the distros get: an explicit directory gets its
            // own session, and without one an open device shell is simply
            // re-attached rather than duplicated.
            val existing = if (newDir == null) {
                sessions.indexOfFirst { sessionModel.descriptorFor(it) is SessionDescriptor.Device }
            } else -1
            if (existing >= 0) {
                switchToSession(existing)
                showImeWhenTerminalTapped(terminalView)
                terminalView.requestFocus()
                return
            }
            createSession(SessionRequest.Device(newDir, intent.getStringExtra(EXTRA_COMMAND)?.trim()?.takeIf { it.isNotEmpty() }))
            terminalView.requestFocus()
            return
        }
        val newDistro = intent.getStringExtra(EXTRA_DISTRO) ?: return

        // An explicit directory (for example "open terminal here" from the file
        // browser) always gets its own session so the user lands where they
        // asked. Otherwise reuse that distro's existing session if there is one.
        if (newDir == null) {
            val existing = sessions.indexOfFirst { s ->
                val d = sessionModel.descriptorFor(s)
                d is SessionDescriptor.Local && d.distro.equals(newDistro, ignoreCase = true)
            }
            if (existing >= 0) {
                switchToSession(existing)
                showImeWhenTerminalTapped(terminalView)
                terminalView.requestFocus()
                return
            }
        }
        createSession(
            SessionRequest.Local(
                distro = newDistro,
                startDir = newDir,
                command = intent.getStringExtra(EXTRA_COMMAND)?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
        terminalView.requestFocus()
    }

    override fun onDestroy() {
        stopConnectWatch()
        hideConnecting()
        // Sessions survive process death; a recording is still-frame-per-frame writing
        // that stops being driven the moment no view is attached to its session. Every
        // open one is closed here, so the files on disk stay complete and valid.
        for (session in sessions.toList()) stopRecording(session, "activity destroyed")
        RedTermWidgetProvider.updateAll(this)
        unregisterReceiver(nightReceiver)
        if (sessions.isEmpty()) {
            stopService(Intent(this, TerminalService::class.java))
        }
        terminalBackend?.onSessionFinished = null
        terminalBackend = null
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.action == android.view.MotionEvent.ACTION_DOWN && ev.y < 100 && ev.rawY < 400) {
            val prefs = getSharedPreferences("settings", MODE_PRIVATE)
            if (prefs.getBoolean("autohide_keys", false)) {
                updateExtraKeysVisibility()
            }
            toggleQuickPanel()
        }
        return super.dispatchTouchEvent(ev)
    }

    /**
     * Routes key events to the focused terminal view.
     *
     * Delegating whole events (rather than calling onKeyDown/onKeyUp per action)
     * is what TerminalView expects, and it keeps the deprecated
     * KeyEvent.ACTION_MULTIPLE path out of here: the platform now delivers bulk
     * text through the IME, so that branch was only ever a fallback. Using the
     * focused view also means split-screen panes receive keys correctly.
     */
    /**
     * Tapping anywhere in the terminal opens the soft keyboard, and the back key closes
     * it again, which is how real Termux behaves and how this app behaved in v1.0.4.
     *
     * It has to be driven by touch, not by focus. Tapping a view that already holds
     * focus produces no focus change, so a focus-based version silently did nothing -
     * which is exactly what happened. The listener returns false, so the terminal's own
     * touch handling is untouched, and it must not call performClick: that fired a
     * synthetic click on every release and stopped text being entered at all.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun showImeWhenTerminalTapped(view: android.view.View?) {
        view?.setOnTouchListener { v, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                v.isFocusableInTouchMode = true
                v.requestFocus()
                imeShownByTap = true
                (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                    // SHOW_IMPLICIT is deprecated and has had no effect since
                    // Android 16, where every show request became implicit; the
                    // deprecation note's replacement is to pass no flag at all.
                    ?.showSoftInput(v, 0)
            }
            false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Back belongs to the input method whenever the keyboard is on screen. This has
        // to be handled here, above the forwarding below: the terminal view is focusable
        // and consumes key events, so `view.dispatchKeyEvent(event) ||` short-circuits and
        // the platform never gets a chance to close the IME. Without this the keyboard
        // could only be dismissed by backgrounding the app, and it reappeared on return.
        // The up event is swallowed too, otherwise it re-shows the keyboard. This matches
        // what Termux does and behaves the same during first-time distro setup.
        // Read the window's live IME state rather than a cached flag. The cached
        // `imeVisible` was only updated by the inset listener on the drawer, so if that
        // listener did not run the flag stayed false and BACK fell straight through to
        // the terminal view, which is exactly the reported symptom. Querying the insets
        // at the moment of the press cannot go stale.
        // isAcceptingText() asks the input method directly whether it is up and
        // consuming input. Reading the window insets instead was unreliable here and
        // reported the keyboard as hidden, so BACK fell through to the terminal view
        // and nothing happened.
        // Whether the keyboard is up is taken from our own record, not from asking the
        // input method. isAcceptingText and isActive both reported false while Gboard was
        // plainly visible, so the press fell through, the activity finished, the terminal
        // session was torn down and a new one started - which is what re-ran .startup and
        // printed the first-time setup again. We are the ones who asked for the keyboard
        // on tap, so we know when it is up.
        val imeShowing = imeShownByTap || imeVisible
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        if (imeShowing && event.keyCode == KeyEvent.KEYCODE_BACK) {
            imeShownByTap = false
            if (event.action == KeyEvent.ACTION_DOWN) {
                imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
            }
            return true
        }
        if (currentIndex !in sessions.indices) return super.dispatchKeyEvent(event)
        if ((event.keyCode == KeyEvent.KEYCODE_DEL || event.keyCode == KeyEvent.KEYCODE_FORWARD_DEL) &&
            isSearchPanelVisible()
        ) {
            return findViewById<android.widget.EditText>(R.id.search_input)
                .dispatchKeyEvent(event)
        }
        val view = focusedTerminalView()
        return view.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menu?.add(0, 1, 0, "Sessions")
        menu?.add(0, 2, 0, "New Session")
        menu?.add(0, 3, 0, "Font +")
        menu?.add(0, 4, 0, "Font -")
        menu?.add(0, 5, 0, "Reset")
        val fontSub = menu?.addSubMenu(0, 7, 0, "Fonts")
        fontSub?.add(0, 71, 0, "JetBrains Mono")
        fontSub?.add(0, 72, 0, "Fira Code")
        fontSub?.add(0, 73, 0, "Source Code Pro")
        fontSub?.add(0, 74, 0, "Ubuntu Mono")
        fontSub?.add(0, 75, 0, "monospace")
        fontSub?.add(0, 76, 0, "Droid Sans Mono")
        fontSub?.add(0, 77, 0, "Noto Sans Mono")
        fontSub?.add(0, 78, 0, "Cascadia Code")
        rebuildCustomFontMenuItems(menu)

        val themeSub = menu?.addSubMenu(0, 6, 0, "Theme")
        themeSub?.add(0, 61, 0, "Catppuccin Dark")
        themeSub?.add(0, 62, 0, "Green Terminal")
        themeSub?.add(0, 63, 0, "Light")
        themeSub?.add(0, 69, 0, "Red Terminal")
        themeSub?.add(0, 68, 0, "AMOLED Black")
        themeSub?.add(0, 64, 0, "Dracula")
        themeSub?.add(0, 65, 0, "Nord")
        themeSub?.add(0, 66, 0, "Tokyo Night")
        themeSub?.add(0, 67, 0, "Gruvbox Dark")
        themeSub?.add(0, 70, 0, "Custom")
        themeSub?.add(0, 79, 0, "Dynamic")
        menu?.add(0, 8, 0, "Find")
        menu?.add(0, 9, 0, "Snippets")
        menu?.add(0, 10, 0, "Quick settings")
        menu?.add(0, 11, 0, "Split view")
        val connectionSub = menu?.addSubMenu(0, 12, 0, getString(R.string.session_connection))
        connectionSub?.add(0, 121, 0, getString(R.string.session_reconnect_mosh))
        connectionSub?.add(0, 122, 0, getString(R.string.session_reconnect_ssh))
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu?): Boolean {
        rebuildCustomFontMenuItems(menu)

        // The connection items only mean something for an SSH session, and only one of
        // them does at a time: offering "reconnect using mosh" inside a mosh session
        // would be an action that changes nothing and reads as a broken menu.
        val descriptor = sessionModel.descriptorFor(session) as? SessionDescriptor.Ssh
        menu?.findItem(12)?.isVisible = descriptor != null
        menu?.findItem(121)?.isVisible = descriptor != null && !descriptor.useMosh
        menu?.findItem(122)?.isVisible = descriptor != null && descriptor.useMosh

        return super.onPrepareOptionsMenu(menu)
    }

    /**
     * Reopens the current SSH session over the other transport.
     *
     * The two protocols are separate processes speaking separate protocols, so this
     * cannot convert a live session — it opens a new one and closes the old one. Anything
     * less would leave a mosh session labelled as ssh, or an ssh session quietly
     * pretending to be mosh.
     *
     * The server's saved preference moves with it. A user who has just asked for mosh
     * wants mosh for this server, not for this one session, and the next tap reverses it.
     */
    private fun reconnectWithTransport(descriptor: SessionDescriptor.Ssh, transport: Transport) {
        val servers = SshStore.load(this).toMutableList()
        val index = servers.indexOfFirst { it.id == descriptor.serverId }
        if (index < 0) {
            // Deleted from the server list while this session is open. Say so rather
            // than reopening a host the user has removed.
            showError(getString(R.string.ssh_server_gone, descriptor.host))
            return
        }
        val updated = servers[index].copy(useMosh = transport == Transport.Mosh)
        servers[index] = updated
        SshStore.save(this, servers)

        deliberatelyClosed.add(descriptor.id)
        sessionModel.removeSessions { it.id == descriptor.id }
        createSession(
            SessionRequest.Ssh(
                server = updated,
                keyId = descriptor.keyId,
                startDir = descriptor.startDir,
                forceTransport = transport,
            )
        )
        invalidateOptionsMenu()
    }

    private fun rebuildCustomFontMenuItems(menu: Menu?) {
        val fontSub = menu?.findItem(7)?.subMenu ?: return
        for (i in 0 until 10) {
            fontSub.removeItem(100 + i)
        }
        customFontFiles().forEachIndexed { i, f ->
            fontSub.add(0, 100 + i, 0, "${f.name.removeSuffix(".ttf").removeSuffix(".TTF").removeSuffix(".otf").removeSuffix(".OTF")} (custom)")
        }
    }

    private fun applyTerminalTheme(themeName: String, notifyOthers: Boolean = true) {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        prefs.edit { putString("theme", themeName) }
        if (notifyOthers) {
            NightModeReceiver.notifyChanged(this, prefs)
        }
        if (isFinishing || isDestroyed) return
        updateTerminalBg()
        val themeRes = when (themeName) {
            "red" -> R.style.Theme_RedTermApp_Red
            "amoled" -> R.style.Theme_RedTermApp_AMOLED
            "green" -> R.style.Theme_RedTermApp_Green
            "light" -> R.style.Theme_RedTermApp_Light
            "dracula" -> R.style.Theme_RedTermApp_Dracula
            "nord" -> R.style.Theme_RedTermApp_Nord
            "tokyo" -> R.style.Theme_RedTermApp_Tokyo
            "gruvbox" -> R.style.Theme_RedTermApp_Gruvbox
            "custom" -> R.style.Theme_RedTermApp_Custom
            else -> R.style.Theme_RedTermApp
        }
        val wrapped = ContextThemeWrapper(this, themeRes)
        fun tca(attr: Int, default: Int): Int {
            val ta = wrapped.obtainStyledAttributes(intArrayOf(attr))
            val c = ta.getColor(0, default); ta.recycle(); return c
        }
        val dynamic = if (themeName == "dynamic") dynamicTerminalColors() else null
        val bg = when {
            themeName == "custom" -> prefs.getInt("custom_bg", 0xFF1E1E2E.toInt())
            dynamic != null -> dynamic.first
            else -> tca(R.attr.terminalBg, 0xFF1E1E2E.toInt())
        }
        val extraBg = when {
            themeName == "custom" -> prefs.getInt("custom_bg", 0xFF0A0A0A.toInt())
            dynamic != null -> dynamic.second
            else -> tca(R.attr.extraKeysBg, 0xFF181825.toInt())
        }
        val textColor = when {
            themeName == "custom" -> prefs.getInt("custom_text", 0xFFCDD6F4.toInt())
            dynamic != null -> dynamic.third
            else -> tca(R.attr.terminalText, 0xFFCDD6F4.toInt())
        }

        val opacity = prefs.getInt("terminal_opacity", 10).coerceIn(0, 10)
        val alpha = (opacity * 25.5).toInt().coerceIn(0, 255)
        val bgWithAlpha = (bg and 0x00FFFFFF) or (alpha shl 24)
        val extraBgWithAlpha = (extraBg and 0x00FFFFFF) or (alpha shl 24)
        // Every terminal view, not just the main one: the split panes are real
        // TerminalViews with their own colours, so leaving them out meant a
        // theme change left half the screen in the old palette until split view
        // was toggled off and on again.
        applyTerminalColours(textColor, bgWithAlpha, *allTerminalViews().toTypedArray())
        for (view in allTerminalViews()) {
            view.setTextSize(currentFontSize)
            view.invalidate()
        }
        drawerLayout.setBackgroundColor(bg)
        val row1 = findViewById<LinearLayout>(R.id.extra_keys_container).apply { setBackgroundColor(extraBgWithAlpha) }
        val row2 = findViewById<LinearLayout>(R.id.extra_keys_container_row2).apply { setBackgroundColor(extraBgWithAlpha) }
        for (i in 0 until row1.childCount) (row1.getChildAt(i) as? android.widget.TextView)?.setTextColor(textColor)
        for (i in 0 until row2.childCount) (row2.getChildAt(i) as? android.widget.TextView)?.setTextColor(textColor)
    }

    private fun updateTerminalBg() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val theme = prefs.getString("theme", NightModeReceiver.DEFAULT_THEME)
        val bg = when {
            theme == "custom" -> {
                prefs.getInt("custom_bg", 0xFF1E1E2E.toInt())
            }
            theme == "dynamic" -> {
                dynamicTerminalColors()?.first ?: 0xFF1E1E2E.toInt()
            }
            else -> {
                val themeRes = when (theme) {
                    "red" -> R.style.Theme_RedTermApp_Red
                    "amoled" -> R.style.Theme_RedTermApp_AMOLED
                    "green" -> R.style.Theme_RedTermApp_Green
                    "light" -> R.style.Theme_RedTermApp_Light
                    "dracula" -> R.style.Theme_RedTermApp_Dracula
                    "nord" -> R.style.Theme_RedTermApp_Nord
                    "tokyo" -> R.style.Theme_RedTermApp_Tokyo
                    "gruvbox" -> R.style.Theme_RedTermApp_Gruvbox
                    else -> R.style.Theme_RedTermApp
                }
                val wrapped = ContextThemeWrapper(this, themeRes)
                val ta = wrapped.obtainStyledAttributes(intArrayOf(R.attr.terminalBg))
                val c = ta.getColor(0, 0xFF1E1E2E.toInt())
                ta.recycle()
                c
            }
        }
        val opacity = prefs.getInt("terminal_opacity", 10).coerceIn(0, 10)
        val alpha = (opacity * 25.5).toInt().coerceIn(0, 255)
        val bgWithAlpha = (bg and 0x00FFFFFF) or (alpha shl 24)
        terminalView.setBackgroundColor(bgWithAlpha)
    }

    /**
     * Terminal colours for the `dynamic` theme: (background, extra-keys background, text).
     *
     * `system_neutral1_N` runs light to dark — 0 is near-white, 1000 is black — so the
     * foreground has to come from the *light* end of the ramp. It was taken from the dark
     * end instead, `neutral1_100` beside a `neutral1_1000` background, which is black text
     * on black: about 1:1, and a terminal you cannot read. Harmless while `dynamic` was
     * something a user chose deliberately, which is the only reason it went unnoticed;
     * as the default theme it would have been the first thing a new install saw.
     *
     * Returns null below API 31, where none of these exist, and on any failure, so a
     * device that cannot answer falls back to the theme's own colours rather than to
     * something unreadable.
     */
    private fun dynamicTerminalColors(): Triple<Int, Int, Int>? {
        if (android.os.Build.VERSION.SDK_INT < 31) return null
        return try {
            Triple(
                getColor(android.R.color.system_neutral1_1000), // background: the dark end
                getColor(android.R.color.system_neutral1_900),   // extra keys, one step up
                getColor(android.R.color.system_neutral1_50)    // text: the light end
            )
        } catch (_: Exception) {
            null
        }
    }

    private var panelVisible = false

    private fun setupSearchPanel() {
        val input = findViewById<android.widget.EditText>(R.id.search_input)
        val prev = findViewById<android.widget.TextView>(R.id.search_prev)
        val next = findViewById<android.widget.TextView>(R.id.search_next)
        val close = findViewById<android.widget.TextView>(R.id.search_close)

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                performSearch(input.text.toString())
                true
            } else false
        }

        prev.setOnClickListener { navigateSearch(-1) }
        next.setOnClickListener { navigateSearch(1) }
        close.setOnClickListener { closeSearchPanel() }
    }

    private fun isSearchPanelVisible(): Boolean =
        findViewById<android.widget.LinearLayout>(R.id.search_panel).isVisible

    private fun searchInputKey(keyCode: Int) {
        findViewById<android.widget.EditText>(R.id.search_input)
            .dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
    }

    private fun closeSearchPanel() {
        findViewById<android.widget.LinearLayout>(R.id.search_panel).visibility = android.view.View.GONE
        searchHighlight.clear()
        val input = findViewById<android.widget.EditText>(R.id.search_input)
        input.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
        terminalView.requestFocus()
    }

    private fun setupQuickPanel(prefs: android.content.SharedPreferences) {
        val panel = findViewById<LinearLayout>(R.id.quick_panel)
        findViewById<TextView>(R.id.panel_close).setOnClickListener { toggleQuickPanel() }

        val keepAwake = com.redtermapp.service.SessionKeepAwake
        findViewById<TextView>(R.id.panel_wakelock).apply {
            setOnClickListener {
                val enabling = !keepAwake.isEnabled(this@TerminalActivity)
                // Releases the lock; does not stop the service, which is what carries
                // the sessions themselves.
                keepAwake.setEnabled(this@TerminalActivity, enabling)
                setCardButtonBg(this, enabling)
                if (enabling) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            setCardButtonBg(this, keepAwake.isEnabled(this@TerminalActivity))
        }
        if (keepAwake.isEnabled(this)) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        findViewById<TextView>(R.id.panel_record).apply {
            setOnClickListener { toggleRecording() }
            setCardButtonBg(this, isRecordingCurrentSession())
        }

        findViewById<TextView>(R.id.panel_split).setOnClickListener { toggleSplit() }
        updateSplitButton()
        findViewById<TextView>(R.id.panel_font_up).setOnClickListener {
            currentFontSize = (currentFontSize + 2).coerceAtMost(36)
            terminalView.setTextSize(currentFontSize)
            prefs.edit { putInt("font_size", currentFontSize) }
        }
        findViewById<TextView>(R.id.panel_font_down).setOnClickListener {
            currentFontSize = (currentFontSize - 2).coerceAtLeast(8)
            terminalView.setTextSize(currentFontSize)
            prefs.edit { putInt("font_size", currentFontSize) }
        }
        findViewById<TextView>(R.id.panel_reset).setOnClickListener {
            session?.reset()
            prefs.edit { putString("font", "monospace") }
            applyFontFromPrefs(prefs)
            currentFontSize = 20
            prefs.edit { putInt("font_size", 20) }
            terminalView.setTextSize(20)
            applyTerminalTheme("amoled")
            toggleQuickPanel()
        }
    }

    private fun toggleQuickPanel() {
        panelVisible = !panelVisible
        findViewById<LinearLayout>(R.id.quick_panel).visibility = if (panelVisible) android.view.View.VISIBLE else android.view.View.GONE
        // Re-read on every reveal: recording tracks the session in front of the user,
        // so a switch to a different one must show that one's state, not the last.
        findViewById<TextView>(R.id.panel_record)?.let { button ->
            setCardButtonBg(button, isRecordingCurrentSession())
        }
    }

    /** Whether what is on screen right now is being recorded. */
    private fun isRecordingCurrentSession(): Boolean =
        terminalView.mTermSession?.let { recorders.containsKey(it) } ?: false

    private fun setCardButtonBg(tv: TextView, active: Boolean) {
        tv.setBackgroundColor(if (active) 0xFF45475A.toInt() else 0x33000000)
        tv.setTextColor(if (active) 0xFF89B4FA.toInt() else tc(R.attr.terminalText, 0xFFCDD6F4.toInt()))
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val prefs = getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        return when (item.itemId) {
            android.R.id.home -> { finish(); true }
            1 -> { drawerLayout.openDrawer(GravityCompat.START); true }
            2 -> { promptForNewSession(); true }
            121 -> {
                (sessionModel.descriptorFor(session) as? SessionDescriptor.Ssh)?.let {
                    reconnectWithTransport(it, Transport.Mosh)
                }
                true
            }
            122 -> {
                (sessionModel.descriptorFor(session) as? SessionDescriptor.Ssh)?.let {
                    reconnectWithTransport(it, Transport.Ssh)
                }
                true
            }
            3 -> { currentFontSize = (currentFontSize + 2).coerceAtMost(36); terminalView.setTextSize(currentFontSize); true }
            4 -> { currentFontSize = (currentFontSize - 2).coerceAtLeast(8); terminalView.setTextSize(currentFontSize); true }
             5 -> {
                session?.reset()
                prefs.edit { putString("font", "monospace") }
                applyFontFromPrefs(prefs)
                currentFontSize = 20
                prefs.edit { putInt("font_size", 20) }
                terminalView.setTextSize(20)
                applyTerminalTheme("amoled")
                true
            }
              61 -> { applyTerminalTheme("default"); true }
              62 -> { applyTerminalTheme("green"); true }
              63 -> { applyTerminalTheme("light"); true }
              69 -> { applyTerminalTheme("red"); true }
              68 -> { applyTerminalTheme("amoled"); true }
              64 -> { applyTerminalTheme("dracula"); true }
              65 -> { applyTerminalTheme("nord"); true }
              66 -> { applyTerminalTheme("tokyo"); true }
              67 -> { applyTerminalTheme("gruvbox"); true }
               70 -> { applyTerminalTheme("custom"); true }
               79 -> { applyTerminalTheme("dynamic"); true }
               71 -> { prefs.edit { putString("font", "JetBrains Mono") }; applyFontFromPrefs(prefs); true }
              72 -> { prefs.edit { putString("font", "Fira Code") }; applyFontFromPrefs(prefs); true }
              73 -> { prefs.edit { putString("font", "Source Code Pro") }; applyFontFromPrefs(prefs); true }
              74 -> { prefs.edit { putString("font", "Ubuntu Mono") }; applyFontFromPrefs(prefs); true }
              75 -> { prefs.edit { putString("font", "monospace") }; applyFontFromPrefs(prefs); true }
              76 -> { prefs.edit { putString("font", "Droid Sans Mono") }; applyFontFromPrefs(prefs); true }
              77 -> { prefs.edit { putString("font", "Noto Sans Mono") }; applyFontFromPrefs(prefs); true }
               78 -> { prefs.edit { putString("font", "Cascadia Code") }; applyFontFromPrefs(prefs); true }
               100 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(0)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               101 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(1)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               102 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(2)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               103 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(3)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               104 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(4)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               105 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(5)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               106 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(6)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               107 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(7)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               108 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(8)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
               109 -> { prefs.edit { putString("font", "custom:${customFontFiles().getOrNull(9)?.name ?: ""}") }; applyFontFromPrefs(prefs); true }
                8 -> { toggleSearch(); true }
                9 -> { showSnippetsDialog(); true }
                10 -> { toggleQuickPanel(); true }
                11 -> { toggleSplit(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }



    private fun customFontFiles(): List<File> =
        File(filesDir, "fonts").listFiles { f ->
            f.isFile && (f.extension.equals("ttf", true) || f.extension.equals("otf", true))
        }?.sortedBy { it.name.lowercase() } ?: emptyList()



    private fun applyFontFromPrefs(prefs: android.content.SharedPreferences) {
        val tf = fontFromPrefs(prefs)
        terminalView.setTypeface(tf)
    }

    private fun fontFromPrefs(prefs: android.content.SharedPreferences): android.graphics.Typeface =
        TerminalTheming.fontFromPrefs(this, prefs)

    private fun applyFontToView(view: com.termux.view.TerminalView, prefs: android.content.SharedPreferences) {
        view.setTypeface(fontFromPrefs(prefs))
    }

    private fun applyTheme() {
        val prefs = getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        val theme = NightModeReceiver.effectiveTheme(prefs)
        if (theme == "dynamic") {
            setTheme(R.style.Theme_RedTermApp)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    com.google.android.material.color.DynamicColors.applyToActivityIfAvailable(this)
                } catch (_: Exception) {}
            }
            return
        }
        when (theme) {
            "red" -> setTheme(R.style.Theme_RedTermApp_Red)
            "amoled" -> setTheme(R.style.Theme_RedTermApp_AMOLED)
            "green" -> setTheme(R.style.Theme_RedTermApp_Green)
            "light" -> setTheme(R.style.Theme_RedTermApp_Light)
            "dracula" -> setTheme(R.style.Theme_RedTermApp_Dracula)
            "nord" -> setTheme(R.style.Theme_RedTermApp_Nord)
            "tokyo" -> setTheme(R.style.Theme_RedTermApp_Tokyo)
            "gruvbox" -> setTheme(R.style.Theme_RedTermApp_Gruvbox)
            "custom" -> {
                setTheme(R.style.Theme_RedTermApp_Custom)
                val bg = prefs.getInt("custom_bg", 0xFF1E1E2E.toInt())
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(bg),
                    navigationBarStyle = SystemBarStyle.dark(bg)
                )
            }
            else -> setTheme(R.style.Theme_RedTermApp)
        }
    }

    /**
     * Keeps both extra-keys rows clear of the soft keyboard.
     *
     * With the keyboard open in landscape the two fixed 40dp key rows sit underneath
     * the IME, so the lower one could not be reached. The bottom inset is applied as
     * padding on the content column, which lifts both rows above the keyboard.
     *
     * The listener has to sit on the drawer, not on terminal_content: that view sets
     * fitsSystemWindows="true", which consumes the insets, so a listener on it always
     * read an IME height of zero and did nothing. When the window does resize for
     * adjustResize the inset is reported as zero anyway, so the two paths cannot
     * double up.
     */
    /**
     * True while the soft keyboard is on screen. Tracked from the same inset pass that
     * pads the terminal, so it costs nothing extra.
     */
    private var imeVisible = false

    /** Set when a terminal tap asks for the keyboard, cleared when back closes it. */
    private var imeShownByTap = false

    /**
     * Back must dismiss the keyboard, not the activity or the terminal.
     *
     * The terminal view is focusable and holds an InputConnection, so the platform
     * delivers BACK to it and the keyboard stays open; the only way out was to
     * background the app and return, at which point the keyboard reappeared. Android's
     * own rule is that BACK belongs to the input method whenever it is visible, so that
     * is what is implemented here: the first press hides the keyboard and only a second
     * press leaves the screen. This is the same contract Termux follows, and it behaves
     * identically during first-time distro setup, which shows the keyboard too.
     */
    /**
     * The terminal gets taller as the keyboard opens, not shorter.
     *
     * This used to add the IME inset as bottom padding to the content, on top of
     * `adjustResize` already shrinking the window. The two fought each other: on a
     * landscape screen the padding consumed the whole remaining height, so the terminal
     * collapsed to nothing under the top bar and the second extra-keys row was left
     * behind the keyboard. The platform already resizes the window correctly, so the
     * padding is gone and only the visibility flag is kept, for the back-button handling.
     */
    private fun applyKeyboardInsets() {
        val root = findViewById<android.view.ViewGroup>(R.id.drawer_layout) ?: return
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            imeVisible = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
            insets
        }
    }

    private fun toggleSearch() {
        val panel = findViewById<android.widget.LinearLayout>(R.id.search_panel)
        if (panel.isVisible) {
            closeSearchPanel()
            return
        }
        panel.visibility = android.view.View.VISIBLE
        val input = findViewById<android.widget.EditText>(R.id.search_input)
        input.requestFocus()
        input.setText("")
        searchMatches.clear()
        searchIndex = -1
        findViewById<android.widget.TextView>(R.id.search_count).text = "0/0"
    }

    private var searchRunId = 0

    private fun performSearch(query: String) {
        searchMatches.clear()
        searchIndex = -1

        val countView = findViewById<android.widget.TextView>(R.id.search_count)

        if (query.isEmpty()) {
            countView.text = "0/0"
            searchHighlight.clear()
            return
        }

        val emulator = terminalView.mEmulator ?: return
        val runId = ++searchRunId

        Thread {
            val matches = try {
                scanTranscript(query, emulator)
            } catch (t: Throwable) {
                emptyList<SearchMatch>()
            }
            runOnUiThread {
                if (runId != searchRunId) return@runOnUiThread
                if (matches.isEmpty()) {
                    countView.text = "0/0"
                    searchHighlight.clear()
                } else {
                    searchMatches.addAll(matches)
                    searchIndex = 0
                    countView.text = getString(R.string.search_match_count_format, 1, searchMatches.size)
                    scrollToMatch(searchMatches[0])
                }
            }
        }.start()
    }

    private fun scanTranscript(query: String, emulator: TerminalEmulator): List<SearchMatch> {
        val buffer = emulator.getScreen()
        val lastRow = emulator.mRows - 1
        val maxCol = emulator.mColumns - 1
        val results = ArrayList<SearchMatch>()
        for (row in -buffer.getActiveTranscriptRows()..lastRow) {
            val internal = try {
                buffer.externalToInternalRow(row)
            } catch (e: IllegalArgumentException) {
                continue
            }
            val terminalRow = buffer.allocateFullLineIfNecessary(internal)
            val line = String(terminalRow.mText, 0, terminalRow.getSpaceUsed())
            var col = line.indexOf(query, ignoreCase = true)
            while (col >= 0) {
                results.add(SearchMatch(row, col, (col + query.length - 1).coerceAtMost(maxCol)))
                col = line.indexOf(query, col + 1, ignoreCase = true)
            }
        }
        return results
    }

    private fun scrollToMatch(match: SearchMatch) {
        val emulator = terminalView.mEmulator ?: return
        val screenRows = emulator.mRows
        val minTopRow = -emulator.getScreen().getActiveTranscriptRows()
        val topRow = (match.row - screenRows + 1).coerceAtLeast(minTopRow)
        terminalView.setTopRow(topRow)
        terminalView.invalidate()
        searchHighlight.setMatches(searchMatches, searchIndex)
    }

    private fun navigateSearch(direction: Int) {
        if (searchMatches.isEmpty()) return
        searchIndex = ((searchIndex + direction) % searchMatches.size + searchMatches.size) % searchMatches.size
        val match = searchMatches[searchIndex]
        findViewById<android.widget.TextView>(R.id.search_count).text = getString(R.string.search_match_count_format, searchIndex + 1, searchMatches.size)
        scrollToMatch(match)
    }

    private fun showSnippetsDialog() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val json = prefs.getString("snippets", "[]") ?: "[]"
        val arr = org.json.JSONArray(json)
        val names = mutableListOf<String>()
        val contents = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            names.add(obj.getString("name"))
            contents.add(obj.getString("content"))
        }

        val items = if (names.isEmpty()) arrayOf("(no snippets — tap + to add)") else names.toTypedArray()

        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Snippets")
        builder.setItems(items) { _, which ->
            if (names.isNotEmpty() && which < contents.size) {
                val content = contents[which]
                // The pane with focus, not the main view: with split view open
                // those are different sessions, and pasting into the hidden one
                // looks like nothing happened.
                val session = focusedSession() ?: return@setItems
                session.write(content.toByteArray(), 0, content.length)
            }
        }
        builder.setPositiveButton("+ Add") { _, _ -> showAddSnippetDialog() }
        builder.setNegativeButton("Edit") { _, _ -> showEditSnippetsDialog() }
        builder.show()
    }

    private fun showAddSnippetDialog() {
        val input = android.widget.EditText(this)
        input.hint = "command or text"
        input.setTextColor(0xFFCDD6F4.toInt())
        input.setHintTextColor(0x66CDD6F4)

        val nameInput = android.widget.EditText(this)
        nameInput.hint = "snippet name"
        nameInput.setTextColor(0xFFCDD6F4.toInt())
        nameInput.setHintTextColor(0x66CDD6F4)

        val layout = android.widget.LinearLayout(this)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.setPadding(48, 16, 48, 16)
        layout.addView(nameInput)
        layout.addView(input)

        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Add Snippet")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                val content = input.text.toString()
                if (name.isNotEmpty() && content.isNotEmpty()) {
                    saveSnippet(name, content)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveSnippet(name: String, content: String) {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val json = prefs.getString("snippets", "[]") ?: "[]"
        val arr = org.json.JSONArray(json)
        val obj = org.json.JSONObject()
        obj.put("name", name)
        obj.put("content", content)
        arr.put(obj)
        prefs.edit { putString("snippets", arr.toString()) }
    }

    private fun showEditSnippetsDialog() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val json = prefs.getString("snippets", "[]") ?: "[]"
        val arr = org.json.JSONArray(json)
        val names = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            names.add(arr.getJSONObject(i).getString("name"))
        }

        if (names.isEmpty()) {
            android.widget.Toast.makeText(this, "No snippets to edit", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Edit / Delete Snippets")
        builder.setItems(names.toTypedArray()) { _, which ->
            if (which < names.size) {
                android.app.AlertDialog.Builder(this)
                    .setTitle(names[which])
                    .setMessage("What to do with this snippet?")
                    .setPositiveButton("Delete") { _, _ ->
                        arr.remove(which)
                        prefs.edit { putString("snippets", arr.toString()) }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
        builder.show()
    }
}
