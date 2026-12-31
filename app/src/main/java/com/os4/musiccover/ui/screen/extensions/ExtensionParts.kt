// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.extensions

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.movableContentOf
import androidx.compose.ui.layout.LookaheadScope
import com.os4.musiccover.ui.component.travels
import com.os4.musiccover.ui.component.CardFace
import com.os4.musiccover.ui.component.cardGlass
import com.os4.musiccover.ui.component.GlassPanel
import com.os4.musiccover.ui.util.iconColor
import com.os4.musiccover.ui.component.GlassTextButton
import com.os4.musiccover.ui.util.LocalPopupBackdrop
import android.content.Context
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.composed
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import top.yukonga.miuix.kmp.icon.symbol.Settings
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.os4.musiccover.R
import com.os4.musiccover.updater.ExtensionRelease
import com.os4.musiccover.updater.ExtensionVersion
import com.os4.musiccover.updater.InstallOutcome
import com.os4.musiccover.updater.UpdateInstaller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.os4.musiccover.ui.component.GlassDialog

/** Alpha, Beta or Stable, from what the extension declares, else its version's suffix, else [fallback]. */
internal fun stageLabel(declared: String?, version: String?, fallback: String): String {
    fun named(word: String?) = when (word?.trim()?.lowercase()) {
        "alpha" -> "Alpha"
        "beta" -> "Beta"
        "stable" -> "Stable"
        else -> null
    }
    return named(declared) ?: named(version?.substringAfter('-', "")?.takeWhile { it.isLetter() }) ?: fallback
}

/** What every extension's page and card share: its name, its stage and where its releases are. */
internal class ExtensionInfo(val name: String, val stage: String, val release: ExtensionRelease,
    val fallbackIcon: Int, val downloading: Int) {
    /**
     * The extension's own word for it: `<meta-data android:name="hmce_stage" android:value="beta"/>`
     * in its application, so that it changes without an HMC-E update. Without one, the installed
     * version's suffix (0.4.0-beta), and [stage] when that says nothing or nothing is installed.
     */
    fun stageOf(context: android.content.Context, version: String?): String {
        val declared = if (version == null) null else runCatching {
            context.packageManager.getApplicationInfo(release.PACKAGE,
                android.content.pm.PackageManager.GET_META_DATA).metaData?.getString("hmce_stage")
        }.getOrNull()
        return stageLabel(declared, version, stage)
    }
}

/** How an extension is doing, one word for every extension. */
internal enum class ExtensionStatus { RUNNING, SETUP, OFF }

/**
 * An extension's GitHub release and its download: kept for the whole Extensions tab, so the list
 * and an extension's page show the same, and GitHub is asked again only after [RECHECK_MS].
 */
@Stable
internal class ReleaseState(val info: ExtensionInfo) {
    var latest by mutableStateOf<ExtensionRelease.Release?>(null)
    var checking by mutableStateOf(true)
    var fetching by mutableStateOf(false)
    var status by mutableStateOf("")
    var rateLimited by mutableStateOf(false)
        private set
    /** The app could not get the APK itself: the pill opens the releases page instead. */
    var githubOnly by mutableStateOf(false)
    var installedVersion by mutableStateOf<String?>(null)
    var downloadedVersion by mutableStateOf<String?>(null)
    private var checkedAt by mutableLongStateOf(0L)

    val canDownload: Boolean get() = latest?.let {
        !checking && !fetching && ExtensionVersion.isNewer(it.version, installedVersion)
    } == true

    fun refreshLocal(context: Context) {
        installedVersion = info.release.installedVersion(context)
        downloadedVersion = info.release.downloadedVersion(context)
    }

