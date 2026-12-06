package travel.rhyme.app

import android.app.Application
import org.maplibre.android.MapLibre

class RhymeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
    }
}
