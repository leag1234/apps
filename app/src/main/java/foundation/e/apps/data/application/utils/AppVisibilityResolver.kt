package foundation.e.apps.data.application.utils

import android.content.Context
import com.aurora.gplayapi.helpers.web.WebAppDetailsHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import foundation.e.apps.data.application.data.Application
import foundation.e.apps.data.handleNetworkResult
import foundation.e.apps.data.playstore.utils.GPlayHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppVisibilityResolver @Inject constructor(
    private val gPlayHttpClient: GPlayHttpClient,
    @ApplicationContext private val context: Context
) {
    suspend fun isApplicationVisible(application: Application): Boolean {
        val webAppDetailsHelper = WebAppDetailsHelper().using(gPlayHttpClient)

        val appDetails = withContext(Dispatchers.IO) {
            val result =
                handleNetworkResult { webAppDetailsHelper.getAppByPackageName(application.package_name) }
            val app = result.data ?: return@withContext null

            app.toApplication(context)
        }
        return appDetails != null
    }
}