    suspend fun check(context: Context) {
        val resources = context.resources
        if (latest != null && System.currentTimeMillis() - checkedAt < RECHECK_MS) { checking = false; return }
        checking = true
        githubOnly = false
        if (latest == null) latest = info.release.stored(context)
        try {
            latest = info.release.latest(context)
            checkedAt = System.currentTimeMillis()
            status = ""
            rateLimited = false
        } catch (e: CancellationException) { throw e }
        catch (e: com.os4.musiccover.updater.GithubRateLimited) {
            val time = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.MEDIUM)
                .format(java.util.Date(e.retryAt))
            status = resources.getString(R.string.github_rate_limited, time)
            rateLimited = true
            githubOnly = latest == null
        }
        catch (e: Exception) {
            rateLimited = false
            status = resources.getString(R.string.update_failed, e.message.orEmpty())
            githubOnly = latest == null
        } finally { checking = false }
    }

    suspend fun download(context: Context, resources: Resources) {
        val asset = latest?.asset ?: return
        if (!canDownload || UpdateInstaller.inFlight) return
        fetching = true
        try {
            githubOnly = !downloadExtension(context, resources, asset, info.release.PACKAGE,
                info.release.pinnedSigner, info.downloading) { status = it }
        } finally {
            refreshLocal(context)
            fetching = false
        }
    }
}

private const val RECHECK_MS = 10 * 60_000L

/** A download that has not moved for this long is given up on; the pill offers GitHub instead. */
private const val DOWNLOAD_STALL_MS = 60_000L

/**
 * Fetch a release's APK, verify it and hand it to the installer, saying how that goes. False when
 * the APK did not get anywhere.
 */
private suspend fun downloadExtension(context: Context, resources: Resources,
    asset: com.os4.musiccover.updater.GithubAsset, pkg: String, pinnedSigner: String?, downloading: Int, onStatus: (String) -> Unit): Boolean {
    try {
        onStatus(resources.getString(R.string.hypercanvas_fetching))
        UpdateInstaller.start(context, asset.url, asset.name, pkg, reuseCached = true,
            pinnedSigner = pinnedSigner)
        var seen = UpdateInstaller.progress
        var movedAt = System.currentTimeMillis()
        var stalled = false
        while (UpdateInstaller.inFlight) {
            val percent = UpdateInstaller.progress?.let { " ${(it * 100).toInt()}%" }.orEmpty()
            onStatus(resources.getString(downloading) + percent)
            delay(250)
            if (UpdateInstaller.progress != seen) {
                seen = UpdateInstaller.progress
                movedAt = System.currentTimeMillis()
            } else if (!stalled && System.currentTimeMillis() - movedAt > DOWNLOAD_STALL_MS) {
                stalled = true
                UpdateInstaller.cancel()
            }
        }
        val outcome = UpdateInstaller.lastOutcome
        onStatus(when (outcome) {
            is InstallOutcome.Installed -> resources.getString(R.string.extension_installed)
            is InstallOutcome.HandedOff -> resources.getString(R.string.hypercanvas_install_ready)
            is InstallOutcome.NotOurs -> resources.getString(R.string.update_not_ours)
            is InstallOutcome.NoInstaller -> resources.getString(R.string.update_no_installer)
            is InstallOutcome.SavedToDownloads -> resources.getString(R.string.update_saved_to_downloads, outcome.name)
            is InstallOutcome.Failed -> resources.getString(R.string.update_failed, outcome.message)
            is InstallOutcome.Cancelled -> resources.getString(R.string.update_failed, "timed out")
            else -> ""
        })
        return outcome is InstallOutcome.Installed || outcome is InstallOutcome.HandedOff ||
            outcome is InstallOutcome.SavedToDownloads
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onStatus(resources.getString(R.string.update_failed, e.message.orEmpty()))
        return false
    }
}

@Composable
private fun ExtensionIcon(info: ExtensionInfo, installedVersion: String?) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val icon = remember(installedVersion) {
        runCatching { context.packageManager.getApplicationIcon(info.release.PACKAGE) }
            .getOrElse { resources.getDrawable(info.fallbackIcon, null) }
    }
    AndroidView(modifier = Modifier.size(42.dp),
        factory = { android.widget.ImageView(it).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        } },
        update = { it.setImageDrawable(icon) })
}

