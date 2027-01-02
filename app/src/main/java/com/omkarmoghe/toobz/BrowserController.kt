package com.omkarmoghe.toobz

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.MainThread
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

class BrowserController(
    context: Context,
    private val view: GeckoView,
    private val onStatusChanged: (String) -> Unit,
    private val onFullScreenChanged: (Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private var session: GeckoSession? = null
    private var currentPageStatus = "Starting"
    private var extensionStatus = "checking"
    private var currentHost = "—"
    private var extensionReady = false

    @MainThread
    fun start() {
        try {
            val runtime = runtime()
            Log.i(TAG, "runtime_started geckoview=$GECKOVIEW_VERSION")

            val browserSession = GeckoSession()
            browserSession.setContentDelegate(object : GeckoSession.ContentDelegate {
                override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                    Log.i(TAG, "fullscreen_changed enabled=$fullScreen")
                    onFullScreenChanged(fullScreen)
                }

                override fun onCrash(session: GeckoSession) {
                    Log.e(TAG, "content_process_crashed")
                    currentPageStatus = "Browser process crashed"
                    publishStatus()
                }

                override fun onKill(session: GeckoSession) {
                    Log.e(TAG, "content_process_killed")
                    currentPageStatus = "Browser process stopped"
                    publishStatus()
                }
            })
            browserSession.setProgressDelegate(object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    currentHost = safeHost(url)
                    currentPageStatus = "Loading $currentHost"
                    Log.i(TAG, "page_start host=$currentHost")
                    publishStatus()
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    currentPageStatus =
                        if (success) "Loaded $currentHost" else "Load failed: $currentHost"
                    Log.i(TAG, "page_stop host=$currentHost success=$success")
                    publishStatus()
                }
            })

            browserSession.open(runtime)
            view.setSession(browserSession)
            session = browserSession
            installOrFindUBO(runtime.webExtensionController)
            loadYouTube()
        } catch (error: Throwable) {
            Log.e(TAG, "runtime_initialization_failed", error)
            extensionStatus = "not initialized"
            currentPageStatus = "GeckoView initialization failed"
            publishStatus()
        }
    }

    @MainThread
    fun loadYouTube() {
        Log.i(TAG, "navigation_requested host=www.youtube.com")
        session?.loadUri(YOUTUBE_URL)
    }

    @MainThread
    fun searchYouTube(query: String) {
        val searchUri = Uri.parse(YOUTUBE_SEARCH_URL)
            .buildUpon()
            .appendQueryParameter("search_query", query)
            .build()
        Log.i(TAG, "navigation_requested host=www.youtube.com path=/results")
        session?.loadUri(searchUri.toString())
    }

    @MainThread
    fun onResume() {
        session?.setActive(true)
    }

    @MainThread
    fun onPause() {
        session?.setActive(false)
    }

    @MainThread
    fun close() {
        session?.close()
        session = null
    }

    private fun runtime(): GeckoRuntime {
        synchronized(BrowserController::class.java) {
            if (sharedRuntime == null) {
                sharedRuntime = GeckoRuntime.create(
                    appContext,
                    GeckoRuntimeSettings.Builder()
                        .extensionsProcessEnabled(true)
                        .build(),
                )
            }
            return sharedRuntime!!
        }
    }

    private fun installOrFindUBO(controller: WebExtensionController) {
        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onReady(extension: WebExtension) {
                if (extension.id == UBLOCK_ID) {
                    extensionReady = true
                    extensionStatus = "ready"
                    Log.i(TAG, "extension_ready id=${extension.id} version=$UBLOCK_VERSION")
                    publishStatus()
                }
            }

            override fun onInstallationFailed(
                extension: WebExtension?,
                installException: WebExtension.InstallException,
            ) {
                if (extension?.id == UBLOCK_ID || installException.extensionId == UBLOCK_ID) {
                    Log.e(
                        TAG,
                        "extension_installation_failed code=${installException.code}",
                        installException,
                    )
                    extensionStatus = "failed (code ${installException.code})"
                    publishStatus()
                }
            }
        })
        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                Log.i(
                    TAG,
                    "extension_permissions id=${extension.id} " +
                            "permissions=${permissions.joinToString()} origins=${origins.joinToString()}",
                )
                // This is the pinned, bundled upstream XPI. Grant its required permissions,
                // but do not grant private-browsing access or data-collection permissions.
                return GeckoResult.fromValue(
                    WebExtension.PermissionPromptResponse(true, false, false),
                )
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<org.mozilla.geckoview.AllowOrDeny> = GeckoResult.deny()

            override fun onUpdatePrompt(
                extension: WebExtension,
                newPermissions: Array<String>,
                newOrigins: Array<String>,
                newDataCollectionPermissions: Array<String>,
            ): GeckoResult<org.mozilla.geckoview.AllowOrDeny> = GeckoResult.deny()
        }

        extensionStatus = "checking installation"
        publishStatus()
        controller.list().accept({ installedExtensions ->
            val installed = installedExtensions
                ?.firstOrNull { it.id == UBLOCK_ID }
            if (installed != null) {
                extensionStatus = if (extensionReady) "ready" else "installed (starting)"
                Log.i(TAG, "extension_found id=$UBLOCK_ID version=$UBLOCK_VERSION")
                publishStatus()
            } else {
                installUBO(controller)
            }
        }, { error ->
            reportExtensionFailure("extension_list_failed", error)
        })
    }

    private fun installUBO(controller: WebExtensionController) {
        extensionStatus = "installing $UBLOCK_VERSION"
        publishStatus()
        Log.i(TAG, "extension_install_started id=$UBLOCK_ID version=$UBLOCK_VERSION")

        controller.install(
            UBLOCK_ASSET_URI,
            WebExtensionController.INSTALLATION_METHOD_FROM_FILE,
        ).accept({ extension ->
            Log.i(
                TAG,
                "extension_installed id=${extension?.id ?: UBLOCK_ID} version=$UBLOCK_VERSION",
            )
            if (!extensionReady) {
                extensionStatus = "installed (starting)"
                publishStatus()
            }
        }, { error ->
            reportExtensionFailure("extension_install_failed", error)
        })
    }

    private fun reportExtensionFailure(event: String, error: Throwable?) {
        val installError = error as? WebExtension.InstallException
        val detail = installError?.let { "code ${it.code}" }
            ?: error?.javaClass?.simpleName
            ?: "unknown error"
        Log.e(TAG, "$event detail=$detail", error)
        extensionStatus = "failed ($detail)"
        publishStatus()
    }

    private fun safeHost(url: String): String =
        Uri.parse(url).host?.takeIf { it.isNotBlank() } ?: "local page"

    private fun publishStatus() {
        onStatusChanged("GeckoView $GECKOVIEW_VERSION  •  uBlock $extensionStatus  •  $currentPageStatus")
    }

    companion object {
        private const val TAG = "Toobz"
        private const val GECKOVIEW_VERSION = "162.0.20261218144139"
        private const val UBLOCK_VERSION = "1.78.2"
        private const val UBLOCK_ID = "uBlock0@raymondhill.net"
        private const val UBLOCK_ASSET_URI =
            "resource://android/assets/uBlock0_1.78.2.firefox.signed.xpi"
        private const val YOUTUBE_URL = "https://www.youtube.com/"
        private const val YOUTUBE_SEARCH_URL = "https://www.youtube.com/results"

        @Volatile
        private var sharedRuntime: GeckoRuntime? = null
    }
}
