package foundation.e.apps.utils

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import kotlinx.coroutines.CompletableDeferred
import timber.log.Timber

/*
This class is used to to deal with PaCO, and get accurate password result
This class is a singleton
 */
object ParentalControlAuthenticator {

    private const val KEY_PARENTAL_CONTROL_AUTHENTICATION =
        "foundation.e.parentalcontrol.START_AUTHENTICATE" //Parental Control intent
    const val KEY_PARENTAL_CONTROL_RESULT = "authentication_result" //Parental Control Key

    private var launcher: ActivityResultLauncher<Intent>? = null
    private var authResultDeferred: CompletableDeferred<Boolean>? = null

    fun initLauncher(launcher: ActivityResultLauncher<Intent>) {
        this.launcher = launcher
    }

    suspend fun awaitAuthentication(): Boolean {
        authResultDeferred = CompletableDeferred()
        launcher?.let {
            val intent = Intent(KEY_PARENTAL_CONTROL_AUTHENTICATION)
            it.launch(intent)
        } ?: run {
            Timber.e("Err: the launcher is NOT started")
            authResultDeferred?.complete(false)
        }

        // Await the Authenticate from Parental Control
        return authResultDeferred?.await() == true
    }

    fun setResult(result: Boolean) {
        authResultDeferred?.complete(result)
    }
}