@Composable
private fun StageBadge(stage: String) = Chip(stage, MiuixTheme.colorScheme.onSurfaceVariantSummary)

@Composable
private fun StatusChip(status: ExtensionStatus) {
    val color = when (status) {
        ExtensionStatus.RUNNING -> Color(0xFF388E3C)
        ExtensionStatus.SETUP -> Color(0xFFD64545)
        ExtensionStatus.OFF -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Chip(stringResource(when (status) {
        ExtensionStatus.RUNNING -> R.string.extension_status_running
        ExtensionStatus.SETUP -> R.string.extension_status_setup
        ExtensionStatus.OFF -> R.string.extension_status_off
    }), color)
}

/**
 * Where an installed extension stands, for its card: [ready] true once it is set up (null while
 * that is not known yet), [run] the next setup step when one can be taken, [busy] while one runs.
 */
internal class CardSetup(val ready: Boolean?, val busy: Boolean = false, val run: (() -> Unit)? = null,
    /** Why the last setup step failed, if it did. */
    val message: String = "", val hint: Int? = null, val label: Int = R.string.extension_set_up)

/** Called only by the Restart scopes action, before marking an extension as restarting. */
internal suspend fun extensionRestartHasRoot(context: Context): Boolean {
    val allowed = hasRoot()
    if (!allowed) Toast.makeText(context, R.string.extension_restart_needs_root, Toast.LENGTH_LONG).show()
    return allowed
}

/** True when su answers as uid 0 within [seconds]; a first grant prompt needs longer than the default. */
internal suspend fun hasRoot(seconds: Long = 8): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val process = ProcessBuilder("su", "-c", "id -u").redirectErrorStream(true).start()
        if (!process.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly()
            false
        } else {
            process.exitValue() == 0 && process.inputStream.bufferedReader().use { it.readText().trim() } == "0"
        }
    }.getOrDefault(false)
}

/**
 * An extension in the list, the new look being tried on HyperCanvas first: a large icon at the top
 * left over a soft glow of its colour, the name and version together beside it, and what it does
 * under the icon. Its status pill says whether it is ready; the button at the bottom right is always
 * the next thing to do - download, set up, update, or open its settings; the card itself does not open.
 */
