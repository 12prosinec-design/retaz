package sk.retaz.studio

import android.app.Application
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.player.Player
import sk.retaz.studio.weather.WeatherRepo

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        FairyManager.init(this)
        Player.init(this)
        WeatherRepo.loadCache()
    }
}
