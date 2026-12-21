package lol.bestai.rjnish

import android.app.Application
import androidx.work.Configuration

// WorkManager requests this configuration on first use. Chat startup does not
// depend on initializing the downloads database in a content provider.
class RjnishApplication : Application(), Configuration.Provider {
    override fun onCreate() {
        super.onCreate()
        lol.bestai.rjnish.data.BridgeLink.restore(this)
    }
    override val workManagerConfiguration by lazy { Configuration.Builder().build() }
}