@Composable
internal fun ExtensionHeroCard(info: ExtensionInfo, release: ReleaseState, summary: String, setup: CardSetup,
    onOpen: () -> Unit, animateButton: Boolean,
    /** Status lines of the extension's own under the summary, each with its colour. */
    lines: List<Pair<String, Color>> = emptyList(),
    /** False on a phone the extension cannot run on: no download is offered. */
    offerDownload: Boolean = true,
    modifier: Modifier = Modifier, grid: Boolean = false, switched: Boolean = false, scope: LookaheadScope) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutines = rememberCoroutineScope()
    val installed = release.installedVersion
    val icon = remember(installed) {
        runCatching { context.packageManager.getApplicationIcon(info.release.PACKAGE) }
            .getOrElse { resources.getDrawable(info.fallbackIcon, null) }
    }
    val glow = remember(icon) { iconColor(icon) }
    val ready = installed != null && setup.ready == true
    val releasesPage = info.release.releasesPage.takeIf { release.githubOnly && (installed == null || release.canDownload) }
    val downloading = installed == null || release.canDownload || release.fetching || releasesPage != null
    var notes by remember { mutableStateOf(false) }
    // Any published release has a changelog to read, installed or not, supported or not.
    val latest = release.latest
    latest?.let {
        // An update: everything since the installed version, with Update. Otherwise the newest notes alone.
        val update = installed != null && release.canDownload && offerDownload
        com.os4.musiccover.ui.screen.about.ChangelogDialog(notes, it.version,
            if (update) it.notesSince(installed) else it.latestNotes(),
            onDismiss = { notes = false },
            onConfirm = if (!update) null else ({ notes = false; coroutines.launch { release.download(context, resources) } }))
    }
    val colors = MiuixTheme.colorScheme
    val quiet = colors.onSurfaceVariantSummary.copy(alpha = .16f)
    val action = when {
        downloading -> if (!offerDownload) null
            else downloadAction(release, releasesPage) { coroutines.launch { release.download(context, resources) } }
        setup.ready == false -> {
            val run = setup.run?.takeUnless { setup.busy }
            CardAction(
                CardButtonContent(if (setup.busy) "…" else stringResource(setup.label),
                    color = if (run == null) colors.onSurface else Color.White),
                if (run == null) quiet else colors.primary, run)
        }
        ready -> CardAction(CardButtonContent(stringResource(R.string.extension_settings),
            MiuixIcons.Symbol.Settings.toImageVector(), colors.onSurface), quiet, onOpen)
        else -> null
    }
    // One icon and one button for both faces, so that they travel rather than being drawn anew.
    val currentIcon by rememberUpdatedState(icon)
    val currentAction by rememberUpdatedState(action)
    val currentAnimate by rememberUpdatedState(animateButton)
    val wide by rememberUpdatedState(grid)
    val picture = remember {
        movableContentOf {
            AndroidView(modifier = Modifier.travels(scope).size(52.dp),
                factory = { android.widget.ImageView(it).apply {
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                } },
                update = { it.setImageDrawable(currentIcon) })
        }
    }
    val button = remember {
        movableContentOf {
            // An emptied slot has no size, and the spring on its way there overshoots below zero and throws.
            val travel = if (currentAction != null) Modifier.travels(scope) else Modifier
            Box(travel.then(if (wide) Modifier.fillMaxWidth() else Modifier)) {
                CardButton(currentAction, currentAnimate, wide)
            }
        }
    }
    val version: @Composable () -> Unit = {
        installed?.let {
            // With an update on offer: where it is and where it goes.
            val next = release.latest?.version?.takeIf { release.canDownload || release.fetching }
            val dim = MiuixTheme.colorScheme.onSurfaceVariantSummary
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(it.substringBefore('-'), fontSize = 17.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, color = dim)
                next?.let { v ->
                    Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null, tint = dim, modifier = Modifier.size(16.dp))
                    Text(v.substringBefore('-'), fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, color = MiuixTheme.colorScheme.primary)
                }
            }
        }
    }
    // The stage and, once installed, whether it is ready.
    val state: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StageBadge(info.stageOf(context, installed))
            if (installed != null) when (setup.ready) {
                true -> Chip(stringResource(R.string.extension_status_ready), Color(0xFF388E3C))
                false -> Chip(stringResource(R.string.extension_status_setup), Color(0xFFE0A100))
                null -> InstalledChip()
            }
        }
    }
    // What the update brings: the home screen update card's pill, at the top right.
    val newsPill: @Composable (Modifier) -> Unit = { place ->
        if (latest != null) Box(place.height(22.dp).cardGlass(RoundedCornerShape(50)).clip(RoundedCornerShape(50))
            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = .16f))
            .clickable(role = Role.Button) { notes = true }
            .padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.update_notes_title), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
    // Warnings and failures, which a tile keeps where it drops the descriptions.
    val warnings: @Composable () -> Unit = {
        lines.forEach { (text, color) -> Text(text, fontSize = 12.sp, color = color, modifier = Modifier.padding(top = 4.dp)) }
        if (setup.message.isNotEmpty()) Text(setup.message, fontSize = 12.sp, color = Color(0xFFD64545),
            modifier = Modifier.padding(top = 4.dp))
    }
    val failure = release.status.takeIf { it.isNotEmpty() && !release.fetching &&
        (release.rateLimited || installed == null || (release.githubOnly && release.canDownload)) }
    GlassPanel(modifier, glow) {
        CardFace(grid, switched) { alpha ->
            val faded = Modifier.graphicsLayer { this.alpha = alpha }
            if (grid) Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    picture()
                    Spacer(Modifier.weight(1f))
                    Column(faded, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        newsPill(Modifier)
                        version()
                    }
                }
                Column(faded.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(info.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    state()
                    if (lines.isNotEmpty() || setup.message.isNotEmpty()) Column { warnings() }
                    failure?.let { Text(it, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                }
                Box(Modifier.fillMaxWidth().padding(top = 12.dp)) { button() }
            } else Column {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        picture()
                        Column(faded.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // The name and the bare version read as one: the same size and weight.
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(info.name, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                version()
                            }
                            state()
                        }
                        newsPill(faded.align(Alignment.Top))
                    }
                    // What it does on the left, the next thing to do at the bottom right.
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(faded.weight(1f)) {
                            Text(summary, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            setup.hint?.let { Text(stringResource(it), fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(top = 4.dp)) }
                            warnings()
                        }
                        button()
                    }
                }
                failure?.let { Text(it, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = faded.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) }
            }
        }
    }
}

