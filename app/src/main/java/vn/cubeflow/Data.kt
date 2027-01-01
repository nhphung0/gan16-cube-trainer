package vn.cubeflow

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.*
import kotlinx.serialization.json.Json

@Entity
data class Mastery(@PrimaryKey val id: String, val reps: Int = 0, val days: Int = 0,
    val ease: Double = 2.5, val due: Long = 0, val elapsed: Long = 0, val mistakes: Int = 0)

@Serializable
@Entity
data class Solve(@PrimaryKey(autoGenerate = true) val id: Long = 0, val date: Long, val scramble: String,
    val duration: Long, val penalty: Int, val turns: String, val gyro: String, val target: String)

@Dao
interface History {
    @Query("SELECT * FROM Solve ORDER BY id DESC") fun solves(): Flow<List<Solve>>
    @Query("SELECT * FROM Mastery") fun mastery(): Flow<List<Mastery>>
    @Insert suspend fun save(solve: Solve): Long
    @Query("SELECT * FROM Solve") suspend fun allSolves(): List<Solve>
    @Update suspend fun editSolve(row: Solve)
    @Delete suspend fun removeSolve(row: Solve)
    @Insert suspend fun importSolves(rows: List<Solve>)
    @Upsert suspend fun update(mastery: Mastery)
}
@Database(entities = [Solve::class, Mastery::class], version = 1)
abstract class CubeDatabase : RoomDatabase() { abstract fun history(): History }

val wca = listOf("FFFFFF","F42536","00B665","FFD500","FF7214","1670F5")
val gan = listOf("FFF8DC","FF4751","0ED49A","FFDA22","FF912D","2489FF")

@Serializable
data class Settings(
    val language: String = "vi", val scheme: Int = 1, val custom: List<String> = gan,
    val gloss: Boolean = true, val badge: Boolean = true, val vibration: Boolean = true,
    val sound: Boolean = true, val inspection: Boolean = true, val mac: String = "",
    val offset: Quaternion = Quaternion(), val lastCheck: Long = 0,
    val methods: List<String> = listOf("BASIC"),
    val rearStyle: Int=0, val moveBadge: Boolean=true, val masking: Boolean=false,
    val turnMs: Int=200, val hintColor: Int=0x34C759, val undoColor: Int=0xFF3B30,
    val rearColor: Int=0x5AC8FA, val rearUndo: Int=0xFF8A80,
    val theme: Int=0, val portrait: Boolean=false, val contrast: Boolean=false,
    val study: Study=Study(), val randomState: Boolean=true,
    val keepScreenOn: Boolean=true, val centerFourU: Boolean=false, val gyroAxes: Int=0
) {
    val palette get() = if(contrast) listOf("FFFFFF","D40026","00A54F","FFED00","FF7900","0049E6") else when(scheme) { 0 -> wca; 1 -> gan; else -> custom }
}
private val Context.prefs by preferencesDataStore("cube")
val json = Json { ignoreUnknownKeys = true }
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val history = Room.databaseBuilder(app, CubeDatabase::class.java, "training.db").build().history()
    private val key = stringPreferencesKey("settings")
    val settings = app.prefs.data.map { p -> p[key]?.let { json.decodeFromString<Settings>(it) } ?: Settings() }
        .stateIn(scope, SharingStarted.Eagerly, Settings())
    fun edit(change: (Settings) -> Settings) {
        scope.launch {
            app.prefs.edit { p ->
                val old = p[key]?.let { json.decodeFromString<Settings>(it) } ?: Settings()
                p[key] = json.encodeToString(change(old))
            }
        }
    }
    suspend fun read(): Settings = app.prefs.data.first()[key]?.let { json.decodeFromString<Settings>(it) } ?: Settings()
    val updates by lazy { GitHubUpdateManager(this) }
    val mock = MockGanCubeConnection()
}
class CubeApp : Application() { val container by lazy { AppContainer(this) } }
