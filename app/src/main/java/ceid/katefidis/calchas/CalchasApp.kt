package ceid.katefidis.calchas

import ceid.katefidis.calchas.surfaces.Surfaces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import android.app.Application
import android.content.Context
import ceid.katefidis.calchas.comms.Launcher
import ceid.katefidis.calchas.data.Capabilities
import ceid.katefidis.calchas.data.CommunicationRepository
import ceid.katefidis.calchas.data.ContactDirectory
import ceid.katefidis.calchas.data.DeviceContext
import ceid.katefidis.calchas.data.PhoneNumbers
import ceid.katefidis.calchas.data.ResearchExport
import ceid.katefidis.calchas.data.SettingsRepository
import ceid.katefidis.calchas.data.db.CalchasDatabase
import ceid.katefidis.calchas.data.sources.CallLogSource
import ceid.katefidis.calchas.data.sources.SmsSource
import ceid.katefidis.calchas.telecom.CallNotifications

/** Hand-written dependency graph; the app is small enough not to need a DI framework. */
class AppGraph(val context: Context) {
    val capabilities = Capabilities(context)
    val settings = SettingsRepository(context)
    val database = CalchasDatabase.create(context)
    val phoneNumbers = PhoneNumbers(context)
    val contacts = ContactDirectory(context.contentResolver, phoneNumbers) { capabilities.contacts }
    val deviceContext = DeviceContext(context)
    val launcher = Launcher(context)
    val repository = CommunicationRepository(
        db = database,
        settings = settings,
        contacts = contacts,
        callLog = CallLogSource(context.contentResolver, contacts),
        sms = SmsSource(context.contentResolver, contacts),
        capabilities = capabilities,
        deviceContext = deviceContext,
    )
    val export = ResearchExport(context.contentResolver, database, repository, settings)
    /** Lives as long as the process; for work that outlasts a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val surfaces = Surfaces(context, repository, settings, appScope)
}

/** The application: builds the [AppGraph] once per process and registers the call notification channels. */
class CalchasApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        CallNotifications.createChannels(this)
    }
}

/** The process-wide [AppGraph], reachable from any context (activities, services, receivers, widgets). */
val Context.graph: AppGraph get() = (applicationContext as CalchasApp).graph