/** An extension not out yet: the hero card's look, with a grey "Coming soon" in place of the action. */
@Composable
internal fun ComingSoonCard(name: String, icon: Int, summary: String,
    modifier: Modifier = Modifier, grid: Boolean = false, switched: Boolean = false, scope: LookaheadScope) {
    val resources = LocalResources.current
    val drawable = remember(icon) { resources.getDrawable(icon, null) }
    val glow = remember(drawable) { iconColor(drawable) }
    val colors = MiuixTheme.colorScheme
    val picture = remember {
        movableContentOf {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon),
                contentDescription = null, modifier = Modifier.travels(scope).size(52.dp))
        }
    }
    val soon = CardAction(CardButtonContent(stringResource(R.string.extension_coming_soon),
        color = colors.onSurfaceVariantSummary), colors.onSurfaceVariantSummary.copy(alpha = .16f), null)
    GlassPanel(modifier, glow) {
        CardFace(grid, switched) { alpha ->
            val faded = Modifier.graphicsLayer { this.alpha = alpha }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                val title: @Composable (Modifier) -> Unit = {
                    Text(name, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = it)
                }
                if (grid) {
                    picture()
                    title(faded.padding(top = 12.dp))
                    Box(Modifier.fillMaxWidth().padding(top = 12.dp)) { CardButton(soon, animate = false, wide = true) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        picture()
                        title(faded.weight(1f))
                    }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(summary, fontSize = 13.sp, color = colors.onSurfaceVariantSummary, modifier = faded.weight(1f))
                        CardButton(soon, animate = false)
                    }
                }
            }
        }
    }
}

/** Taps [onClick], sinking a little under the finger as HyperOS's buttons do instead of rippling. */
private fun Modifier.pressSink(onClick: () -> Unit): Modifier = composed {
    val sink = remember { androidx.compose.animation.core.Animatable(1f) }
    val scope = rememberCoroutineScope()
    // From the finger's first touch, not the list's press (held back ~100ms to tell taps from
    // scrolls): a quick tap still sinks all the way before it springs back.
    graphicsLayer { scaleX = sink.value; scaleY = sink.value }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val down = scope.launch { sink.animateTo(.92f, androidx.compose.animation.core.tween(90)) }
                waitForUpOrCancellation()
                scope.launch {
                    down.join()
                    sink.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .55f, stiffness = 500f))
                }
            }
        }
        .clickable(indication = null, interactionSource = null, role = Role.Button, onClick = onClick)
}

private data class CardButtonContent(val label: String, val icon: ImageVector? = null, val color: Color)
private class CardAction(val content: CardButtonContent, val background: Color, val run: (() -> Unit)?)

