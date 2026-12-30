package com.citywalk.app

import android.app.Application
import androidx.room.Room
import com.citywalk.app.data.RecordingRepository
import com.citywalk.app.data.local.CitywalkDatabase
import com.citywalk.app.data.local.MIGRATION_1_2
import com.citywalk.app.data.local.MIGRATION_2_3
import com.citywalk.app.diagnostics.DiagnosticJournal
import com.citywalk.app.diagnostics.AccelerometerCapture

class CitywalkApp : Application() {
    val database: CitywalkDatabase by lazy {
        Room.databaseBuilder(this, CitywalkDatabase::class.java, "citywalk.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
    val recordingRepository: RecordingRepository by lazy { RecordingRepository(database) }
    val diagnostics: DiagnosticJournal by lazy { DiagnosticJournal(this) }
    val accelerometerCapture: AccelerometerCapture by lazy { AccelerometerCapture(this, diagnostics, database) }
}
