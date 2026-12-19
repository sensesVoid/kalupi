package id.kalupi.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// The unique index is the dedupe: the same notification (package, text, time) is stored once.
@Entity(
    tableName = "quarantine",
    indices = [Index(name = "idx_quarantine_dedupe", value = ["packageName", "rawText", "postedAt"], unique = true)],
)
data class QuarantineEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val rawText: String,
    val amountCentavos: Long,
    val merchant: String,
    val postedAt: Long,
    val status: String,
)