/** Keep one button at the card's trailing edge while its contents change size; [wide] fills a tile. */
@Composable
private fun CardButton(action: CardAction?, animate: Boolean, wide: Boolean = false) {
    val targetColor = action?.background ?: Color.Transparent
    val background = if (animate) animateColorAsState(targetColor,
        animationSpec = tween(220), label = "Extension button color").value else targetColor
    val press = action?.run?.let { Modifier.pressSink(it) } ?: Modifier
    // An empty button slot stays empty: no glass without a button.
    val glass = if (action == null) Modifier else Modifier.cardGlass(RoundedCornerShape(50))
    val width = if (wide) Modifier.fillMaxWidth() else Modifier
    Box(width.then(press).then(glass).clip(RoundedCornerShape(50)).background(background)) {
        if (animate) {
            AnimatedContent(targetState = action?.content, contentAlignment = Alignment.CenterEnd,
                transitionSpec = {
                    (fadeIn(tween(150, delayMillis = 45)) togetherWith fadeOut(tween(95)))
                        .using(SizeTransform { _, _ -> tween(220) })
                }, label = "Extension button morph") { content ->
                if (content != null) CardButtonLabel(content, width)
            }
        } else if (action != null) {
            CardButtonLabel(action.content, width)
        }
    }
}

@Composable
private fun CardButtonLabel(content: CardButtonContent, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        modifier = modifier.height(36.dp).padding(horizontal = 16.dp)) {
        content.icon?.let {
            Icon(it, contentDescription = null, tint = content.color, modifier = Modifier.size(14.dp))
        }
        Text(content.label, color = content.color, fontSize = 13.sp,
            fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun InstalledChip() = Chip(stringResource(R.string.extension_installed), Color(0xFF388E3C))

/**
 * The card's download, as a rounded button at its bottom right: Download or Update with the version
 * on offer, the progress while it fetches, GitHub when the app could not get the APK. Nothing when
 * the installed version is the latest.
 */
@Composable
private fun downloadAction(release: ReleaseState, releasesPage: String?, onDownload: () -> Unit): CardAction? {
    val context = LocalContext.current
    val installed = release.installedVersion != null
    val latest = release.latest
    val action = release.canDownload || releasesPage != null
    if (installed && !action && !release.fetching) return null
    val label = when {
        release.fetching -> UpdateInstaller.progress?.let { "${(it * 100).toInt()}%" } ?: "…"
        releasesPage != null -> "GitHub"
        release.checking -> "…"
        // The versions stand by the name; the button says only what it does.
        installed -> stringResource(R.string.update_confirm)
        release.downloadedVersion != null && (latest == null ||
            !ExtensionVersion.isNewer(latest.version, release.downloadedVersion)) -> stringResource(R.string.extension_downloaded)
        else -> stringResource(R.string.extension_download) + (latest?.version?.let { " $it" } ?: "")
    }
    val primary = MiuixTheme.colorScheme.primary
    val fg = if (action) Color.White else primary
    val run: (() -> Unit)? = if (!action) null else if (releasesPage == null) onDownload else {
        { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse(releasesPage))) } }
    }
    return CardAction(CardButtonContent(label, MiuixIcons.Symbol.Download.toImageVector().takeIf { action }, fg),
        if (action) primary else primary.copy(alpha = .16f), run)
}

/**
 * The cards' one chip: a tinted, borderless capsule of one height. [filled] is for an action
 * (solid, white text); [dim] for something not ready yet.
 */
@Composable
private fun Chip(text: String, color: Color, filled: Boolean = false, dim: Boolean = false, icon: Boolean = false,
    onClick: (() -> Unit)? = null) {
    val fg = if (filled) Color.White else color
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.alpha(if (dim) .5f else 1f).height(22.dp).clip(RoundedCornerShape(50))
            .background(if (filled) color else color.copy(alpha = .16f))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp)) {
        if (icon) Icon(MiuixIcons.Symbol.Download.toImageVector(), contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** The top of an extension's page: its name, stage and version, and how it is doing. */
@Composable
internal fun ExtensionHeader(info: ExtensionInfo, version: String?, status: ExtensionStatus) {
    val icon = rememberExtensionIcon(info, version)
    // Its card's look, larger and centred: the icon, the name and version as one, and how it is
    // doing. The glow is the page's own, from the top of the screen (see [rememberExtensionGlow]).
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        AndroidView(modifier = Modifier.size(76.dp),
            factory = { android.widget.ImageView(it).apply {
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            } },
            update = { it.setImageDrawable(icon) })
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(info.name, fontSize = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            version?.let {
                Text(it.substringBefore('-'), fontSize = 22.sp, fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1)
            }
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StageBadge(info.stageOf(LocalContext.current, version))
            StatusChip(status)
        }
    }
}

@Composable
private fun rememberExtensionIcon(info: ExtensionInfo, version: String?): android.graphics.drawable.Drawable {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(version) {
        runCatching { context.packageManager.getApplicationIcon(info.release.PACKAGE) }
            .getOrElse { resources.getDrawable(info.fallbackIcon, null) }
    }
}

/** The colour of an extension's icon, for its page's glow from the top of the screen. */
@Composable
internal fun rememberExtensionGlow(info: ExtensionInfo, version: String?): Color {
    val icon = rememberExtensionIcon(info, version)
    return remember(icon) { iconColor(icon) }
}
/** A titled group of an extension's page. */
@Composable
internal fun ExtensionGroup(title: Int?, content: @Composable () -> Unit) {
    Column {
        title?.let { SmallTitle(text = stringResource(it)) }
        GlassPanel(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) { content() }
    }
}

/**
 * The last group of every extension's page: its update, when there is one, and its removal - asked
 * about first, as it cannot be taken back. [uninstall] answers 2 removed, 1 removed but the restart
 * after it failed, 0 failed.
 */
@Composable
internal fun ExtensionManageGroup(info: ExtensionInfo, release: ReleaseState, uninstallSummary: Int,
    removed: Int, removedRestartFailed: Int, removeFailed: Int, uninstall: (Context) -> Int, onRemoved: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf(false) }
    var removalStatus by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    ExtensionGroup(R.string.extension_group_manage) {
        if (release.rateLimited && !release.fetching)
            Text(release.status, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        val latest = release.latest
        if (release.canDownload || release.fetching) ArrowPreference(
            title = stringResource(R.string.extension_update_to, latest?.version.orEmpty()),
            summary = release.status.takeIf { release.fetching || release.githubOnly }
                ?: stringResource(R.string.extension_update_summary),
            enabled = !release.fetching && !removing,
            onClick = {
                if (release.githubOnly) runCatching { context.startActivity(android.content.Intent(
                    android.content.Intent.ACTION_VIEW, android.net.Uri.parse(info.release.releasesPage))) }
                else scope.launch { release.download(context, resources) }
            })
        ArrowPreference(title = stringResource(R.string.extension_uninstall, info.name),
            summary = removalStatus.ifEmpty { stringResource(uninstallSummary) },
            enabled = !removing && !release.fetching,
            onClick = { asking = true })
    }
    GlassDialog(backdrop = LocalPopupBackdrop.current, show = asking, title = stringResource(R.string.extension_uninstall_confirm_title, info.name),
        summary = stringResource(uninstallSummary), onDismissRequest = { asking = false }) {
        val dismiss = LocalDismissState.current
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.padding(top = 12.dp)) {
            GlassTextButton(modifier = Modifier.weight(1f), text = stringResource(R.string.update_cancel),
                onClick = { dismiss?.invoke() })
            Spacer(Modifier.width(20.dp))
            GlassTextButton(modifier = Modifier.weight(1f), text = stringResource(R.string.extension_uninstall_confirm),
                primary = true,
                onClick = {
                    dismiss?.invoke()
                    if (!removing) {
                        removing = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO + NonCancellable) { uninstall(context) }
                            release.refreshLocal(context)
                            removalStatus = resources.getString(when (result) {
                                2 -> removed
                                1 -> removedRestartFailed
                                else -> removeFailed
                            })
                            android.widget.Toast.makeText(context, removalStatus, android.widget.Toast.LENGTH_LONG).show()
                            removing = false
                            if (result != 0) onRemoved()
                        }
                    }
                })
        }
    }
}
